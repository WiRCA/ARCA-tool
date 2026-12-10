### Build Status

[![Build Status](http://wirca.soberit.hut.fi:8000/jenkins/buildStatus/icon?job=GitHub ARCA Test)](http://wirca.soberit.hut.fi:8000/jenkins/job/GitHub%20ARCA%20Test/)

# ARCA-tool Readme

ARCA-tool is the finalist project of the [Software Development Project (2011-2012)](http://www.soberit.hut.fi/T-76.4115/) course in Aalto University.

ARCA-tool is a tool for doing root cause analysis. It is a web application implemented with Kotlin and Spring Boot. The original version used Play! framework.

Current version includes:

  - Registering user accounts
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
  - Causes can be downloaded as a cvs file
  - Causes and corrective actions can be monitored through a separate monitoring view
    - Search can be filtered with multiple ways
    - Causes and corrective actions can be liked
    - States of causes and corrective actions can be changed

# Installation

You need a Java 25 JDK and PostgreSQL. Docker or Podman can provide the database:

```bash
docker compose up -d --wait
./gradlew bootRun
```

The application is then available at `http://localhost:8080`. To use another PostgreSQL server, create the empty databases `arca_db` and `user_db` and set the variables below. The application creates and updates the tables when it starts. `./gradlew bootJar` builds a runnable jar.

| Variable | Purpose |
|---|---|
| `ARCA_MAINDB_URL`, `ARCA_USERDB_URL` | JDBC URLs of the two databases |
| `ARCA_DB_USERNAME`, `ARCA_DB_PASSWORD` | Database credentials |
| `ARCA_BASE_URL` | Public address of the application, used in invitation links |
| `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` | Mail server for invitations. Without a host, invitation links are only written to the log |
| `ARCA_MAIL_FROM` | Sender of the invitations |

Run only one copy of the application per database: live updates of the graph and login sessions are not shared between copies.

`SPRING_BOOT_MIGRATION_PLAN.md` has notes for upgrading an installation of the original Play version.

# Testing

`./gradlew check` runs the JVM tests. `ACCEPTANCE_TESTING.md` describes the browser tests.
