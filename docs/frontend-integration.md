# Frontend integration checklist

## Required compatibility updates

| Surface | Required change |
| --- | --- |
| Admin records, users, player claims | Read `response.content` instead of treating the response as an array; use `page`, `size`, `totalElements`, `totalPages` for pagination. |
| Player profile demons | `hardestDemon` and `completedDemons` use `name` instead of `levelTitle`, with `levelId`, `position`, `points`, `creator`, `youtubeUrl`, `skillsetTags`. `hardestDemon` can be null. |
| Normal record submission | Send auth cookies with `credentials: 'include'`. Omit `playerId`; the backend uses the currently linked player. Notes are optional; raw footage remains required for every tier. |
| Region selectors and types | Accept `SOFIA_CITY` alongside `SOFIA` (28 region codes). Prefer `GET /players/regions` rather than a hardcoded list. |
| Password changes | After successful 204, clear frontend auth state and return to login: all sessions are revoked and cookies are cleared. |

Paths here are relative to `/api/v1`. UUID `demon.id` is used in submission and
event bodies; numeric `demon.levelId` is used in demon detail URLs.

## Replace mocked or missing flows

| Page / component | Backend call and response |
| --- | --- |
| Home recent demons | `GET /demons?sort=NEWEST&size=5`; render `content`. |
| Home stats | `GET /stats`; use `totalPlayers`, `totalDemons`, `totalAcceptedRecords`, `totalPoints`. Points can briefly lag moderation while the existing background update runs. |
| Demon list tiers | `minPosition=1&maxPosition=50` for main; `minPosition=51&maxPosition=150` for extended; `minPosition=151` for beginner. Bounds are inclusive. |
| Demon filters | Public `GET /skillset-tags`; send repeated `tagIds`, `tagMatch=ANY` (OR, default) or `ALL` (AND). Sort values are uppercase `POSITION` or `NEWEST`. |
| Roulette / demon dropdowns | `GET /demons/options`, with optional position bounds; returns the full lightweight array `{id,levelId,name,position}`. Local roulette saves remain supported without backend storage. |
| Demon detail records | `GET /demons/{levelId}/records?page=1&size=20`; rows are `response.records.content`, with separate `totalVictors` and nullable `firstVictor`. |
| Submission status | `GET /records/me?page=1&size=20`; rows in `content` include all statuses, `createdAt`, and private submission data. IDs remain UUIDs; do not assume sequential numeric record numbers. |
| Player profile | Use enriched demon summaries, `createdAt`, `firstVictorsCount`, and `badges`. Summaries and public record holders include nullable `region` and badges. |
| Profile region | Read `auth/me`'s `user.region`; no separate player-details request is needed just for this field. |
| Player claims | `GET /players/claimable?name=...`; includes unowned zero-point players. `GET /player-claims/me` shows the authenticated requester's history. After acceptance, refresh `auth/me` because the linked player changes. |
| Admin player selection | `GET /players/all?name=...&unownedOnly=false`; active players include zero-point entries and an `owned` flag. |
| Events | Public `GET /events` and `/events/{id}`. Use bilingual title/description fields; `active` means published, while dates describe the event window. |
| Player badges | Use response `badges` (including automatic awards); `GET /badges` provides definitions. A nullable icon needs a fallback rather than a broken image. |

Private record responses can contain `rawFootageUrl: null` for imported legacy
history. Keep raw footage required in both normal and admin creation forms; the
internal import marker is not a request or response field. Legacy `createdAt`
values preserve ordering synthetically rather than representing completion dates.

Demon details and summaries also include nullable `overrideThumbnail` and boolean
`overrideThumbnailEnabled`. Attempt the YouTube thumbnail first. On image-load
failure, use the configured override only when enabled; if it also fails, show a
placeholder and stop retrying. Admin forms can save the optional URL through
demon create/full PUT, then toggle it with `PATCH /api/v1/demons/{levelId}/thumbnail`
and `{"enabled":true}` or `{"enabled":false}`. Disabling preserves the URL.
Only admins can change these settings; enabling without a URL returns 400.

Demon details may return `levelPassword: null`. Admin create/edit forms may omit
it or send null when unavailable; hide the password display/copy action for null.
Provided passwords remain nonblank and limited to 255 characters. Full PUT
omission clears a previously stored level password.

Demon descriptions may be empty strings. Preserve empty values in edit forms and
omit the description section when empty; do not send null for this field.
`musicId` and `musicUrl` may be null when unknown. Use an explicit null check for
song IDs because 0 identifies an official song. Hide song links when the URL is
null. Full PUT omission clears a stored music ID or URL.

The public record response intentionally omits raw footage and notes. Partial
accepted runs appear in the record rows, but only 100% runs count as victors.
First Victor uses the earliest submission timestamp, with a record UUID
tie-breaker. Do not infer First Victor from the first row or from the current
page; read `firstVictor` from the envelope.

New pages use one-based pagination, default size 20, and sizes 1-100. Read
`totalPages` before requesting another page. The existing public player
leaderboard retains its size of 15.

Region flags use the existing server-file convention:
`apiOrigin + '/files' + region.flagPath`. Both Sofia region entries currently
share the Sofia flag asset.

## Admin forms and moderation

- Record/claim lists support `status=PENDING|ACCEPTED|REJECTED` and `search`.
  User lists support `search`, `role=USER|ADMIN`, and `enabled=true|false`.
  Omit filters to include every status. Account passwords are never returned;
  keep password inputs empty unless the admin explicitly replaces a password.
- Forward `length` and numeric `gameVersion` from `/gd/api/{levelId}` into demon
  create/update bodies. A measured `durationLabel` is optional: the proxy only
  supplies a length category, not an exact time. Existing demons have null
  metadata. Preserve those fields when editing; full PUT replacement clears
  omitted metadata. Use the existing GD version formatter for encoded versions
  such as `21` (2.1).
- `POST /auth/change-password` accepts `{currentPassword,newPassword}`. Surface
  the 400 response for an incorrect password or an account with no local
  password. New passwords need at least eight characters and at most 72 UTF-8
  bytes; `TextEncoder` can measure the byte length.
- ADMIN events use `GET /events/admin`, `POST /events`, and `PUT`/`DELETE
  `/events/{id}`. End must follow start; linked demon/badge IDs are optional.
  Date-times follow the API's existing local ISO date-time format. Align the
  date-picker display with the backend deployment timezone.
- ADMIN badges use `POST /badges`, `PUT`/`DELETE /badges/{id}`, and
  `PUT`/`DELETE /badges/{id}/players/{playerId}` for manual awards. Do not offer
  manual award/revoke controls for definitions whose `rule` is not `MANUAL`.
  Automatic rules are computed from current standings/completions, and event
  badge association alone does not grant participation.

Use the updated Postman collection for complete request examples and the
[backend contract](backend-contract.md) for validation, publishing, soft-delete,
and badge-rule details.
