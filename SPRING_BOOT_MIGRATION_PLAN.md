# Spring Boot migration plan for ARCA-tool

## Goal and current state

This repository is in the middle of a migration from the legacy Play Framework 1.x application to a Kotlin + Spring Boot application. The README still documents Play 1.2.3 and a custom Play build, while the active build and code under `src/main/kotlin` already reflect the Spring Boot direction.

The migration is partially complete, with the current Spring test suite passing:

- The app bootstrap is already in place (`src/main/kotlin/org/wirca/arca/ArcaApplication.kt`).
- Spring configuration exists (`src/main/kotlin/org/wirca/arca/config/*`).
- Some domain classes have already been moved from the old `app/models` location into Kotlin under `src/main/kotlin/org/wirca/arca/rca`.
- The `PersistenceConfiguration` marks the project as a multi-database setup with `maindb` and `userdb` data sources.
- Several migrated files still include Java/Play-era code, comments, or partially rewritten patterns; the project is compilable, but not yet in a clean or complete legacy-parity state.

The migration is now buildable and test-backed for the migrated RCA/user slice, but it is not yet feature-complete or at full legacy parity. It should continue as a disciplined domain-by-domain conversion rather than a broad rewrite.

## Status reconciliation (2026-09-19)

This section is the authoritative progress summary. The detailed checklists below describe the intended work and are being updated incrementally.

### Documentation maintenance rule

Keep this roadmap and `RCA_FIRST_BATCH_IMPLEMENTATION_GUIDE.md` synchronized after every migration slice. This file owns the overall phase/status view; the RCA guide owns file-level RCA decisions, acceptance criteria, and remaining RCA work. Choose each next slice only after consulting both documents, and update both when the slice changes their status or sequencing.

### Completed

- [x] Spring Boot/Gradle bootstrap and the two-datasource configuration for `maindb` and `userdb`.
- [x] Kotlin RCA and user model baseline, including `RcaCase`, `Cause`, `Classification`, `ClassificationPair`, `ClassificationDimension`, `User`, `Invitation`, and the enum conversions used by the migrated slice.
- [x] Explicit `JdbcTemplate` repository boundaries for the RCA database.
- [x] Classification, classification-dimension, and classification-pair JDBC queries with typed row mapping.
- [x] Integer persistence conversion for legacy classification dimension IDs (`WHAT=1`, `WHERE=2`).
- [x] Spring MVC migration of the initial index, user, registration, RCA case, and public RCA case flows.
- [x] Public `URLHash` case access, private-case access checks, owner assignment, owner case-list membership, and invitation/share authorization.
- [x] SHA-256 invitation/password hashing for the active Spring flow, with backward-compatible verification of legacy SHA-1 invitation tokens.
- [x] Regression tests for public/private access, authenticated ownership, missing users, invitation sharing, classification repositories, and the Spring application context.
- [x] Schema-backed tests for `RcaCaseRepository`, cause-tree behavior, classification graph membership, and production/test migration parity.
- [x] Deterministic cause-relation and classification-pair ordering, with focused graph regression tests.
- [x] Spring MVC route and initial Thymeleaf view migration for classification table and dimension diagram, including public/private case access checks.
- [x] Public/private RCA case CSV export is mapped at `/{URLHash}/csv` and emits the semicolon-separated case/cause structure shown by the surviving legacy view; full legacy action/header/access parity is open because the referenced controller is absent (see route inventory).
- [x] Legacy invitation URL paths at `/invitation/{invitationId}/{rcaCaseId}/{inviteHash}` are mapped alongside the Spring registration URL; both legacy SHA-1 and current SHA-256 tokens are accepted (see route inventory).
- [x] Legacy GET/POST `/CreateRCACase` paths delegate to the Spring RCA creation flow. The POST adapter maps the surviving Play form fields and numeric enums; blank import selections are accepted and nonblank `importId` is rejected explicitly because import semantics are unknown (see route inventory).
- [x] Cause rename persistence endpoint with legacy owner/creator/root-node authorization constraints.
- [x] RCA case multinational flag now round-trips through create, edit, and persistence flows.
- [x] Root-cause inserts now populate required `updated` and legacy status/coordinate columns; schema-backed tests cover the insert.
- [x] Correction like/dislike persistence and access checks preserve the legacy response fields (`count`, `hasliked`, `isowner`).
- [x] Cause like/dislike persistence now preserves owner duplicate-like and one-at-a-time dislike semantics.
- [x] Legacy relation add/delete endpoints preserve direction, enforce same-case boundaries, and check case access.
- [x] Graph corrective-action creation persists required fields and default status with public/private case access checks.
- [x] Legacy graph corrective-action retrieval now renders escaped modal HTML with per-user like state.
- [x] Legacy graph cause-classification replacement now parses classification pairs, validates same-case ownership, and atomically updates join-table membership.
- [x] Case-level classification create/edit/remove routes now preserve owner-only authorization, legacy parameter/JSON contracts, and in-use deletion errors.
- [x] Legacy case event polling path now provides bounded long polling with case-scoped sequence IDs and compatible `{id,data:{type,...}}` event envelopes.
- [x] Cause create/delete/rename/like/move, relation add/delete, correction create, cause classification replacement, and classification CRUD publish the corresponding legacy event types.
- [x] Legacy graph cause creation now persists the child, parent relation, initial status, and radial layout coordinates.
- [x] Legacy graph cause deletion enforces root/owner/creator rules and removes owned dependent rows transactionally.
- [x] Legacy `nodeMoved` persistence now updates cause coordinates after public/private case access checks.
- [x] `RcaCaseRepository` graph hydration for persisted causes, relations, classification-pair memberships, likes, and root-cause references.
- [x] Correction and comment Kotlin models plus persisted correction/comment/like hydration.
- [x] Dedicated JDBC relation create/delete boundary preserving legacy `causeFrom=child` and `causeTo=parent` direction.
- [x] Correction/comment field and nullability parity review against the legacy schema, including required correction ownership and explicit comment timestamp/tag columns.
- [x] Explicit decision to keep `RcaCaseType` and `CompanySize` as Spring JPA string enums; legacy numeric values remain supported by the JDBC compatibility mapping where required.
- [x] Small, logical migration commits for the completed slices.
- [x] User case-membership helpers preserve sorted, idempotent add/remove/access semantics.
- [x] Invitation registration transfers all invited case memberships and consumes the invitation within the `userdb` transaction.
- [x] Cross-database RCA creation service persists the case and initial problem in `maindb`, then synchronizes creator membership in `userdb`.
- [x] Successful registration creates the legacy private tutorial case, its nine-cause graph, eight classifications, cross-relation, and two sample corrections through the RCA `maindb` repositories; it then establishes a Spring Security session and continues to an invited case or `/user`.
- [x] Legacy Google Plus sign-in has an explicit `POST /googleplus` retirement response (`410 Gone`). The retired Google+ API v1 profile endpoint is no longer available, and no OAuth credentials/protocol contract exists for a replacement. Spring CSRF remains enabled; this endpoint does not authenticate or create users.
- [x] Selected migrated page, monitoring, and correction/cause actions have Play catch-all action-path aliases alongside current Spring links. Route-path coverage is recorded in the inventory; parameter, response, and authorization parity is not implied, and documented gaps remain. No endpoint was added for stale JavaScript calls without a checked-in legacy action.

### Partially completed

- [ ] RCA entity parity is incomplete for exact legacy `SortedSet` behavior beyond the current ID-ordered graph accessors and broader write-flow parity.
- [ ] Cross-database failure compensation and distributed transaction policy remain a deployment-level follow-up; the current service uses explicit ordered writes and surfaces failures.
- [ ] Share-management AJAX UI remains deferred because its retained JavaScript has no corresponding legacy controller action in the checked-in Play application.
- [ ] `RcaCaseRepository` has focused schema-backed coverage for its current methods; broader parity coverage is still needed as additional RCA behavior is migrated.
- [ ] Route inventory is complete, but route parity remains open for invited legacy registration POSTs that omit the invitation hash, missing legacy controller actions, and selective catch-all compatibility aliases (see route inventory). Browser-level parity also remains to be verified.
- [ ] Cause classification and correction editing controls are not yet present in the graph UI; correction deletion is not a checked-in legacy route.
- [ ] Browser-level verification of event delivery and the interactive RCA graph remains outstanding. The isolated acceptance Compose stack and `acceptance` Spring profile are running and live PostgreSQL smoke checks have verified app startup, both database connections, registration/tutorial creation, signed-in case listing, case-page rendering, and a CSRF-protected cause mutation. Playwright/browser interaction checks still require an available browser runner that can reach the app.
- [ ] Cause creation publishes the `classify` flag; the initial interactive client currently passes `classify=false`, and classification editing remains deferred.
- [ ] Event history is in-memory and process-local with a bounded 200-event window; cross-instance distribution and durable replay are not implemented.
- [x] The case page renders its typed ForceDirected graph and semantic cause-list fallback with safe text. Authenticated viewers have CSRF-protected cause create/rename/delete, likes, relation create/delete, and non-root drag/move controls; successful mutations reload the page.
- [x] The Spring graph page polls the case event endpoint after graph and handler initialization. Its cursor is captured before graph hydration so intervening events are delivered; handlers tolerate already-present cause additions. Cause add/delete/rename/like/move and relation add/delete events update the graph and accessible cause list; correction and classification events are safely consumed and update only represented internal metadata. Polling uses bootstrap `lastReceived`, one in-flight request, paced retry/backoff, and reloads on an unrecoverable cursor gap (HTTP 410). Legacy text is rendered through text nodes rather than HTML.
- [ ] Browser-level event polling and interactive graph verification remains outstanding. Cause classification/correction editors are deferred; their events do not expose new editor UI. Event delivery remains process-local and bounded.
- [ ] The legacy Play application remains in the repository as a reference and has not been retired.

