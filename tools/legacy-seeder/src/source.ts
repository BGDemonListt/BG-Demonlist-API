import { createHash } from 'node:crypto';
import { readFile } from 'node:fs/promises';
import { resolve } from 'node:path';
import { z } from 'zod';
import { engineHash, hash, loadConfig, positiveId, readJson } from './config.ts';
import type { Config } from './config.ts';

const levelRecord = z.looseObject({ name: z.string(), recordNum: z.number().int().min(0), video: z.string() });
const playerRecord = z.looseObject({ first: z.boolean().optional(), name: z.string().optional(), video: z.string().optional() });
export const legacySchema = z.looseObject({
  levels: z.record(z.string(), z.looseObject({
    creator: z.string(), name: z.string(), pos: positiveId, video: z.string(),
    records: z.record(z.string(), levelRecord).default({}),
  })),
  users: z.record(z.string(), z.looseObject({
    name: z.string().optional(), province: z.string().optional(),
    records: z.record(z.string(), playerRecord).default({}),
  })),
});
export type Legacy = z.infer<typeof legacySchema>;
export type Fingerprints = {
  sourceSha256: string;
  configSha256: string;
  metadataSha256: string;
  engineSha256: string;
};
export type Context = {
  config: Config;
  configDirectory: string;
  source: Legacy;
  rawSource: unknown;
  cache: Record<string, unknown>;
  fingerprints: Fingerprints;
  inputDigest: string;
};

export async function loadContext(configDirectory: string, sourcePath?: string): Promise<Context> {
  const config = await loadConfig(configDirectory);
  const exportPath = resolve(configDirectory, sourcePath ?? config.source.exportPath);
  const bytes = await readFile(exportPath);
  const rawSource: unknown = JSON.parse(bytes.toString('utf8'));
  const source = legacySchema.parse(rawSource);
  const cache: Record<string, unknown> = {};
  const cacheDirectory = resolve(configDirectory, config['metadata-policy'].cacheDirectory);
  for (const id of new Set(Object.values(config['level-ids'].levels))) {
    if (id === null) continue;
    const path = resolve(cacheDirectory, `${id}.json`);
    try {
      cache[String(id)] = await readJson(path);
    } catch (error) {
      if (!(error instanceof Error && 'code' in error && error.code === 'ENOENT')) throw error;
    }
  }
  const fingerprints: Fingerprints = {
    sourceSha256: createHash('sha256').update(bytes).digest('hex'),
    configSha256: hash(config), metadataSha256: hash(cache), engineSha256: await engineHash(),
  };
  return { config, configDirectory, source, rawSource, cache, fingerprints, inputDigest: hash(fingerprints) };
}

export const normalize = (value: string) => value.normalize('NFC').trim().toLowerCase();
export const pairKey = (player: string, level: string) => JSON.stringify([player, level]);

export function stableUuid(namespace: string, parts: string[]): string {
  const bytes = createHash('sha1')
    .update(Buffer.from(namespace.replaceAll('-', ''), 'hex')).update(JSON.stringify(parts)).digest().subarray(0, 16);
  bytes[6] = ((bytes[6] ?? 0) & 0x0f) | 0x50;
  bytes[8] = ((bytes[8] ?? 0) & 0x3f) | 0x80;
  const hex = bytes.toString('hex');
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}
