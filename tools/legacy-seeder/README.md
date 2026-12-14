# BGDL 1.0 legacy seeder

Standalone TypeScript tooling for importing a Firebase RTDB export into the
current PostgreSQL schema. Requires Node.js 24+; the backend still uses Java 21.
Only `apply` writes to PostgreSQL. There is no import on installation, inspection,
metadata enrichment, validation, or plan generation.

See [the configuration checklist](CONFIGURATION.md) for the exact fields and
current export issues that need review before a future import.

## Current preparation

`config/level-ids.json` contains all **549 original level keys**. The AREDL lookup
on December 14, 2026 filled **493 unique matches**; **56 IDs remain null**:
17 ambiguous names and 39 names not found. See the complete
[match report](reports/aredl-match-report.json) for names, candidate IDs, ranks,
and source provenance. Resolve the remaining IDs manually; the seeder itself
never searches by name, guesses IDs, or assigns placeholder IDs. The two orphan
`white album` record references are not invented as a 550th level.

The mapping and `demon-overrides.json` position overrides are sorted by AREDL
position, hardest first. Unresolved levels follow in their original BGDL order;
their appended positions are placeholders, not difficulty estimates. Review their
positions when filling their IDs. Keep each existing position when adding metadata
overrides. The original export is unchanged.

Matching ignores case and excess whitespace. Unqualified names consider all
AREDL entries sharing the base name, including creator and Solo/2P variants;
multiple entries stay unresolved even when they share an ID. A source name already
containing a parenthesized creator must match that full name uniquely. Source
creator fields are not used to resolve ambiguities. No fuzzy or typo matching is
performed.

The provided export was copied into ignored `input/legacy-export.json` locally.
On a new checkout, put your export there or use `--source /absolute/path/export.json`.
Use the same source override for every command in that workflow.

```bash
cd tools/legacy-seeder
nvm use                    # if using nvm
npm ci
npm run inspect
```

Inspection writes `output/inspection-report.json` and a fresh
`output/level-ids.template.json`. It **never overwrites your filled config**.
It succeeds even with unresolved data; `validate` and `plan` exit unsuccessfully
until all blockers are resolved. Output, metadata caches, exports, credentials,
and dependencies are ignored by Git. Reports and source archives contain legacy
data and should stay local.

## Separate JSON configs

All config files require `schemaVersion: 1`. Runtime validation rejects unknown
properties, invalid enums, unsafe integer IDs, and embedded URL credentials.
Matching editor schemas live under `schemas/`; regenerate with `npm run schemas`
after changing the TypeScript config schemas. Runtime validation also checks
cross-file references and URL restrictions that JSON Schema cannot fully express.

Paths inside JSON are relative to the **configuration directory**, not the shell
working directory. Use `--config /absolute/path/config` to select a complete
alternative configuration directory. CLI `--plan` paths are relative to the shell.

| File | What to edit |
| --- | --- |
| `source.json` | Export file and local output directory. |
| `database.json` | Host, port, expected database, credential environment-variable names, TLS, optional CA file, and maintenance acknowledgement. No passwords in JSON. |
| `import-policy.json` | Stable import ID and UUID namespace; synthetic timestamp base. Positions compact to a contiguous list; target conflicts fail. |
| `level-ids.json` | Original source key to positive GD level ID. Null is an unresolved blocker for included levels. |
| `metadata-policy.json` | Existing GD proxy URL, cache location, timeout, delay, retry count, and retry delay. |
| `demon-overrides.json` | Explicit metadata defaults and per-level corrections, ordering positions, or exclusions with reasons. |
| `player-aliases.json` | Source/reference spelling to exact canonical player key, with a reason. No automatic ambiguous merges. |
| `player-overrides.json` | Corrected names, explicit regions (including null), or player exclusions with reasons. |
| `regions.json` | Legacy province code to current enum; null explicitly means unknown region. Review these mappings before importing. |
| `record-policy.json` | Accepted 100% historical completions, strict evidence, nullable legacy raw footage or required raw footage, and ordering policy. |
| `record-overrides.json` | Canonical player/level pairs with corrected evidence, first flag, order, or exclusion reason. |
| `content-policy.json` | Explicitly archives unsupported packs, tiers, guidelines, icons, and unknown fields. |

