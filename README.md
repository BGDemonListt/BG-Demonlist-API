# BG Demonlist API

Backend API for the Bulgarian Geometry Dash Demonlist platform. The service manages authentication, demon catalog data, leaderboard players, record submissions, skillset tagging, Geometry Dash level lookups, and static file delivery for region assets.

## What is in the API

- JWT authentication with registration, email confirmation, login, refresh-token rotation, and password reset
- Google OAuth sign-in plus Discord account linking for existing users
- Paginated demon list with search and skillset-tag filtering
- Player leaderboard with 1-based pagination, region filtering, hardest demon tracking, and completed-demon history
- Map packs with live completion bonuses on profiles and the leaderboard
- Record submission moderation and admin-added accepted runs that update affected player scores and ranks
- Admin CRUD for demons, users, and skillset tags
- Database-backed Bulgarian and English Markdown guidelines with public reads and admin updates
- Static file serving for region flags and uploaded assets under `/files/**`
- Geometry Dash level metadata proxy under `/gd/api/{levelId}`

## Tech stack

- Java 21
- Spring Boot 3.4
- Spring Security + JWT
- PostgreSQL
- JPA / Hibernate
- Resilience4j rate limiting
- Google OAuth + Discord OAuth linking
- Spring Mail

## Current behavior worth knowing

- Player pages return up to `15` items per page.
- Demon pages default to `20` items; `size` supports `1-100`.
- Page numbers are 1-based.
- `POST /api/v1/records` requires authentication and always stores `PENDING`. It uses the linked player or creates and links one during the account's first successful submission.
- Demon order changes and accepted-record changes both request a leaderboard rebuild.
- Flyway applies migrations in `src/main/resources/db/migration`; Hibernate uses `ddl-auto=validate`.
- Admin records, users, and player claims return bounded `PageResponse` objects rather than arrays.
- Stats, published community events, badge definitions, skillset tags, and accepted demon records are public.
- Player unlinking is an admin-panel operation: only admins can use `DELETE /api/v1/users/{id}/player` (204). The self-service `/users/me/player` route is removed. Player history remains intact, and unlinked accounts can submit a new player claim.
- Community events support optional `endsAt` (null means ongoing), `bannerImage`, and `badgeImage`. Flyway V20 seeds Lucid Nightmares and Cataclysm monthly events plus an ongoing Subterminal Point event, with images served at `/files/events/`.
- Shared per-instance limits are `3000/min` for general endpoints, `100/min` for sensitive endpoints, and `600/min` for admin record moderation.
- Legacy imports can retain missing raw footage; new HTTP submissions still require it. Private record responses may contain `rawFootageUrl: null` for imported history.
- Demons support an optional HTTP(S) `overrideThumbnail` URL and an admin-controlled `overrideThumbnailEnabled` flag. Clients can use the enabled override when a YouTube thumbnail fails to load.
- Demon `levelPassword` is optional: omitted or null means unavailable. A provided value must be nonblank and at most 255 characters.
- Demon descriptions may be empty strings. `musicId` and `musicUrl` may be null when unknown; official song ID `0` is valid. Provided music IDs must be nonnegative and provided music URLs must be nonblank and at most 255 characters.

## Legacy Database Seeder

The standalone [TypeScript seeder](tools/legacy-seeder/README.md) provides separate
JSON configurations, a complete 549-entry level ID mapping, offline
inspection/validation, metadata caching, reviewable import plans, transactional
application, and read-only verification. It requires Node.js 24+ and Flyway V19.
Only its explicit `apply` command imports data; no import runs during installation
or inspection. The supplied export remains in an ignored local input directory.

## Environment configuration

The application reads its runtime settings from environment variables referenced in `src/main/resources/application.yaml`.

### Required

