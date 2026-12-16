import { createHash, randomUUID } from 'node:crypto';
import { mkdir, readFile, readdir, rename, rm, writeFile } from 'node:fs/promises';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { z } from 'zod';

export const toolRoot = fileURLToPath(new URL('../', import.meta.url));
const version = z.literal(1);
export const nonblank = z.string().trim().min(1);
export const positiveId = z.number().int().positive().max(Number.MAX_SAFE_INTEGER);
export const region = z.enum([
  'BLAGOEVGRAD', 'BURGAS', 'DOBRICH', 'GABROVO', 'HASKOVO', 'KARDZHALI',
  'KYUSTENDIL', 'LOVECH', 'MONTANA', 'PAZARDZHIK', 'PERNIK', 'PLEVEN',
  'PLOVDIV', 'RAZGRAD', 'RUSE', 'SHUMEN', 'SILISTRA', 'SLIVEN', 'SMOLYAN',
  'SOFIA', 'SOFIA_CITY', 'STARA_ZAGORA', 'TARGOVISHTE', 'VARNA',
  'VELIKO_TARNOVO', 'VIDIN', 'VRATSA', 'YAMBOL',
]);
export const httpUrl = z.url().refine(value => {
  if (!URL.canParse(value)) return false;
  const url = new URL(value);
  return ['http:', 'https:'].includes(url.protocol) && !url.username && !url.password;
}, 'Expected an HTTP(S) URL without embedded credentials');
const dbText = nonblank.max(255);
const url = httpUrl.max(255);
const musicId = z.number().int().nonnegative().max(Number.MAX_SAFE_INTEGER);
const metadataFields = {
  levelTitle: dbText.optional(),
  creatorName: dbText.optional(),
  creatorId: positiveId.optional(),
  description: z.string().optional(),
  levelPassword: dbText.nullable().optional(),
  youtubeUrl: url.nullable().optional(),
  overrideThumbnail: httpUrl.max(2048).nullable().optional(),
  overrideThumbnailEnabled: z.boolean().optional(),
  musicName: dbText.optional(),
  musicId: musicId.nullable().optional(),
  musicCreatorName: dbText.optional(),
  musicUrl: url.nullable().optional(),
  requirement: z.number().int().min(0).max(100).optional(),
  difficulty: z.enum(['EASY', 'MEDIUM', 'HARD', 'INSANE', 'EXTREME']).optional(),
  length: z.enum(['TINY', 'SHORT', 'MEDIUM', 'LONG', 'XL', 'PLATFORMER']).nullable().optional(),
  durationLabel: nonblank.max(64).nullable().optional(),
  gameVersion: positiveId.nullable().optional(),
};
export const metadataPatch = z.strictObject(metadataFields);
export const demonData = z.strictObject({
  ...metadataFields,
  levelTitle: dbText,
  creatorName: dbText,
  creatorId: positiveId,
  description: z.string(),
  levelPassword: dbText.nullable(),
  youtubeUrl: url.nullable(),
  overrideThumbnail: httpUrl.max(2048).nullable(),
  overrideThumbnailEnabled: z.boolean(),
  musicName: dbText,
  musicId: musicId.nullable(),
  musicCreatorName: dbText,
  musicUrl: url.nullable(),
  requirement: z.number().int().min(0).max(100),
  difficulty: z.enum(['EASY', 'MEDIUM', 'HARD', 'INSANE', 'EXTREME']),
  length: metadataFields.length.unwrap(),
  durationLabel: metadataFields.durationLabel.unwrap(),
  gameVersion: metadataFields.gameVersion.unwrap(),
}).refine(value => !value.overrideThumbnailEnabled || value.overrideThumbnail !== null, {
  path: ['overrideThumbnail'], message: 'An enabled thumbnail override requires a URL',
});
const timestamp = z.iso.datetime({ precision: 3 });
const sourceKey = z.string().min(1);
const keyMap = <T extends z.ZodType>(value: T) => z.record(sourceKey, value);

