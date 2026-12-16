# What remains to configure

This checklist describes the supplied export and configs as of December 16, 2026.
It prepares an import; it does not authorize or execute one. Keep
`database.json`'s `maintenanceModeAcknowledged` set to `false` during preparation.

The Spring Boot compatibility changes, Flyway V16/V17/V18, backend tests, and API docs
are on `main`. The seeder and its configs are on `codex/legacy-seeder`, based on
that backend commit. Keep later backend changes on `main` and merge them into
the seeder branch before a future import. Never reuse applied migration versions.
For durable metadata collection and resuming after limits, follow [FETCHING.md](FETCHING.md).

## First prepare metadata

All 549 IDs are present in the current committed mapping. The earlier
[AREDL report](reports/aredl-match-report.json) documents the 493 unique matches
from that lookup and its 56 unresolved names. Those 56 appended levels still
need placement review: their positions were not inferred difficulty ratings.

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

All 549 API responses are now cached with verified matching IDs; no levels remain
to fetch. The responses leave required metadata gaps on 42 levels. The proxy
supplied the other fields, and unknown passwords are optional. Put unresolved or
corrected values in each level's `metadata` object in `demon-overrides.json`. Preserve its
existing `position` field. Explicit per-level overrides win over proxy metadata.

| Metadata field | What you need to supply |
| --- | --- |
| `levelPassword` | Optional. Leave absent or null when unknown; no manual research is required. A known value must be nonblank and at most 255 characters. The proxy does not return this field. |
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

## Remaining metadata and review decisions

These lists use the original config keys, including `catharisis`; its imported
display title is already corrected to `Catharsis`.

| Field | Levels needing a value or schema decision |
| --- | --- |
| `description` (16) | `poocubed`, `bpata mpaka`, `citra`, `game over`, `a bizarre phantasm`, `eternal`, `ch1ll puddy`, `laranja azul rosa`, `plus ultra`, `cicada3302`, `brimtanic paradise`, `snowdrift`, `troll level`, `catharisis`, `the mines`, `aec kozlodui` |
| `musicUrl` (29) | `minusdry`, `tartarus`, `hard machine`, `calamity`, `necromancer`, `quantum theory`, `delta interface`, `stereo extremeness`, `quantum processing`, `dusker processing`, `silentium gradas`, `conical depression`, `ch1ll puddy`, `to the stars ii`, `necropolix`, `quadratic function`, `red world rebirth`, `elite z rebirth`, `polish alphabet`, `cicada3302`, `pointiercrate`, `violetwall`, `eclipse`, `dragonlocked`, `red world`, `soft machine`, `le4che`, `horrorcore`, `aec kozlodui` |
| `musicId` (3) | `stereo extremeness` and `conical depression` use official song ID 0, which the current backend rejects; `horrorcore` has no song metadata. Do not substitute invented IDs. |
| `musicName`, `musicCreatorName` (1 each) | `horrorcore` |

These gaps overlap across 42 levels. The seeder derives 447 canonical Newgrounds
song-page URLs only where the response explicitly identifies a Newgrounds song
and supplies its ID; this does not resolve missing official/library song URLs.
The audit also lists 37 responses with `isDemon: false`, which need a classification
or mapping review. No such levels are silently removed or reclassified. Review
the 56 appended difficulty positions from the earlier AREDL lookup separately.

`output/metadata-audit.json` contains each missing field, the 37 flagged levels,
the three approved title decisions, the two inferred first victors, and every
remaining record issue. `cache/enrichment-progress.json` records all 549 responses
as processed with no pending or failed IDs; neither file indicates import readiness.

## Walk through every JSON file

