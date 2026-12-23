# BGDL Manual Testing Procedure

Use this checklist when validating new backend changes locally. It is written around `docs/postman/BGDL-API.postman_collection.json` and the current API behavior in the codebase.

## Setup

1. Start the API locally.
2. Import `docs/postman/BGDL-API.postman_collection.json` into Postman.
3. Set `baseUrl` to your running API, usually `http://localhost:8080`.
4. Prepare at least:
   - one `ADMIN` account for moderation and demon/tag management
   - one normal `USER` account for profile and record submission testing
5. Keep these collection variables updated as you go:
   - `authEmail`
   - `authPassword`
   - `userId`
   - `playerId`
   - `adminUserId`
   - `demonId`
   - `recordId`
   - `skillsetTagId`
   - `filePath`
6. If you want to test Google or Discord flows, make sure the frontend redirect URLs and OAuth credentials are configured first.

## Smoke Check

1. Run `Get All Demons`, `Get Players Page`, `Get Regions`, `Get GD Level By Id`, and `Get File`.
2. Expect `200 OK` from the public endpoints.
3. Set `filePath` to `regions/flags/targovishte.png`.
4. Confirm `Get File` returns image bytes with a cacheable image content type.
5. Confirm `Get Regions` returns objects with `code`, `name`, and `flagPath`.
6. If sample data already exists, confirm:
   - `Get Players Page` returns at most `15` items
   - `Get All Demons` returns at most `20` items
   - page numbers in responses are 1-based

## Legacy Record Compatibility

After Flyway V16, verify imported-record fixtures alongside normal submissions:

1. Private record reads may contain null raw footage for legacy history; public
   record reads must still omit raw footage and notes.
2. New normal and admin submissions without raw footage must return 400, including
   requests containing an unrecognized `legacyImported: true` property.
3. Moderating legacy records without raw footage must still work. The internal
   import marker is never a request or response field.
4. First victors use stored submission ordering; imported history may use
   synthetic ordering timestamps rather than actual completion dates.

## Legacy Import Preparation And Verification

Follow [the seeder guide](../tools/legacy-seeder/README.md). Preparation is offline:
run `npm ci`, `npm run inspect`, and review `config/level-ids.json`. The AREDL
lookup fills unique matches; ambiguous or missing names retain null IDs.
Unresolved mappings, evidence, identities, or metadata block
`validate` and `plan`. Neither command writes to PostgreSQL. Do not run `apply`
until the import is explicitly intended and the target has been reviewed.

For a separately authorized import into a backed-up target, apply Flyway V16,
stop API instances, acknowledge maintenance mode in `database.json`, regenerate
the plan, and follow the guide's explicit apply command. Then:

1. Restart the API and wait for startup leaderboard repair.
2. Run the seeder's read-only `verify` against the saved plan.
3. Use Postman public demon/record/player reads to check ordering, first victors,
   regions, completion counts, scores, and automatic badges.
4. Confirm players remain unclaimed and no login accounts were invented.
5. On admin private record reads, accept null raw footage for imported records;
   public record reads must still omit raw footage and notes.
6. Submit a new normal and admin record without raw footage and expect 400. An
   added `legacyImported: true` property must not bypass creation validation.
7. Preserve the plan, source archive, and reports locally. Packs, tiers,
   guidelines, and icon references are archived, not mapped into unrelated tables.

## Authentication Flow

1. Clear the authentication cookies and run `Register` with a fresh email. Expect 200 with `{"confirmationRequired":false}` and no `Set-Cookie` header. In the frontend, account creation should redirect to sign-in.
2. Run `Authenticate` with the registration credentials. Postman saves the returned cookies and the collection stores `user.id` and `user.playerId`.
3. Run `Get Me` using the saved cookies. Expect the same user and role, with `playerId: null` and `canRequestPlayerClaim: true` for a fresh account.
4. Run `Refresh Token` and confirm a fresh auth response.
5. To test recovery, repeat `Register` with the email and original password of a pending registration. Expect 200. Verify that password sign-in now works and the old confirmation link returns 401.

### With registration confirmation enabled

1. Set `AUTH_REQUIRE_EMAIL_VERIFICATION=true` in a test environment with working SMTP. Run `Register` and expect 204 with no auth cookies. The frontend shows the check-your-email screen.
2. Run `Authenticate` before using the confirmation link and expect 400. Open the link and verify the redirect to sign-in, then authenticate.
3. Repeat registration for a pending account with its original password. Verify the previous link returns 401 and the replacement link activates the account.
4. Temporarily configure invalid test SMTP credentials. Verify `Register` returns 503, then restore the working credentials and retry.

