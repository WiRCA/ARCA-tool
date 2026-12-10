> **Superseded.** Historical notes from the first migration batch; parts are outdated. See `SPRING_BOOT_MIGRATION_PLAN.md`.

# RCA first batch implementation guide

This document is the execution brief for the first migration batch: the RCA domain cluster. The batch is now substantially implemented. This guide is retained as the implementation record; its completed items and intentional deviations are reconciled below before the next migration slice begins.

## Reconciled status (2026-09-19)

This guide is maintained together with `SPRING_BOOT_MIGRATION_PLAN.md`. The roadmap owns overall migration sequencing and phase status; this guide owns detailed RCA implementation status and decisions. Every completed slice must update both documents before the next slice is selected.

### Completed in the first RCA batch

- `RcaCase`, `Cause`, classification, pair, dimension, and enum classes are active Kotlin models.
- RCA repositories use explicit, typed SQL through the `maindb` `JdbcTemplate`.
- `RcaCaseRepository` has schema-backed coverage for generated IDs, reads, updates, URL-hash lookup, ordering, nullable references, and legacy JDBC enum mapping.
- The 2026-10-04 parity slice maps case type/company size enums to their legacy integer values and aligns long-text JPA column declarations with the checked-in SQL contract.
- Cause-tree direction and traversal are covered, including multiple parents, relation detachment, status, likes, and root-cause deletion protection.
- Classification-pair join-table mapping and case/classification filtering are covered.
- Production/test migration parity is checked for the current RCA schema slice.
- Cause relations and classification pairs have deterministic ID ordering through JPA ordering annotations and explicit Kotlin traversal/accessor methods.
- Classification-table and dimension-diagram Spring MVC route shells, view templates, JSON model generation, and access checks are implemented.
- Public/private RCA case CSV export now preserves the legacy `/{URLHash}/csv` route, localized column headings, cause ordering, child IDs, and relation IDs.
- `RcaCaseRepository` hydrates persisted causes, relations, classification-pair memberships, likes, and root-cause references for case lookups.
- Correction, comment, correction-like, and comment-type/status models are active Kotlin models, and correction/comment state is hydrated from the legacy tables.
- `RelationRepository` provides explicit `maindb` JDBC create/delete operations and keeps both in-memory relation collections synchronized.
- Correction/comment mappings now explicitly match the legacy required fields: correction ownership, correction name/description/status, comment text/tag, and comment timestamps.
- The complete Spring test suite passes.

### Intentional deviations from the original guide