- `DB_URL` example: `postgresql://localhost:5432/bgdl`
- `DB_USER`
- `DB_PASSWORD`
- `DB_POOL_SIZE` (optional, defaults to `30` connections per API instance)
- `DB_POOL_MIN_IDLE` (optional, defaults to `10`)
- `JWT_SECRET`
- `JWT_EXPIRATION`
- `REFRESH_TOKEN_EXPIRATION`
- `FRONTEND_URL`
- `BACKEND_URL`
- `AUTH_REQUIRE_EMAIL_VERIFICATION` (optional, defaults to `false` while registration email is paused)
- `GMAIL_USERNAME`
- `GMAIL_PASSWORD`
- `GOOGLE_CLIENT_ID`
- `GOOGLE_CLIENT_SECRET`

Set `BACKEND_URL` to the public API origin, such as `https://api.example.com`, for email confirmation links. Password reset and optional registration confirmation use Gmail SMTP on port 587 with STARTTLS. Use the sender's email address for `GMAIL_USERNAME` and its [Google app password](https://support.google.com/accounts/answer/185833) for `GMAIL_PASSWORD`.

### Needed for Discord linking

- `DISCORD_CLIENT_ID`
- `DISCORD_CLIENT_SECRET`

### Frontend redirects derived from `FRONTEND_URL`

- `${FRONTEND_URL}/login`
- `${FRONTEND_URL}/process-oauth2`
- `${FRONTEND_URL}/process-discord-link`
- `${FRONTEND_URL}/forgotten-password`

## Running locally

1. Create a PostgreSQL database.
2. Export the environment variables listed above.
3. Start the API:

```bash
./mvnw spring-boot:run
```

4. Run the test suite when needed:

```bash
./mvnw test
```

The PostgreSQL leaderboard integration tests use Testcontainers and require a running Docker daemon. The measured 300-reader/20-admin workload is opt-in:

```bash
./mvnw -Dtest=LeaderboardPostgresIntegrationTest -Dbgdl.runLeaderboardLoadTest=true test
```

It prints `LEADERBOARD_LOAD` with the initial rebuild time, asynchronous worker-drain time, read p95, and commit-to-visibility lag. These are local service/database timings, not HTTP production latency or fixed performance targets.

The API starts on `http://localhost:8080` by default.

## API overview

### Authentication

- `POST /api/v1/auth/register`
- `GET /api/v1/auth/registrationConfirm?token=...`
- `POST /api/v1/auth/authenticate`
- `POST /api/v1/auth/refresh-token`
- `GET /api/v1/auth/me`
- `POST /api/v1/auth/forgot-password?email=...`
- `POST /api/v1/auth/password-reset?token=...&newPassword=...`
- `POST /api/v1/auth/change-password` (authenticated; revokes sessions on success)

Registration currently returns `200 OK` with `{"confirmationRequired":false}`. The user can sign in immediately. A pending user can submit the original email and password again to activate the account. Registration issues no auth cookies in either mode.

New accounts start without a linked player. Users with existing leaderboard profiles can request a claim in Settings and wait for approval before submitting a record. If the account is still unlinked when a record is submitted successfully, the API creates and links a player using the account's name.

Set `AUTH_REQUIRE_EMAIL_VERIFICATION=true` to restore confirmation for new and pending registrations once email delivery is available. In that mode, registration returns `204 No Content` after SMTP accepts the confirmation message. Repeating registration with the original email and password replaces the previous link. An SMTP failure returns `503 Service Unavailable` and registration can be retried. Accounts activated while confirmation was paused keep password sign-in.

Authentication endpoints set `HttpOnly` auth cookies for the access token and refresh token. Authenticated browser requests should be sent with credentials enabled so the API receives cookies instead of an `Authorization` bearer header.

Deleting a user in the admin panel keeps the account record, blocks password and Google sign-in, and revokes existing sessions. After an admin restores the account, the user must sign in again.

### OAuth2 and account linking

- `GET /api/v1/oauth2/url/google`
- `GET /api/v1/oauth2/authenticate/google?code=...`
- `GET /api/v1/oauth2/url/discord/link`
- `POST /api/v1/oauth2/link/discord?code=...&state=...`
- `DELETE /api/v1/oauth2/link/discord`

