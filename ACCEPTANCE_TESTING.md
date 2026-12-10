# Local acceptance environment

This setup provides disposable PostgreSQL databases and a test mail server for browser acceptance. It is separate from the existing `docker-compose.yml`, uses a different host port and volume, and must not be pointed at production data.

## Start the services

With Docker Compose:

```bash
docker compose -f docker-compose.acceptance.yml up -d --wait
```

With Podman on macOS, initialize and start a Podman machine if one is not already available, then use:

```bash
podman machine init
podman machine start
podman compose -f docker-compose.acceptance.yml up -d --wait
```

If the default host port is occupied, set `ARCA_ACCEPTANCE_DB_PORT` before starting Compose and point `ARCA_MAINDB_URL` and `ARCA_USERDB_URL` at that same port when starting Spring.

The Compose project initializes an empty `arca_db` and `user_db` with a PostgreSQL-compatible schema needed by the current Spring application. The schema is a local acceptance fixture, not an execution or conversion of the historical MySQL migrations. Initialization scripts run only when the dedicated `arca_acceptance_postgres_data` volume is first created.

The default database password (`arca-acceptance-only`) is for this loopback-only local test service. To override it, export `ARCA_DB_PASSWORD` before both starting Compose and the Spring app. The same value must be used for each.

The mail server is Mailpit. It delivers nothing: the invitations that the application sends are shown at `http://localhost:58025`.

## Start the Spring app

Run from the repository root. The acceptance profile defaults to connecting to the Compose service through `localhost:55432`:

```bash
SPRING_PROFILES_ACTIVE=acceptance ./gradlew bootRun --args='--server.address=0.0.0.0'
```

The app should be reachable at `http://localhost:8080/`. Binding to `0.0.0.0` lets a browser runner in a separate container reach the host app through the host's forwarded address; only use this on a trusted development machine/network, and configure the browser runner with the correct host URL. This does not expose PostgreSQL beyond loopback. Do not change the databases to a production endpoint.

To override database addresses, usernames, or credentials, set `ARCA_MAINDB_URL`, `ARCA_USERDB_URL`, `ARCA_DB_USERNAME`, and `ARCA_DB_PASSWORD`. Do not put real credentials in the repository.

## Run the browser tests

With the application running, and Node.js and Chrome installed:

```bash
cd e2e
npm install
npm test
```

The tests are independent of each other and register new users on every run, so the database does not need to be reset. To run some of them, use for example `npm test -- graph` or `npm test -- -g "renamed"`.

After a failure `npm run report` shows a screenshot and a trace, in which you can step through what the browser did. `npm test -- --ui` runs the tests interactively.

Set `ARCA_URL` if the application is not at `http://localhost:8080`, and `ARCA_BROWSER_CHANNEL` to use another installed browser such as `msedge`.

## Stop and reset

Stop the acceptance service while keeping its local test data:

```bash
docker compose -f docker-compose.acceptance.yml down
# or
podman compose -f docker-compose.acceptance.yml down
```

To discard and recreate only the acceptance database volume, use `docker compose -f docker-compose.acceptance.yml down -v` (or `podman compose -f docker-compose.acceptance.yml down -v`). This permanently removes acceptance data; do not run it against the existing `docker-compose.yml` stack or any non-test environment.

The development stack in `docker-compose.yml` uses the same schema scripts but a separate volume, `arca_postgres_data`.