- `RcaCaseType` and `CompanySize` use explicit numeric attribute converters: checked-in `SMALLINT` columns and legacy Java values are numeric, so JPA now follows the same persisted values as JDBC.
- User/auth and initial controller flows were implemented before every RCA feature was complete because those flows were required to exercise the migrated application. The original sequencing rule is historical guidance, not a current blocker.
- Current relationship collections retain set semantics. Their current graph accessors are deterministically ID-ordered; exact legacy `SortedSet` behavior in the classification-table and dimension-diagram UI remains a follow-up validation item.
- User case membership now has explicit sorted, idempotent add/remove/access helpers; creation of the RCA case and initial problem remains outside the user entity because it crosses the `userdb`/`maindb` boundary.
- `RcaCaseCreationService` now coordinates case creation, initial root-problem creation, case linkage, and creator membership synchronization across the two repositories. The operation intentionally uses ordered explicit writes rather than pretending the two datasource transactions are atomic.
- Invitation-based registration now transfers all invitation case IDs through `User.addRcaCase`, saves the user, and deletes the invitation inside the `userTransactionManager` transaction. Invalid invitation hashes leave both records untouched.
- The legacy `/invitation/{invitationId}/{rcaCaseId}/{inviteHash}` path accepts both outstanding Play SHA-1-hex-Base64 tokens and the current Spring SHA-256-hex-Base64 token format; token generation is unchanged.
- Legacy GET and POST `/CreateRCACase` routes delegate to the Spring creation flow. The POST adapter maps every verified Play form field, converts numeric case-type/company-size values, treats the company-size `-1` sentinel as unselected, and rejects malformed enum/boolean values. Missing fields use the active `RcaCaseForm` defaults. Blank `rcaCase.importId` is accepted; any nonblank value returns 400 rather than being silently dropped, because the legacy controller is absent and import semantics are unknown. `/rcacases/new`, route security, and CSRF behavior are unchanged. The absent action's exact validation/persistence/redirect contract remains open.
- Cause renaming now has an explicit `maindb` JDBC write and Spring endpoint. It preserves legacy rules: case access is required, only the case owner or cause creator can rename, and the root cause cannot be renamed.
- The `isMultinational` case field now round-trips through both case forms, the creation service, and the case edit/update flow.
- Root cause creation now supplies `cause.updated` (required by legacy migrations), initial status, and coordinates, and attaches the persisted root to the in-memory case graph.
- Correction likes now have `maindb` JDBC add/remove operations and authenticated case-access checks. The response preserves the legacy like count, current-user-liked, and case-owner flags; non-owners' likes are idempotent, while case-owner likes retain the legacy duplicate-count behavior. The legacy UI does not publish correction-like stream events.
- Cause likes now have matching `maindb` JDBC persistence and owner/member/public-case access checks. Owners may add duplicate likes as in the legacy model; a dislike removes one matching row, and non-owners cannot repeat a like or remove another user's like.
- Cause coordinates can now be persisted through the legacy `/CauseController/nodeMoved` path after validating case access. The interactive Spring graph sends signed-in viewers' non-root drag moves as CSRF-protected POSTs; the backend retains its legacy public-case authorization behavior.
- The Spring `/CauseController/addRelation` and `/CauseController/deleteRelation` handlers persist directed relations through `RelationRepository`, allow public-case operations, require access to private cases, reject self/cross-case relations, and delete one matching directed relation at a time. `addRelation` accepts both legacy `causeId,toId` and current graph `fromId,toID` request names; focused MVC tests cover both. Missing or conflicting aliases are rejected.
- The Spring `/CauseController/addCorrection` action inserts the correction with its cause, required name/description, and default `IDEA` status after checking case access. It accepts both legacy `causeId` and current graph `toId`; focused MVC tests cover both and reject a request with neither.
- The legacy `/CauseController/getCorrections` AJAX action now renders an escaped Thymeleaf HTML fragment, ordered corrections, counts, and the current user's like state. Public cases can be read anonymously; private cases require membership or ownership. Correction likes now serialize using the legacy JSON names.
- The legacy `/CauseController/setClassifications` action accepts either the generated Play caller's `classifications` parameter or `rawClassifications`, validates the existing semicolon-delimited `parent:child` payload and that classifications belong to the cause's case, and replaces the join-table membership transactionally. An explicitly empty value clears the cause's classifications; an omitted payload is rejected. Focused MVC tests cover both names and the clear operation.
- Case-level classification create/edit/remove endpoints now preserve the legacy AJAX query parameters and JSON `{success: true}` / `{error: ...}` response shape. All three require the authenticated case owner; removal reports the existing “in use” condition when classification-pair foreign keys prevent deletion. These operations publish the corresponding legacy classification event types.
- The legacy `/{URLHash}/update/{lastReceived}` polling route now long-polls an in-memory, case-scoped bounded event stream. Sequence IDs and `{id,data:{type,...}}` envelopes follow the browser handlers; persisted graph mutations publish legacy event names for cause create/delete/rename/like/move, relation add/delete, correction create, cause reclassification, and classification CRUD.
- Event history is currently local to one application process and retains at most 200 events per case. Restart recovery, multi-instance fan-out, and browser-level verification are still open. A client cursor outside the retained range now receives HTTP 410 and must reload.
- The legacy `/CauseController/addCause` action now creates a child cause and directed child-to-parent relation atomically in `maindb`, initializes its legacy status/timestamp, and calculates the radial layout coordinates from the parent's child count. It publishes the legacy add-cause event including the `classify` flag; the initial graph client passes `classify=false`, while cause classification editing remains deferred.
- The legacy `/CauseController/deleteCause` action now enforces private-case access, root protection, and owner/creator authorization. In one `maindb` transaction it removes relations, likes, correction/comment records, and cause-classification memberships, while detaching any retained classification rows from the deleted cause.
- Retained `user-index.js` references share-management AJAX calls without checked-in Play actions; the current Spring invite handler also differs in request parameter and response format. Do not infer or add a replacement contract until the original controller/generated routes are recovered.
- New registrations now get the legacy private tutorial RCA case: the default RCA metadata, root and nine tutorial causes, eight dimension classifications, tutorial cross-relation, and two sample corrections. The case/root/graph/classifications/corrections use `maindb` repositories; owner membership uses the existing `userdb` path. Registration hashes the submitted password, establishes and persists an authenticated Spring Security session (rotating an existing session ID), and redirects to `/user` or the invited case's URL-hash page. Invalid or missing invitation hashes are rejected. There is no distributed transaction across the two databases.
- Registration accepts the verified legacy uninvited POST names (`user.name`, `user.email`, `user.password`, `password2`) as well as the current flat Spring names. Repeated parameters and conflicting current/legacy aliases are rejected, while the existing password confirmation and invitation checks remain in force. The checked-in Play invitation form posts no `inviteHash`; invited legacy POSTs without that token are intentionally rejected, and hash validation is not weakened. The active Spring invitation form carries its validated token. Focused tests cover both uninvited field formats, alias conflicts/duplicates, password mismatch, and missing/invalid invitation hashes without user saves or invitation consumption.
- Legacy Google Plus sign-in is explicitly retired at `POST /googleplus` with `410 Gone`. The original code calls the now-retired Google+ API v1 `/people/me` endpoint, and this migration has neither OAuth credentials nor a current protocol contract; it does not substitute a different authentication provider. Spring CSRF protection remains in force.
- Selected Play catch-all action paths have Spring aliases without removing current Spring routes; the full list and contract differences are in the route inventory in `SPRING_BOOT_MIGRATION_PLAN.md`. Do not treat a matching URL alone as parameter, response, or authorization parity; the inventory records mismatches and unknown actions. No route was added for stale JavaScript calls lacking a checked-in Play action.
- The Spring public/private case page now has an interactive first slice for authenticated viewers: cause create/rename/delete, like/dislike, relation create/delete, and non-root drag/move. It uses the Spring request CSRF token/header for POSTs, safe text rendering, accessible selection/status controls, and reloads after successful mutations; anonymous viewers see no controls.