Google sign-in enables accounts with verified Gmail or Google Workspace addresses. When Google proves ownership of an account with an unverified email, the API keeps the account and clears local credentials and Discord linking established before verification. Users can set a local password through password reset.

### Demons

- `GET /api/v1/demons?page=1&size=20&name=&sort=POSITION&tagMatch=ANY`
- `GET /api/v1/demons/options?minPosition=1&maxPosition=50`
- `GET /api/v1/demons/{levelId}/records?page=1&size=20`
- `GET /api/v1/demons/{levelId}/records/order?page=1&size=100` (admin-only, approved records and order revision)
- `PUT /api/v1/demons/{levelId}/records/order` (admin-only, replace the approved record order)
- `GET /api/v1/demons/{levelId}`
- `POST /api/v1/demons`
- `PUT /api/v1/demons/{levelId}`
- `DELETE /api/v1/demons/{id}`

Important demon features:

- search by partial `name`
- filter by one or more `tagIds`
- inclusive `minPosition`/`maxPosition` filters; `sort=NEWEST` for recent additions
- `tagMatch=ALL` for intersection, with `ANY` as the existing OR default
- stored nullable GD `length`, `durationLabel`, and numeric `gameVersion`
- `youtubeUrl` is supported on demons
- up to `4` skillset tags can be attached to a demon
- points are recalculated from list position
- removing a demon used in a map pack returns `409 Conflict` with the affected pack names

### Map packs

- `GET /api/v1/map-packs?name=&page=1&size=20` lists public pack summaries in tier order. The optional `tierId` combines with name search.
- `GET /api/v1/map-packs/{id}` returns the pack summary and levels in pack order.
- `GET /api/v1/players/{id}/map-packs?page=1&size=20` lists completed and in-progress packs. A pack appears after the first active, accepted 100% clear.
- `POST /api/v1/map-packs/bonus-preview` projects bonuses from an optional `playerId` and arrays of `addedDemonIds` and `removedDemonIds`.
- `POST /api/v1/map-packs`, `PUT /api/v1/map-packs/{id}`, and `DELETE /api/v1/map-packs/{id}` require an admin. Create and update take `name`, one existing `tierId`, and an ordered array of 3–20 distinct active `demonIds`. Pack summaries include the tier name, color, and position.
- `GET /api/v1/map-pack-tiers?page=1&size=20` returns the ordered public tier list with pack counts.
- Admins create and edit tiers with `POST /api/v1/map-pack-tiers` and `PUT /api/v1/map-pack-tiers/{id}`. Both take a `name` and a hex `color` in `#RRGGBB` format.
- Admins move a tier one step with `PUT /api/v1/map-pack-tiers/{id}/order?direction=UP` or `DOWN`. Deleting a tier with packs requires `DELETE /api/v1/map-pack-tiers/{id}?replacementTierId=...` to move those packs in the same transaction. An empty tier can be deleted without a replacement.

Each completed pack adds 10% of the sum of its current level points. Clears that predate a pack count toward it, and shared levels count toward each pack they belong to. Bonuses and ranks follow accepted-record changes, pack membership changes, and demon point changes through the after-commit rebuild. Pack deletion permanently removes its membership rows and revokes its bonuses after the rebuild.

Flyway V26 permanently removes the V25 pack definitions and memberships before enforcing required tiers. The leaderboard startup rebuild reconciles saved bonuses. Deploy the tier-aware API and SPA together. In the SPA, create a tier in `/admin/map-packs?tab=tiers` before creating a pack. The public catalog is at `/map-packs`.

### Players

- `GET /api/v1/players?page=1&name=&region=SOFIA`
- `GET /api/v1/players/regions`
- `GET /api/v1/players/{id}`
- `GET /api/v1/players/claimable?name=&page=1&size=20`
- `GET /api/v1/players/all?name=&unownedOnly=false&page=1&size=20` (admin)
- `GET /api/v1/player-claims/me` (authenticated `{player, pendingClaim}` snapshot; full current player details and an active pending request, each nullable; no claim history or pagination)