| File in `config/` | Required action |
| --- | --- |
| `level-ids.json` | All 549 IDs are present. Review only verified ID corrections; any future null value blocks that included level. Keep the original keys. |
| `source.json` | The current `../input/legacy-export.json` works locally. On another checkout, supply the export there or update `exportPath`. `outputDirectory: ../output` can remain. Both paths are relative to the config directory. |
| `metadata-policy.json` | Set `apiBaseUrl` to the running backend's `/gd/api` if not localhost:8080. Cache location, request delay, timeout, and bounded retry settings can remain. |
| `demon-overrides.json` | Complete the remaining metadata listed above; passwords may remain absent/null. Name overrides already preserve `ruber cash 23` and use `Catharsis` and `SL8O`. Review the final position of the 56 appended levels. Keep existing generated positions when adding metadata. |
| `player-aliases.json` | Already merges administrator-confirmed duplicate `Koki` into canonical `koki`, preserving its province and complete records. Other unambiguous case differences match automatically. |
| `player-overrides.json` | Usually leave `players: {}`. Add entries only for corrected names, specific region overrides (null allowed), or explicit player exclusions. `thebrakerr` has no stored name and already falls back to its source key. |
| `regions.json` | Review the provided province mappings, especially `C -> SOFIA_CITY` and `CO -> SOFIA`. No unknown province codes currently block the import. Missing provinces already become null; filling them is optional. |
| `record-overrides.json` | White Album exclusions, the nebes/Bloodbath URL, and the duplicate evelyn/SHATTER order are already corrected. Resolve the 22 remaining evidence issues and three first victors below. Every entry needs `playerKey`, `levelKey`, `action`, and `reason`. |
| `record-policy.json` | Historical entries are `ACCEPTED`, `progress: 100`, with `rawFootage: legacy-null`. `singleRecordIsFirstVictor: true` marks a level's only included, deduplicated record as first when no first flag is set, even if historically false. Each inference is reported. Missing historical raw footage does not need to be collected under this policy. |
| `import-policy.json` | Normally leave the import ID, UUID namespace, timestamp base, compact positions, and fail-on-conflict policy unchanged. Timestamps are synthetic ordering values. Keep identity settings stable; changes alter generated UUIDs and invalidate plans. |
| `database.json` | Before an eventual import, fill the actual target `host`, `port`, and `database`; select TLS settings for that target. Credential fields name environment variables, not passwords. Leave maintenance acknowledgement false for now. |
| `content-policy.json` | No edits needed for the current scope. Packs, tiers, guidelines, icons, and unknown fields are archived. Importing these into backend features would require a separate implementation. |

If the database uses the default credential variable names, set
`BGDL_SEED_DB_USER` and `BGDL_SEED_DB_PASSWORD` outside JSON. No database credentials
are needed for inspect, enrich, validate, or plan. For a remote database use
`ssl: verify-full`; set `caFile` only when a custom CA certificate is needed.

## Applied player identity merge

The administrator confirmed that both names represent the same player. This
merge is already in the alias file:

```json
{
  "schemaVersion": 1,
  "aliases": {
    "Koki": {
      "playerKey": "koki",
      "reason": "Administrator confirmed duplicate identity"
    },
    "koki": {
      "playerKey": "koki",
      "reason": "Canonical identity retains province and complete records"
    }
  }
}
```

The merge recovers the three incomplete `Koki` records from the lowercase user's
complete evidence and resolves the duplicate xo first-victor claim. Aliases point
directly to the final source player key. Do not create alias chains.

## Record decisions in the current inspection

These are current record blockers after applying the authorized corrections.
Resolving further exclusions or evidence can change this list; rerun
`inspect` after editing and use its current report as the authority.

- 22 player/level pairs need valid evidence URLs or an explicit exclusion reason.
- `ekleraaa / white album` and `rekt / white album` are already excluded.
- `evelyn / shatter` is already merged with its trailing-space duplicate, retaining order 1.
- `nebes / bloodbath` already uses the clean URL present in the legacy note.
- `evernouu / chopstep` and `mirkonamore / worse trip` are now inferred first
  victors because each level has only one included, deduplicated record.
- `doradura`, `ragnarok`, and `reanimate` have multiple records and need a reviewed
  first victor. Set `first: true` on the correct player/level override.
- The duplicate `xo` first-victor claim is already resolved by the player merge.

The 22 evidence pairs still requiring review are:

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