### Full route inventory summary (2026-10-04)

The full `conf/routes` audit is recorded in `SPRING_BOOT_MIGRATION_PLAN.md`: **21** non-comment declarations (18 method/path rules, two module directives, and one catch-all), with **17** direct Spring MVC mappings covering 16 explicit controller actions and the favicon 404. Row statuses are **11 migrated, 1 retired, 2 deferred, and 7 unknown/open**; the three RCA mutation parameter mismatches are closed with explicit, required aliases and request-binding tests. The signed-in root redirect, private-case login/return flow, legacy monitoring CSV query, `/public/**` static asset alias, favicon 404, and legacy uninvited registration field names now have focused coverage. The Google Plus endpoint is explicitly retired; missing Play controller sources prevent assumptions about user, case-creation, polling, and case-CSV actions. Remaining work includes the explicitly rejected invited legacy registration POST (the Play form omits its required invitation hash) and stale share-management calls in the already-dirty `user-index.js`.

### Schema/entity parity audit (2026-10-04)

- Compared `RcaCase`, `Cause`, `Classification`, `ClassificationPair`, `Relation`, `Correction`, `Comment`, likes, and dimensions plus their JDBC repositories against ordered production/test migrations 1–5. The RCA repositories consistently use the `mainDbJdbcTemplate`; account/access/invitation repositories remain on `userdb`.
- Production and test migration streams match after normalizing their production/test database names. The focused contract test now checks that normalized equality and verifies the RCA, correction/comment, likes, coordinate, status, and classification schema objects.
- Fixed entity mapping mismatches: JPA case-type/company-size values now convert to the legacy integer IDs; case goals are non-null and legacy null reads are normalized to empty text; JPA text fields explicitly declare the migration `TEXT` type. The JDBC case insert now supplies the required creation timestamp when bypassing JPA callbacks. No schema migration was needed, so the ordered production/test files remain unchanged.
- The tutorial service uses the existing case field values, `WHAT=1`/`WHERE=2` dimension IDs, repository-default cause/correction status values, and child-to-parent relation direction. Focused tests cover its classifications and cross-relation calls.
- No additional JDBC query/schema mismatch was established in this slice. Core legacy Java entity definitions for `RCACase`, `Cause`, `Classification`, `ClassificationPair`, and `ClassificationDimension` are absent from the checked-in `app/models`; their parity is verified against migrations and remaining legacy call sites rather than guessed class annotations.

