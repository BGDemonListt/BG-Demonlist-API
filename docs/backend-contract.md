# Backend contract additions

## Rollout and consumer changes

Apply Flyway V12-V20 through normal application startup. Hibernate remains in
`validate` mode. Existing migration files are unchanged. V12 removes the record
notes non-null and non-blank constraints; V13 adds nullable demon metadata and
read indexes; V14 creates badges, manual player awards, and community events.
V15 extends the existing player-region check constraint to accept `SOFIA_CITY`.
V16 adds the internal `legacy_imported` record marker and the `legacy_seed_runs`
audit table. Only marked legacy records may have null raw footage; non-null
footage remains nonblank. The marker is absent from HTTP request/response models.
V17 adds nullable `demons.override_thumbnail` and a non-null
`override_thumbnail_enabled` flag defaulting to false for existing rows.
V18 permits null `demons.level_password` values while retaining existing provided
passwords and their nonblank constraint.
V19 permits empty demon descriptions, nullable music IDs/URLs, and official song
ID 0. Existing metadata is preserved. Descriptions remain non-null; provided music
IDs must be nonnegative and provided music URLs remain nonblank.
Existing demons retain null metadata until an admin updates them.

V20 makes event end dates nullable, adds `banner_image`/`badge_image`, and seeds
three featured events with valid stable UUIDs `ec000000-0000-0000-0000-000000000001`
through `ec000000-0000-0000-0000-000000000003`. The first two feature Lucid Nightmares
and Cataclysm for the calendar month when migration runs; Subterminal Point has
no end date. Monthly windows use the database session timezone, and do not roll
forward automatically. Active demons are matched case-insensitively by title
(lowest UUID breaks ties). If a demon is absent/deleted, its reference stays null;
an admin can attach it later with full PUT. Existing events and custom badge icons
are preserved. The migration creates missing MANUAL `EXTENDED_OF_THE_MONTH` and
`NOVICE_OF_THE_MONTH` badge definitions, reusing active definitions with those codes.
It fills the active TOP_DEMON icon only when empty. Image files ship under
`src/main/resources/static/events/` and are public at `/files/events/*.png`.

Two response changes require frontend updates:

- `GET /api/v1/records`, `/api/v1/users/all`, and `/api/v1/player-claims` return
  `{content, page, size, totalElements, totalPages}` instead of arrays.
- Player details now use demon summaries for `hardestDemon` and
  `completedDemons`: `name` replaces `levelTitle`, with `id`, `levelId`,
  `position`, `points`, `creator`, `youtubeUrl`, and `skillsetTags`.

New paginated endpoints use one-based pages and sizes of 1-100 (default 20).
Invalid bounds return 400; valid pages past the end return an empty `content`.
Results use a UUID tie-breaker for stable ordering.

## Security and submissions

- `GET /users/{id}/admin` requires ADMIN. `AdminUserResponse.password` accepts
  admin update input but is never serialized, including in lists and updates.
- `POST /records` requires USER or ADMIN. The service locks and reloads the
  authenticated account and uses its current linked active player. Client
  `playerId` and `status` cannot choose ownership or acceptance.
- `POST /records/admin` remains ADMIN-only, requires `playerId`, and creates an
  accepted record immediately. Moderation `PUT /records` requires `id` and
  `status` without requiring unrelated creation fields.
- Notes (`description`) may be omitted, null, or blank. Video and raw footage
  remain required in every list tier, with URLs limited to 255 characters;
  progress must be 0-100.
- `GET /records/me?page=1&size=20` requires USER or ADMIN and returns active
  submissions for the currently linked player across all statuses, newest first.
  Private record responses now include `createdAt`; `rawFootageUrl` may be null
  for imported legacy history. Both HTTP creation endpoints still require raw
  footage, even if a caller sends an unrecognized `legacyImported` property.
