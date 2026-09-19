# Copilot instructions for ARCA-tool

## Project status and architecture

ARCA-tool is a root-cause-analysis web application being migrated from the legacy Play Framework 1.x application to Kotlin/Spring Boot. The README references Play 1.2.3 and a custom Play build based on an older upstream commit. Treat the Gradle build and `src/` as the active migration target:

- `src/main/kotlin/org/wirca/arca/ArcaApplication.kt` starts the Spring Boot application.
- Spring MVC controllers are in `src/main/kotlin/org/wirca/arca/{controller,user,rca}`. Views are Thymeleaf templates under `src/main/resources/templates`, and legacy browser assets are under `src/main/resources/public`.
- RCA domain entities (`RcaCase`, `Cause`, `Classification`, `ClassificationPair`, and dimensions) are being converted to Kotlin/JPA in `src/main/kotlin/org/wirca/arca/rca`.
- Persistence currently exposes separate `mainDbJdbcTemplate` and `userDbJdbcTemplate` beans in `PersistenceConfiguration`; do not silently collapse the two-database design.
- `db/migrate/` contains the original schema and ordered production/test SQL migrations. Preserve existing table and column names when completing the Kotlin migration.
- The original Play application remains in `app/`, `conf/`, `test/`, and `app/views/`. It is the main reference for legacy behavior, routes, templates, and functional tests, but it is not part of the current Gradle compilation.

The migration is incomplete. Several Kotlin files still contain commented Play-era code or Java remnants, and not all legacy controllers/features have Spring replacements. Trace behavior through the corresponding old controller/model/template before implementing a replacement.

## Build, run, and test

Use the checked-in Gradle wrapper from the repository root:

```bash
./gradlew build
./gradlew bootRun
./gradlew test
./gradlew test --tests org.wirca.arca.ArcaApplicationTests
./gradlew check
```

`./gradlew tasks --all` lists the available tasks. There is currently no dedicated lint or formatting task in `build.gradle.kts`.

The active build uses Kotlin 2.4, Spring Boot 4.1, and the Java toolchain configured in `build.gradle.kts`. `HELP.md` mentions Java 24, but the build file currently requests Java 25; follow the build file when diagnosing toolchain issues and keep those files consistent when changing the toolchain.

The current test suite is small and the repository is mid-migration: as of this baseline, `./gradlew test` fails during Kotlin compilation because `Cause.kt` still references unavailable `Sort`/`SortType` APIs. Do not treat a failed test run as evidence that an unrelated change caused the failure without checking the compiler output.

The legacy Play project documents these commands, which require the project-specific Play 1 distribution and its dependencies:

```bash
play deps --sync
play migrate:create --%prod
play migrate:up --%prod
play run --%prod
play test
```

Legacy functional tests live in `test/*.test.html`; when using the Play tool, run an individual test file with `play test test/Authentication.test.html`.

## Configuration

- Spring configuration is in `src/main/resources/application.yaml`; development-only logging and devtools settings are in `application-dev.yaml`.
- The current YAML expects two PostgreSQL databases (`arca_db` and `user_db`) on `localhost`; credentials and database availability are environment-specific. Avoid committing real credentials.
- `SecurityConfiguration` owns the current Spring Security filter chain. Public static paths and `/` are explicitly permitted; new endpoints must be checked against the intended authentication behavior.
- `LocaleConfiguration` uses a session locale and the `language` request parameter. Keep message keys in both `messages.properties` and `messages_fi.properties` when adding user-facing text.

## Code conventions specific to this repository

- Keep the package/domain terminology used by the migration (`RcaCase` in Kotlin, while the legacy code calls it `RCACase`). Use the current Kotlin package `org.wirca.arca.rca` for new migrated domain code.
- Preserve legacy schema names and relationships in JPA annotations, including names such as `rcacase`, `cause`, `classification`, `classificationpair`, `rcaCaseId`, and `URLHash`.
- Repository classes currently use explicit `JdbcTemplate` queries and named qualified beans rather than Spring Data repository interfaces. Match that pattern unless the persistence layer is intentionally redesigned.
- Thymeleaf templates are a migration of Play templates and often retain old expressions or JavaScript assumptions. When changing a page, inspect its layout fragment (`main.html`), navigation, controller model attributes, and page JavaScript together.
- The UI relies on the existing legacy JavaScript/CSS bundle and endpoint names. Preserve those paths and response shapes while migrating controllers.
- Keep database changes synchronized across both `db/migrate/production` and `db/migrate/test` where the schema change applies to both environments.
- Existing source files retain the repository's MIT copyright headers; preserve them in migrated files.
