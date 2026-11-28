#!/usr/bin/env bash

set -euo pipefail

: "${AUTH_E2E_CLIENT_SECRET:?Set AUTH_E2E_CLIENT_SECRET before starting the server}"
jar_path="${1:?Pass the path of the authorization server JAR}"
runtime_dir="${2:?Pass the directory for the PID and startup log}"
issuer_url='http://localhost:9000'

if [[ ! -f "$jar_path" ]]; then
    echo "Authorization server JAR is missing." >&2
    exit 1
fi
mkdir -p "$runtime_dir"

# The development server enables Spring Security TRACE in application.properties.
nohup java -jar "$jar_path" --server.address=127.0.0.1 \
    --logging.level.org.springframework.security=INFO >"$runtime_dir/auth-server.log" 2>&1 </dev/null &
auth_server_pid=$!
printf '%s\n' "$auth_server_pid" >"$runtime_dir/auth-server.pid"

deadline=$((SECONDS + 45))
while (( SECONDS < deadline )); do
    if ! kill -0 "$auth_server_pid" 2>/dev/null; then
        echo "Authorization server exited during startup." >&2
        exit 1
    fi
    if metadata=$(curl --ipv4 --fail --silent --max-time 2 "$issuer_url/.well-known/openid-configuration") &&
        jwks_uri=$(jq -er --arg issuer "$issuer_url" '
            select(.issuer == $issuer)
            | .jwks_uri
            | select(type == "string" and startswith($issuer + "/"))
        ' <<< "$metadata") &&
        curl --ipv4 --fail --silent --max-time 2 "$jwks_uri" |
            jq -e '.keys | type == "array" and length > 0' >/dev/null; then
        echo "Authorization server metadata and signing keys are ready."
        exit 0
    fi
    sleep 1
done

echo "Timed out waiting for authorization server metadata and signing keys." >&2
exit 1
