# Backend gap implementation plan

Source: `backend_gaps.md`, checked against this repository on 2026-12-14.
The audit is a requirements reference; repository conventions govern implementation.

## Steps

1. Done: close S1/S2 and P0 blockers. Protect admin data, bind normal
   submissions to their authenticated owner, expose public tags, fix level IDs,
   and migrate optional record notes. Add security and validation regression tests.
2. Done: complete P1 public flows. Add demon filters and accepted records,
   own submissions, region mapping, and enriched player profiles with first victors.
3. Done: complete P2 account and catalog flows. Add password changes, player
   lookup and own claims, persisted GD metadata, bounded admin pagination, and
   demon options. Preserve existing point rules.
4. Done: add P3 stats, events, and badges, including admin management,
   manual awards, and automatic awards calculated from current leaderboard data.
5. Done: update Postman, API documentation, manual checks, and rollout notes.
   Frontend changes are listed in [frontend-integration.md](frontend-integration.md).
6. Done with the Checkstyle limitation below: run targeted and full verification,
   inspect migrations and diff, and report exact verification status.

## Contract decisions

- Keep raw footage required for every tier until the list team changes its rule.
- Keep tag OR matching as the default; add explicit ALL matching.
- Keep the 323-point formula; design mockups do not establish scoring policy.
- Use one-based pages, bounded sizes (1-100), and deterministic ordering.
- Admin list endpoints return `PageResponse` rather than unbounded arrays. This
  is an intentional consumer contract change and will be documented.
- First victor means the earliest active, accepted 100% submission for an active
  player/demon, breaking timestamp ties by record UUID. Partial records remain
  visible but do not count as victors.
- Persist available GD metadata from the existing admin lookup workflow; unknown
  durations remain null rather than inventing times from GD length categories.
- Reject password changes for accounts without a local password, with a clear
  client error. Successful changes revoke existing sessions.
- Optional server-side roulette saves are deferred: no cross-device requirement
  is established by the audit. The public options endpoint supports local saves.

## Completion impact

- Tests: unit, HTTP security/validation, and persistence/migration coverage.
- Postman: update all changed and new contracts and their auth requirements.
- Migrations: append V12-V15; preserve all existing migrations. V15 supports
  the subsequently added SOFIA_CITY region without changing existing region data.
- Documentation: describe consumer changes, nullable legacy metadata, and manual
  verification of the new public and admin flows.

## Verification completed

- Java 21 targeted security, service, and H2 contract tests passed.
- Full build passed with a dedicated disposable PostgreSQL 16 database:

  ```bash
  ./mvnw clean verify \
    -Dbgdl.test.postgres.url=jdbc:postgresql://127.0.0.1:55439/bgdl_gap_test \
    -Dbgdl.test.postgres.user=bgdl_gap_test
  ```

- Result: 171 tests discovered, 170 passed, zero failures/errors, one skipped.
  The only skip is the opt-in 300-reader/20-admin leaderboard load test.
  Both Testcontainers PostgreSQL suites ran successfully in this verification.
- The configured PostgreSQL suite passed 14 tests, including the shared contract
  checks, Hibernate validation after Flyway, and a V11-to-V15 upgrade with existing
  records. Existing notes survived; null/blank notes and SOFIA_CITY writes worked.
- All 64 Postman requests have valid JSON bodies and declared variable references;
  all 34 test scripts parse successfully. Live Postman execution and external
  OAuth/email flows were not rerun; manual procedures document those checks.
- Supplementary checks with the installed Checkstyle engine passed across all
  77 task Java files: unused imports, 4-space indentation with the repository's
  annotation-array convention, and a 200-character line ceiling.
- Authoritative IntelliJ UI Checkstyle remains unverified because computer-use
  permissions are unavailable. The machine's global course profile also reports
  Javadoc/100-column findings across existing and added code; the supplementary
  checks are not a substitute for an IntelliJ Checkstyle approval.
- Test impact: updated region and password tests; added HTTP authorization and
  validation checks, shared H2/PostgreSQL contract tests, and an existing-data
  migration regression. No existing tests were weakened or disabled.
- API contract impact: Postman and manual/API documentation are updated;
  [frontend-integration.md](frontend-integration.md) identifies consumer changes.
- Persistence impact: V12-V15 implement optional notes, nullable GD metadata,
  badges/events, and the expanded region constraint. No old migration was edited.

Optional server-side roulette persistence is deferred as an explicit scope
decision; all non-optional audit items are implemented. The disposable local
test cluster is stopped after verification; no deployed database was changed.
