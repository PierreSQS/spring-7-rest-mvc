---
paths:
  - "compose.yaml"
  - ".env.example"
  - "src/main/resources/**/*"
  - "src/test/**/MySqlIT.java"
---

# Database environments and profiles

Loaded with `CLAUDE.md` when Claude reads or edits one of the files above. Moved out of `CLAUDE.md` to keep the context of every session small.

| Environment | Database / connection | Schema management | Configuration |
|---|---|---|---|
| Default application and H2 tests | In-memory H2; Compose disabled via `spring.docker.compose.enabled=false` (it is on by default once `spring-boot-docker-compose` is on the classpath, and this line applies to every profile that does not override it) | Hibernate generates schema; Flyway off | `src/main/resources/application.properties` |
| `localmysql` with Compose | `mysql:9.5` (pinned, not `latest`), host port **3308** (shared with the containers of other lessons: only one can run at a time), container `mysql-spring7-rest-sec17-chap180`, database `jt_spring7_rest_sec17_chap180_db` | Flyway on; `ddl-auto=validate` | `application-localmysql.properties` (`spring.docker.compose.enabled=true`) and `compose.yaml` |
| `testcontainers` (tests only) | Shared `mysql:9.5` container; connection supplied by `@ServiceConnection` | Flyway on; `ddl-auto=validate` | `src/test/resources/application-testcontainers.properties` |

The `localmysql` profile declares **no** `spring.datasource.*` of its own: url, user and password all come from Compose, so the profile only works with Compose enabled. It does configure a Hikari pool named `RestDB-Pool` (max 5 connections) and logs formatted SQL with its bind values.

Flyway warns `Using MySQL 9.5 which is newer than the version Flyway has been verified with` - expected, the migrations apply normally. Both the Compose service and the Testcontainers image are pinned to `mysql:9.5`; keep them equal so local runs and tests validate on the same server.

## Compose setup and lifecycle

1. Copy `.env.example` to `.env` beside `compose.yaml`.
2. Fill in `MYSQL_USER`, `MYSQL_PASSWORD` and `MYSQL_ROOT_PASSWORD`. The file is Git-ignored; Compose rejects missing values.
3. Start with the `localmysql` command of `CLAUDE.md` section 2. Boot waits for the container to become healthy.

| Detail | Behavior |
|---|---|
| Project isolation | Keep the Compose project name `spring-7-rest-mvc-sb411-sec17-chap180` and the fixed `container_name` `mysql-spring7-rest-sec17-chap180`: both name this lecture, so Docker cannot mix the container up with one from another lesson. The project name matters most: when a container of the same project is already running, Boot skips `docker compose up` and connects to it, whatever its database. Rename project, container, volume and database together, and only when a new Flyway migration changes the schema: a lecture without one keeps the previous names, so the names show the chapter in which the current schema was first created. |
| Graceful shutdown | `spring.docker.compose.stop.command=down` with `stop.arguments=-v` makes Boot run `docker compose down -v`, removing the container, network and the named data volume. The next start migrates and seeds a fresh database. |
| Forced termination | No shutdown hook runs; the container and its data remain. The data directory is the **named** volume `mysql-spring7-rest-sec17-chap180-data` (declared in `compose.yaml` with an explicit `name:`, so Compose adds no project prefix), so a leftover can be inspected or removed by name instead of being an anonymous hash. |
| Changed credentials or database name | `MYSQL_USER`, `MYSQL_PASSWORD` and `MYSQL_DATABASE` only affect an **empty** volume: renaming one without `docker compose down -v` produces `Access denied`. That command removes the old container and volume, and deletes their data. |

The `src/scripts/*.sql` files are leftovers of the standalone MySQL of earlier lessons (port 3307); nothing uses them any more.

## Migration rule

**Add a new migration whenever an entity column changes; never edit an applied migration.**

Store migrations in `src/main/resources/db/migration` using `V<n>__description.sql`. H2 can still start successfully when the MySQL schema is out of sync; `localmysql` validates it and fails.
