# Local acceptance environment

This setup provides disposable PostgreSQL databases for manual browser acceptance. It is separate from the existing `docker-compose.yml`, uses a different host port and volume, and must not be pointed at production data.

## Start the databases

With Docker Compose:

```bash
docker compose -f docker-compose.acceptance.yml up -d --wait
```

With Podman on macOS, initialize and start a Podman machine if one is not already available, then use:

```bash
podman machine init
podman machine start
podman compose -f docker-compose.acceptance.yml up -d
```

If the default host port is occupied, set `ARCA_ACCEPTANCE_DB_PORT` before starting Compose and point `ARCA_MAINDB_URL` and `ARCA_USERDB_URL` at that same port when starting Spring.

The Compose project initializes an empty `arca_db` and `user_db` with a PostgreSQL-compatible schema needed by the current Spring application. The schema is a local acceptance fixture, not an execution or conversion of the historical MySQL migrations. Initialization scripts run only when the dedicated `arca_acceptance_postgres_data` volume is first created.

The default database password (`arca-acceptance-only`) is for this loopback-only local test service. To override it, export `ARCA_DB_PASSWORD` before both starting Compose and the Spring app. The same value must be used for each.

## Start the Spring app

Run from the repository root. The acceptance profile defaults to connecting to the Compose service through `localhost:55432`:

```bash
SPRING_PROFILES_ACTIVE=acceptance ./gradlew bootRun
```

The app should be reachable at `http://localhost:8080/`. Playwright MCP (or another browser runner) must be able to reach that URL from its browser environment; if its browser runs remotely or in a separate container, expose/forward the app port through that environment rather than changing the database to a production endpoint.

To override database addresses, usernames, or credentials, set `ARCA_MAINDB_URL`, `ARCA_USERDB_URL`, `ARCA_DB_USERNAME`, and `ARCA_DB_PASSWORD`. Do not put real credentials in the repository.

## Stop and reset

Stop the acceptance service while keeping its local test data:

```bash
docker compose -f docker-compose.acceptance.yml down
```

To discard and recreate only the acceptance database volume, use `down -v` with this same Compose file. This permanently removes acceptance data; do not run it against the existing `docker-compose.yml` stack or any non-test environment.

The existing `docker-compose.yml` and its `arca_postgres_data` volume are unchanged.