### Deployment and acceptance decision (2026-10-04)

- **Gate deployment to one active application instance.** The event stream holds at most 200 events per case in process-local memory. It is non-durable, is not fanned out across instances, and is lost on restart; an expired cursor requires a page reload. Do not run multiple active instances or overlapping instances during rollout until shared event delivery/replay and recovery are implemented and accepted. Sticky sessions do not resolve event loss or cross-instance delivery.
- **Do not describe registration or case creation as failure-atomic.** Their writes span `userdb` and `maindb`, with no coordinated cross-database transaction. Before making a failure-atomicity claim, define and test reconciliation/compensation for partial writes (including orphaned users, cases, and memberships) and a coordinated backup/restore policy for both databases, with recovery ordering and consistency checks. Until then, the deployment/runbook must explicitly account for partial completion.
- **Browser acceptance remains blocked, not passed.** This checkout has no detected browser executable or browser automation runner/dependency. Neither checked local PostgreSQL endpoint (`127.0.0.1:5432`, `::1:5432`) accepts a connection, and PostgreSQL client/readiness commands (`psql`, `pg_isready`) are unavailable. No credentials were used, no non-test database was contacted, and no migrations were run.
- **Checks completed from this checkout:** `./gradlew check` succeeded; `node --check` succeeded across the JavaScript assets, including the graph client and pre-existing dirty `user-index.js`; `git diff --check` succeeded. These checks do not establish browser or PostgreSQL acceptance.
- **Remaining acceptance actions:** bring up or identify a verified isolated PostgreSQL test target with the authoritative schema and safe fixtures; launch the app against that target; use a browser to exercise public/private access and CSRF, graph mutations/reload and safe rendering, classification/dimension, monitoring/CSV, event delivery from multiple clients, cursor expiry/restart recovery, and persistence after reload; complete dialect/schema parity checks; and define/test cross-database reconciliation, compensation, and coordinated backup/restore. The single-instance gate stays in force until the operational prerequisites are addressed.

Open parity questions:

- The checked-in migration scripts are MySQL-specific (for example, `AUTO_INCREMENT`, `UNSIGNED`, backticks, and a MySQL trigger), while active Spring datasource configuration uses PostgreSQL. This slice did not execute or translate historical migrations; confirm the authoritative deployed PostgreSQL schema and migration strategy before asserting dialect-level parity.
- Because Hibernate DDL generation is disabled and no isolated PostgreSQL migration fixture is configured, database-specific behavior of JPA text bindings and generated identifiers remains unverified. The explicit text declarations match the historical migration contract, but should be validated against the authoritative PostgreSQL schema when that fixture exists.

### Remaining first-batch work

