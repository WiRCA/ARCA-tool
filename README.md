# ARCA-tool

ARCA-tool is the finalist project of the [Software Development Project (2011-2012)](http://www.soberit.hut.fi/T-76.4115/) course in Aalto University.

ARCA-tool is a tool for doing root cause analysis. It is a web application implemented with Kotlin and Spring Boot. The original version used Play! framework.

Current version includes:

  - Registering user accounts, and changing or resetting the password
  - Making cause-effect diagrams for RCA Cases
    - Adding subcauses to causes
    - Adding additional relations between causes
    - Deleting causes
    - Renaming causes
    - Adding corrective actions for causes
    - Recommending and de-recommending causes
    - Creating classifications for causes
    - Tagging causes with classifications
  - Opening a view with the RCA Case condensed into a classification diagram
    - Opening relations between classifications to see a deeper dimension
    - Seeing the causes related to different classification relations
  - Viewing percentage statistics and charts about the cause classification distribution
    - Categorized by percentage of total amount/ with corrective actions /with recommendations
    - Also pie charts related to the abovementioned figures
  - Sharing RCA Cases by email
  - Users can be invited even if they do not have an account
  - Cause-effect diagrams can be made simultaneously by multiple people, collaboratively
  - Causes can be downloaded as a CSV file
  - Causes and corrective actions can be monitored through a separate monitoring view
    - Search can be filtered with multiple ways
    - Causes and corrective actions can be liked
    - States of causes and corrective actions can be changed

# Running

With Docker or Podman, and nothing else installed:

```bash
docker compose --profile app up -d --build
```

The application is then available at `http://localhost:8080`, with its data in a Docker volume.

## API

The pages use a JSON API under `/api`, defined by hand in [`openapi.yaml`](src/main/resources/openapi/openapi.yaml); the Kotlin controller interfaces and models are generated from it at build time. With the `dev` or `acceptance` profile, Swagger UI shows it at `http://localhost:8080/swagger-ui/index.html`. Its requests use the session of the browser, so log in to the application first.

## In production

Build the image with `docker build -t arca-tool .` and give it a PostgreSQL server with two empty databases, `arca_db` and `user_db`. The application creates and updates the tables when it starts, so its database user needs the right to do that.

```bash
docker run -d --name arca --stop-timeout 35 -p 127.0.0.1:8080:8080 --env-file arca.env arca-tool
```

| Variable | Purpose |
|---|---|
| `ARCA_MAINDB_URL`, `ARCA_USERDB_URL` | JDBC URLs of the two databases |
| `ARCA_DB_USERNAME`, `ARCA_DB_PASSWORD` | Database credentials |
| `ARCA_BASE_URL` | Public address of the application, used in the links of mails |
| `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` | Mail server for invitations and password reset links. Without a host, the mails are only written to the log, where anyone who can read it could use the links |
| `ARCA_MAIL_FROM` | Sender of the mails |
| `TZ` | Time zone of the dates shown to users, for example `Europe/Helsinki`. The default in a container is UTC |
| `SERVER_REQUEST_HEADER_FORWARDED_STRATEGY` | Set to `web-server` behind a reverse proxy that handles HTTPS and sets the `X-Forwarded-*` headers. The proxy has to be in a private network (10.x, 172.16–31.x or 192.168.x); otherwise list its address in `SERVER_TOMCAT_REMOTEIP_INTERNAL_PROXIES`. Without this, login cookies are not marked secure |

- Use HTTPS through a reverse proxy. The proxy has to allow requests of 30 seconds, because open case pages wait for updates.
- Run only one copy of the application per database: live updates of the graph and login sessions are kept in memory. A restart logs people out, and open pages of private cases then lead through the login back to the case.
- Back up both databases together, because cases and the rights to them are in different ones.
- `/actuator/health` tells whether the application and its databases are working.

`UPGRADING.md` is for installations of the original Play version.

# Development

You need a Java 25 JDK. Start the database and the application:

```bash
docker compose up -d --wait
./gradlew bootRun
```

`./gradlew check` runs the JVM tests. `ACCEPTANCE_TESTING.md` describes the browser tests and `load/README.md` the load tests.