## Map Packs

1. As an admin, open **Admin → Map Packs → Tiers**, create two tiers, and move one up. Try the color swatches and enter a hex color. Create a named pack with three active levels and select a tier. Verify its badge, color, and level order on **Challenges → Map Packs**. Combine the tier filter with name search. Pack requests with duplicate levels, fewer than 3 levels, more than 20 levels, or a missing tier must return `400`. An unknown tier returns `404`. Invalid tier colors return `400`, and a regular user receives `403` on writes.
2. Visit a profile with no full clears in the pack. An accepted partial record alone leaves the pack out of the panel. Accept a 100% record for one member and verify the panel shows `1 / 3`. Complete the remaining levels and verify the pack shows its bonus and the leaderboard total rises by 10% of the sum of those levels after the rebuild.
3. Use a level in a second pack. Complete both and verify both bonuses are included. Change the demon list order and recheck the bonus against the new points. Load the profile in the calculator and remove a completed member to verify the projected bonus drops.
4. Try to delete a level used in both packs. Verify `409 Conflict` and both names in the admin dialog. Edit one pack and permanently delete the other, then verify its missing catalog entry, preserved records, and updated leaderboard total.
5. On a narrow viewport and a throttled connection, open the catalog and expand a profile's initially collapsed Map Packs panel. Verify the skeleton crossfades, the panel scrolls within its height cap, and reduced-motion mode opens the panel without animation.
6. Delete a tier that has packs. Verify the dialog requires a replacement and shows the move count. Pick another tier and confirm the packs appear under it with its color, including on player profiles. Verify their rewards still match the completed levels.

## Admin Role Management

1. Apply Flyway V27 and prepare three separate sessions for a `USER`, an `ADMIN`, and a `SUPER_ADMIN`. Assign the last role directly in the database following the README.
2. Verify both admin roles can open `/admin/users` and use existing moderation screens. Check the Super Admin filter and badge. Verify only the super admin sees Make Admin and Remove Admin controls and that super-admin rows offer neither control.
3. Use `Change Admin Role` in Postman as each actor. Expect `403` for `USER` and `ADMIN` callers. As `SUPER_ADMIN`, promote the user and demote them again, expecting `204` for both. With the target's original session, verify admin endpoints work after promotion and return `403` after demotion.
4. As a super admin, try to assign `SUPER_ADMIN`, change the role of a super-admin account, or change any role via `Update User`. Expect `403`. Also verify `Update User` and deletion cannot change another super admin's sign-in state.
5. Remove `SUPER_ADMIN` directly in the database. Verify the former super admin loses role-management access on the next request.

## Admin User Deletion And Restore

1. Sign in as a confirmed user and as an admin in separate cookie jars.
2. With the admin cookies, run `Delete User` for the confirmed user. Expect 200 and verify the user's `deletedAt` is set in the admin details.
3. With the user's old cookies, run `Get Me` and `Refresh Token`. Expect 401 from both. Try `Authenticate` with the user's correct password and expect 400. If Google OAuth is configured, obtain a fresh code for the same email, run `Authenticate With Google`, and expect 400 with no authentication cookies.
4. Restore the account in the admin panel or run `Delete User` again with the admin cookies. Expect 200 and verify `deletedAt` is null. The original cookies must still return 401. Sign in again and verify the new cookies work.

## Google OAuth Sign-In

1. Run `Get Google OAuth URL`.
2. Open the returned URL in a browser and complete the Google login flow with a verified Gmail or Google Workspace address.
3. Capture the `code` from the frontend redirect URL.
4. Run `Authenticate With Google` with that code.
5. Verify:
   - Postman receives the authentication cookies
   - the admin user details show `enabled: true`
   - a player is created for the user if it did not already exist
6. Repeat for an email already used for a pending local registration. Google sign-in should activate the existing account and consume its pending confirmation link. The user can set a local password using the password reset flow.

## Discord Account Linking

1. Authenticate as a normal user and keep the auth cookies active.
2. Run `Get Discord Link URL`.
3. Open the returned URL in a browser and complete the Discord authorization flow.
4. Capture `code` and `state` from the frontend redirect URL.
5. Run `Link Discord Account`.
6. Verify the returned user includes:
   - `discord.id`
   - `discord.username`
   - `discord.avatarUrl`
   - `discord.linkedAt`
7. Run `Unlink Discord Account`.
8. Verify the returned user has `discord = null`.