- The Spring graph page now polls the compatible case endpoint after graph and handler initialization; it does not load `rca-case-show.js` or `eventstream.js`. Graph cause/relation/like/move events update the live graph and safe DOM, while classification and correction events are consumed without invoking their editor-only legacy handlers. Cause classification/correction editing remain deferred. The checked-in legacy routes do not establish a correction-deletion endpoint, so none is being invented.
- Initial route parity review found no graph bootstrap on the Spring case page, no Google sign-in mapping, and registration differences for tutorial-case generation/auto-login; those gaps are now implemented or explicitly retired with tests. The full route inventory is now documented, with remaining contract gaps and source-level unknowns tracked in the roadmap; browser verification is still outstanding.
- A typed, deterministic graph-bootstrap projection builder and controller model attribute now cover node/adjacency, classification-pair, like, correction, and cursor data. The Thymeleaf case view renders the ForceDirected graph and semantic cause list from it; authenticated viewers can use the first CSRF-protected mutation controls. All case classifications remain in the projection, but classification editing is deferred.
- The page exposes the Spring request CSRF token/header to its graph client and sends every mutation as a POST. Its own polling client uses the Thymeleaf-encoded case URL and graph bootstrap's `lastReceived` cursor, captured before graph hydration; handlers are idempotent when the initial snapshot already contains a newly added cause. It allows one in-flight request, backs off on errors, advances over recognized or deferred event types, and reloads on HTTP 410 retention/future-cursor gaps. It does not load `rca-case-show.js` or `eventstream.js`.
- Live-supported event types are cause add/delete/rename/like/move and relation add/delete. Correction-add marks only internal `hasCorrections` metadata; classification CRUD is ignored because no classification editor exists, while cause reclassification updates internal graph metadata without editor UI. Browser-level validation remains outstanding.
- New child-cause coordinates are persisted as absolute graph coordinates calculated from the parent's saved position. `addcauseevent` retains its legacy relative `x/y` offsets and also carries absolute coordinates for the Spring client; drag/move persistence remains absolute. This aligns newly added causes between event-time placement and reload; pre-existing legacy-created rows cannot be distinguished from moved rows, so their old coordinate semantics are not rewritten.
- Cause-like JSON now exposes the legacy `hasliked`/`isowner` fields. Classification and tag-editor labels are created as text nodes rather than HTML concatenation so stored names cannot inject markup when live events are enabled.
- Validate the current ordering behavior through browser-level classification-table and dimension-diagram UI flows, and verify migrated endpoints against the active browser scripts.
- Finish field/nullability parity review for remaining entities and all schema migrations.
- Follow the dependency-ordered “Remaining migration execution plan” in `SPRING_BOOT_MIGRATION_PLAN.md`: uncovered routes, schema parity, then browser/deployment acceptance. The event client is implemented, but browser verification, classification/correction editors, and the process-local event-stream deployment decision remain deferred.

The next feature slice must be selected from these remaining items or explicitly moved to the controller/view phase; this guide no longer treats the already-completed user/auth work as unplanned code.

## Scope

Files in scope:

- `src/main/kotlin/org/wirca/arca/rca/RcaCase.kt`
- `src/main/kotlin/org/wirca/arca/rca/Cause.kt`
- `src/main/kotlin/org/wirca/arca/rca/Classification.kt`
- `src/main/kotlin/org/wirca/arca/rca/ClassificationPair.kt`
- `src/main/kotlin/org/wirca/arca/rca/ClassificationDimension.kt`
- `src/main/kotlin/org/wirca/arca/rca/ClassificationDimensionId.kt`
- `src/main/kotlin/org/wirca/arca/rca/CompanySize.kt`
- `src/main/kotlin/org/wirca/arca/rca/RcaCaseType.kt`
- `src/main/kotlin/org/wirca/arca/rca/StatusOfCause.kt`
- `src/main/kotlin/org/wirca/arca/rca/RcaCaseRepository.kt`
- `src/main/kotlin/org/wirca/arca/rca/ClassificationRepository.kt`
- `src/main/kotlin/org/wirca/arca/rca/ClassificationDimensionRepository.kt`
- `src/main/kotlin/org/wirca/arca/rca/ClassificationPairRepository.kt`