Player details include:

- region metadata
- leaderboard rank
- hardest completed demon
- completed demons sorted by demon position
- demon summaries for cards, membership time, first-victor count, and badges

### Record submissions

- `GET /api/v1/records`
- `GET /api/v1/records/me?page=1&size=20` (authenticated own submissions)
- `POST /api/v1/records`
- `POST /api/v1/records/admin` (admin-only, immediately accepted)
- `PUT /api/v1/records`
- `DELETE /api/v1/records/{id}`

The admin order applies to the public level list and first-victor counts. The first active,
approved 100% completion in that order is the First Victor. Older records start in their
original chronological order, with UUIDs breaking timestamp ties. New approvals and
restored accepted records append to the list.

To reorder, read every page of the admin order at the same revision, then send
`{"revision":0,"recordIds":["<approved-record-uuid>", "..."]}` with every active approved
record ID exactly once. The endpoint returns the new revision. Reload after a `409 Conflict`
and use the updated list before retrying.

For production rollout, apply Flyway V24 and switch all API instances that accept
record writes to the new build before releasing the SPA. Drain older API instances
from record moderation during the cutover so approvals use the new append rule.

Leaderboard updates run after a record, demon, or map pack change commits. They recalculate affected players and then rerank active players. Requests made while the background update is running can briefly see the previous standings. Players with no accepted active demon records are excluded from leaderboard pages.

Submission payloads support:

- `progress`
- `youtubeUrl`
- `rawFootageUrl`
- `description` (optional, including null/blank)
- `playerId` (required only for admin creation; ignored on normal submission)
- `demonId`

### Users

- `GET /api/v1/users/all`
- `GET /api/v1/users/{id}/admin`
- `PUT /api/v1/users/{id}`
- `PATCH /api/v1/users/{id}/role`
- `PATCH /api/v1/users/{id}/profile`
- `DELETE /api/v1/users/{id}`

`SUPER_ADMIN` inherits all `ADMIN` permissions. Only a super admin can use the
role endpoint to switch an account between `USER` and `ADMIN`. Send
`{"role":"ADMIN"}` to promote or `{"role":"USER"}` to demote. Success returns
`204 No Content`. The general user update rejects requests that change the role.
Administrative account edits and delete/restore are restricted for super-admin
accounts. Super admins can still use their own profile and sign-in flows.

Profile updates currently support `name` and `region`. Discord profile data is
read-only.

#### Manage Super Admins in Railway

Deploy the API and its Flyway migration before the SPA. After both are live, use
the Railway PostgreSQL database to grant `SUPER_ADMIN` to an existing, enabled
account with a verified email. Confirm the user's identity and UUID before
updating the row. The migration adds the role without promoting any accounts.

```sql
UPDATE users
SET role = 'SUPER_ADMIN', updated_at = CURRENT_TIMESTAMP
WHERE id = '<account-uuid>' AND role IN ('USER', 'ADMIN')
  AND enabled AND email_verified AND deleted_at IS NULL
RETURNING id, role;
```

To remove super-admin access, update that same row in Railway from `SUPER_ADMIN`
to `ADMIN` or `USER`, according to the intended access. The API reads the new
role on the next authenticated request. Refresh the SPA to reload its session.
Before rolling back to an API build that predates this role, remove any
`SUPER_ADMIN` values from the database.

### Skillset tags

- `GET /api/v1/skillset-tags`
- `POST /api/v1/skillset-tags`
- `PUT /api/v1/skillset-tags/{id}`
- `DELETE /api/v1/skillset-tags/{id}`

### Website guidelines

- `GET /api/v1/guidelines` (public, 200)
- `PUT /api/v1/guidelines` (ADMIN only, 200)

