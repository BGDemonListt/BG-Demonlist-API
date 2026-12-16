import { setTimeout as delay } from 'node:timers/promises';
import { resolve } from 'node:path';
import { z } from 'zod';
import { hash, positiveId, readJson, writeJson } from './config.ts';
import type { Context } from './source.ts';

const responseSchema = z.object({ id: positiveId, name: z.string().min(1) }).passthrough();
const entrySchema = z.object({
  levelKeys: z.array(z.string()),
  status: z.enum(['pending', 'in-flight', 'processed', 'failed', 'rate-limited']),
  attempts: z.number().int().min(0),
  lastAttemptAt: z.string().optional(), fetchedAt: z.string().optional(),
  lastError: z.string().optional(), httpStatus: z.number().int().optional(),
  retryNotBefore: z.string().optional(),
});
type Entry = z.infer<typeof entrySchema>;
const previousSchema = z.object({
  schemaVersion: z.literal(1), apiBaseUrl: z.string(),
  levels: z.record(z.string(), entrySchema), resumeAfter: z.string().optional(),
  pauseReason: z.string().optional(),
}).passthrough();
export type EnrichmentResult = {
  fetched: number; cached: number; processed: number; failed: number; pending: number;
  unresolved: number; paused: boolean; progressPath: string;
};
type Hooks = {
  beforeAttempt?: (attempt: number) => Promise<void>;
  beforeRetry?: (error: MetadataFetchError, retryAt: string) => Promise<void>;
};

export class MetadataFetchError extends Error {
  readonly kind: 'http' | 'network' | 'response';
  readonly status: number | undefined;
  readonly retryNotBefore: string | undefined;

  constructor(
    message: string,
    kind: 'http' | 'network' | 'response',
    status: number | undefined = undefined,
    retryNotBefore: string | undefined = undefined,
  ) {
    super(message);
    this.kind = kind;
    this.status = status;
    this.retryNotBefore = retryNotBefore;
  }
}

export function retryAfterMs(value: string | null, now = Date.now()): number {
  if (value === null) return 0;
  const seconds = Number(value);
  if (Number.isFinite(seconds)) return Math.max(0, seconds * 1000);
  const date = Date.parse(value);
  return Number.isFinite(date) ? Math.max(0, date - now) : 0;
}

export async function fetchMetadata(
  id: number, context: Context, fetcher: typeof fetch = fetch, hooks: Hooks = {},
): Promise<unknown> {
  const policy = context.config['metadata-policy'];
  const url = `${policy.apiBaseUrl.replace(/\/$/, '')}/${id}`;
  for (let attempt = 1; attempt <= policy.maxAttempts; attempt++) {
    await hooks.beforeAttempt?.(attempt);
    let response: Response | undefined;
    let failure: MetadataFetchError | undefined;
    let waitMs = policy.retryDelayMs * attempt;
    try {
      response = await fetcher(url, {
        signal: AbortSignal.timeout(policy.timeoutMs), redirect: 'error',
        headers: { Accept: 'application/json' },
      });
    } catch (error) {
      if (!(error instanceof TypeError || error instanceof Error && error.name === 'TimeoutError')) throw error;
      failure = new MetadataFetchError(`Level ${id}: ${error.message}`, 'network');
    }
    if (response) {
      if (response.ok) {
        let body: unknown;
        try { body = await response.json(); }
        catch (error) {
          if (!(error instanceof SyntaxError)) throw error;
          throw new MetadataFetchError(`Level ${id}: response is not JSON`, 'response');
        }
        const parsed = responseSchema.safeParse(body);
        if (!parsed.success || parsed.data.id !== id) {
          throw new MetadataFetchError(`Level ${id}: invalid metadata response or mismatched ID`, 'response');
        }
        return parsed.data;
      }
      const status = response.status;
      const serverDelay = retryAfterMs(response.headers.get('retry-after'));
      await response.body?.cancel();
      waitMs = Math.max(waitMs, serverDelay, status === 429 ? policy.rateLimitDelayMs : 0);
      const retryAt = new Date(Date.now() + waitMs).toISOString();
      failure = new MetadataFetchError(`Metadata lookup for supplied level ID ${id} failed: HTTP ${status}`,
        'http', status, status === 429 || serverDelay > 0 ? retryAt : undefined);
      const retryable = status === 429 || status >= 500;
      if (!retryable) throw failure;
    }
    if (!failure) throw new Error(`Level ${id}: no response or fetch error`);
    // Persist the retry deadline before sleeping. Long server cooldowns are resumed in a later run.
    const retryAt = failure.retryNotBefore ?? new Date(Date.now() + waitMs).toISOString();
    await hooks.beforeRetry?.(failure, retryAt);
    if (attempt === policy.maxAttempts || waitMs > Math.max(120000, policy.rateLimitDelayMs * 2)) throw failure;
    await delay(waitMs);
  }
  throw new Error(`Metadata attempts exhausted for ${id}`);
}

async function previousProgress(path: string): Promise<z.infer<typeof previousSchema> | undefined> {
  try { return previousSchema.parse(await readJson(path)); }
  catch (error) {
    if (error instanceof Error && 'code' in error && error.code === 'ENOENT') return undefined;
    throw error;
  }
}