## Explicit migration principles

1. Preserve the legacy business meaning and database naming of the original domain.
2. Do not introduce a second abstraction layer for the same RCA model.
3. Keep `maindb` as the datasource for the RCA cluster unless the legacy contract clearly says otherwise.
4. Remove Play/Hibernate leftovers only when the Spring Boot replacement is in place.
5. Preserve table names and relationships where database contract is already defined by the legacy app and migrations.
6. Use the smallest compile/test target after each file or file-group change.

## Source-of-truth mapping

Use the legacy application as the source of truth for the behavior of these classes. The domain model should be consistent with the old Java version even if the Kotlin code is reorganized.

Important legacy semantics to preserve:

- `rcacase` table name and fields
- `cause` tree structure and parent/child relations
- `classification` and `classificationpair` relationship graph
- `dimension` table and `ClassificationDimensionId` enum semantics
- `company size` and `RCA case type` enum values used by the UI and stored data
- `statusValue` and `ownerId` semantics
- `URLHash` as unique case hash

## File-by-file implementation steps

### 1. `RcaCase.kt`

Primary objective: make this entity structurally valid and semantically faithful to the legacy `RCACase` model.

Required work:

- [ ] Confirm the field list against the old Java model and the database schema.
- [x] Keep `@Entity` and `@Table(name = "rcacase")`.
- [x] Validate that the current JPA properties match the existing SQL migrations.
- [ ] Keep `caseName`, `URLHash`, `importId`, `caseTypeValue`, `companySizeValue`, `companyName`, `description`, `isMultinational`, `companyProducts`, `isCasePublic`, `ownerId`, `problem`, `causes`, `created`, `updated`.
- [x] Make a clear decision about initialization defaults for `problem` and `causes`.
- [ ] Replace temporary hacks like `owner.username.toLongOrNull() ?: 1L` with a real, explicit user-id strategy or a stable placeholder contract.
- [ ] Reconcile the constructor overloads so the entity can be created from both existing application flows and the migration context.
- [x] Keep the `@PrePersist` timestamp behavior consistent with the migrated lifecycle.
- [ ] Review the old helpers (`setProblem`, `deleteCause`, `getCauseNamesForClassification`) and convert them to idiomatic Kotlin without changing logic.
- [ ] Remove redundant commented-out Play code once the replacement is stable.

Acceptance criteria:

- no unresolved Play/Jakarta imports or legacy Java assumptions remain in the active class body
- entity fields match the old model semantics
- constructor patterns are consistent and do not hide invalid state
- `problem` and `causes` are valid for the RCA case lifecycle

### 2. `Cause.kt`

Primary objective: restore the cause-effect hierarchy and remove all Play/Hibernate leftovers.

Required work:

- [ ] Compare against the legacy Java model and preserve all key properties.
- [x] Keep `@Entity` and `@Table(name = "cause")`.
- [ ] Review `classifications`, `rcaCase`, `creatorId`, `updated`, `causeRelations`, `effectRelations`, `corrections`, `statusValue`, `xCoordinate`, `yCoordinate`, `likes`.
- [ ] Remove unresolved `Sort` and `SortType` references.
- [x] Rewrite the active legacy graph logic in Kotlin while preserving parent/child relation direction.
- [x] Confirm the current likes mapping strategy against the migrated schema.
- [x] Add JPA `@OrderBy("id ASC")` to the active relation and classification collections; UI-level parity remains to be validated.
- [ ] Port the following methods carefully:
  - `deleteCause()`
  - `addCause(String, User)`
  - `addCause(Cause)`
  - `getParent()`
  - `getParents()`
  - `getCauses()`
  - `getAllRelatedCauses()`
  - `getRelations()`
  - `isChildOf()`
  - `getStatus()` / `setStatus()`
