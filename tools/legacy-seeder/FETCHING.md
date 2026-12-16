# Fetch and resume level metadata

This procedure collects metadata only. Do not run `apply` while preparing the
migration. Keep `database.json`'s maintenance acknowledgement false.

1. Apply the Java changes first. They are pushed to `main` and include Flyway V17
   for optional thumbnail URLs and the admin toggle, plus V18 for optional level
   passwords. The seeder branch includes those backend changes. Metadata reads use
   the already running server; they do not deploy, restart, or migrate the
   application database.
2. The current committed `level-ids.json` supplies IDs for all 549 levels. Preserve
   original source keys. The earlier AREDL report's 56 unresolved matches are a
   historical snapshot; those levels still need a review of their appended
   difficulty positions. Any future null mappings are reported and not queried.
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
   fields, source/API name differences, and levels not reported as classic demons.
9. Fill only the still-missing truthful values in `demon-overrides.json`, then
   inspect again. The current `/gd/api/{levelID}` payload has no password field;
   unknown passwords now remain null and require no manual input.
   Empty descriptions, missing song details, official song ID 0, or non-URL song
   placeholders may also require manual review. Preserve raw responses for audit.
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

After those corrections, the export yields 151 players and 1754 reconciled
records. The sole-record policy marks `evernouu / chopstep` and
`mirkonamore / worse trip` as first victors. The remaining record issues are 22
invalid/empty public evidence URLs and three unresolved first victors: doradura,
ragnarok, and reanimate. Raw footage stays optional specifically for imported
legacy history.

All 549 API responses have been collected and their IDs verified. The API still
leaves required metadata gaps on 42 levels: 16 descriptions, 29 song URLs, three
song IDs, and HorrorCore's song title and artist. Unknown passwords are not gaps.
The name decisions are explicit overrides: preserve `ruber cash 23`, and use
`Catharsis` and `SL8O` from the API. Raw responses and original source keys remain
unchanged. See CONFIGURATION.md and the generated metadata audit for exact lists.