## Discord Bot Integration

1. Apply V23 to a test database and configure a shared `BGDL_DISCORD_BOT_TOKEN`. Confirm internal bot endpoints
   return `401` with a website login or an invalid service token.
2. Link a Discord account via the settings page and claim a player. Confirm the bot's player response uses the
   committed points, rank, and full-completion flag for the #1 level.
3. Accept or reject a pending submission for that player. Claim the decision and record `SENT` using its lease ID.
   Repeat the same moderation status and confirm the claim endpoint returns `204`.
4. Moderate another linked submission, then unlink Discord before claiming the event. Confirm the event has a null
   Discord recipient and that the player lookup returns `404`. Confirm a decision made while unlinked queues no event.
5. Reorder the #1 level or change an accepted submission and wait for the rebuild. Confirm points, rank and the
   #1 victory flag update together for the affected player and verify the ranks of other linked players as well.

## User Profile And Region Update

1. Authenticate as a normal user.
2. Run `Update Profile` for the authenticated user id.
3. Send a new `name` and a valid `region`, for example `SOFIA`.
4. Run `Get Me`, `Get Player Details`, and `Get Players Page`.
5. Verify:
   - the updated name is visible in the user response
   - the linked player name changes too
   - the player details response includes the selected region metadata
   - filtering players by that region returns the player

## Skillset Tag Management

1. Authenticate as an admin.
2. Run `Create Skillset Tag` twice with distinct names.
3. Save one created id to `skillsetTagId`.
4. Run `Get All Skillset Tags`.
5. Verify both tags appear once and names are trimmed/unique as expected.
6. Run `Update Skillset Tag` on one tag.
7. Run `Delete Skillset Tag` on the other tag.
8. Re-run `Get All Skillset Tags` and verify the deleted tag is gone from active results.

## Demon Management, Tags, And Recalculation

Create a demon with `levelPassword` omitted or null and verify it persists as
null in detail reads. Set a known value through full PUT, then omit/send null to
clear it. Empty, whitespace-only, and over-255-character provided passwords must
return 400. Existing nonblank passwords must survive the V18 migration.

After V19, create a demon with `description: ""`, `musicId: 0`, and `musicUrl: null`.
Verify the empty description and official ID 0 survive a detail read. Full PUT
can set a known music ID/URL and then clear them by omitting or sending null;
detail reads must return null rather than 0 for an unknown ID. Negative music IDs,
null/omitted descriptions, and blank or overlong provided music URLs must return
400. Existing descriptions and music metadata must survive migration unchanged.

For thumbnail fallback, create/update a demon with a valid `overrideThumbnail`
HTTP(S) URL and `overrideThumbnailEnabled: false`. Verify details, list cards,
and nested player/event summaries expose both values. Run the Postman enable and
disable thumbnail requests as an admin: disabling must retain the URL and both
toggles must preserve positions and points. Enabling without a configured URL,
missing/null `enabled`, malformed URLs, credential-bearing URLs, or URLs longer
than 2048 characters must fail with 400. User/anonymous toggle requests must fail
with the configured authorization status. In the frontend, break the YouTube
thumbnail and confirm the override is used only while enabled; an invalid override
must terminate at a placeholder instead of triggering an image retry loop.

1. Authenticate as an admin.
2. Create one or more skillset tags if you have not already.
3. Run `Create Demon` twice with different `levelId` values and positions `1` and `2`.
4. Attach one or more `skillsetTagIds` to at least one demon.
5. Run `Get All Demons`.
6. Verify:
   - demons are sorted by `position`
   - every demon has `points`
   - the top demon has more points than lower demons
   - `youtubeUrl` is returned when provided
   - `skillsetTags` are returned in the summary response
7. Run `Get All Demons` again with:
   - a partial `name`
   - one or more `tagIds`
8. Verify search and tag filtering both work.
9. Move a demon with `Update Demon` to another position.
10. Run `Get All Demons` again.
11. Verify all affected demons have updated `position` and recalculated `points`.
12. Optionally attempt to assign more than four tags and confirm the request is rejected.

## Record Submission Lifecycle

