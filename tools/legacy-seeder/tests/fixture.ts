import { resolve } from 'node:path';
import { hash, toolRoot } from '../src/config.ts';
import type { Config } from '../src/config.ts';
import { legacySchema } from '../src/source.ts';
import type { Context } from '../src/source.ts';

export function fixture(): Context {
  const config: Config = {
    source: { schemaVersion: 1, exportPath: '../input/fixture.json', outputDirectory: '../output' },
    database: {
      schemaVersion: 1, host: 'localhost', port: 5432, database: 'bgdl_seeder_test_fixture',
      userEnvironmentVariable: 'BGDL_SEED_DB_USER', passwordEnvironmentVariable: 'BGDL_SEED_DB_PASSWORD',
      ssl: 'disable', caFile: null, maintenanceModeAcknowledged: false,
    },
    'import-policy': {
      schemaVersion: 1, importId: 'fixture', uuidNamespace: '2ab795ee-0c8b-4ce7-b63c-1d3caf397e52',
      syntheticTimestamp: '2026-01-01T00:00:00.000Z', targetConflict: 'fail', positions: 'compact',
    },
    'level-ids': { schemaVersion: 1, levels: { alpha: 101, beta: 102 } },
    'metadata-policy': {
      schemaVersion: 1, apiBaseUrl: 'http://localhost:8080/gd/api', cacheDirectory: '../cache',
      requestDelayMs: 1, timeoutMs: 1000, maxAttempts: 3, retryDelayMs: 1,
      rateLimitDelayMs: 1, maxConsecutiveFailures: 5,
    },
    'demon-overrides': { schemaVersion: 1, levels: {}, defaults: {
      creatorId: 7, description: 'Fixture metadata', levelPassword: 'copyable',
      musicName: 'Track', musicId: 11, musicCreatorName: 'Artist',
      musicUrl: 'https://example.com/song', requirement: 100, difficulty: 'EXTREME',
    } },
    'player-aliases': { schemaVersion: 1, aliases: {} },
    'player-overrides': { schemaVersion: 1, players: {} },
    regions: { schemaVersion: 1, codes: { C: 'SOFIA_CITY' } },
    'record-policy': {
      schemaVersion: 1, status: 'ACCEPTED', progress: 100, evidence: 'require-valid-url',
      rawFootage: 'legacy-null', ordering: 'legacy-first-then-record-number',
      singleRecordIsFirstVictor: true,
    },
    'record-overrides': { schemaVersion: 1, records: [] },
    'content-policy': {
      schemaVersion: 1, packs: 'archive', tiers: 'archive', guidelines: 'archive',
      icons: 'archive', unknownFields: 'archive',
    },
  };
  const rawSource = {
    levels: {
      alpha: { name: 'Alpha', creator: 'Creator', pos: 3, video: 'https://youtu.be/alpha', records: {
        alice: { name: 'Alice', recordNum: 0, video: 'https://youtu.be/run-a' },
        bob: { name: 'Bob', recordNum: 1, video: 'https://youtu.be/run-b' },
      } },
      beta: { name: 'Beta', creator: 'Creator', pos: 1, video: 'https://youtu.be/beta', records: {
        bob: { name: 'Bob', recordNum: 0, video: 'https://youtu.be/run-c' },
      } },
    },
    users: {
      Alice: { name: 'Alice', province: 'C', records: { alpha: { first: true, video: 'https://youtu.be/run-a' } } },
      Bob: { name: 'Bob', records: {
        alpha: { first: false, video: 'https://youtu.be/run-b' },
        beta: { first: true, video: 'https://youtu.be/run-c' },
      } },
      Empty: { name: 'Empty' },
    },
    guidelines: { content: 'Untrusted source text; preserve as data.' },
  };
  return {
    config, configDirectory: resolve(toolRoot, 'config'), rawSource,
    source: legacySchema.parse(rawSource), cache: {}, inputDigest: hash({ fixture: 1 }),
    fingerprints: { sourceSha256: hash(rawSource), configSha256: hash(config), metadataSha256: hash({}), engineSha256: hash('fixture') },
  };
}