- `POST /auth/change-password` accepts `{currentPassword,newPassword}` and
  requires USER or ADMIN. The new password needs at least 8 characters and at
  most 72 UTF-8 bytes (BCrypt's limit). A wrong current password or an account
  with no local password returns 400. Success returns 204, revokes all existing
  access/refresh tokens, and clears cookies; the user must sign in again.

All paths in this guide are relative to `/api/v1` unless stated otherwise.

## Catalog and public records

`GET /demons` supports `name`, repeated `tagIds`, `page`, `size`, inclusive
`minPosition`/`maxPosition`, `sort=POSITION|NEWEST`, and `tagMatch=ANY|ALL`.
POSITION and ANY preserve the previous defaults. Use bounds 1-50 for the main
list, 51-150 for extended, and 151+ for beginner. `sort=NEWEST&size=5` powers
recent additions. Tag matching excludes soft-deleted tags. Tag collections are
fetched after paging, so collection fetches cannot turn bounded pages into
unbounded in-memory pagination.

`GET /demons/options` returns the complete lightweight active pool of
`{id,levelId,name,position}` and accepts the same optional position bounds.
Use the UUID `id` for submissions and the numeric `levelId` for detail links.
`GET /skillset-tags` is public; mutations still require ADMIN.

`GET /demons/{levelId}/records?page=1&size=20` is public and returns:

```json
{
  "records": {"content": [], "page": 1, "size": 20, "totalElements": 0, "totalPages": 0},
  "totalVictors": 0,
  "firstVictor": null
}
```

Only active accepted records for active players are visible, oldest submission
first. Each item contains `id`, `progress`, `youtubeUrl`, `createdAt`, and
`holder` (player summary with region and badges). Raw footage and notes remain
private. Partial runs are visible but do not count as victors. `totalVictors`
counts distinct holders of 100% runs. `firstVictor` is the earliest such holder,
breaking timestamp ties by record UUID. This uses submission time because the
existing model has no independent completion timestamp. Deleted/unknown demons
return 404. First-victor profile counts use the same rules.

`DemonRequest` and detail responses include nullable `length` (GD enum),
`durationLabel` (up to 64 characters), and `gameVersion` (positive integer in
the GD proxy's encoding, for example 21 for 2.1). Admin clients forward metadata
from `/gd/api/{levelId}` during create/edit. The proxy supplies a length category,
not an exact duration: provide a measured duration label separately when known.
Public detail reads only use stored data. Full PUT replacement can clear these
fields by omitting them or sending null; there is no speculative external fetch
or invented metadata backfill.

`levelPassword` is also optional on demon creation and full PUT. Omitted/null
values are stored and returned as null; provided values must be nonblank and at
most 255 characters. Blank or overlong values return 400. Full PUT omission clears
a previously known password. The GD proxy does not expose a level password, so
unknown values should remain null rather than using a placeholder.

Demon `description` accepts an empty string, which is stored and returned unchanged;
null or omitted descriptions return 400. `musicId` and `musicUrl` are optional on
creation and full PUT: omitted/null values remain null in storage and detail
responses. Song ID 0 is a valid official-song identifier; negative IDs return 400.
Provided music URLs must be nonblank and at most 255 characters. Full PUT omission
clears existing music IDs and URLs. Music names and artist names remain required.

The existing 323-point formula and raw-footage requirement for new submissions
are unchanged. Legacy import timestamps are synthetic ordering values rather
than recovered completion dates; imported private notes document this provenance.
See [the seeder guide](../tools/legacy-seeder/README.md) for preparation and checks.

## Demon thumbnail fallback

Admin demon creation and full PUT replacement accept `overrideThumbnail` (null
or an absolute HTTP(S) URL of at most 2048 characters, without credentials) and
`overrideThumbnailEnabled` (boolean, default false). Enabling requires a URL.
Malformed URLs, empty strings, and enabled overrides without URLs return 400.
Omitting both fields on full PUT clears the URL and disables the override, matching
the replacement semantics of other optional demon metadata.

`PATCH /api/v1/demons/{levelId}/thumbnail` requires ADMIN and accepts
`{"enabled":true}` or `{"enabled":false}`. It returns the updated demon detail
with status 200. Missing/null `enabled` returns 400, an unknown/deleted demon
returns 404, and enabling without a configured URL returns 400. Disabling retains
the stored URL; the toggle does not reorder demons or request a leaderboard rebuild.

Demon details and summaries expose both fields, including summaries nested in
player histories and events. The stored URL is returned even while disabled.
Clients should attempt their normal YouTube thumbnail first and use the override
on image-load failure only when `overrideThumbnailEnabled` is true and the URL is
present. Use a placeholder if neither image loads and avoid recursive error
fallbacks. The API does not fetch image URLs or detect browser image-load errors.

## Players, claims, and admin searches

Player summaries include nullable `region` and `badges`. Player details also
include `createdAt` and `firstVictorsCount`. `auth/me` exposes the linked player's
region in `user.region`; it is read-only user response data.
The region catalog contains 28 entries, including distinct `SOFIA` and
`SOFIA_CITY` codes; both currently use the Sofia flag asset.

- `GET /players/claimable?name=&page=1&size=20` is public. It includes active
  unowned players with zero points. Owned players and deleted players are
  excluded. Ownership is retained while an account is soft-deleted, matching
  the existing unique account/player relationship.
- `GET /players/all?name=&unownedOnly=false&page=1&size=20` requires ADMIN and
  searches all active players. Items include `owned` with no account details.
- `GET /player-claims/me` requires USER or ADMIN and returns
  `{ "player": PlayerDetailsResponse | null, "pendingClaim": PlayerClaimRequestResponse | null }`
  for the authenticated account. `player` is the currently linked active player,
  including full profile details (completed demons, hardest demon, badges, region,
  points, position, createdAt, firstVictorsCount), even if assigned directly by an
  admin rather than through a claim. `pendingClaim` is the account's active
  PENDING request, if any. Missing or soft-deleted linked players and absent
  pending requests are returned as null. Accepted/rejected history is excluded;
  admins retain access to it through `GET /player-claims`. This replaces the
  former PageResponse contract; status/page/size no longer filter or paginate it.
  `auth/me` and `PublicUserResponse` are unchanged.
- `DELETE /users/{id}/player` requires ADMIN and is intended for the admin panel.
  The self-service `DELETE /users/me/player` route is removed. The admin route
  returns 204 when already unlinked and 404 for a missing/deleted
  account. The service locks the active account before removing its association.
  The player, records, leaderboard points and awards remain unchanged; the former
  player becomes unowned. Unlinked accounts may request a new claim, including
  when the former player has records. Linked accounts still require no active
  submissions on their player. An existing pending claim continues to block new
  requests. Claim acceptance attaches the new player as usual. This endpoint
  does not clear login cookies or replace a missing player. Existing Google sign-in
  still creates a default player when none is linked; new claims can be submitted
  in the current session without signing in again.
- Admin records and claims accept optional `status`, `search`, `page`, `size`.
  Search matches holder/demon names or requester/target-player names respectively.
- Admin users accept optional `search`, `role`, `enabled`, `page`, `size`.
  Search matches name/email. User status uses the existing `enabled` boolean
  rather than the record/claim status enum. Disabled and deleted accounts stay
  available to admins for account management, as in the previous list.

## Stats, events, and badges

`GET /stats` is public and returns `totalPlayers`, `totalDemons`,
`totalAcceptedRecords`, `totalPoints`. Counts exclude deleted entities and
accepted records with deleted holders/demons. Player count includes unranked
players; total points sums active players' awarded scores and reflects the
existing asynchronous leaderboard refresh. The service reads current aggregates;
it does not add a separate stale cache.

Events have bilingual titles/descriptions, optional active `demonId` and
`badgeId` references, local ISO `startedAt`/`endsAt` timestamps, optional
`bannerImage` (max 2048 characters) and `badgeImage` (max 255), and an `active`
publishing flag. Start is required; omitted/null end means ongoing. A provided
end must be strictly after start. Image strings are trimmed and blank values
become null; relative asset paths and full CDN URLs are supported. Responses
include all three nullable fields. Full PUT omission clears optional fields.
Seeded image paths start with `/files/events/` and resolve against the API origin.
Event publication and the date window
are separate: published upcoming and past events remain discoverable.

- Public `GET /events?search=&page=1&size=20` lists published events by newest
  start time; `GET /events/{id}` returns 404 for drafts or deleted events.
- ADMIN `GET /events/admin?active=&search=&page=1&size=20` also lists drafts.
  Omit `active` for both published and draft events.
- ADMIN `POST /events` returns 201; `PUT /events/{id}` replaces all fields;
  `DELETE /events/{id}` returns 204 and soft-deletes the event.

Badges expose `id`, `code`, `name`, `description`, `iconPath`, `color`, `rule`.
Codes are uppercase identifiers up to 64 characters; colors are optional
`#RRGGBB`. Supply an existing asset path for `iconPath`, or leave it null.

- Public `GET /badges` lists active definitions.
- ADMIN `POST /badges` creates a MANUAL definition (201), `PUT /badges/{id}`
  changes metadata, and `DELETE /badges/{id}` hides the definition and awards
  through soft deletion (204).
- ADMIN `PUT /badges/{id}/players/{playerId}` idempotently awards a manual
  badge; DELETE on the same path revokes it (both 204).
- V14 seeds TOP_PLAYER (current rank 1 with positive points), TOP_DEMON (an
  active accepted 100% run of the current #1 demon), and TEN_MAIN_LIST (ten
  distinct active accepted 100% main-list demons).
- Automatic awards are calculated in batches on public leaderboard, profile,
  and demon-record reads. They respond to moderation/deletion/list changes
  without persisting stale awards. The top-player badge follows the existing
  after-commit leaderboard update. Automatic rules and codes cannot be changed
  through manual awards; editing their display metadata is supported. Deleting
  an automatic definition disables its displayed award.

Event association with a badge does not automatically award participation: admins
use the manual award endpoint until event-specific completion rules are defined.
Optional server-side roulette saves remain deferred; the options pool supports
client-side persistence and import/export.