- [ ] Decide whether `updated` should be managed using JPA lifecycle methods or a repository-level update pattern.

Acceptance criteria:

- the cause hierarchy is structurally correct
- the cause tree behavior matches the legacy app
- no lingering `Sort`/`SortType` unresolved references
- no unresolved Play-era APIs remain in the current class body

### 3. `Classification.kt`

Primary objective: make classification records valid and compatible with the old model.

Required work:

- [x] Keep `@Entity` and `@Table(name = "classification")`.
- [ ] Preserve `name`, `explanation`, `abbreviation`, `rcaCase`, `creatorId`, `updated`, `classificationDimension`, and `cause` relationship.
- [ ] Resolve the ambiguity around `cause: Cause? = null` and determine whether it is still used.
- [ ] Decide whether the dimension should remain an `Int` or be explicitly mapped to a dimension entity.
- [ ] Ensure `@PrePersist` and `@PreUpdate` update `rcaCase.updated` consistently.
- [ ] Keep the user `creatorId` model consistent with the rest of the migration and not rely on a temporary username conversion in the long term.

Acceptance criteria:

- the classification model is valid for the old domain without relying on heuristic assumptions
- the relation to `RcaCase` and `Cause` is explicit and stable
- only intentional optional fields remain optional

### 4. `ClassificationPair.kt`

Primary objective: keep the classification pairing semantics valid.

Required work:

- [x] Keep `@Entity` and `@Table(name = "classificationpair")`.
- [ ] Preserve the `parent` and `child` relationship semantics.
- [x] Preserve deterministic ID ordering for classification pairs without changing set semantics.
- [x] Add explicit ordering logic for active cause/classification graph accessors.
- [ ] Confirm how it is used in `Cause.classifications`.

Acceptance criteria:

- classification pairs are stable and deterministic
- the pair semantics match the old app
- no accidental ordering constraints are introduced without justification

### 5. `ClassificationDimension.kt`

Primary objective: make the dimension model match the legacy dimension graph.

Required work:

- [x] Keep `@Entity` and `@Table(name = "dimension")`.
- [ ] Preserve `name` and `dimensionId` semantics.
- [ ] Verify whether `dimensionId` should be an enum-backed field or an integer-backed field.
- [ ] Keep `ClassificationDimensionId` enum values consistent with the legacy app and database migration files.
- [ ] Decide whether dimensions should be treated as a master table or stored alongside classification values.

Acceptance criteria:

- the dimension model matches the legacy schema and enum meaning
- no guessed field semantics remain

### 6. `ClassificationDimensionId.kt`

Primary objective: preserve enum meaning.

Required work:

- [ ] Confirm the enum values against the legacy app and any SQL migration scripts.
- [ ] Ensure the enum names and numeric values are consistent with the old domain.
- [ ] Keep the naming stable; do not rename values just to suit Kotlin style if the database or UI expects the legacy names.

Acceptance criteria:

- enum meaning stays aligned with the old application contract

### 7. `CompanySize.kt`, `RcaCaseType.kt`, `StatusOfCause.kt`

Primary objective: preserve enum values and domain semantics.

Required work:

- [ ] Confirm the exact values against the legacy Java enums.
- [ ] Ensure persisted database representations remain compatible with the old data.
- [ ] Keep names and numbers stable; do not silently reorder or re-encode these values.

Acceptance criteria:

- existing data continues to map correctly to the enum values

### 8. Repository layer for the RCA cluster

Primary objective: rebuild the repository layer around a consistent and explicit contract.

#### `RcaCaseRepository.kt`

- [ ] Confirm that `mainDbJdbcTemplate` is indeed the correct datasource for this entity.
- [ ] Replace ad hoc or invalid SQL strings with explicit, working query patterns that match the legacy semantics.
- [ ] Decide whether `getRcaCase(urlHash)` should remain a direct `JdbcTemplate` query or become a JPA repository method.
- [ ] Keep `getClassificationsByCaseId` and `getClassificationsByCaseId(..., classificationDimension)` aligned with the classification model.

