# Fetch and resume level metadata

This procedure collects metadata only. Do not run `apply` while preparing the
migration. Keep `database.json`'s maintenance acknowledgement false.

1. Apply the Java changes first. They are pushed to `main` and include Flyway V17
   for optional thumbnail URLs and the admin toggle, plus V18 for optional level
   passwords, and V19 for empty descriptions, null music IDs/URLs, and official
   song ID 0. The seeder branch includes those backend changes. Metadata reads use
   the already running server; they do not deploy, restart, or migrate the
   application database.
2. The current committed `level-ids.json` supplies IDs for all 549 levels. Preserve
   original source keys. The earlier AREDL report's 56 unresolved matches are a
   historical snapshot. Their appended order follows the original export's
   relative order, with generated numeric positions; the administrator accepted
   that ordering. Any future null mappings are reported and not queried.
3. Use `metadata-policy.json` to select `http://localhost:8080/gd/api`. The current
   settings space requests by two seconds, limit each request to 15 seconds, and
   make at most three attempts. Credentials and alternate client-IP headers are
   not needed for this public endpoint.
4. Run `npm run enrich` from `tools/legacy-seeder`. Each response must have the
   requested ID and a level name before it is saved as `cache/<levelId>.json`.
   Responses and progress are written using atomic file replacement.
5. After every attempt/result, inspect `cache/enrichment-progress.json`. It lists
   processed, pending, and failed numeric IDs, unresolved source keys, attempts,
   errors, last attempt times, and any retry deadline. An interrupted in-flight
   request becomes pending on the next run. A successfully cached response is
   reused even if interruption occurred before its final progress update.
6. On HTTP 429, honor `Retry-After` seconds or its HTTP date. Without that header,
   wait at least `rateLimitDelayMs` (currently 60 seconds). Transient network and
   HTTP 5xx failures use bounded retries. Individual 400/404 failures are recorded
   and other levels continue. Persistent rate limits, HTTP 403, a long requested
   cooldown, or two consecutive systemic failures pause the batch with progress saved.
7. Resume with the same `npm run enrich` command after the saved cooldown. It
   skips valid cached responses and retries incomplete/failed IDs. Starting
   before `resumeAfter` performs no network requests. Exit code 2 means there are
   failures, pending requests, or a pause; their exact IDs remain in the manifest.
   Use `--refresh` only when intentionally replacing existing metadata caches.
8. Run `npm run inspect` to rebuild the remaining data issues from source,
   corrections, and cached metadata. `processed` in the fetch manifest means the
   response was collected; it does not mean every database-required field exists.
   Metadata validation errors include structured field names for follow-up.
   `output/metadata-audit.json` summarizes collected/missing responses, required
   fields, optional metadata gaps (including excluded levels), source/API name
   differences, and unrated levels. `isDemon: false` is accepted, not a blocker.
9. Fill only the still-missing truthful values in `demon-overrides.json`, then
   inspect again. The current `/gd/api/{levelID}` payload has no password field;
   unknown passwords now remain null and require no manual input.
   Empty descriptions remain unchanged; unknown music IDs/URLs remain null and
   official song ID 0 is valid. Missing song names/artists still block included
   levels. HorrorCore is excluded rather than given invented song metadata.
   Preserve raw responses for audit.
   If a fetched song is explicitly marked as Newgrounds and its download URL is
   absent/invalid, the seeder derives its canonical Newgrounds song-page URL from
   the fetched song ID. Official/library song URLs are not invented. Every such
   derivation is listed in the metadata audit; raw cache responses stay unchanged.
10. Stop at inspection/validation and preparation. A future import requires its
    own reviewed plan and authorization. No database write is part of enrichment.

The source export, metadata caches, progress manifest, and generated inspection
reports remain local in ignored directories. The scripts, policies, correction
configs, and this procedure are versioned on `codex/legacy-seeder`.

## Applied record corrections

- Exclude `ekleraaa / white album` and `rekt / white album`.
- Merge `Koki` into canonical `koki`, retaining its province and complete records.
- Set `nebes / bloodbath` to the URL already present in the legacy note.
- Merge the trailing-space `evelyn ` SHATTER entry with `evelyn`; retain order 1
  for their identical completion video.

The current configs yield 548 levels, 151 players, and 1638 reconciled records.
HorrorCore and its record are excluded. Doradura, Ragnarok, Reanimate, Acu,
The Ultimate Phase, and Wasureta remain as levels, with 93 records excluded pending
staff review. The sole-record policy marks `evernouu / chopstep` and
`mirkonamore / worse trip` as first victors. The 22 invalid/empty public evidence
records are excluded and preserved with their original evidence and first flags
in the staff snapshot. Excluding all remaining records on Acu (64), The Ultimate
Phase (5), and Wasureta (3) resolves the previous first-victor validation blockers.
Offline validation now passes. Target database checks still happen only during
the eventual database commands. Raw footage stays optional specifically for
imported legacy history.

All 549 API responses have been collected and their IDs verified. The API still
leaves optional staff follow-up on 41 included levels: 16 empty descriptions and
28 null song URLs. Excluded HorrorCore has no song metadata and is separately
archived for review, making 42 levels in the full gap list. These are not blockers.
The name decisions are explicit overrides: preserve `ruber cash 23`, and use
`Catharsis` and `SL8O` from the API. Raw responses and original source keys remain
unchanged. See CONFIGURATION.md, `reports/staff-review.json`, and the generated
metadata audit for exact lists.
