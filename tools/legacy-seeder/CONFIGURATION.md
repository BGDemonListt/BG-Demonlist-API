# What remains to configure

This checklist describes the supplied export and configs as of December 17, 2026.
It prepares an import; it does not authorize or execute one. Keep
`database.json`'s `maintenanceModeAcknowledged` set to `false` during preparation.

The Spring Boot compatibility changes, Flyway V16-V19, backend tests, and API docs
are on `main`. The seeder and its configs are on `codex/legacy-seeder`, based on
that backend commit. Keep later backend changes on `main` and merge them into
the seeder branch before a future import. Never reuse applied migration versions.
For durable metadata collection and resuming after limits, follow [FETCHING.md](FETCHING.md).

## First prepare metadata

All 549 IDs are present in the current committed mapping. The earlier
[AREDL report](reports/aredl-match-report.json) documents the 493 unique matches
from that lookup and its 56 unresolved names. Those 56 were appended in their
relative order from the original export, with generated numeric positions after
the AREDL-matched levels. No relative difficulty was guessed. The administrator
accepted this ordering; excluding HorrorCore leaves 55 appended levels included.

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
to fetch. There are no required metadata blockers for the 548 included levels.
Empty descriptions and unknown music IDs/URLs are accepted, and HorrorCore is
excluded. Staff may fill optional gaps later in each level's `metadata` object
in `demon-overrides.json`. Preserve its existing `position` field. Explicit
per-level overrides win over proxy metadata.

| Metadata field | What you need to supply |
| --- | --- |
| `levelPassword` | Optional. Leave absent or null when unknown; no manual research is required. A known value must be nonblank and at most 255 characters. The proxy does not return this field. |
| `creatorId` | Normally fetched from GD `creatorPlayerId`; manually fill a positive integer only if missing. This is the GD player ID, not an account UUID. |
| `description` | Normally fetched. Empty strings remain empty in the database; no replacement text is needed. Whitespace is preserved. The field itself cannot be null. |
| `difficulty` | Normally fetched. If missing, supply `EASY`, `MEDIUM`, `HARD`, `INSANE`, or `EXTREME` after review. |
| `musicName` | Normally fetched from the song title; fill only if missing or incorrect. |
| `musicId` | Optional. Missing values remain null. Official song ID 0 is valid; other supplied IDs must be nonnegative safe integers. No invented ID is needed. |
| `musicCreatorName` | Normally fetched from the song artist; fill only if missing or incorrect. |
| `musicUrl` | Optional. Missing/invalid fetched URLs remain null unless a canonical Newgrounds page can be derived. Staff may supply a verified HTTP(S) URL later. Explicit overrides must be valid URLs or null. |
| `levelTitle`, `creatorName`, `youtubeUrl` | Already taken from the export and/or proxy. Correct only mistakes. A level's `youtubeUrl` may explicitly be null. |
| `requirement` | Already defaults to 100. Change only if an included level has a different approved requirement. |
| `length`, `durationLabel`, `gameVersion` | Optional. Leave null unless known. No need to research an exact duration to pass validation. |

Names and provided passwords/URLs must be nonblank and are limited to 255
characters. `description` may be empty and has no 255-character limit. `durationLabel` is limited
to 64 characters. Do not rename the source keys used by the mapping and overrides.

## Metadata available for staff review

These lists use the original config keys, including `catharisis`; its imported
display title is already corrected to `Catharsis`.

| Field | Optional follow-up; these no longer block importing included levels |
| --- | --- |
| `description` (16) | `poocubed`, `bpata mpaka`, `citra`, `game over`, `a bizarre phantasm`, `eternal`, `ch1ll puddy`, `laranja azul rosa`, `plus ultra`, `cicada3302`, `brimtanic paradise`, `snowdrift`, `troll level`, `catharisis`, `the mines`, `aec kozlodui` |
| `musicUrl` (29) | `minusdry`, `tartarus`, `hard machine`, `calamity`, `necromancer`, `quantum theory`, `delta interface`, `stereo extremeness`, `quantum processing`, `dusker processing`, `silentium gradas`, `conical depression`, `ch1ll puddy`, `to the stars ii`, `necropolix`, `quadratic function`, `red world rebirth`, `elite z rebirth`, `polish alphabet`, `cicada3302`, `pointiercrate`, `violetwall`, `eclipse`, `dragonlocked`, `red world`, `soft machine`, `le4che`, `horrorcore`, `aec kozlodui` |
| `musicId` (1) | Excluded `horrorcore` has no song metadata. `stereo extremeness` and `conical depression` now retain their valid official song ID 0. |
| `musicName`, `musicCreatorName` (1 each) | `horrorcore` |