1. Register and sign in as a fresh user. Confirm the email if registration confirmation is enabled, then verify the account has no linked player.
2. Set a valid `demonId` in the Postman variables. The request to create a record needs no `playerId`.
3. Run `Create Record Submission`. Repeat with a different demon and verify that the same holder is used.
4. Verify each response stores `status = PENDING` even if another status was sent. Run `Get Me` and verify the account now has the first response's `holder.id` and can no longer request a self-service claim.
5. Keep the returned submission `id` as `recordId` and the `holder.id` as `playerId` for moderation checks.
6. Authenticate as an admin.
7. Run `Get All Records`.
8. Verify the new submission appears with the correct holder and demon info.
9. Run `Moderate Record Submission` with `status = ACCEPTED`.
10. Run `Get Player Details`.
11. Verify:
   - `points` increased by the accepted demon’s points
   - `completedDemons` contains the demon
   - `hardestDemon` matches the best-ranked accepted demon
   - `position` is populated when the player enters the leaderboard

An admin can run `Admin Add Accepted Record` to grant a completion directly. It must appear on the leaderboard after the queued update. `Delete Record Submission` removes that completion; running it again restores it if no replacement record for the same player and demon exists.

Repeat with a fresh account that claims an existing profile in Settings. After approval, verify its first submission uses the claimed player's ID. For an unlinked account, submit with a nonexistent demon ID and verify `Get Me` still reports `playerId: null`.

## Bulk Record Ordering

1. Pick a level with two approved full completions, an approved partial run, and
   a pending submission. Open **Admin → Records → Reorder records**, then select
   that level. Verify the pending submission is excluded.
2. Move the partial run to the top and move the second completion ahead of the
   first. Check that the rows slide on desktop and mobile, and that keyboard
   focus stays on the moved row. Check reduced-motion mode as well.
3. Use **Discard changes** and verify the original order returns. Repeat the
   moves and save once. Verify the order on the public page with a page size of
   one, and verify FV credit transfers between the two profiles. Compare their
   points and placements with the values before the reorder.
4. Open the editor in two sessions. In the first, approve a pending record. In
   the second, save the older draft and verify a conflict keeps the draft
   visible. Discard and reload, then verify the approved record is last.
5. In Postman, try a duplicate, a missing ID, or an ID from another level at
   the current revision. Expect 400 and verify the saved order and revision.
   Repeat the read and write as a non-admin and expect access to be denied.

## Rejection, Re-Acceptance, And Delete Rollback

1. Update the same record to `REJECTED`.
2. Run `Get Player Details`.
3. Verify:
   - the demon is removed from `completedDemons`
   - `points` decreased accordingly
   - `position` changed or became `null` if no accepted records remain
   - `hardestDemon` moved to the next best completed demon or became `null`
4. Re-accept the record and verify the values are restored.
5. Delete the accepted record.
6. Re-run `Get Player Details` and `Get Players Page`.
7. Verify leaderboard state is recalculated again.

## Multiple Accepted Records And Hardest Demon

1. Accept records for two different demons for the same player.
2. Confirm the hardest demon is the one with the smaller list `position`.
3. Reject or delete the hardest accepted record.
4. Confirm the next hardest accepted demon becomes `hardestDemon`.

## Demon Delete Rebuild

1. Delete a demon that already has accepted records tied to it.
2. Re-run `Get All Demons`, `Get Player Details`, and `Get Players Page`.
3. Verify:
   - remaining demons are re-numbered
   - demon points are recalculated
   - player points are recalculated
   - completed demon lists stay consistent
   - leaderboard positions update consistently

## Authorization Checks

1. Without admin auth cookies, call:
   - `Create Demon`
   - `Update Demon`
   - `Delete Demon`
   - `Get All Records`
   - `Moderate Record Submission`
   - `Delete Record Submission`
   - `Create Skillset Tag`
2. Expect access denial for admin-only operations.
3. Confirm public endpoints still work without authentication.
4. Confirm authenticated user profile actions still work for the logged-in user.

## Gap Regression And Contract Checks

1. Import the updated collection. Admin record/user/claim lists now return
   `content` with page metadata. Check `page=2&size=1`, optional status/search,
   and user `role`/`enabled` filters; sizes 0/101 and page 0 must return 400.
2. With cookies cleared, verify public skillset tags, stats, events, badges,
   demon options, and accepted demon records return 200. User admin details,
   moderation lists, own submissions/claims, and normal record creation must
   reject anonymous requests. A normal USER must also be denied admin access.
3. As ADMIN, inspect user detail/list/update responses: `password` must never
   appear. Confirm admin password-update input still works.
4. As USER, submit a record without notes, then one with blank notes on a
   different demon. Both must succeed as PENDING. Send another player's id:
   the holder must remain the authenticated account's current linked player.
   Missing raw footage or invalid progress must return 400 for every tier.