### Remaining migration execution plan (2026-10-04)

The current Spring feature set is substantially implemented, but whole-application completion cannot be estimated reliably until the documented route gaps and unknowns are resolved or explicitly retired. Execute the remaining work in dependency order, keeping each feature slice independently testable:

1. **Inventory all legacy route declarations (audit complete; route parity still open).** The table below accounts for all 21 non-comment directives in `conf/routes` (18 method/path rules, two module directives, and the generic catch-all). Ten rows are migrated, one is explicitly retired, three are deferred gaps, and seven are unknown/open because the referenced legacy controller/action is absent or its behavior cannot be established. There are 16 direct Spring MVC method/path mappings for the 16 controller-target method/path rules; `/googleplus` is the one mapped endpoint that intentionally returns `410 Gone`. The catch-all audit also records parameter/response mismatches and the stale share-management JavaScript calls.
2. **Restore the RCA graph bootstrap and initial interactions (implemented).** The typed, deterministic projection and public/private case view now include authenticated graph controls for cause create/rename/delete, likes, relation create/delete, and non-root drag/move. Every mutation uses the Spring URL/parameter contract and the request CSRF token/header; page reload follows success. Verify root/child/relation direction, classifications (including unused ones), likes, corrections, and safe text rendering through browser acceptance. Legacy classification/correction editing remains deferred.
3. **Wire live updates (implemented; browser acceptance pending).** The graph page polls only after graph and handler initialization. It handles graph cause/relation/like/move events and consumes correction/classification payloads without unsafe rendering or implying deferred editors exist. Cursor gaps and out-of-range cursors return HTTP 410 and reload; empty results and network/server failures use paced retries. Newly added causes are persisted at absolute graph coordinates while their event payloads retain legacy parent-relative offsets. Verify browser behavior, access, and multi-session updates; event storage remains process-local, bounded, and non-durable. Cause classification and correction editing remain a separate UI slice; correction deletion is not a legacy route.
4. **Finish discovered route/controller parity.** Google Plus is explicitly retired and registration/tutorial behavior is implemented, but this inventory still identifies concrete contract gaps and source-level unknowns. Resolve or explicitly defer them using the evidence and next actions in the table; do not infer behavior for missing legacy controller classes. Preserve the separate `maindb`/`userdb` boundaries. Unsupported share-management JavaScript remains out of scope until its original action contract can be recovered.
5. **Complete schema/entity parity.** Compare every migrated model and repository query with production and test migrations and legacy Java behavior. Reconcile remaining nullability, ordering, and fixtures, and cover each persistence operation against the test database.
6. **Run end-to-end acceptance and deployment readiness.** Exercise public/private access and the major user journeys with seeded PostgreSQL data; verify the legacy graph, classifications, dimensions, monitoring, CSV, and event behavior in a browser. Until shared event delivery is durable and cross-database recovery is defined, enforce the single-instance deployment gate below. Document restart, retention, backup, reconciliation, and compensation policy before production acceptance.

**Completion gate:** all in-scope legacy routes are migrated or explicitly deferred with rationale; active user-facing flows pass focused integration/browser tests; production/test schemas remain aligned; known operational limitations have explicit deployment decisions. Keep per-slice verification and commits, and do not claim percentage completion until route inventory establishes the remaining denominator.

### Full legacy route inventory (2026-10-04)

This inventories route declarations; it does not claim every row is behaviorally equivalent. `migrated` means a checked-in legacy action and Spring handler agree on the observable route contract; `retired` means the feature is intentionally unavailable with a stated reason; `deferred` identifies an evidenced compatibility gap and safe next action; `unknown/open` means checked-in sources do not establish the route's actual behavior. The two Play module directives and generic catch-all are counted because they are explicit entries in `conf/routes`. Action URLs below are catch-all-generated paths, not additional explicit declarations.