These gaps overlap across 42 original levels, including excluded HorrorCore.
The 41 included levels have 16 empty descriptions and 28 null music URLs; the
29-URL table includes HorrorCore. The seeder derives 447 canonical Newgrounds
song-page URLs only where the response explicitly identifies a Newgrounds song
and supplies its ID; this does not resolve missing official/library song URLs.
The audit also lists 37 responses with `isDemon: false`. These unrated levels are
accepted and need no classification correction. Appended positions are accepted
as described above; every original/current position is listed in the staff snapshot.

The versioned [staff review snapshot](reports/staff-review.json) lists all metadata
gaps, excluded records for the three unknown first victors, HorrorCore's record,
all 22 evidence exclusions with their original values, the three remaining
first-victor blockers, and every appended position's provenance. It is a
dated snapshot, not an import config. Keep it when resolving records later.

`output/metadata-audit.json` is regenerated by inspection and contains each missing
or accepted empty/null field, the 37 unrated levels,
the three approved title decisions, the two inferred first victors, and every
remaining record issue. `cache/enrichment-progress.json` records all 549 responses
as processed with no pending or failed IDs; neither file indicates import readiness.

## Walk through every JSON file

| File in `config/` | Required action |
| --- | --- |
| `level-ids.json` | All 549 IDs are present. Review only verified ID corrections; any future null value blocks that included level. Keep the original keys. |
| `source.json` | The current `../input/legacy-export.json` works locally. On another checkout, supply the export there or update `exportPath`. `outputDirectory: ../output` can remain. Both paths are relative to the config directory. |
| `metadata-policy.json` | Set `apiBaseUrl` to the running backend's `/gd/api` if not localhost:8080. Cache location, request delay, timeout, and bounded retry settings can remain. |
| `demon-overrides.json` | No required metadata edits remain. HorrorCore is explicitly excluded. Names preserve `ruber cash 23` and use `Catharsis` and `SL8O`. Optional staff corrections can be added later; keep accepted sort positions. |
| `player-aliases.json` | Already merges administrator-confirmed duplicate `Koki` into canonical `koki`, preserving its province and complete records. Other unambiguous case differences match automatically. |
| `player-overrides.json` | Usually leave `players: {}`. Add entries only for corrected names, specific region overrides (null allowed), or explicit player exclusions. `thebrakerr` has no stored name and already falls back to its source key. |
| `regions.json` | Review the provided province mappings, especially `C -> SOFIA_CITY` and `CO -> SOFIA`. No unknown province codes currently block the import. Missing provinces already become null; filling them is optional. |
| `record-overrides.json` | The prior fixes remain, all 21 records on Doradura/Ragnarok/Reanimate are excluded while retaining those levels, and the 22 missing/invalid evidence records are excluded. Acu/The Ultimate Phase/Wasureta still need a staff decision because their marked first-victor records were excluded. Every entry needs `playerKey`, `levelKey`, `action`, and `reason`. |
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

These are current record decisions after applying the authorized corrections.
Resolving further exclusions or evidence can change this list; rerun
`inspect` after editing and use its current report as the authority.

- All 22 player/level pairs with missing/invalid evidence are explicitly excluded;
  their original values and first-victor flags remain in `reports/staff-review.json`.
- The remaining blockers are `acu` (64 retained records), `the ultimate phase`
  (5), and `wasureta` (3). Their excluded marked first victors are `rozengerj`
  for Acu/The Ultimate Phase and `ANeph` for Wasureta. Recover valid evidence for
  those records or have staff decide how to handle the retained records.
- `ekleraaa / white album` and `rekt / white album` are already excluded.
- `evelyn / shatter` is already merged with its trailing-space duplicate, retaining order 1.
- `nebes / bloodbath` already uses the clean URL present in the legacy note.
- `evernouu / chopstep` and `mirkonamore / worse trip` are now inferred first
  victors because each level has only one included, deduplicated record.
- `doradura`, `ragnarok`, and `reanimate` remain as levels; all 21 historical
  records are explicitly excluded. Staff must resolve their first victor before
  restoring records. The review snapshot preserves candidates and original evidence.
- `horrorcore` and its one record are excluded; their metadata and evidence are
  preserved in the same snapshot for any later restoration.
- The duplicate `xo` first-victor claim is already resolved by the player merge.

The 22 excluded evidence pairs preserved for staff review are:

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

To restore a record in `record-overrides.json`, change its existing `exclude`
entry to `resolve` using the exact canonical player key and original level key;
do not add a duplicate entry. This incomplete example stays blocked until you
replace null with the actual recovered public evidence URL:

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
