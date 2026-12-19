# ARCA-tool

Root cause analysis web application, written in Kotlin and Spring Boot. It was migrated from Play Framework 1.x, which explains some names and the old JavaScript. `README.md` covers running it and `UPGRADING.md` the differences from the Play version.

## Commands

```bash
./gradlew check                                             # all JVM tests (H2, no database needed), and types and tests of frontend/
./gradlew test --tests org.wirca.arca.ApplicationFlowTest   # whole application with security and templates
docker compose -f docker-compose.acceptance.yml up -d --wait   # or podman compose
SPRING_PROFILES_ACTIVE=acceptance ./gradlew bootRun
cd e2e && npm install && npm test                           # browser tests against the running application
cd frontend && npx vitest                                   # tests of the React pages while working on them
docker compose --profile app up -d --build                  # the application itself in a container
```

There is no linter. Run the browser tests after changing templates, JavaScript or the endpoints they call: the JVM tests do not execute JavaScript.

## Structure

- `src/main/kotlin/org/wirca/arca/`: one package per domain, each with its model, repository, services and controllers:
  - `rcacase`: the case itself, its creation (also the tutorial case), its details form, and the access rules in `CaseAccess.kt`.
  - `casepage`: the shared case page at `/cases/{urlHash}`, its CSV, and the live event stream that the API publishes to.
  - `cause`: causes, relations and corrections, with their API controllers.
  - `classification`: classifications, dimensions, the classification table and diagrams.
  - `sharing`: the owner's sharing dialog and invitations to a case.
  - `monitoring`: the monitoring pages across cases.
  - `user`: accounts, login, passwords, registration and mail.
  - `web`: the static pages and what controllers share, such as the API error handler; `config`: Spring setup only.
- `src/main/resources/openapi/openapi.yaml`: the JSON API under `/api`, written by hand. The build generates a controller interface per tag and the request and response models into `org.wirca.arca.api` (`build/generated/openapi`); `schemaMappings` in `build.gradle.kts` reuse existing classes instead. Swagger UI shows it at `/swagger-ui/index.html` in the `dev` and `acceptance` profiles.
- `src/main/resources/templates/`: Thymeleaf. `main.html` is the normal layout and `case-page.html` the full-screen layout of the graph, diagram and table.
- `src/main/resources/public/javascripts/`: the original jQuery 1.7 client, without a build step. Pages pass data and URLs to it in `window.arca`.
- `frontend/`: the pages in React and TypeScript, for now the cause graph and the classification diagram, with a directory for each page and `shared/` for what they share. Gradle downloads Node, generates the API types from `openapi.yaml` into `frontend/src/api` and builds the pages into the jar under `/app`. A page gets its data from its Thymeleaf template in `window.arca`. Its texts are listed in `shared/messages.ts`, and the template names their groups for `@pageMessages`. Calculations, such as what an event does to the graph (`graph.ts`), are plain functions with tests.
- `e2e/`: Playwright tests. Prepare data with the `prepare…` and `createCase` helpers, use the menus only for what the test is about, and never wait for a fixed time.
- `src/test/kotlin/`: tests of the whole application extend `FullApplicationTest` (fresh databases, `register`, `createCase`, and a `Browser` that keeps the session and sends the CSRF token). Repository tests use `MainDatabase`, which creates the real `maindb` schema with the Flyway migrations: never hand-write tables. Rows inserted with an explicit id use ids from 1000, because the sequences start at 1.
- `src/main/resources/db/migration/`: Flyway migrations, run at startup and by the tests: `maindb`, `userdb`, and `userdb-postgresql` for what H2 does not support. `docker/postgres/init/` only creates the second database.

## Finding legacy behaviour

The Play sources are only in git history. Commit `5a2ab84^` has the controllers, models, views, routes and tests; the navigation, login and message files were removed earlier:

```bash
git show 5a2ab84^:app/controllers/RCACaseController.java
git show f24a522^:app/views/tags/login.html
```

## Rules

- There are two databases, `maindb` (cases) and `userdb` (accounts, case membership), without a shared transaction. Use the qualified JDBC template or transaction manager.
- `maindb` is accessed with explicit `JdbcTemplate` SQL and `userdb` with Spring Data JPA. Keep the legacy table and column names.
- Pages are HTML under resource paths (`/cases/{urlHash}`, `/cases/{urlHash}/table`); JSON belongs to the API under `/api`. Paths identify a case by its `urlHash`; only the case selection of monitoring and the invitation links still carry case ids.
- Change the API by editing `openapi.yaml` first and then implementing the generated interface; `ApiContractTest` fails if an `/api` endpoint and the spec differ. API errors are `ResponseStatusException`s, which `ApiExceptionHandler` answers as `application/problem+json`; the pages show `detail` to the user.
- Enumerations in JSON are descriptive names (`PROCESS_AREA`, `FIXED`), not the integers stored in the database.
- Check access with the functions in `CaseAccess.kt`. Viewing a public case never implies managing it: members may edit, only the owner may share, change visibility or edit classifications. Changes to the cause graph go through `canEditGraph`: anonymous visitors may change a public case only if its owner has allowed it.
- Change the schema with a new migration, never by editing one that has been released. `userdb` and `userdb-postgresql` share their version numbers.
- The API uses the HTTP methods for what they mean (`POST` creates, `PUT` replaces, `PATCH` changes, `DELETE` removes); a page form posts. Never change state in a `GET`. `arca-common.js` adds the CSRF token to jQuery requests, and `apiRequest()` sends JSON to the API.
- Names are stored and sent as plain text. In JavaScript use `.text()` or `escapeHtml()`, never `.html()` with user text.
- Every UI change that adds or changes visible text updates the translations of all languages, currently `messages.properties` and `messages_fi.properties`. If a translation cannot be written with confidence, add the best attempt and tell the user which texts need checking.
- In Finnish an RCA case is an *analyysi*, or a *juurisyyanalyysi* in headings, never a *tapaus*.
- Keep the MIT copyright header in files that have one, and use the text in `.idea/copyright/wirca2013.xml` (2011 - 2013) for new files under `src/main`. Tests have no header.