export async function enrich(context: Context, refresh: boolean, fetcher: typeof fetch = fetch): Promise<EnrichmentResult> {
  const policy = context.config['metadata-policy'];
  const directory = resolve(context.configDirectory, policy.cacheDirectory);
  const progressPath = resolve(directory, 'enrichment-progress.json');
  const previous = await previousProgress(progressPath);
  const targets = new Map<number, string[]>();
  const unresolvedLevelKeys: string[] = [], excludedLevelKeys: string[] = [];
  for (const [key, id] of Object.entries(context.config['level-ids'].levels)) {
    if (context.config['demon-overrides'].levels[key]?.excludeReason) { excludedLevelKeys.push(key); continue; }
    if (id === null) { unresolvedLevelKeys.push(key); continue; }
    targets.set(id, [...(targets.get(id) ?? []), key]);
  }
  const levels: Record<string, Entry> = {};
  const invalidCaches = new Set<number>();
  const sameEndpoint = previous?.apiBaseUrl === policy.apiBaseUrl;
  let fetched = 0, cached = 0, consecutiveFailures = 0;
  let resumeAfter: string | undefined = sameEndpoint ? previous?.resumeAfter : undefined;
  let pauseReason: string | undefined = sameEndpoint ? previous?.pauseReason : undefined;
  let paused = false;
  for (const [id, keys] of targets) {
    const old = sameEndpoint ? previous?.levels[String(id)] : undefined;
    const status = old?.status === 'failed' || old?.status === 'rate-limited' ? old.status : 'pending';
    const entry: Entry = { ...old, levelKeys: keys, status, attempts: old?.attempts ?? 0 };
    const cache = context.cache[String(id)];
    if (!refresh && cache !== undefined) {
      const parsed = responseSchema.safeParse(cache);
      if (parsed.success && parsed.data.id === id) {
        entry.status = 'processed';
        delete entry.lastError;
        delete entry.httpStatus;
        delete entry.retryNotBefore;
        cached++;
      } else {
        entry.status = 'failed';
        invalidCaches.add(id);
        entry.lastError = 'Invalid cache identity/shape; run enrich --refresh to replace it';
      }
    }
    levels[String(id)] = entry;
  }
  const summary = (): EnrichmentResult => {
    const values = Object.values(levels);
    return {
      fetched, cached, processed: values.filter(entry => entry.status === 'processed').length,
      failed: values.filter(entry => entry.status === 'failed').length,
      pending: values.filter(entry => ['pending', 'in-flight', 'rate-limited'].includes(entry.status)).length,
      unresolved: unresolvedLevelKeys.length, paused, progressPath,
    };
  };
  const checkpoint = async () => {
    const entries = Object.entries(levels);
    await writeJson(progressPath, {
      schemaVersion: 1, apiBaseUrl: policy.apiBaseUrl,
      mappingDigest: hash([...targets]), updatedAt: new Date().toISOString(),
      summary: summary(), unresolvedLevelKeys, excludedLevelKeys,
      processedIds: entries.filter(([, entry]) => entry.status === 'processed').map(([id]) => Number(id)),
      failedIds: entries.filter(([, entry]) => entry.status === 'failed').map(([id]) => Number(id)),
      pendingIds: entries.filter(([, entry]) => ['pending', 'in-flight', 'rate-limited'].includes(entry.status)).map(([id]) => Number(id)),
      ...(resumeAfter ? { resumeAfter } : {}), levels,
      ...(pauseReason ? { pauseReason } : {}),
    });
  };
  if (resumeAfter && Date.parse(resumeAfter) > Date.now()) {
    paused = true;
    await checkpoint();
    process.stdout.write(`Server cooldown remains active until ${resumeAfter}; progress preserved.\n`);
    return summary();
  }
  resumeAfter = undefined;
  pauseReason = undefined;
  await checkpoint();
  let attempted = false;
  for (const [id] of targets) {
    const entry = levels[String(id)];
    if (!entry || entry.status === 'processed' || invalidCaches.has(id)) continue;
    if (attempted) await delay(policy.requestDelayMs);
    attempted = true;
    try {
      const data = await fetchMetadata(id, context, fetcher, {
        beforeAttempt: async () => {
          entry.status = 'in-flight'; entry.attempts++;
          entry.lastAttemptAt = new Date().toISOString();
          delete entry.retryNotBefore;
          await checkpoint();
        },
        beforeRetry: async (error, retryAt) => {
          entry.status = error.status === 429 ? 'rate-limited' : 'pending';
          entry.lastError = error.message; entry.retryNotBefore = retryAt;
          if (error.status !== undefined) entry.httpStatus = error.status;
          await checkpoint();
          process.stdout.write(`Retrying ${id} at ${retryAt}: ${error.message}\n`);
        },
      });
      await writeJson(resolve(directory, `${id}.json`), data);
      context.cache[String(id)] = data;
      entry.status = 'processed'; entry.fetchedAt = new Date().toISOString();
      delete entry.lastError; delete entry.httpStatus; delete entry.retryNotBefore;
      fetched++; consecutiveFailures = 0;
      await checkpoint();
      process.stdout.write(`Cached ${summary().processed}/${targets.size}: ${id} (${entry.levelKeys.join(', ')})\n`);
    } catch (error) {
      if (!(error instanceof MetadataFetchError)) throw error;
      entry.status = error.status === 429 ? 'rate-limited' : 'failed';
      entry.lastError = error.message;
      if (error.status !== undefined) entry.httpStatus = error.status;
      if (error.retryNotBefore) entry.retryNotBefore = error.retryNotBefore;
      const systemic = error.kind !== 'http' || (error.status ?? 0) >= 500;
      consecutiveFailures = systemic ? consecutiveFailures + 1 : 0;
      const serverCooldown = error.retryNotBefore !== undefined && Date.parse(error.retryNotBefore) > Date.now();
      paused = error.status === 429 || error.status === 403 || serverCooldown
        || consecutiveFailures >= policy.maxConsecutiveFailures;
      if (paused) { resumeAfter = error.retryNotBefore; pauseReason = error.message; }
      await checkpoint();
      process.stdout.write(`Unprocessed ${id}: ${error.message}${paused ? '; pausing batch with checkpoint' : ''}\n`);
      if (paused) break;
    }
  }
  await checkpoint();
  return summary();
}