| # | Legacy declaration | Legacy contract evidence: parameters, response/view, auth | Spring comparison and status |
|---:|---|---|---|
| 1 | `* / module:secure` | Play secure-module routing is referenced by `conf/dependencies.yml`; its complete route set and action behavior are not checked in here. | Spring Security has `/login`, `/logout`, and a form-login page, but equivalence to the module's full route set is not established. **Unknown/open** — inspect the resolved Play module routes/runtime only if those module URLs remain in scope. |
| 2 | `* / module:press` | Play Press module is referenced in dependencies; `press.enabled` is commented out in `conf/application.conf`. The checked-in routes/actions and whether it was active in deployed environments are unknown. | No Spring equivalent is evidenced. **Unknown/open** — establish whether Press was deployed/in scope before deciding whether to migrate or retire it. |
| 3 | `GET /` → `IndexPageController.index` | No path/query/body parameters. Public index view; legacy `@Before isConnected` sends an authenticated user to `UserController.index`. | `GET /` → `IndexPageController.index`; anonymous users render the public template and authenticated users redirect to `/user`. **Migrated** for the evidenced signed-in redirect (the absent legacy `UserController` still leaves the destination's detailed contract open under row 4). |
| 4 | `GET /user` → `UserController.index` | No parameters. The referenced `app/controllers/UserController.java` is absent, so the legacy response, case-list rules, and auth requirement cannot be verified from checked-in action code. | `GET /user` and `/UserController/index` require authentication and render `UserController/index` with the current account's cases. **Unknown/open** — recover the legacy controller/history or mark its intended behavior explicitly before asserting parity. |
| 5 | `GET /register` → `RegisterController.registerUser` | No parameters; renders `RegisterController/registerUser.html`; public. | `GET /register` renders the active registration template; public. **Migrated** for the page/view route. |
| 6 | `POST /register` → `RegisterController.register` | Form fields are `user.name`, `user.email`, `user.password`, `password2`, optional `invitationId` and `rcaCaseId`; success consumes invitation, creates tutorial case, authenticates the session, and shows invited case or returns through `/`. Public action. | Same method/path and core account/tutorial/session flow. Spring accepts current flat names and maps the verified legacy field names for uninvited registrations. Repeated parameters and conflicting current/legacy aliases are rejected; password confirmation remains enforced. Spring CSRF is required. **Deferred (invited legacy form limitation)** — the legacy invitation form posts no `inviteHash`, so an invited legacy POST is deliberately rejected; do not relax hash validation. The active Spring form submits its validated hash. Focused tests cover both uninvited field contracts, conflicts, password mismatch, and invitation non-consumption on missing/invalid hashes. |
| 7 | `POST /googleplus` → `RegisterController.googlePlus` | Body/query fields `googleAccessToken` and `authenticityToken`; checks Play authenticity token, calls Google+ API v1, may create/login account; public. | `POST /googleplus` returns `410 Gone`; CSRF remains enabled. **Retired** — Google+ API v1 is unavailable and no supported replacement contract/credentials are present. |
| 8 | `GET /invitation/{invitationId}/{rcaCaseId}/{inviteHash}` → `RegisterController.registerInvitation` | Three path variables; validates invite hash, redirects already-connected users, otherwise renders registration form; public with token validation. Legacy mail uses SHA-1 digest → hex → Base64. | Spring maps the same path variables/view and accepts both SHA-1 and SHA-256 digest → hex → Base64 using constant-time digest-text comparisons; blank tokens are rejected. The current Spring invitation form posts the validated hash. **Compatible** for the invitation-token contract (counted as migrated); the old invited POST omission remains the explicit limitation in row 6. |
| 9 | `GET /CreateRCACase` → `RCACaseController.createRCACase` | No parameters. The target controller is absent. A surviving `app/views/RCACaseController/createRCACase.html` renders a case form, but its action's model/auth/redirect behavior is unknown. | Spring maps this path through `LegacyRcaCaseCreationController` to `/rcacases/new`, returning the newer form and requiring a signed-in user. **Unknown/open** — recover the missing legacy action contract; compare visibility and form options before claiming equivalent behavior. |
| 10 | `POST /CreateRCACase` → `RCACaseController.create` | Target controller is absent. The surviving legacy form submits `rcaCase.caseName`, `rcaCase.caseTypeValue`, `problemName`, `rcaCase.description`, `rcaCase.caseGoals`, `rcaCase.companyName`, `rcaCase.companySizeValue`, `rcaCase.companyProducts`, `rcaCase.isMultinational`, `rcaCase.isCasePublic`, and `rcaCase.importId`; exact action validation/persistence/redirect is unknown. | Spring adapts these verified fields to `RcaCaseForm`; case type and company size are mapped from their numeric enum values, `-1` is the company-size unselected sentinel, and missing values follow the active creation form's defaults. Malformed/unknown enum and boolean values return 400. Empty/blank `importId` is accepted; any nonblank selection is explicitly rejected with 400 and never discarded because its legacy import behavior is unknown. The current `/rcacases/new` binder/action is unchanged. Route authentication and CSRF remain governed by the existing security chain. **Unknown/open** — the binding adapter is implemented, but import selection and the missing legacy action's exact validation/persistence/redirect contract remain unknown. |
| 11 | `GET /monitoring` → `MonitoringController.index` | No parameters; renders monitoring index with cause/correction status lists; public. | Same method/path, status lists, template, and public access. **Migrated**. |
| 12 | `GET /about` → `AboutController.index` | No parameters; renders About view; public. | Same method/path and `AboutController/index` template; public. **Migrated**. |
| 13 | `GET /contact` → `ContactController.index` | No parameters; renders Contact view; public. | Same method/path and `ContactController/index` template; public. **Migrated**. |
| 14 | `GET /{URLHash}` → `PublicRCACaseController.show` | Path variable `URLHash`; renders case page. Public cases are anonymous; private cases require case membership, with anonymous requests sent through the login flow and requested URL flashed. | `GET /{urlHash}` renders the active graph/case page; public cases are anonymous and private cases allow owner or membership. Anonymous private access redirects to `/` to show login; a successful login resumes the case URL using a session-stored hash encoded as one local path segment. **Migrated** for the evidenced anonymous login/return behavior; authenticated non-members still receive 403. |
| 15 | `GET /{URLHash}/update/{lastReceived}` → `RCACaseController.waitMessages` | Path variables `URLHash`, `lastReceived`; intended JSON long-poll of indexed cause events. The declared `RCACaseController` is absent, while a similarly shaped `PublicRCACaseController.waitMessages(String URLHash, Long lastReceived)` exists and returns indexed JSON after checking case rights. The route target/controller mismatch leaves actual dispatch uncertain. | Spring `CaseEventController` maps this exact path and returns indexed event envelopes; public cases are anonymous, private cases require owner/membership, and stale cursors return 410. **Unknown/open** — verify the legacy route target from a runnable/reference Play build or authoritative history before treating the sibling method as the routed action. |
| 16 | `GET /{URLHash}/csv` → `RCACaseController.extractCSV` | Path variable `URLHash`; controller target absent. Surviving `app/views/RCACaseController/extractCSV.csv` shows semicolon-separated case/cause data, but action response headers, access handling, and whether that view was selected are not verifiable. | Spring `PublicRcaCaseController.exportCsv` maps the path, checks public/private access, and returns a downloadable semicolon-formatted CSV. **Unknown/open** — confirm the missing action's dispatch/headers from a legacy reference before marking response parity. |
| 17 | `GET /{URLHash}/table` → `ClassificationTableController.index` | Path variable `URLHash`; checks case rights and renders the classification-table view. | Same path variable, public/private access purpose, and `ClassificationTableController/index` template. **Migrated**. |
| 18 | `GET /{URLHash}/dimensions` → `DimensionDiagramController.show` | Path variable `URLHash`; checks case rights and renders the dimension diagram/relation map. | Same path variable, access purpose, relation-map projection, and `DimensionDiagramController/show` template. **Migrated** for `show`; the separate `nameEdge` action is audited under catch-all below. |
| 19 | `GET /favicon.ico` → `404` | Explicit unconditional 404; no parameters. | `GET /favicon.ico` has a dedicated Spring handler returning an empty 404 without looking up an RCA case; anonymous access remains permitted by the existing route security. **Migrated**. |
| 20 | `GET /public/` → `staticDir:public` | Static directory route for `/public/...` assets; no action parameters/auth. | Spring Boot serves checked-in `public` resources at root paths such as `/stylesheets/...`, `/images/...`, and `/javascripts/...`; an explicit `/public/**` resource handler serves the same `classpath:/public/` assets, and security permits these GETs. **Migrated**; both URL forms address the same classpath files. |
| 21 | `* /{controller}/{action}` → `{controller}.{action}` | Generic Play action-path convention for any HTTP method, binding action arguments from request parameters/body as Play does. It exposes the action URLs listed below; the route itself does not define a finite parameter contract. | Spring has selected aliases, not an equivalent generic dispatcher. Several aliases differ in parameter names, verb or response behavior; see below. **Deferred** — close concrete mismatches and keep missing/unknown actions out of scope until their contracts are recovered. |

#### Catch-all action paths, aliases, and stale callers

Spring's checked-in aliases cover `GET /IndexPageController/index`, `/UserController/index`, `/AboutController/index`, `/ContactController/index`, `/HelpController/index`; `GET /MonitoringController/{index,rcaCaseSelecting,dimensionDiagram,classificationTable,causesAndCorrections}`; `POST /MonitoringController/{changeCauseStatus,changeCorrectionStatus}`; `GET /ClassificationController/{createClassification,editClassification,removeClassification}`; `GET /CauseController/{getCorrections,setClassifications}`; `POST /CauseController/{addCause,deleteCause,addRelation,deleteRelation,addCorrection,like,dislike,nodeMoved,renameCause}`; and `POST /CorrectionController/{like,dislike}`. These action URLs are aliases over current Spring handlers, not additional explicit `conf/routes` entries. `/register/{invitationId}/{rcaCaseId}/{inviteHash}` is also an extra Spring alias, not a separate legacy declaration.

Three verified RCA mutation parameter mismatches are now handled by explicit aliases, with focused MVC request-binding tests for both forms: `addRelation` accepts current `fromId,toID` and legacy `causeId,toId`; `addCorrection` accepts current `toId` and legacy `causeId`; and `setClassifications` accepts current `classifications` and legacy `rawClassifications`. Missing aliases and conflicting duplicate values are rejected; an explicitly empty classification payload still clears classifications. Existing verbs and Spring CSRF configuration are unchanged, so current graph POST callers retain CSRF protection. Legacy evidence is the `CauseController` signatures plus `PublicRCACaseController/show.html`'s generated `jsAction` callers. The legacy monitoring export query `csvExport=true` now selects the existing CSV response on both `/monitoring/causes-and-corrections` and `/MonitoringController/causesAndCorrections`; a focused MVC test verifies the legacy path, attachment header, content type, and CSV body.

`DimensionDiagramController.nameEdge(fromId,toId,name)` is reachable by the Play action-path convention and is referenced by the legacy dimension template's `jsAction`; its checked-in body only changes the request-local relation-map object and does not persist the name. Spring has no corresponding mapping. **Deferred/intentional non-persistence** — verify whether the old UI invoked it and whether product scope requires durable labels before implementing anything.

The explicit poll rule names missing `RCACaseController.waitMessages`, although a same-purpose method exists on `PublicRCACaseController`; the catch-all URL `/PublicRCACaseController/waitMessages` is a separate Play-style action path and has no Spring alias. Likewise, the surviving `RCACaseController` create/CSV/share templates do not establish controller behavior: `app/controllers/RCACaseController.java` is absent.

The retained, already-dirty `src/main/resources/public/javascripts/user-index.js` also calls share APIs that are not legacy route declarations and have no checked-in Play actions: it POSTs `/rcacases/{id}/invite` with `invitedEmail` and expects JSON fields `invalidEmail`, `invited`, `id`, `name`, and `email`; it also calls `window.arca.ajax.getRCACaseUsers({rcaCaseId})` and `removeUserAction({rcaCaseId,isInvitedUser,email})`, whose generated URL definitions are absent. The current Spring `POST /rcacases/{id}/invite` binds `email` and redirects with flash attributes, so it does not satisfy that stale AJAX contract. `RCACaseController/getUsers.json` and `inviteUser.json` templates exist but the action class does not. **Not counted among the 21 legacy declarations and not inferred as a feature request** — recover the original generated routes/controller from authoritative history before deciding whether to retire the UI or migrate a verified contract.

#### Totals and next actions

- **21** non-comment route declarations: **18** verb/path rules, **2** module directives, and **1** generic catch-all.
- **17** direct Spring MVC method/path mappings cover the 16 explicit controller-target verb/path rules plus the explicit favicon 404; this includes `/googleplus`, which deliberately returns 410. The `/public/**` static alias is a resource handler rather than an MVC method mapping.
- Row status totals (mutually exclusive): **11 migrated, 1 retired, 2 deferred, 7 unknown/open**. These totals describe status, not whether a URL-shaped Spring mapping happens to exist.
- **Top actionable gaps (4):** (1) recover missing `UserController`/`RCACaseController` behavior and the old case-CSV action contract; (2) preserve invited legacy registration submissions only if their invitation hash can be securely supplied without weakening validation (currently rejected); (3) recover `/CreateRCACase` import semantics and the absent action's exact contract; (4) resolve stale share AJAX only from recovered legacy evidence. Verified uninvited registration and case-creation form fields now bind through tested adapters; unsupported imports are rejected. The signed-in home redirect, private-case login/return flow, monitoring CSV URL, `/public/**` asset alias, favicon 404, and three audited RCA mutation parameter mismatches are also covered by targeted tests.

### Deployment and final acceptance decision (2026-10-04)

- **Deployment gate: one active application instance only.** The case event stream is bounded to 200 events, in-memory, process-local, and non-durable. Events are not shared between instances and are lost on restart; clients that fall outside the retained cursor window must reload. Do not horizontally scale or run overlapping application instances during a rollout until shared event fan-out/replay and its recovery behavior are implemented and accepted. Session affinity alone does not provide durability or cross-instance delivery.
- **Cross-database writes are not failure-atomic.** Registration and case creation span `userdb` and `maindb` without a coordinated distributed transaction. Ordered writes and surfaced errors do not guarantee rollback across both databases. Before treating either flow as failure-atomic, define and test partial-write reconciliation/compensation (including orphaned cases, users, and memberships) and a backup/restore policy that coordinates both databases, including recovery ordering and consistency checks. Until then, operational procedures must account for partial completion.
- **Browser acceptance is not complete; it is blocked in this checkout environment.** `./gradlew check` passes, but no browser executable or browser automation runner/dependency was detected. The checked local PostgreSQL endpoints (`127.0.0.1:5432` and `::1:5432`) refuse connections, and `psql`/`pg_isready` are unavailable. No database credentials were used and no non-test database was contacted.
- **Acceptance evidence available now:** the full Gradle `check` suite succeeds; `node --check` succeeds for the JavaScript assets, including the graph client and the pre-existing dirty `user-index.js`; `git diff --check` reports no whitespace errors. These checks do not substitute for PostgreSQL-backed or browser acceptance.
- **Remaining acceptance actions:** provide a verified, isolated test PostgreSQL target with the authoritative schema and safe seeded public/private RCA fixtures; run the application against that test target; perform browser checks for access/CSRF, graph mutations and reload, safe text rendering, classification/dimension, monitoring, CSV, and event updates from multiple clients; verify cursor expiry/restart behavior and persistence after reload; complete PostgreSQL schema/entity parity checks; and define/test cross-database reconciliation, compensation, and coordinated backup/restore procedures. Keep the single-instance gate until these operational dependencies are resolved.

### Skipped or deferred

- [x] Full inventory of every `conf/routes` declaration, catch-all behavior, and checked-in route target; remaining parity gaps/unknowns are listed in the route inventory above.
- [x] Production/test migration fixture reconciliation for the current RCA schema slice, including the coordinate migration database-name typo.
- [ ] Production/test fixture reconciliation for entities and features not yet migrated.
- [x] Google Plus API v1 sign-in is explicitly retired at `POST /googleplus` with HTTP 410; a replacement provider is deferred until credentials and a supported OAuth contract are supplied.
- [~] Migration of the monitoring behavior (core Spring route, filtered cause/correction results, accessible-case selection, owner-only status updates, legacy-compatible case selection, classification JSON endpoints, and interactive filter wiring implemented; CSV export and browser verification remain).

### Monitoring slice completed

The Spring monitoring slice now provides:

- `GET /monitoring` with cause/correction status values;
- `GET /monitoring/causes-and-corrections` with case, item-type, and status filters;
- all-case selection limited to the authenticated user's cases plus public cases;
- owner-only cause and correction status updates;
- JDBC-backed monitoring queries and a minimal Thymeleaf results view.

CSV export is now implemented with the legacy filename, semicolon-separated output, cause/correction filtering, and escaped text fields. Representative monitoring integration tests now verify persisted cause/correction rows, likes, status filtering, and owner-only status updates. Manual browser verification remains dependent on seeded local PostgreSQL data.
- [ ] Browser-level verification against a running PostgreSQL/MySQL-compatible deployment.

### Lessons learned and plan updates

- Use the legacy SQL migration files as the persistence contract; a Kotlin enum that represents a legacy integer column needs an explicit converter.
- `JdbcTemplate` requires SQL table/column syntax, not JPQL entity syntax. Repository tests should execute against H2 or an equivalent schema rather than only checking compilation.
- Spring Data repositories are configured for `userdb`, while RCA JDBC repositories must be explicitly qualified for `maindb`; every new repository needs a datasource-bound integration test.
- Authentication and authorization need controller-level regression tests even when Spring Security also protects the route. Public URL-hash routes and authenticated management routes have different policies.
- The creator’s case membership and the case’s `ownerId` are separate compatibility concerns; both must be maintained for dashboard and access behavior.
- The Spring JPA entity intentionally uses string enum persistence for `RcaCaseType` and `CompanySize`; this is a current application-layer decision and does not rewrite the legacy migration files.
- Legacy graph collections were `SortedSet`-based and ID-comparable. The current Kotlin model preserves deterministic ID ordering through JPA `@OrderBy` and explicit accessors while retaining set semantics; UI-level parity remains to be verified.
- Migration commits should remain narrow. Unrelated IDE, legacy-view, and frontend changes must not be folded into domain migration commits.
- The plan should treat “compiles” and “legacy parity verified” as separate acceptance criteria.

## Migration principles

1. Preserve existing legacy behavior and schema contracts.
2. Keep the two-database structure (`maindb` and `userdb`) explicit until the domain boundaries are fully migrated.
3. Convert models to Kotlin without losing the original model semantics or table names.
4. Prefer one migration task per domain cluster, not a repo-wide rewrite.
5. Validate after each domain group with the smallest practical Gradle test or compile target.
6. Defer cleanup of legacy Play code until the migrated Spring Boot version is stable.

## Current project structure and responsibilities

### Legacy Play side (reference implementation)

Relevant legacy code still exists in:

- `app/controllers/`
- `app/models/`
- `app/views/`
- `conf/routes`
- `conf/application.conf`
- `db/migrate/`
- `test/`

This code remains important as the source of truth for:

- entity fields and relationships
- route paths and endpoint behavior
- validation rules and application flow
- database migration ordering
- functional expectations captured in Play tests

### Spring Boot side (active migration target)

The active, buildable target is:

- `src/main/kotlin/org/wirca/arca/ArcaApplication.kt`
- `src/main/kotlin/org/wirca/arca/config/`
- `src/main/kotlin/org/wirca/arca/controller/`
- `src/main/kotlin/org/wirca/arca/rca/`
- `src/main/kotlin/org/wirca/arca/user/`
- `src/main/resources/application*.yaml`
- `src/main/resources/templates/`

The new Kotlin code should follow Spring Boot conventions, but it must retain compatibility with the old domain logic and schema names wherever that matters.

## Data source strategy

The repository is intentionally using two database datasources configured in `org.wirca.arca.config.PersistenceConfiguration`:

- `maindb` for the main RCA domain data
- `userdb` for user/account-related data

The migration should not collapse these into a single datasource prematurely. The domain model conversion should respect the split until there is a clear reason to unify it.

### Conventions to preserve

- existing table names such as `rcacase`, `cause`, `classification`, `classificationpair`, `usercases`, etc.
- existing `Entity` names and column names used by SQL migrations
- `URLHash`, `caseIds`, `ownerId`, and other domain fields that are referenced by legacy controllers and templates
- `@Table`, `@JoinColumn`, `@OneToMany`, `@ManyToOne`, and `@ElementCollection` semantics that map to the legacy database design

## Recommended migration sequence

### Phase 1: complete the domain model conversion first

Priority: highest

Convert the core RCA domain entities to Kotlin in a clean, idiomatic way while preserving field names and semantics.

Target classes:

- `RcaCase` / `RCACase`
- `Cause`
- `Classification`
- `ClassificationPair`
- `ClassificationDimension`
- `ClassificationDimensionId`
- `CompanySize`
- `RcaCaseType`
- `StatusOfCause`
- `Relation`
- `Correction`
- `Comment`

Current status: the case, cause-tree, classification, and dimension portions of this phase are implemented and tested. `Correction`, `Comment`, relation persistence behavior, and exact legacy collection ordering remain open.

#### Work items

- Confirm each Java entity’s fields and relationships against the legacy Play model.
- Convert each entity to Kotlin data class or regular Kotlin class depending on JPA lifecycle needs.
- Add JPA annotations and explicit table/column names as needed.
- Replace Play-specific API usage (`Model`, `save()`, `findById()`, etc.) with Spring/JPA equivalents or explicit repository methods.
- Make sure `sorted`/`ordered` collections remain stable where legacy code depends on them.
- Keep constructor overloads only when required by existing call sites.

#### Acceptance criteria

- Each migrated entity compiles cleanly under the Kotlin + JPA setup.
- Entity relationships map to the same logical model as the old application.
- No accidental API or table renames are introduced.

### Phase 2: convert the user/account model and auth boundary

Priority: high

The user model is a distinct domain and currently lives in `userdb`.

Target files:

- `app/models/User.java` (legacy)
- `src/main/kotlin/org/wirca/arca/user/UserController.kt`
- security wiring in `SecurityConfiguration.kt`

#### Work items

- Create a proper Kotlin `User` entity or a user-domain class aligned with `userdb`.
- Preserve the `caseIds` collection semantics.
- Preserve `email`, `name`, and `password` validation rules.
- Decide whether the project needs a dedicated Spring Security user implementation or a lightweight custom authentication layer.
- Keep login and registration flows aligned with the legacy `RegisterController` and `SecurityController` behavior.

#### Acceptance criteria

- User persistence and lookup work cleanly through the `userdb` datasource.
- Auth flows are explicit and tested.
- No hidden dependency on Play `Model` lifecycle remains.

### Phase 3: repositories and query layer

Priority: high

The migration currently includes explicit `JdbcTemplate` repositories such as `RcaCaseRepository.kt`, which is a good pattern to retain for the intermediate step.

#### Work items

- Complete repository implementations for the migrated entities.
- Replace unsafe or incomplete queries with explicit JPA repository criteria or `JdbcTemplate` queries that match the old SQL semantics.
- Preserve `maindb` and `userdb` separation in repository wiring.
- Decide which persistence layer is the repository boundary for each domain: JPA entity repository vs. query-oriented repository.

#### Acceptance criteria

- Each repository resolves the correct datasource.
- Entity queries are explicit and predictable.
- Domain-specific lookups keep the old behavior intact.

### Phase 4: controller and view migration

Priority: medium-high

A large amount of application behavior is in legacy controllers and templates.

#### Work items

- Migrate controllers one by one, not all at once.
- Keep endpoints and route names consistent with the legacy Play URLs (`conf/routes`).
- Rebuild the acceptance flow for cases like:
  - user home / cases listing
  - create RCA case
  - invite and share users
  - public RCA case page
  - classification table and diagram views
  - monitoring dashboard
- Keep the template structure and model attributes aligned with existing Thymeleaf files.

#### Acceptance criteria

- Existing route names continue to work or are intentionally redesigned with clear scope.
- Page model attributes match the view templates.
- Browser UI flows remain aligned with the original application behavior.

### Phase 5: database migration and test fixture alignment

Priority: high

The repository includes SQL migration scripts under `db/migrate/production` and `db/migrate/test`.

#### Work items

- Use the current SQL scripts as the contract for legacy schema.
- When a JPA entity changes, verify whether the schema is expected to be generated by Hibernate or preserved as a migration script.
- Keep production and test migrations synchronized.
- Align `application.yaml` credentials and database names with local development expectations.

#### Acceptance criteria

- A new developer can run the app against the expected DB setup without guessing schema assumptions.
- Migrations and JPA entities agree on table names and foreign keys.

### Phase 6: tests and verification

Priority: medium

There are existing Play functional tests under `test/*.test.html`, and a minimal Spring Boot smoke test exists under `src/test/kotlin`.

#### Work items

- Stabilize the Spring Boot smoke test as the baseline compile/test gate.
- Add focused tests for each migrated domain group.
- When legacy Play tests are still used, treat them as a reference for behavior rather than the active unit-test framework.
- Run the smallest useful Gradle target after each domain migration.

#### Acceptance criteria

- The project compiles and the Spring Boot test suite passes.
- Critical flows are covered by focused tests.
- The migration is reversible in clearly defined domain chunks.

## Concrete execution checklist for the first migration batches

The following checklist turns the plan into a practical execution order. Each item should be completed in isolation before moving to the next one. The work should be done in small, reviewable batches and each batch should compile before proceeding.

### Batch 0: freeze the legacy contract

Before converting any entity, record the source-of-truth behavior.

- [ ] Review `app/models/` for each target entity and confirm fields, annotations, and relationships.
- [ ] Map each legacy model to its corresponding database table and `@Table`/`@JoinColumn` names.
- [x] Confirm which domain belongs to `maindb` and which to `userdb`.
- [ ] Record the route and controller behavior in `conf/routes` and the matching `app/controllers/*` classes.
- [ ] Capture any required validation rules from Play annotations (`@Required`, `@Email`, `@MaxSize`, etc.).
- [x] Verify whether the old model uses Play’s `Model` lifecycle or custom entity methods that must be ported for the migrated slice.

Success condition: every migrated class can be mapped to a legacy Java model and a database table without guesswork.

### Batch 1: RCA domain cluster (first milestone)

This is the recommended first coded milestone.

#### 1.1 `RcaCase` / `RCACase`

- [ ] Confirm the full field list from `app/models/RCACase.java` and compare it to `src/main/kotlin/org/wirca/arca/rca/RcaCase.kt`.
- [x] Preserve `@Table(name = "rcacase")` and the relevant columns (`name`, `URLHash`, `caseTypeValue`, `companySizeValue`, `ownerId`, `problemId`, `created`, `updated`).
- [ ] Preserve relationship semantics with `Cause` and `Classification`.
- [ ] Decide whether `problem` is a required one-to-one relation or is lazily initialized in code.
- [ ] Port `setProblem`, `deleteCause`, `getCauseNamesForClassification`, and similar logic into Kotlin equivalents.
- [ ] Validate that the constructor overloads do not break old callers.

#### 1.2 `Cause`

- [ ] Compare `app/models/Cause.java` to `src/main/kotlin/org/wirca/arca/rca/Cause.kt` and resolve the remaining Java/Play references.
- [ ] Remove or replace Play/Hibernate references such as `Sort`, `SortType`, and Java-specific persistence APIs.
- [ ] Preserve `@Table(name = "cause")`, `@ManyToOne`, `@OneToMany`, and classification relation behavior.
- [ ] Port `addCause`, `deleteCause`, `getParent`, `getParents`, `isChildOf`, and all relation logic in a way that does not break the RCA tree model.
- [x] Preserve `creatorId`, `likes`, `statusValue`, and coordinates (`xCoordinate`, `yCoordinate`) in the current Kotlin model.

#### 1.3 `Classification`, `ClassificationPair`, and dimensions

- [x] Confirm the legacy model behavior and table names for:
  - `Classification`
  - `ClassificationPair`
  - `ClassificationDimension`
  - `ClassificationDimensionId`
- [ ] Preserve all classification associations between `Cause` and `ClassificationDimension`.
- [ ] Confirm how paired classifications are ordered and sorted; the old app uses `SortedSet` patterns and ordering is significant.
- [x] Port the current repository methods that enumerate classifications by `rcaCaseId` and `classificationDimension`.

#### 1.4 repositories and query layer for the RCA cluster

- [ ] Review `ClassificationRepository.kt`, `ClassificationPairRepository.kt`, `ClassificationDimensionRepository.kt`, and `RcaCaseRepository.kt`.
- [x] Make each classification repository resolve the `mainDbJdbcTemplate`; `RcaCaseRepository` has focused schema-backed coverage for its current methods.
- [ ] Preserve `maindb` naming and any custom SQL selection semantics.
- [x] Ensure the classification repositories return typed domain objects rather than raw maps.

#### 1.5 verification for the RCA batch

- [x] Run `./gradlew compileKotlin` and `./gradlew test` after the completed RCA migration slices.
- [ ] Fix compile errors before moving to the next domain type.
- [ ] Keep a short changelog of each entity migration: what was converted, what remained as a TODO, and what behavior was preserved.

Success condition: the RCA domain cluster compiles and its repository/query layer matches the old semantics without broad refactoring.

### Batch 2: user model and auth boundary

This batch should happen immediately after the RCA domain cluster is stable.

#### 2.1 `User` entity

- [x] Review `app/models/User.java` and identify the migrated field names and case-sharing logic.
- [ ] Decide whether the Spring version should use a Kotlin JPA entity in `org.wirca.arca.user` or a dedicated domain model under `org.wirca.arca.rca`.
- [x] Preserve the `userdb` datasource split through the dedicated Spring entity manager and repository configuration.
- [x] Keep `caseIds` as a sorted collection and preserve id-based authorization logic.
- [x] Port the current case-list membership behavior into Kotlin; removal and broader query parity remain follow-up work.

#### 2.2 security and login flow

- [ ] Review `RegisterController.java`, `SecurityController.java`, and all legacy auth-related views.
- [ ] Align `SecurityConfiguration.kt` to the legacy route flow rather than introducing a different auth model without necessity.
- [ ] Preserve user registration and invitation flows; Google login remains deferred until its migration scope is confirmed.
- [ ] Decide whether custom Spring Security logic is needed or if a lightweight adapter is enough for the current migration stage.

#### 2.3 verification for the user batch

- [ ] Run the smallest Gradle compile/test target after the user model and auth wiring are updated.
- [ ] Ensure no accidental `maindb`/`userdb` confusion is introduced.

Success condition: user persistence and auth flow are stable without depending on Play `Model` semantics.

### Batch 3: controller and route migration

Once the domain and auth layers are stable, migrate controllers incrementally.

#### 3.1 route parity

- [ ] Keep `conf/routes` as the source of route names and URL patterns.
- [ ] Map each legacy route to a Spring MVC controller and request mapping.
- [ ] Preserve public vs. authenticated route behavior.

#### 3.2 controller migration order

Recommended order:

1. `IndexPageController`
2. `UserController`
3. `RegisterController`
4. `RCACaseController`
5. `PublicRCACaseController`
6. `MonitoringController`
7. `ClassificationTableController`
8. `DimensionDiagramController`

- [x] Migrate the initial index, user, registration, RCA case, and public RCA case controllers incrementally.
- [ ] Keep the response model attributes identical to the expectations in the legacy template.
- [ ] Preserve old JavaScript hooks and IDs when the UI depends on them.

#### 3.3 template compatibility

- [ ] Validate `main.html`, navigation templates, and the relevant page templates after each controller migration.
- [ ] Check whether the template still expects Play expressions or old session variables.
- [ ] Keep the same path conventions under `src/main/resources/templates` and `src/main/resources/public`.

Success condition: controllers and templates continue to render the same content model without breaking legacy UI conventions.

### Batch 4: database migration and fixture alignment

This is critical once entities are stable.

- [x] Confirm that the existing SQL migrations remain the schema contract and Hibernate auto-DDL is disabled in the current configuration.
- [ ] Compare the schema in `db/migrate/production/*` and `db/migrate/test/*` against JPA annotations for each migrated model.
- [ ] Keep both DB environments in sync when a column or join table changes.
- [ ] Review `src/main/resources/application.yaml` and `application-dev.yaml` for database names and credentials.
- [ ] Keep secrets out of source control and local environment values separate from repo defaults.

Success condition: schema assumptions are explicit and not hidden in a partially migrated JPA setup.

### Batch 5: test and validation gate

Each batch should end with verification.

- [x] Run the smallest target that checks compile or behavior for the completed batches.
- [x] Prefer `./gradlew compileKotlin` for entity-only changes.
- [x] Prefer `./gradlew test --tests ...` for targeted Spring Boot behavior changes.
- [x] Use legacy Play tests as a reference rather than a blind migration target.
- [ ] If a batch fails, resolve the failure before moving on.

Recommended validation flow:

1. `./gradlew compileKotlin`
2. `./gradlew test --tests org.wirca.arca.ArcaApplicationTests`
3. targeted controller or repository tests when available
4. broader `./gradlew test` only after the migration is stable

## Recommended project-specific agent roles

A small set of targeted Copilot agents would help avoid a noisy, repo-wide rewrite.

### 1. Domain migration agent
Purpose: convert each Play Java model to Kotlin while preserving JPA semantics.

Responsibilities:

- compare legacy Java entity to migrated Kotlin file
- keep field names, annotations, and relationships intact
- identify unresolved Play framework APIs
- produce a domain-by-domain conversion checklist

### 2. Persistence and schema agent
Purpose: keep the dual-database architecture and migration files aligned.

Responsibilities:

- review `PersistenceConfiguration.kt`
- validate datasource wiring and repository usage
- compare table names with SQL migration files
- identify mismatch between entity annotations and schema migration scripts

### 3. Controller and view migration agent
Purpose: migrate the old Play controller behavior into Spring MVC/Thymeleaf with minimal behavior drift.

Responsibilities:

- map Play routes to Spring mappings
- preserve model attributes and template contracts
- check compatibility between controllers, template fragments, and JavaScript expectations

### 4. Validation and test agent
Purpose: keep the project buildable and guarded by focused verification.

Responsibilities:

- run the narrowest Gradle compile/test commands
- identify the exact source of compilation failures
- recommend the next smallest validation and test step

### 5. Architecture review agent
Purpose: guard the migration from “accidental modernization” and keep the old app semantics intact.

Responsibilities:

- review whether a proposed change preserves the business logic
- flag unsafe simplifications in naming, schema, or auth boundaries
- enforce the rule that the migration stays compatible with the existing data model

## Concrete execution checklist for the first migration batches

The following checklist turns the plan into a practical execution order. Each item should be completed in isolation before moving to the next one. The work should be done in small, reviewable batches and each batch should compile before proceeding.

### Batch 0: freeze the legacy contract

Before converting any entity, record the source-of-truth behavior.

- [ ] Review `app/models/` for each target entity and confirm fields, annotations, and relationships.
- [ ] Map each legacy model to its corresponding database table and `@Table`/`@JoinColumn` names.
- [ ] Confirm which domain belongs to `maindb` and which to `userdb`.
- [ ] Record the route and controller behavior in `conf/routes` and the matching `app/controllers/*` classes.
- [ ] Capture any required validation rules from Play annotations (`@Required`, `@Email`, `@MaxSize`, etc.).
- [ ] Verify whether the old model uses Play’s `Model` lifecycle or custom entity methods that must be ported.

Success condition: every migrated class can be mapped to a legacy Java model and a database table without guesswork.

### Batch 1: RCA domain cluster (first milestone)

This is the recommended first coded milestone.

#### 1.1 `RcaCase` / `RCACase`

- [ ] Confirm the full field list from `app/models/RCACase.java` and compare it to `src/main/kotlin/org/wirca/arca/rca/RcaCase.kt`.
- [ ] Preserve `@Table(name = "rcacase")` and the relevant columns (`name`, `URLHash`, `caseTypeValue`, `companySizeValue`, `ownerId`, `problemId`, `created`, `updated`).
- [ ] Preserve relationship semantics with `Cause` and `Classification`.
- [ ] Decide whether `problem` is a required one-to-one relation or is lazily initialized in code.
- [ ] Port `setProblem`, `deleteCause`, `getCauseNamesForClassification`, and similar logic into Kotlin equivalents.
- [ ] Validate that the constructor overloads do not break old callers.

#### 1.2 `Cause`

- [ ] Compare `app/models/Cause.java` to `src/main/kotlin/org/wirca/arca/rca/Cause.kt` and resolve the remaining Java/Play references.
- [ ] Remove or replace Play/Hibernate references such as `Sort`, `SortType`, and Java-specific persistence APIs.
- [ ] Preserve `@Table(name = "cause")`, `@ManyToOne`, `@OneToMany`, and classification relation behavior.
- [ ] Port `addCause`, `deleteCause`, `getParent`, `getParents`, `isChildOf`, and all relation logic in a way that does not break the RCA tree model.
- [ ] Preserve `creatorId`, `likes`, `statusValue`, and coordinates (`xCoordinate`, `yCoordinate`).

#### 1.3 `Classification`, `ClassificationPair`, and dimensions

- [ ] Confirm the legacy model behavior and table names for:
  - `Classification`
  - `ClassificationPair`
  - `ClassificationDimension`
  - `ClassificationDimensionId`
- [ ] Preserve all classification associations between `Cause` and `ClassificationDimension`.
- [ ] Confirm how paired classifications are ordered and sorted; the old app uses `SortedSet` patterns and ordering is significant.
- [ ] Port any helper/repository methods that enumerate classification relationships by `rcaCaseId` and `classificationDimension`.

#### 1.4 repositories and query layer for the RCA cluster

- [ ] Review `ClassificationRepository.kt`, `ClassificationPairRepository.kt`, `ClassificationDimensionRepository.kt`, and `RcaCaseRepository.kt`.
- [ ] Make each repository resolve the correct `JdbcTemplate` bean or JPA repository wrapper.
- [ ] Preserve `maindb` naming and any custom SQL selection semantics.
- [ ] Ensure repositories return the expected domain objects rather than raw maps if the legacy behavior depends on domain objects.

#### 1.5 verification for the RCA batch

- [ ] Run `./gradlew compileKotlin` or `./gradlew test` after each entity conversion.
- [ ] Fix compile errors before moving to the next domain type.
- [ ] Keep a short changelog of each entity migration: what was converted, what remained as a TODO, and what behavior was preserved.

Success condition: the RCA domain cluster compiles and its repository/query layer matches the old semantics without broad refactoring.

### Batch 2: user model and auth boundary

This batch should happen immediately after the RCA domain cluster is stable.

#### 2.1 `User` entity

- [ ] Review `app/models/User.java` and identify all field names, validation attributes, and case-sharing logic.
- [ ] Decide whether the Spring version should use a Kotlin JPA entity in `org.wirca.arca.user` or a dedicated domain model under `org.wirca.arca.rca`.
- [ ] Preserve `@PersistenceUnit(name = "userdb")` semantics and the `userdb` datasource split.
- [ ] Keep `caseIds` as a sorted collection and preserve any id-based authorization logic.
- [ ] Port `addRCACase`, `removeRCACase`, and `getRCACases` into Kotlin while keeping the same semantics.

#### 2.2 security and login flow

- [ ] Review `RegisterController.java`, `SecurityController.java`, and all legacy auth-related views.
- [ ] Align `SecurityConfiguration.kt` to the legacy route flow rather than introducing a different auth model without necessity.
- [ ] Preserve user registration, Google login, and invitation flows that are still relevant.
- [ ] Decide whether custom Spring Security logic is needed or if a lightweight adapter is enough for the current migration stage.

#### 2.3 verification for the user batch

- [ ] Run the smallest Gradle compile/test target after the user model and auth wiring are updated.
- [ ] Ensure no accidental `maindb`/`userdb` confusion is introduced.

Success condition: user persistence and auth flow are stable without depending on Play `Model` semantics.

### Batch 3: controller and route migration

Once the domain and auth layers are stable, migrate controllers incrementally.

#### 3.1 route parity

- [ ] Keep `conf/routes` as the source of route names and URL patterns.
- [ ] Map each legacy route to a Spring MVC controller and request mapping.
- [ ] Preserve public vs. authenticated route behavior.

#### 3.2 controller migration order

Recommended order:

1. `IndexPageController`
2. `UserController`
3. `RegisterController`
4. `RCACaseController`
5. `PublicRCACaseController`
6. `MonitoringController`
7. `ClassificationTableController`
8. `DimensionDiagramController`

- [ ] Migrate one controller at a time.
- [ ] Keep the response model attributes identical to the expectations in the legacy template.
- [ ] Preserve old JavaScript hooks and IDs when the UI depends on them.

#### 3.3 template compatibility

- [ ] Validate `main.html`, navigation templates, and the relevant page templates after each controller migration.
- [ ] Check whether the template still expects Play expressions or old session variables.
- [ ] Keep the same path conventions under `src/main/resources/templates` and `src/main/resources/public`.

Success condition: controllers and templates continue to render the same content model without breaking legacy UI conventions.

### Batch 4: database migration and fixture alignment

This is critical once entities are stable.

- [ ] Confirm whether the app should rely on Hibernate auto-DDL or explicit SQL migrations.
- [ ] Compare the schema in `db/migrate/production/*` and `db/migrate/test/*` against JPA annotations for each migrated model.
- [ ] Keep both DB environments in sync when a column or join table changes.
- [ ] Review `src/main/resources/application.yaml` and `application-dev.yaml` for database names and credentials.
- [ ] Keep secrets out of source control and local environment values separate from repo defaults.

Success condition: schema assumptions are explicit and not hidden in a partially migrated JPA setup.

### Batch 5: test and validation gate

Each batch should end with verification.

- [ ] Run the smallest target that checks compile or behavior for the current batch.
- [ ] Prefer `./gradlew compileKotlin` for entity-only changes.
- [ ] Prefer `./gradlew test --tests ...` for targeted Spring Boot behavior changes.
- [ ] Use legacy Play tests as a reference rather than a blind migration target.
- [ ] If a batch fails, resolve the failure before moving on.

Recommended validation flow:

1. `./gradlew compileKotlin`
2. `./gradlew test --tests org.wirca.arca.ArcaApplicationTests`
3. targeted controller or repository tests when available
4. broader `./gradlew test` only after the migration is stable

## Recommended project-specific agent roles

A small set of targeted Copilot agents would help avoid a noisy, repo-wide rewrite.

### 1. Domain migration agent
Purpose: convert each Play Java model to Kotlin while preserving JPA semantics.

Responsibilities:

- compare legacy Java entity to migrated Kotlin file
- keep field names, annotations, and relationships intact
- identify unresolved Play framework APIs
- produce a domain-by-domain conversion checklist

### 2. Persistence and schema agent
Purpose: keep the dual-database architecture and migration files aligned.

Responsibilities:

- review `PersistenceConfiguration.kt`
- validate datasource wiring and repository usage
- compare table names with SQL migration files
- identify mismatch between entity annotations and schema migration scripts

### 3. Controller and view migration agent
Purpose: migrate the old Play controller behavior into Spring MVC/Thymeleaf with minimal behavior drift.

Responsibilities:

- map Play routes to Spring mappings
- preserve model attributes and template contracts
- check compatibility between controllers, template fragments, and JavaScript expectations

### 4. Validation and test agent
Purpose: keep the project buildable and guarded by focused verification.

Responsibilities:

- run the narrowest Gradle compile/test commands
- identify the exact source of compilation failures
- recommend the next smallest validation and test step

### 5. Architecture review agent
Purpose: guard the migration from “accidental modernization” and keep the old app semantics intact.

Responsibilities:

- review whether a proposed change preserves the business logic
- flag unsafe simplifications in naming, schema, or auth boundaries
- enforce the rule that the migration stays compatible with the existing data model

## Concrete execution checklist for the first migration batches

The following checklist turns the plan into a practical execution order. Each item should be completed in isolation before moving to the next one. The work should be done in small, reviewable batches and each batch should compile before proceeding.

### Batch 0: freeze the legacy contract

Before converting any entity, record the source-of-truth behavior.

- [ ] Review `app/models/` for each target entity and confirm fields, annotations, and relationships.
- [ ] Map each legacy model to its corresponding database table and `@Table`/`@JoinColumn` names.
- [ ] Confirm which domain belongs to `maindb` and which to `userdb`.
- [ ] Record the route and controller behavior in `conf/routes` and the matching `app/controllers/*` classes.
- [ ] Capture any required validation rules from Play annotations (`@Required`, `@Email`, `@MaxSize`, etc.).
- [ ] Verify whether the old model uses Play’s `Model` lifecycle or custom entity methods that must be ported.

Success condition: every migrated class can be mapped to a legacy Java model and a database table without guesswork.

### Batch 1: RCA domain cluster (first milestone)

This is the recommended first coded milestone.

#### 1.1 `RcaCase` / `RCACase`

- [ ] Confirm the full field list from `app/models/RCACase.java` and compare it to `src/main/kotlin/org/wirca/arca/rca/RcaCase.kt`.
- [ ] Preserve `@Table(name = "rcacase")` and the relevant columns (`name`, `URLHash`, `caseTypeValue`, `companySizeValue`, `ownerId`, `problemId`, `created`, `updated`).
- [ ] Preserve relationship semantics with `Cause` and `Classification`.
- [ ] Decide whether `problem` is a required one-to-one relation or is lazily initialized in code.
- [ ] Port `setProblem`, `deleteCause`, `getCauseNamesForClassification`, and similar logic into Kotlin equivalents.
- [ ] Validate that the constructor overloads do not break old callers.

#### 1.2 `Cause`

- [ ] Compare `app/models/Cause.java` to `src/main/kotlin/org/wirca/arca/rca/Cause.kt` and resolve the remaining Java/Play references.
- [ ] Remove or replace Play/Hibernate references such as `Sort`, `SortType`, and Java-specific persistence APIs.
- [ ] Preserve `@Table(name = "cause")`, `@ManyToOne`, `@OneToMany`, and classification relation behavior.
- [ ] Port `addCause`, `deleteCause`, `getParent`, `getParents`, `isChildOf`, and all relation logic in a way that does not break the RCA tree model.
- [ ] Preserve `creatorId`, `likes`, `statusValue`, and coordinates (`xCoordinate`, `yCoordinate`).

#### 1.3 `Classification`, `ClassificationPair`, and dimensions

- [ ] Confirm the legacy model behavior and table names for:
  - `Classification`
  - `ClassificationPair`
  - `ClassificationDimension`
  - `ClassificationDimensionId`
- [ ] Preserve all classification associations between `Cause` and `ClassificationDimension`.
- [ ] Confirm how paired classifications are ordered and sorted; the old app uses `SortedSet` patterns and ordering is significant.
- [ ] Port any helper/repository methods that enumerate classification relationships by `rcaCaseId` and `classificationDimension`.

#### 1.4 repositories and query layer for the RCA cluster

- [ ] Review `ClassificationRepository.kt`, `ClassificationPairRepository.kt`, `ClassificationDimensionRepository.kt`, and `RcaCaseRepository.kt`.
- [ ] Make each repository resolve the correct `JdbcTemplate` bean or JPA repository wrapper.
- [ ] Preserve `maindb` naming and any custom SQL selection semantics.
- [ ] Ensure repositories return the expected domain objects rather than raw maps if the legacy behavior depends on domain objects.

#### 1.5 verification for the RCA batch

- [ ] Run `./gradlew compileKotlin` or `./gradlew test` after each entity conversion.
- [ ] Fix compile errors before moving to the next domain type.
- [ ] Keep a short changelog of each entity migration: what was converted, what remained as a TODO, and what behavior was preserved.

Success condition: the RCA domain cluster compiles and its repository/query layer matches the old semantics without broad refactoring.

### Batch 2: user model and auth boundary

This batch should happen immediately after the RCA domain cluster is stable.

#### 2.1 `User` entity

- [ ] Review `app/models/User.java` and identify all field names, validation attributes, and case-sharing logic.
- [ ] Decide whether the Spring version should use a Kotlin JPA entity in `org.wirca.arca.user` or a dedicated domain model under `org.wirca.arca.rca`.
- [ ] Preserve `@PersistenceUnit(name = "userdb")` semantics and the `userdb` datasource split.
- [ ] Keep `caseIds` as a sorted collection and preserve any id-based authorization logic.
- [ ] Port `addRCACase`, `removeRCACase`, and `getRCACases` into Kotlin while keeping the same semantics.

#### 2.2 security and login flow

- [ ] Review `RegisterController.java`, `SecurityController.java`, and all legacy auth-related views.
- [ ] Align `SecurityConfiguration.kt` to the legacy route flow rather than introducing a different auth model without necessity.
- [ ] Preserve user registration, Google login, and invitation flows that are still relevant.
- [ ] Decide whether custom Spring Security logic is needed or if a lightweight adapter is enough for the current migration stage.

#### 2.3 verification for the user batch

- [ ] Run the smallest Gradle compile/test target after the user model and auth wiring are updated.
- [ ] Ensure no accidental `maindb`/`userdb` confusion is introduced.

Success condition: user persistence and auth flow are stable without depending on Play `Model` semantics.

### Batch 3: controller and route migration

Once the domain and auth layers are stable, migrate controllers incrementally.

#### 3.1 route parity

- [ ] Keep `conf/routes` as the source of route names and URL patterns.
- [ ] Map each legacy route to a Spring MVC controller and request mapping.
- [ ] Preserve public vs. authenticated route behavior.

#### 3.2 controller migration order

Recommended order:

1. `IndexPageController`
2. `UserController`
3. `RegisterController`
4. `RCACaseController`
5. `PublicRCACaseController`
6. `MonitoringController`
7. `ClassificationTableController`
8. `DimensionDiagramController`

- [ ] Migrate one controller at a time.
- [ ] Keep the response model attributes identical to the expectations in the legacy template.
- [ ] Preserve old JavaScript hooks and IDs when the UI depends on them.

#### 3.3 template compatibility

- [ ] Validate `main.html`, navigation templates, and the relevant page templates after each controller migration.
- [ ] Check whether the template still expects Play expressions or old session variables.
- [ ] Keep the same path conventions under `src/main/resources/templates` and `src/main/resources/public`.

Success condition: controllers and templates continue to render the same content model without breaking legacy UI conventions.

### Batch 4: database migration and fixture alignment

This is critical once entities are stable.

- [ ] Confirm whether the app should rely on Hibernate auto-DDL or explicit SQL migrations.
- [ ] Compare the schema in `db/migrate/production/*` and `db/migrate/test/*` against JPA annotations for each migrated model.
- [ ] Keep both DB environments in sync when a column or join table changes.
- [ ] Review `src/main/resources/application.yaml` and `application-dev.yaml` for database names and credentials.
- [ ] Keep secrets out of source control and local environment values separate from repo defaults.

Success condition: schema assumptions are explicit and not hidden in a partially migrated JPA setup.

### Batch 5: test and validation gate

Each batch should end with verification.

- [ ] Run the smallest target that checks compile or behavior for the current batch.
- [ ] Prefer `./gradlew compileKotlin` for entity-only changes.
- [ ] Prefer `./gradlew test --tests ...` for targeted Spring Boot behavior changes.
- [ ] Use legacy Play tests as a reference rather than a blind migration target.
- [ ] If a batch fails, resolve the failure before moving on.

Recommended validation flow:

1. `./gradlew compileKotlin`
2. `./gradlew test --tests org.wirca.arca.ArcaApplicationTests`
3. targeted controller or repository tests when available
4. broader `./gradlew test` only after the migration is stable

## Concrete execution checklist for the first migration batches

The following checklist turns the plan into a practical execution order. Each item should be completed in isolation before moving to the next one. The work should be done in small, reviewable batches and each batch should compile before proceeding.

### Batch 0: freeze the legacy contract

Before converting any entity, record the source-of-truth behavior.

- [ ] Review `app/models/` for each target entity and confirm fields, annotations, and relationships.
- [ ] Map each legacy model to its corresponding database table and `@Table`/`@JoinColumn` names.
- [ ] Confirm which domain belongs to `maindb` and which to `userdb`.
- [ ] Record the route and controller behavior in `conf/routes` and the matching `app/controllers/*` classes.
- [ ] Capture any required validation rules from Play annotations (`@Required`, `@Email`, `@MaxSize`, etc.).
- [ ] Verify whether the old model uses Play’s `Model` lifecycle or custom entity methods that must be ported.

Success condition: every migrated class can be mapped to a legacy Java model and a database table without guesswork.

### Batch 1: RCA domain cluster (first milestone)

This is the recommended first coded milestone.

#### 1.1 `RcaCase` / `RCACase`

- [ ] Confirm the full field list from `app/models/RCACase.java` and compare it to `src/main/kotlin/org/wirca/arca/rca/RcaCase.kt`.
- [ ] Preserve `@Table(name = "rcacase")` and the relevant columns (`name`, `URLHash`, `caseTypeValue`, `companySizeValue`, `ownerId`, `problemId`, `created`, `updated`).
- [ ] Preserve relationship semantics with `Cause` and `Classification`.
- [ ] Decide whether `problem` is a required one-to-one relation or is lazily initialized in code.
- [ ] Port `setProblem`, `deleteCause`, `getCauseNamesForClassification`, and similar logic into Kotlin equivalents.
- [ ] Validate that the constructor overloads do not break old callers.

#### 1.2 `Cause`

- [ ] Compare `app/models/Cause.java` to `src/main/kotlin/org/wirca/arca/rca/Cause.kt` and resolve the remaining Java/Play references.
- [ ] Remove or replace Play/Hibernate references such as `Sort`, `SortType`, and Java-specific persistence APIs.
- [ ] Preserve `@Table(name = "cause")`, `@ManyToOne`, `@OneToMany`, and classification relation behavior.
- [ ] Port `addCause`, `deleteCause`, `getParent`, `getParents`, `isChildOf`, and all relation logic in a way that does not break the RCA tree model.
- [ ] Preserve `creatorId`, `likes`, `statusValue`, and coordinates (`xCoordinate`, `yCoordinate`).

#### 1.3 `Classification`, `ClassificationPair`, and dimensions

- [ ] Confirm the legacy model behavior and table names for:
  - `Classification`
  - `ClassificationPair`
  - `ClassificationDimension`
  - `ClassificationDimensionId`
- [ ] Preserve all classification associations between `Cause` and `ClassificationDimension`.
- [ ] Confirm how paired classifications are ordered and sorted; the old app uses `SortedSet` patterns and ordering is significant.
- [ ] Port any helper/repository methods that enumerate classification relationships by `rcaCaseId` and `classificationDimension`.

#### 1.4 repositories and query layer for the RCA cluster

- [ ] Review `ClassificationRepository.kt`, `ClassificationPairRepository.kt`, `ClassificationDimensionRepository.kt`, and `RcaCaseRepository.kt`.
- [ ] Make each repository resolve the correct `JdbcTemplate` bean or JPA repository wrapper.
- [ ] Preserve `maindb` naming and any custom SQL selection semantics.
- [ ] Ensure repositories return the expected domain objects rather than raw maps if the legacy behavior depends on domain objects.

#### 1.5 verification for the RCA batch

- [ ] Run `./gradlew compileKotlin` or `./gradlew test` after each entity conversion.
- [ ] Fix compile errors before moving to the next domain type.
- [ ] Keep a short changelog of each entity migration: what was converted, what remained as a TODO, and what behavior was preserved.

Success condition: the RCA domain cluster compiles and its repository/query layer matches the old semantics without broad refactoring.

### Batch 2: user model and auth boundary

This batch should happen immediately after the RCA domain cluster is stable.

#### 2.1 `User` entity

- [ ] Review `app/models/User.java` and identify all field names, validation attributes, and case-sharing logic.
- [ ] Decide whether the Spring version should use a Kotlin JPA entity in `org.wirca.arca.user` or a dedicated domain model under `org.wirca.arca.rca`.
- [ ] Preserve `@PersistenceUnit(name = "userdb")` semantics and the `userdb` datasource split.
- [ ] Keep `caseIds` as a sorted collection and preserve any id-based authorization logic.
- [ ] Port `addRCACase`, `removeRCACase`, and `getRCACases` into Kotlin while keeping the same semantics.

#### 2.2 security and login flow

- [ ] Review `RegisterController.java`, `SecurityController.java`, and all legacy auth-related views.
- [ ] Align `SecurityConfiguration.kt` to the legacy route flow rather than introducing a different auth model without necessity.
- [ ] Preserve user registration, Google login, and invitation flows that are still relevant.
- [ ] Decide whether custom Spring Security logic is needed or if a lightweight adapter is enough for the current migration stage.

#### 2.3 verification for the user batch

- [ ] Run the smallest Gradle compile/test target after the user model and auth wiring are updated.
- [ ] Ensure no accidental `maindb`/`userdb` confusion is introduced.

Success condition: user persistence and auth flow are stable without depending on Play `Model` semantics.

### Batch 3: controller and route migration

Once the domain and auth layers are stable, migrate controllers incrementally.

#### 3.1 route parity

- [ ] Keep `conf/routes` as the source of route names and URL patterns.
- [ ] Map each legacy route to a Spring MVC controller and request mapping.
- [ ] Preserve public vs. authenticated route behavior.

#### 3.2 controller migration order

Recommended order:

1. `IndexPageController`
2. `UserController`
3. `RegisterController`
4. `RCACaseController`
5. `PublicRCACaseController`
6. `MonitoringController`
7. `ClassificationTableController`
8. `DimensionDiagramController`

- [ ] Migrate one controller at a time.
- [ ] Keep the response model attributes identical to the expectations in the legacy template.
- [ ] Preserve old JavaScript hooks and IDs when the UI depends on them.

#### 3.3 template compatibility

- [ ] Validate `main.html`, navigation templates, and the relevant page templates after each controller migration.
- [ ] Check whether the template still expects Play expressions or old session variables.
- [ ] Keep the same path conventions under `src/main/resources/templates` and `src/main/resources/public`.

Success condition: controllers and templates continue to render the same content model without breaking legacy UI conventions.

### Batch 4: database migration and fixture alignment

This is critical once entities are stable.

- [ ] Confirm whether the app should rely on Hibernate auto-DDL or explicit SQL migrations.
- [ ] Compare the schema in `db/migrate/production/*` and `db/migrate/test/*` against JPA annotations for each migrated model.
- [ ] Keep both DB environments in sync when a column or join table changes.
- [ ] Review `src/main/resources/application.yaml` and `application-dev.yaml` for database names and credentials.
- [ ] Keep secrets out of source control and local environment values separate from repo defaults.

Success condition: schema assumptions are explicit and not hidden in a partially migrated JPA setup.

### Batch 5: test and validation gate

Each batch should end with verification.

- [ ] Run the smallest target that checks compile or behavior for the current batch.
- [ ] Prefer `./gradlew compileKotlin` for entity-only changes.
- [ ] Prefer `./gradlew test --tests ...` for targeted Spring Boot behavior changes.
- [ ] Use legacy Play tests as a reference rather than a blind migration target.
- [ ] If a batch fails, resolve the failure before moving on.

Recommended validation flow:

1. `./gradlew compileKotlin`
2. `./gradlew test --tests org.wirca.arca.ArcaApplicationTests`
3. targeted controller or repository tests when available
4. broader `./gradlew test` only after the migration is stable

## Final recommendation

Focus the first migration effort on the RCA domain cluster, then move to the user/auth boundary, and only then tackle controllers and views. This order reduces risk, keeps table and relationship names aligned with the legacy app, and makes the multi-database split explicit rather than accidental.

## Updated next-step order

1. Reconcile and test the remaining uncommitted `RcaCaseController`, `RcaCaseRepository`, and `PublicRcaCaseControllerTest` changes as one focused RCA access slice.
2. Add schema-backed tests for all `RcaCaseRepository` read/write paths, including null handling and legacy enum values.
3. Verify browser parity for the classification-table and dimension-diagram flows, using the now-deterministic graph ordering.
5. Reconcile production/test SQL fixtures with the migrated entity mappings.
6. Only after those slices are stable, migrate remaining RCA support entities (`Relation`, `Correction`, and `Comment`) and consider retiring the legacy Play paths.

The checklist below contains older repeated execution sections retained for historical context. When a detailed item conflicts with the status reconciliation above, the status reconciliation is authoritative; the repeated sections should be consolidated during the next documentation-only cleanup.

### 1. Domain migration agent
Purpose: convert each Play Java model to Kotlin while preserving JPA semantics.

Responsibilities:

- compare legacy Java entity to migrated Kotlin file
- keep field names, annotations, and relationships intact
- identify unresolved Play framework APIs
- produce a domain-by-domain conversion checklist

### 2. Persistence and schema agent
Purpose: keep the dual-database architecture and migration files aligned.

Responsibilities:

- review `PersistenceConfiguration.kt`
- validate datasource wiring and repository usage
- compare table names with SQL migration files
- identify mismatch between entity annotations and schema migration scripts

### 3. Controller and view migration agent
Purpose: migrate the old Play controller behavior into Spring MVC/Thymeleaf with minimal behavior drift.

Responsibilities:

- map Play routes to Spring mappings
- preserve model attributes and template contracts
- check compatibility between controllers, template fragments, and JavaScript expectations

### 4. Validation and test agent
Purpose: keep the project buildable and guarded by focused verification.

Responsibilities:

- run the narrowest Gradle compile/test commands
- identify the exact source of compilation failures
- recommend the next smallest validation and test step

### 5. Architecture review agent
Purpose: guard the migration from “accidental modernization” and keep the old app semantics intact.

Responsibilities:

- review whether a proposed change preserves the business logic
- flag unsafe simplifications in naming, schema, or auth boundaries
- enforce the rule that the migration stays compatible with the existing data model

## Concrete execution approach

Use this order for actual implementation work:

1. Start with a single domain cluster, such as `RcaCase` + `Cause` + `Classification` + `ClassificationPair`.
2. Confirm the old Java model fields and relationships.
3. Convert the Kotlin entities to JPA-friendly Kotlin with the exact legacy names.
4. Fix datasource wiring and repository access for the entity.
5. Move one controller or route group to the new Spring Boot architecture.
6. Validate with the smallest `./gradlew` compile/test target.
7. Only then proceed to the next domain cluster.

This is the safest way to finish the migration without losing the functional behavior of the old application.

## Recommended first milestone

The first milestone should be the RCA domain cluster in `org.wirca.arca.rca`:

- `RcaCase`
- `Cause`
- `Classification`
- `ClassificationPair`
- `ClassificationDimension`
- related enums/repositories

This cluster currently contains most of the business logic and is the most central to the app. Completing it before broader controller work will reduce ambiguity and keep the migration coherent.

## Summary

The repository is not “missing a few files”; it is in a real multi-stage migration where the legacy architecture and the new Spring Boot architecture coexist. The right continuation is a domain-oriented Kotlin conversion with explicit attention to the two-database design, legacy schema compatibility, and incremental validation.

The migration should proceed in phases, with the RCA domain objects as the first major milestone and the user/auth domain following immediately after. This keeps the work grounded in the original app while gradually replacing the Play-specific runtime.