#### `ClassificationRepository.kt`

- [ ] Replace the current placeholder query with a real repository contract.
- [ ] Ensure `findById(id: Long)` returns a real classification object or `null` without invalid assumptions.
- [ ] Confirm whether this repository should live on `maindb` or be backed by JPA entity operations.

#### `ClassificationDimensionRepository.kt`

- [ ] Fix the raw `queryForList` patterns so they correspond to actual SQL semantics.
- [ ] Ensure `getClassificationDimensions()` and `valueOf(classificationDimensionId)` return valid dimension objects.

#### `ClassificationPairRepository.kt`

- [ ] Review whether this repository is used by the app or is a dead migration artifact.
- [ ] If it is used, keep semantics consistent with `ClassificationPair` and the overall classification graph.

Acceptance criteria:

- repository methods are explicit, typed, and match the intended database interactions
- they do not depend on guesswork or placeholder SQL
- all repository lookups are compatible with the `maindb` design

## Required implementation order

Implement in this exact order:

1. `RcaCase.kt`
2. `Cause.kt`
3. `Classification.kt`
4. `ClassificationPair.kt`
5. `ClassificationDimension.kt`
6. `ClassificationDimensionId.kt`
7. `CompanySize.kt`
8. `RcaCaseType.kt`
9. `StatusOfCause.kt`
10. repositories (`RcaCaseRepository.kt`, `ClassificationRepository.kt`, `ClassificationDimensionRepository.kt`, `ClassificationPairRepository.kt`)

The original implementation order placed user/auth after this batch. That sequencing was not followed literally; user/auth was needed for the migrated controller flows. Do not treat the remaining RCA follow-up work as a reason to undo or repeat the completed user/auth migration.

## Validation flow

After completing each file or group of files, run the narrowest relevant command:

```bash
./gradlew compileKotlin
```

Then, once the RCA cluster is compiling:

```bash
./gradlew test --tests org.wirca.arca.ArcaApplicationTests
```

Only after this batch is stable should the project move on to the next phase.

## Stop conditions

Stop the implementation and reassess if any of the following happens:

- a field or relationship name is uncertain and there is no clear legacy contract
- a table name or enum value is being guessed instead of matched to the legacy schema
- a repository query is written without a clear requirement from the old model or migration scripts
- a file still depends on Play-specific `Model` or `save()` semantics after the migration is supposed to be complete

## Completion definition

The first batch is complete only when:

- all RCA domain Kotlin classes compile cleanly
- no unresolved Play/Hibernate references remain in the RCA domain set
- repository methods are explicit and consistent with the intended data access
- the entity relationships preserve the old application behavior
- the Spring Boot build reaches a stable, testable state for this domain
after the `./gradlew compileKotlin` and `./gradlew test --tests org.wirca.arca.ArcaApplicationTests` checks
## Monitoring slice status

The initial monitoring slice is implemented separately from the RCA graph work:

- `MonitoringController` serves the legacy `/monitoring` route and filtered result route.
- `MonitoringRepository` reads causes/corrections from `maindb`, including likes and correction counts.
- Case selection supports explicitly selected cases and authenticated-user/public all-case selection.
- Cause/correction status updates are restricted in SQL to the RCA case owner.
- Focused controller coverage verifies status-list rendering, filters, and accessible-case selection.

The compatibility slice is now implemented: Spring accepts the legacy comma-separated selection parameters, exposes case-selection, classification-table, and dimension-diagram endpoints, returns the frontend JSON fields required by the retained JavaScript, and wires the monitoring filter controls to those endpoints. CSV export now preserves the legacy download filename and semicolon-separated cause/correction formats. H2-backed integration tests verify representative persisted monitoring rows, counts, filters, and owner-only updates. Manual browser-level validation remains dependent on seeded local PostgreSQL data.