export const configSchemas = {
  source: z.strictObject({ schemaVersion: version, exportPath: nonblank, outputDirectory: nonblank }),
  database: z.strictObject({
    schemaVersion: version, host: nonblank, port: positiveId.max(65535), database: nonblank,
    userEnvironmentVariable: nonblank, passwordEnvironmentVariable: nonblank,
    ssl: z.enum(['disable', 'verify-full']), caFile: nonblank.nullable(),
    maintenanceModeAcknowledged: z.boolean(),
  }),
  'import-policy': z.strictObject({
    schemaVersion: version, importId: nonblank.max(64),
    uuidNamespace: z.uuid(), syntheticTimestamp: timestamp,
    targetConflict: z.literal('fail'), positions: z.literal('compact'),
  }),
  'level-ids': z.strictObject({ schemaVersion: version, levels: keyMap(positiveId.nullable()) }),
  'metadata-policy': z.strictObject({
    schemaVersion: version, apiBaseUrl: httpUrl, cacheDirectory: nonblank,
    requestDelayMs: z.number().int().min(0), timeoutMs: positiveId,
    maxAttempts: positiveId.max(10), retryDelayMs: positiveId,
    rateLimitDelayMs: positiveId,
    maxConsecutiveFailures: positiveId,
  }),
  'demon-overrides': z.strictObject({
    schemaVersion: version, defaults: metadataPatch,
    levels: keyMap(z.strictObject({
      excludeReason: nonblank.optional(), position: positiveId.optional(), metadata: metadataPatch,
    })),
  }),
  'player-aliases': z.strictObject({
    schemaVersion: version,
    aliases: keyMap(z.strictObject({ playerKey: sourceKey, reason: nonblank })),
  }),
  'player-overrides': z.strictObject({
    schemaVersion: version,
    players: keyMap(z.strictObject({
      name: nonblank.min(2).max(255).optional(), region: region.nullable().optional(),
      excludeReason: nonblank.optional(),
    })),
  }),
  regions: z.strictObject({ schemaVersion: version, codes: keyMap(region.nullable()) }),
  'record-policy': z.strictObject({
    schemaVersion: version, status: z.literal('ACCEPTED'), progress: z.literal(100),
    evidence: z.literal('require-valid-url'), rawFootage: z.enum(['legacy-null', 'require']),
    ordering: z.literal('legacy-first-then-record-number'),
    singleRecordIsFirstVictor: z.boolean(),
  }),
  'record-overrides': z.strictObject({
    schemaVersion: version,
    records: z.array(z.strictObject({
      playerKey: sourceKey, levelKey: sourceKey,
      action: z.enum(['resolve', 'exclude']), reason: nonblank,
      youtubeUrl: url.nullable().optional(), rawFootageUrl: url.nullable().optional(),
      first: z.boolean().optional(), order: z.number().int().min(0).optional(),
    })),
  }),
  'content-policy': z.strictObject({
    schemaVersion: version, packs: z.literal('archive'), tiers: z.literal('archive'),
    guidelines: z.literal('archive'), icons: z.literal('archive'), unknownFields: z.literal('archive'),
  }),
};
export type Config = { [K in keyof typeof configSchemas]: z.infer<(typeof configSchemas)[K]> };
export type ConfigName = keyof Config;
export const configNames = Object.keys(configSchemas) as ConfigName[];

export function canonical(value: unknown): string {
  if (Array.isArray(value)) return `[${value.map(canonical).join(',')}]`;
  if (value !== null && typeof value === 'object') {
    return `{${Object.entries(value).sort(([a], [b]) => a < b ? -1 : a > b ? 1 : 0)
      .map(([key, item]) => `${JSON.stringify(key)}:${canonical(item)}`).join(',')}}`;
  }
  const encoded = JSON.stringify(value);
  if (encoded === undefined) throw new Error('Cannot hash undefined');
  return encoded;
}

export const hash = (value: unknown) => createHash('sha256').update(canonical(value)).digest('hex');
export async function readJson(path: string): Promise<unknown> {
  return JSON.parse(await readFile(path, 'utf8'));
}
export async function writeJson(path: string, value: unknown): Promise<void> {
  await mkdir(dirname(path), { recursive: true });
  const temporary = `${path}.${randomUUID()}.tmp`;
  try {
    await writeFile(temporary, `${JSON.stringify(value, null, 2)}\n`, { mode: 0o600, flag: 'wx' });
    await rename(temporary, path);
  } finally {
    await rm(temporary, { force: true });
  }
}
export async function loadConfig(directory: string): Promise<Config> {
  const values = await Promise.all(configNames.map(async name => {
    const path = resolve(directory, `${name}.json`);
    const parsed = configSchemas[name].safeParse(await readJson(path));
    if (!parsed.success) throw new Error(`${path}: ${z.prettifyError(parsed.error)}`);
    return [name, parsed.data];
  }));
  // Each key is parsed with its corresponding schema above.
  return Object.fromEntries(values) as Config;
}

export async function engineHash(): Promise<string> {
  const names = (await readdir(resolve(toolRoot, 'src'))).filter(name => name.endsWith('.ts')).sort();
  const files = await Promise.all(names.map(async name => [name, await readFile(resolve(toolRoot, 'src', name), 'utf8')]));
  files.push(['package-lock.json', await readFile(resolve(toolRoot, 'package-lock.json'), 'utf8')]);
  return hash(files);
}

export async function writeSchemas(): Promise<void> {
  await Promise.all(configNames.map(name => writeJson(resolve(toolRoot, 'schemas', `${name}.schema.json`), {
    ...z.toJSONSchema(configSchemas[name]), title: `${name}.json`,
  })));
}