5. Add records with PENDING, REJECTED, and ACCEPTED statuses for two players.
   `Get My Record Submissions` must include only the logged-in linked player's
   active submissions, newest first, with `createdAt` and private footage.
6. In `Get Public Demon Records`, verify only accepted active records/holders
   appear, in saved order. Before saving an order, existing records appear
   chronologically and newly approved records append. Notes/raw footage must be
   absent. Move a partial run ahead of both full completions and confirm the
   first eligible full completion gets the First Victor credit. Reject/delete
   that completion and verify the profile `firstVictorsCount` changes for both players.
7. Test main (1-50), extended (51-150), and beginner (151+) position bounds,
   `sort=NEWEST&size=5`, and multiple tags with ANY versus ALL. Every summary
   must include its numeric `levelId`; unknown tags should produce no matches.
   `Get Demon Options` must expose the full matching lightweight pool.
8. Create/edit a demon with GD `length`/numeric `gameVersion` and an optional
   measured `durationLabel`. Public detail must return stored metadata without
   GD access. Existing migrated demons must remain readable with null metadata.
9. Verify player summaries include region and public badges; profile demons
   include card data, and `auth/me` includes the linked region. Update frontend
   profile access from `levelTitle` to `name` for the enriched summary fields.
10. Create zero-point unowned and owned players. `Get Claimable Players` must
    find the unowned one; `Admin Search All Players` must find both and report
    ownership. `Get My Current Player Claim` must return only `player` (the
    current linked player's full profile) and `pendingClaim` (the authenticated
    requester's active PENDING request). Each is null when absent. Check a
    linked player with no pending request, a pending request with/without a
    linked player, and neither. REJECTED/ACCEPTED and soft-deleted requests must
    never appear as pending. After acceptance, `player` must be the new target
    and `pendingClaim` must be null; rejected requests leave the linked player
    unchanged. Other accounts' pending requests must never appear. The response
    has no page metadata; old status/page/size parameters have no effect. Confirm
    `auth/me` retains its existing response.
11. Run `Change Password` last in the authenticated session: incorrect current
    password, short/overlong new password, and Google-only accounts with no local
    password must return 400. Success must return 204 and expire auth cookies;
    old access/refresh tokens and the old password must fail, and new login works.

## Events, Badges, And Stats

After V20, verify the three featured events in public and admin lists. The two
monthly events use the migration month's boundaries; the Subterminal Point race
has `endsAt: null`. Missing/deleted demons leave null references and can be linked
later through full PUT. Check `/files/events/event-lucid.png`,
`/files/events/event-cataclysm.png`, `/files/events/event-subterminal.png`,
`/files/events/badge-extended.png`, `/files/events/badge-novice.png`, and
`/files/events/badge-hardest.png` return readable PNGs. Confirm existing events and
custom badge icons survive the upgrade. Monthly badges require manual awards;
TOP_DEMON retains its existing automatic current-number-one rule.

Create an event with omitted/null `endsAt`, `bannerImage`, and `badgeImage`.
Verify nulls survive public detail/list and admin reads. Supply image paths with
surrounding spaces and verify trimmed values. Full PUT can switch an ongoing
event to a dated event and back; omission/blank images clear previous values.
Reject missing start, equal/earlier end, banner images over 2048 characters and
badge images over 255 with 400. USER and anonymous event mutations remain denied.

1. As ADMIN, create a draft and published event. Public events show only the
   published one; admin listing shows both. Test bilingual search, pagination,
   publishing via PUT, invalid date ranges, and invalid/deleted linked ids.
2. Delete an event and verify it disappears from lists and public detail returns
   404. Date windows and the publication flag are separate; published upcoming
   and past events remain visible.
3. Create a manual badge, award it twice to a player, and confirm only one award
   appears on their profile, leaderboard row, and public demon-record holder.
   Revoke it, then award again and delete its definition; both flows must hide
   the badge. Invalid codes/colors and duplicate active codes return 400.
4. Verify seeded automatic badges: current rank 1, accepted 100% current #1
   demon, and ten distinct 100% current main-list completions. Partial, pending,
   rejected, or deleted runs must not qualify. Reject/delete a qualifying run or
   move the relevant demon out of range and verify the corresponding award goes
   away. Rank changes become visible after the queued leaderboard refresh.
5. Attempt to manually award an automatic badge and expect 400. Its rule/code
   stays fixed, while display metadata can be edited. Event badge references do
   not grant participation automatically; use manual awards.
6. Compare stats with active database entities. Pending/rejected records and
   deleted holders/demons must not increase accepted-record count. Zero-point
   players count as players; totalPoints sums active player scores after the
   existing leaderboard rebuild completes.

## Website Guidelines

1. Apply Flyway V21 and run Postman's `Get Guidelines` without cookies. Expect
   200 with `markdownBg`, `markdownEn`, and `updatedAt`, plus
   `Cache-Control: no-store`. Compare both translations with the published rules,
   including headings, introduction, lists, and the nested ULDM bullets.
2. Authenticate as ADMIN. Save the original content, then run `Update Guidelines`
   with both Markdown translations. Expect 200 and a refreshed `updatedAt`.
   Read again anonymously and after restarting the API; edits and Markdown
   whitespace (including indentation and trailing spaces) must survive. Restore
   the original content through PUT when finished.
3. Send omitted/null/blank translations and values over 100,000 characters in
   either language. Expect 400 with no persisted changes. Anonymous and USER
   updates must return 403 and preserve both translations.
4. In the separately maintained frontend, start from a non-rules route with the
   browser Network panel open. Confirm exactly one background
   `GET /api/v1/guidelines` starts while the initial page renders. Open `/rules`,
   navigate away/back, and switch BG/EN: no extra guidelines request should run.
   On slow/error responses, the rest of the website stays usable and the rules
   page shows loading/error feedback. A full reload fetches current content once.
   Markdown rendering must disable raw HTML or sanitize it.
5. PostgreSQL coverage for seed data, schema validation, replacement persistence,
   the singleton constraint, and V20-to-V21 migration is available with Docker:
   `./mvnw -Dtest=GuidelinesPostgresIntegrationTest test`.
   Without Docker, use the disposable-database command below with
   `-Dtest=GuidelinesConfiguredPostgresIntegrationTest`.

## Database And Build Verification

1. Use Java 21 and run `./mvnw clean verify`.
2. With a healthy Docker daemon, run
   `./mvnw -Dtest=BackendGapsPostgresIntegrationTest test` to exercise the same
   contracts against Flyway migrations and Hibernate schema validation. A skipped
   Testcontainers run does not verify PostgreSQL or migrations.
3. Run IntelliJ Checkstyle on all changed Java files. The Maven lifecycle does
   not invoke the IntelliJ plugin.
4. Without Docker, use a dedicated disposable PostgreSQL database and run:

   ```bash
   ./mvnw -Dtest=BackendGapsConfiguredPostgresIntegrationTest \
     -Dbgdl.test.postgres.url=jdbc:postgresql://localhost:55439/bgdl_gap_test \
     -Dbgdl.test.postgres.user=bgdl_gap_test test
   ```

   An optional `bgdl.test.postgres.password` property is available. The suite
   applies Flyway and validates Hibernate mappings, runs the shared contract
   tests, and tests V11-to-current migration with existing records in an
   isolated temporary schema. The configured database must be disposable.
   The suite also upgrades from V21 to V22 and checks demon points at the
   scoring boundaries, player points and ranks from accepted records, and
   preservation of soft-deleted rows.
5. After V15, set a profile region to `SOFIA_CITY` and confirm database writes,
   `auth/me`, player details, and the 28-entry region catalog agree.

## Regression Notes

- Player leaderboard state should reflect accepted submissions only.
- Changing demon positions must recalculate both demon points and affected player standings.
- Region metadata should stay aligned with the file-serving endpoint under `/files`.
- Discord linking should reject invalid or replayed state values.
- Duplicate record submissions for the same player and demon should be rejected.

## Player Unlinking And New Claims

1. Record a USER account's current player ID and its records/points/badges,
   then run `Admin Unlink Player From User` as ADMIN in the admin panel. Expect
   204, including on repetition. `Get Me` for the affected USER account
   should report `playerId: null`, null region, and claim eligibility. The former
   player, records, points and awards must remain available and unchanged.
2. Without signing in again, submit a player claim for an active unowned target.
   Verify it becomes PENDING even if the former player has submissions. A second
   pending request must return 400. Accept as ADMIN and confirm the new player is
   linked and the former player remains unowned.
3. As ADMIN, run `Admin Unlink Player From User` for another active account and
   expect 204, including when already unlinked. Unknown or soft-deleted account
   IDs must return 404. Admins can unlink themselves using their UUID on this route.
4. As USER, attempt the admin unlink route, including with your own UUID: expect
   403. Anonymous calls to the admin route must be denied. The removed
   `DELETE /users/me/player` route must fail for USER and ADMIN without changing
   ownership, even if a userId is supplied.
