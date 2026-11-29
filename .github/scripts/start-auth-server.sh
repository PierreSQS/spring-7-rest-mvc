#!/usr/bin/env bash

# Fail on unhandled command errors, unset variables, or errors inside a pipeline.
set -euo pipefail

# The : command does nothing. The expansion requires a nonempty secret without printing it.
: "${AUTH_E2E_CLIENT_SECRET:?Set AUTH_E2E_CLIENT_SECRET before starting the server}"
# In ${1:?message} and ${2:?message}, 1 and 2 are the argument positions.
# Bash exits with that message if the argument is missing or empty.
jar_path="${1:?Pass the path of the authorization server JAR}"
runtime_dir="${2:?Pass the directory for the PID and startup log}"
issuer_url='http://localhost:9000'
startup_timeout_seconds=45
auth_log="$runtime_dir/auth-server.log"

if [[ ! -f "$jar_path" ]]; then
    echo "Authorization server JAR is missing." >&2
    exit 1
fi
mkdir -p "$runtime_dir"

fail_startup() {
    echo "$1" >&2
    # Extract known startup messages only. Full log lines can carry application data.
    if ! grep -Eo 'Web server failed to start[.] Port [0-9]+ was already in use[.]|Address already in use|Tomcat started on port [0-9]+ [(]http[)]|UnsupportedClassVersionError|Unable to access jarfile|Invalid or corrupt jarfile' "$auth_log" | tail -n 6 >&2; then
        echo "No recognized startup message in the authorization server log." >&2
    fi
    exit 1
}

# The development server enables Spring Security TRACE in application.properties.
nohup java -jar "$jar_path" --server.address=127.0.0.1 \
    --logging.level.org.springframework.security=INFO >"$auth_log" 2>&1 </dev/null &
auth_server_pid=$!
printf '%s\n' "$auth_server_pid" >"$runtime_dir/auth-server.pid"

deadline=$((SECONDS + startup_timeout_seconds))
readiness_failure='OpenID discovery did not return a successful response'
while (( SECONDS < deadline )); do
    if ! kill -0 "$auth_server_pid" 2>/dev/null; then
        fail_startup "Authorization server exited during startup."
    fi

    # The server binds to IPv4 loopback. Discovery confirms it can serve OAuth metadata.
    if metadata=$(curl --ipv4 --fail --silent --max-time 2 "$issuer_url/.well-known/openid-configuration"); then
        # Only follow a signing-key URL under the expected local issuer.
        if jwks_uri=$(jq -er --arg issuer "$issuer_url" '
            select(.issuer == $issuer)
            | .jwks_uri
            | select(type == "string" and startswith($issuer + "/"))
        ' <<< "$metadata" 2>/dev/null); then
            # The Resource Server needs at least one public key to verify the JWT.
            if curl --ipv4 --fail --silent --max-time 2 "$jwks_uri" |
                jq -e '.keys | type == "array" and length > 0' >/dev/null 2>&1; then
                echo "Authorization server metadata and signing keys are ready."
                exit 0
            fi
            readiness_failure='the signing-key endpoint did not return a nonempty key set'
        else
            readiness_failure='OpenID discovery did not return the expected issuer and signing-key URL'
        fi
    else
        readiness_failure='OpenID discovery did not return a successful response'
    fi
    sleep 1
done

fail_startup "Authorization server was not ready after $startup_timeout_seconds seconds: $readiness_failure."
