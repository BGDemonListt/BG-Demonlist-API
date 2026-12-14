# What remains to configure

This checklist describes the supplied export and configs as of December 14, 2026.
It prepares an import; it does not authorize or execute one. Keep
`database.json`'s `maintenanceModeAcknowledged` set to `false` during preparation.

The Spring Boot compatibility changes, Flyway V16, backend tests, and API docs
are on `main`. The seeder and its configs are on `codex/legacy-seeder`, based on
that backend commit. Keep later backend changes on `main` and merge them into
the seeder branch before a future import. Never reuse Flyway V16 for a new change.

## First prepare metadata

The 493 matched IDs are already configured. Another 56 are null: 17 ambiguous
names and 39 not found. See [the AREDL report](reports/aredl-match-report.json).
After resolving a missing ID, review that level's ordering as well: unresolved
levels were appended after the AREDL-ranked matches, without an inferred rating.

Point `metadata-policy.json` at a running backend's `/gd/api`, then run:

```bash
cd tools/legacy-seeder
nvm use
npm ci
npm run enrich
npm run inspect
```

Enrichment only looks up configured numeric IDs and writes local metadata cache
files. It does not import data. The backend proxy must already be running. Do not
start an application against an unintended database just to perform lookups;
normal application startup applies Flyway and runs leaderboard repair.

Before enrichment, 493 levels currently fail metadata validation because the
export lacks required fields. You do not need to type all of these fields by hand:
the proxy supplies most of them when available. Put unresolved or corrected
values in each level's `metadata` object in `demon-overrides.json`. Preserve its
existing `position` field. Explicit per-level overrides win over proxy metadata.

| Metadata field | What you need to supply |
| --- | --- |
| `levelPassword` | A truthful nonblank value for every included level. The proxy does not return this field. Use a global default only if it is correct for every level it applies to. Do not invent a numeric password. |
| `creatorId` | Normally fetched from GD `creatorPlayerId`; manually fill a positive integer only if missing. This is the GD player ID, not an account UUID. |
| `description` | Normally fetched. If GD has no description, provide truthful nonblank descriptive/provenance text; empty strings cannot be imported. |
| `difficulty` | Normally fetched. If missing, supply `EASY`, `MEDIUM`, `HARD`, `INSANE`, or `EXTREME` after review. |
| `musicName` | Normally fetched from the song title; fill only if missing or incorrect. |
| `musicId` | Normally fetched; must be a positive safe integer. Official song ID 0 cannot currently satisfy the backend schema: resolve the schema policy separately or exclude the level rather than inventing a different ID. |
| `musicCreatorName` | Normally fetched from the song artist; fill only if missing or incorrect. |
| `musicUrl` | Normally fetched from the song download URL; provide a real HTTP(S) URL if missing or if the proxy returns a placeholder. |
| `levelTitle`, `creatorName`, `youtubeUrl` | Already taken from the export and/or proxy. Correct only mistakes. A level's `youtubeUrl` may explicitly be null. |
| `requirement` | Already defaults to 100. Change only if an included level has a different approved requirement. |
| `length`, `durationLabel`, `gameVersion` | Optional. Leave null unless known. No need to research an exact duration to pass validation. |

Required text must be nonblank; names, passwords, and URLs are limited to 255
characters. `description` has no 255-character limit. `durationLabel` is limited
to 64 characters. Do not rename the source keys used by the mapping and overrides.

## Walk through every JSON file

| File in `config/` | Required action |
| --- | --- |
| `level-ids.json` | Resolve the 56 remaining null IDs, or explicitly exclude a level in `demon-overrides.json` with `excludeReason`. Keep the original keys. |
| `source.json` | The current `../input/legacy-export.json` works locally. On another checkout, supply the export there or update `exportPath`. `outputDirectory: ../output` can remain. Both paths are relative to the config directory. |
| `metadata-policy.json` | Set `apiBaseUrl` to the running backend's `/gd/api` if not localhost:8080. Cache location, request delay, timeout, and bounded retry settings can remain. |
| `demon-overrides.json` | Complete remaining metadata after enrichment; `levelPassword` always needs an explicit policy/value. Review the final position of unresolved levels. Keep existing generated positions when adding metadata. |
| `player-aliases.json` | Decide whether `Koki` and `koki` are separate players or one player, then add explicit aliases with a reason. Other unambiguous case differences match automatically. |
| `player-overrides.json` | Usually leave `players: {}`. Add entries only for corrected names, specific region overrides (null allowed), or explicit player exclusions. `thebrakerr` has no stored name and already falls back to its source key. |
| `regions.json` | Review the provided province mappings, especially `C -> SOFIA_CITY` and `CO -> SOFIA`. No unknown province codes currently block the import. Missing provinces already become null; filling them is optional. |
| `record-overrides.json` | Correct or explicitly exclude invalid evidence; resolve orphan records, inconsistent ordering, and first-victor decisions listed below. Every entry needs `playerKey`, `levelKey`, `action`, and `reason`. |
| `record-policy.json` | Current values intentionally import historical entries as `ACCEPTED`, `progress: 100`, with `rawFootage: legacy-null`. Leave them if that interpretation is correct. Missing historical raw footage does not need to be collected under this policy. |
| `import-policy.json` | Normally leave the import ID, UUID namespace, timestamp base, compact positions, and fail-on-conflict policy unchanged. Timestamps are synthetic ordering values. Keep identity settings stable; changes alter generated UUIDs and invalidate plans. |
| `database.json` | Before an eventual import, fill the actual target `host`, `port`, and `database`; select TLS settings for that target. Credential fields name environment variables, not passwords. Leave maintenance acknowledgement false for now. |
| `content-policy.json` | No edits needed for the current scope. Packs, tiers, guidelines, icons, and unknown fields are archived. Importing these into backend features would require a separate implementation. |