The scoring formula, database tables, soft-delete protection, and target-conflict
behavior follow the backend and cannot be changed into arbitrary SQL through JSON.

### IDs and metadata

After filling some IDs, `npm run enrich` fetches only those IDs through
`/gd/api/{levelId}`. It skips null mappings and excluded levels. Successful responses
are immediately cached as `cache/<id>.json`; reruns reuse caches. Use
`npm run enrich -- --refresh` to refetch. Only transient network failures, HTTP 429,
and HTTP 5xx are retried, within the configured maximum attempts. Wrong returned
IDs and other HTTP failures stop the command. No database connection is made by
the seeder during enrichment; the configured backend proxy must already be running.

Metadata precedence, from lowest to highest:

1. Original title, creator name, and level video; null optional metadata.
2. Explicit global defaults from `demon-overrides.json`.
3. Cached GD response for the supplied numeric level ID.
4. Explicit per-level metadata overrides.

Only `requirement: 100` is initially configured as a metadata default. Missing
password, creator ID, description, difficulty, and song information block planning.
The existing proxy does not provide a level password or exact duration. Empty GD
descriptions, official song ID 0, or non-URL song placeholders also need truthful
explicit corrections or a separate schema decision; no values are fabricated.

Example override structure (replace with actual reviewed values):

```json
{
  "schemaVersion": 1,
  "defaults": { "requirement": 100 },
  "levels": {
    "acu": {
      "metadata": { "description": "Reviewed level description" }
    }
  }
}
```

To exclude a level, set `excludeReason` beside `metadata: {}`. Its records are also
omitted. `position` beside `metadata` changes its sort position before compacting;
duplicate sort positions fail. Original positions remain in the report.

### Players and records

Legacy `users` become unclaimed `players`, including players with no records.
No authentication accounts, emails, passwords, sessions, or ownership links are
created. Missing names fall back to their original source key. Unicode display
names are retained. The source remains archived unchanged.

Unambiguous case differences match automatically. `Koki` and `koki` are ambiguous
in this export. To keep them separate while assigning the lower-case level-side
reference to `koki`, an explicit decision would look like:

```json
{
  "schemaVersion": 1,
  "aliases": {
    "koki": { "playerKey": "koki", "reason": "Reviewed identity; keep Koki separate" }
  }
}
```

This example is intentionally not prefilled. A reviewed merge would additionally
map `Koki` to `koki`. Aliases must point directly to final source player keys;
alias chains are rejected. Player overrides apply to the canonical destination.

Both record branches are reconciled into one completion per canonical player and
level. Missing mirrored fields can be recovered from the other branch. Different
nonempty video values, incompatible record numbers, and conflicting first flags
require overrides. Leading/trailing whitespace is trimmed and scheme-less
YouTube links get `https://`; notes do not become evidence URLs. Valid evidence
must be HTTP(S), without embedded credentials, and at most 255 characters.

Overrides normally use exact canonical player keys and original level keys:

```json
{
  "schemaVersion": 1,
  "records": [
    {
      "playerKey": "ANeph",
      "levelKey": "wasureta",
      "action": "resolve",
      "youtubeUrl": null,
      "reason": "Unresolved: recover and enter the actual evidence URL"
    }
  ]
}
```

Null evidence deliberately remains a blocker. To exclude an orphan record, use
its exact source pair, `action: "exclude"`, and a reason. Unknown or unused
overrides fail validation. `rawFootageUrl`, `first`, and `order` can be supplied on
resolve entries. `order` replaces `recordNum`; it is not percentage progress.

