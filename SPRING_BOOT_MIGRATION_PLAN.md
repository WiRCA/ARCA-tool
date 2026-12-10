# Spring Boot migration status

Updated 2026-12-10. The earlier detailed plan and route inventory are in the git history of this file.

**Status:** the features of the Play application work in the Spring Boot application. The Play sources have been removed; `CLAUDE.md` tells how to read them from git.

## Verified

- `./gradlew check`, including `ApplicationFlowTest`, which runs the security filters, templates and schema together.
- `e2e/acceptance.mjs` in Chrome against PostgreSQL: registration, tutorial case, case creation with imported classifications, sharing, simultaneous editing by two people, likes, corrective actions, classification, relations, moving nodes, classification table and diagram, monitoring, CSV export, unsharing, and returning to a private case after login.

Not verified: sending mail through a real SMTP server, and data from a real Play installation.

## Routes of the Play application

| Route | Status |
|---|---|
| `/`, `/user`, `/register`, `/about`, `/contact`, `/monitoring` | Migrated |
| `/invitation/{id}/{case}/{hash}` | Migrated; links mailed by the Play application still work |
| `/CreateRCACase` | Migrated, including importing classifications; `/rcacases/new` is the new address |
| `/{URLHash}` and its `/update`, `/csv`, `/table`, `/dimensions` | Migrated |
| `/{controller}/{action}` | Only the actions that the pages use. Changes require POST, also where Play accepted GET |
| `/googleplus` | Retired (410): Google has shut the API down |
| `DimensionDiagramController/nameEdge` | Not migrated: it never saved anything and no menu opened it |
| Play Secure and Press modules | Replaced by Spring Security; asset bundling is not needed |

## Intended differences from the Play application

- Passwords are stored with salted PBKDF2. SHA-1 hashes from the Play database are accepted and replaced at the next login.
- Monitoring shows only cases that the user may view. Play returned any case by its id.
- Only the owner can see who a case is shared with.
- Members can edit the details of a case; Play had no edit page.
- The owner can also rename and delete causes that others created; Play allowed this only on the server side.
- Removed: Google Analytics (the property type no longer exists) and Google+ scripts.

## Upgrading a Play installation

There is no migration tool, and this has not been tried with real data. The table and column names are unchanged, so the data can be copied from MySQL to PostgreSQL table by table, for example with pgloader:

1. Bring the MySQL databases to the last version in `db/migrate/production`.
2. Create the PostgreSQL databases with the scripts in `docker/postgres/init`, and empty the `dimension` table.
3. Copy `arcatool` to `arca_db` and `arcatooluser` to `user_db` as data only, keeping the ids. `rcacase` and `cause` refer to each other, so add `rcacase_problem_fk` after copying. Some columns that could be null in MySQL are required, for example `rcacase.ownerId`.
4. Set every sequence past the largest id of its table. The sequences in `arca_db` are named `<table>_seq`.

Users keep their passwords.

## Open decisions

- **Schema changes.** The schema is created by the Docker init scripts only. Choose a tool such as Flyway before the first production schema change.

## Operational limits

- Run one copy of the application per database. Live updates go through the memory of the process (200 events per case), so people connected to different copies would not see each other's changes until they reload. Nothing is lost: the changes themselves are in the database. After a restart open pages reload themselves. Login sessions are in memory too, so a restart logs people out.
- The two databases have no shared transaction. A case is rolled back if saving its membership fails. If the final commit of the case fails after that, the user has a membership to a case that does not exist, which is ignored. Back up both databases together.