If the database uses the default credential variable names, set
`BGDL_SEED_DB_USER` and `BGDL_SEED_DB_PASSWORD` outside JSON. No database credentials
are needed for inspect, enrich, validate, or plan. For a remote database use
`ssl: verify-full`; set `caFile` only when a custom CA certificate is needed.

## Player identity decision

To keep both users and explicitly assign lower-case references to `koki`, this
would be the alias file after you verify that decision:

```json
{
  "schemaVersion": 1,
  "aliases": {
    "koki": {
      "playerKey": "koki",
      "reason": "Reviewed identity; keep Koki and koki separate"
    }
  }
}
```

If you verify they are the same player, also map `Koki` to `koki` with a reason.
Resolve this identity before reviewing the three incomplete `Koki` records;
merging can recover their evidence from the other branch. Aliases point directly
to the final source player key. Do not create alias chains.

## Record decisions in the current inspection

These are current blockers before enrichment and before choosing the player
alias. Resolving identities, exclusions, or evidence can change this list; rerun
`inspect` after editing and use its current report as the authority.

- 26 player/level pairs need valid evidence URLs or an explicit exclusion reason.
- `ekleraaa / white album` and `rekt / white album` reference a level absent
  from the export. Restore its real source data or explicitly exclude those pairs.
- `evelyn / shatter` has conflicting record numbers; supply the reviewed `order`.
- `chopstep`, `doradura`, `ragnarok`, `reanimate`, and `worse trip` need a reviewed
  first victor. Set `first: true` on the correct player/level override.
- `xo` has multiple first-victor claims. Resolve the identity issue and leave
  exactly one first-victor claim after review; use `first: false` to correct a
  conflicting claim where needed.

The 26 evidence pairs currently reported are:

| Player key | Level key |
| --- | --- |
| `GDvladi` | `acu` |
| `Martin` | `acu` |
| `rozengerj` | `acu` |
| `Martin` | `artificial ascent` |
| `soletki` | `azurite` |
| `stefandp` | `azurite` |
| `Martin` | `blade of justice` |
| `Martin` | `bloodbath` |
| `nebes` | `bloodbath` |
| `evelyn` | `cataclysm` |
| `LSiper` | `cataclysm` |
| `Martin` | `cataclysm` |
| `rozengerj` | `cataclysm` |
| `soletki` | `cataclysm` |
| `gdStraightfly` | `devil vortex` |
| `gst0` | `fish fish godmode` |
| `zInslanex` | `forbidden isle` |
| `Martin` | `glide` |
| `GDvladi` | `misty mountains` |
| `soletki` | `showdown` |
| `clnfr` | `shukufuku` |
| `rozengerj` | `the ultimate phase` |
| `ANeph` | `wasureta` |
| `Koki` | `bloodbath` |
| `Koki` | `sonic wave` |
| `Koki` | `xo` |

For a correction in `record-overrides.json`, use the exact canonical player key
and original level key. This incomplete example stays blocked until you replace
null with the actual recovered public evidence URL:

```json
{
  "schemaVersion": 1,
  "records": [
    {
      "playerKey": "ANeph",
      "levelKey": "wasureta",
      "action": "resolve",
      "youtubeUrl": null,
      "reason": "Evidence recovery pending"
    }
  ]
}
```

Alternatively use `action: exclude` and explain why the record is intentionally
omitted. For orphan pairs use their exact source keys. `order` is a nonnegative
ordering number, not progress; `first` is a boolean. Record URLs must be real
HTTP(S) URLs without credentials, at most 255 characters.

## Safe stopping point

Run only preparation commands while the migration is pending:

```bash
npm run inspect
npm run validate
```

`inspect` reports issues without failing solely because data is incomplete.
`validate` exits unsuccessfully until all blockers are resolved. Neither writes
to PostgreSQL. A later `plan` is also offline, but must be regenerated whenever
the source, configs, metadata cache, seeder code, or locked dependencies change.

Do not run `apply` yet. Before a separately authorized import, merge current
backend changes, ensure its Flyway migrations have been applied, review the
target and plan, and follow the maintenance procedure in [README.md](README.md).