First flags select the first victor; conflicting flags or an inconsistent unique
`recordNum: 0` need corrections. Without first flags, one unique zero can identify
the first victor. Remaining records sort by record number and canonical pair for
ties, with warnings for tied numbers. Timestamps are the configured synthetic
base plus millisecond offsets **within each level**. They preserve resolved
ordering, not historical completion dates; imported record notes say so explicitly.
The initial base comes from this export's `meta.lastUpdated`, interpreted as UTC.
The backend's public first-victor behavior therefore remains consistent.

## Review and eventual application

```bash
npm run validate
npm run plan
```

Resolve the inspection/validation report first. A valid plan writes exact rows,
the ordering report, exclusions, and source/config/cache/engine hashes to
`output/import-plan.json`, plus a complete `output/source-archive.json`. Packs,
tiers, guidelines, and icon references stay in that archive: the current backend
has no equivalent tables or player-icon field. Referenced icon binaries are not
present in the export and are not downloaded. Guideline content and unknown fields
are treated as data, never executed or interpreted as instructions.

For a future import, after reviewing the plan and backing up the target:

1. Apply Flyway V16 through normal application deployment/startup. No migration
   is executed by the seeder itself.
2. Stop all API instances. In `database.json`, set the intended target and
   `maintenanceModeAcknowledged: true`.
3. Set `BGDL_SEED_DB_USER` and `BGDL_SEED_DB_PASSWORD`, or the variable names you
   configured. For remote databases, select `ssl: "verify-full"` and optionally
   provide `caFile`; certificate validation is never disabled in this mode.
4. Regenerate and review the plan after any config change, including maintenance
   acknowledgement. Changed source/config/cache/code/dependencies invalidate it.
5. Only when ready, explicitly run:

   ```bash
   npm run apply -- --plan output/import-plan.json
   ```

6. Restart the API, wait for its existing startup leaderboard repair, then run:

   ```bash
   npm run verify -- --plan output/import-plan.json
   ```

Application uses parameterized SQL in one transaction, the backend's advisory
lock, and table locks preventing concurrent mutations. It checks the actual
database name, public schema, and V16 before writing. The first import requires
empty demons, players, records, and completion joins, including soft-deleted rows.
Flyway-provided accounts and badge definitions may remain; no accounts are added.

UUIDs are stable for the import namespace, import ID, and original canonical keys.
An identical rerun validates existing business fields and returns unchanged.
Different imports, extra rows, changed imported fields, and soft-deleted matches
fail; nothing is overwritten, deleted, resurrected, or merged into a live catalog.
`legacy_seed_runs` records the successful plan digest in the same transaction.
Any failed insertion or verification rolls everything back.

Demon points use the current 323-point formula. Player points, ranks, hardest
demons, and completion joins are initially empty and rebuilt by the Java backend,
which owns those rules. `verify` uses a read-only repeatable-read transaction and
checks rows, completion membership, sums, hardest demons, and rank order after
repair. Run it immediately after migration, before normal data edits; it is a
strict migration check, not an ongoing live-catalog monitor.

V16 allows `raw_footage_url = NULL` only on `legacy_imported` records. The existing
nonblank constraint still rejects empty raw footage. The marker has no HTTP
request/response field. New user and admin HTTP submissions still require raw
footage. Private record responses may now contain null raw footage for imported
history; public records still omit it entirely. Automatic badges remain computed
by the backend rather than inserted as manual awards.

## Tests

```bash
npm run typecheck
npm test
```

These tests use synthetic fixtures, including an offline CLI test, and never
import the real export. Optional PostgreSQL coverage applies SQL migrations and
fixture rows only to a completely empty disposable database whose name begins
with `bgdl_seeder_test_`:

```bash
BGDL_SEED_TEST_DATABASE_URL=postgresql://postgres@localhost:55439/bgdl_seeder_test_local npm run test:postgres
```

The PostgreSQL tests refuse any preexisting public tables and do not reset an
existing database. They cover nullable legacy evidence, unchanged reruns, target
conflicts, leaderboard verification, and rollback after partial inserts. Java
tests separately exercise Flyway, JPA validation, private/public mapping,
moderation, and unchanged HTTP raw-footage validation.