Both return `{ "markdownBg": "...", "markdownEn": "...", "updatedAt": "..." }`.
PUT replaces both translations together; each is required, nonblank, and limited
to 100,000 characters. Markdown whitespace is preserved. Invalid bodies return
400; unauthorized writes return 403. A missing/soft-deleted singleton returns
404. Flyway V21 seeds both translations from the published
[rules page](https://demonlist.gdbgc.com/rules), including the title and introduction.
Later startups preserve admin edits. The API returns raw Markdown inside JSON;
the frontend should disable raw HTML or sanitize rendered HTML before display.
Responses use `Cache-Control: no-store`; the next website load reads current data.

The sibling `BG-Demonlist-SPA` repository integrates this through
`GuidelinesLoader` and `useFetchGuidelines`. The app starts one background query
at startup without blocking initial rendering. Both translations remain in the
shared TanStack Query cache for the page's lifetime. Route/language changes,
window focus, and reconnects do not refetch. `/rules` uses this cached Markdown
with loading/error feedback and an explicit retry action. Automatic retries
are disabled; a full reload fetches current content again. Deploy V21 before
the frontend update. Frontend source is maintained in that separate repository.

### External and static resources

Public site data includes `GET /api/v1/stats`, `/api/v1/events`, and
`/api/v1/badges`. Events and badges have admin CRUD, and manual badges have
admin award/revoke endpoints. See [the full contract and rollout notes](docs/backend-contract.md)
for parameters, response shapes, automatic badge rules, and frontend changes.

- `GET /gd/api/{levelId}` fetches Geometry Dash level data
- `GET /files/{*filePath}` serves static assets with cache headers

Example file request:

```text
/files/regions/flags/targovishte.png
```

## Example payloads

### Create a demon

```json
{
  "levelTitle": "Example Demon",
  "levelId": 123456,
  "creatorName": "Creator",
  "creatorId": 9999,
  "description": "Short description",
  "levelPassword": "Free Copy",
  "youtubeUrl": "https://www.youtube.com/watch?v=example",
  "musicName": "Track Name",
  "musicId": 1234,
  "musicCreatorName": "Artist",
  "musicUrl": "https://www.newgrounds.com/audio/listen/example",
  "requirement": 100,
  "position": 1,
  "difficulty": "EXTREME",
  "skillsetTagIds": []
}
```

### Update a profile

```json
{
  "name": "Player Name",
  "region": "SOFIA"
}
```

### Create a record submission

```json
{
  "demonId": "11111111-1111-1111-1111-111111111111",
  "progress": 100,
  "youtubeUrl": "https://www.youtube.com/watch?v=example",
  "rawFootageUrl": "https://drive.google.com/example",
  "description": "Click sync run"
}
```

## Discord bot service

Apply Flyway migration V23 and set `BGDL_DISCORD_BOT_TOKEN` on the API and bot to the same randomly generated secret.
The API rejects bot requests when the token is unset. The token must contain 32 to 256 printable ASCII characters.
The bot sends it as `Authorization: Bearer <token>` on `/api/v1/internal/discord` requests.
Keep this service token separate from website JWT credentials and the Discord application token.

The internal endpoints return linked Discord IDs with committed points, rank and the current #1 victory flag, store
server reward rules, and lease record decisions for private delivery. A PostgreSQL trigger records accept/reject
transitions in the record transaction for accounts linked at the time of the decision. Retried leases check that the
original account link still exists. Decisions expire after 30 days. An hourly job deletes expired decisions in
batches of up to 1,000 per API instance. Configure existing Discord OAuth credentials as before for website account linking.
Use the **Discord bot (internal)** Postman folder to exercise the service contract.

## Docs in this repo

- Main project guide: `README.md`
- Developer quick reference: `HELP.md`
- Manual QA checklist: `docs/manual-testing.md`
- Postman collection: `docs/postman/BGDL-API.postman_collection.json`
- Backend implementation plan: `docs/backend-gap-plan.md`
- Contract additions and rollout: `docs/backend-contract.md`
- Frontend migration checklist: `docs/frontend-integration.md`
