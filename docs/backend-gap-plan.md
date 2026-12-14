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
5. In progress: update Postman, API documentation, manual checks, and rollout notes.
6. In progress: run targeted and full verification, inspect migrations and diff, and
   report the exact status of Docker and IntelliJ Checkstyle verification.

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
- Migrations: append V12+; preserve all existing migrations.
- Documentation: describe consumer changes, nullable legacy metadata, and manual
  verification of the new public and admin flows.
