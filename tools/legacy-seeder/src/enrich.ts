import { setTimeout as delay } from 'node:timers/promises';
import { resolve } from 'node:path';
import { z } from 'zod';
import { writeJson } from './config.ts';
import type { Context } from './source.ts';

export async function fetchMetadata(id: number, context: Context, fetcher: typeof fetch = fetch): Promise<unknown> {
  const policy = context.config['metadata-policy'];
  const url = `${policy.apiBaseUrl.replace(/\/$/, '')}/${id}`;
  for (let attempt = 1; attempt <= policy.maxAttempts; attempt++) {
    let response: Response;
    try {
      response = await fetcher(url, { signal: AbortSignal.timeout(policy.timeoutMs), redirect: 'error' });
    } catch (error) {
      const retryable = error instanceof TypeError || error instanceof Error && error.name === 'TimeoutError';
      if (!retryable || attempt === policy.maxAttempts) throw error;
      await delay(policy.retryDelayMs * attempt);
      continue;
    }
    if (response.ok) {
      const data: unknown = await response.json();
      return z.object({ id: z.literal(id) }).passthrough().parse(data);
    }
    await response.body?.cancel();
    if (!(response.status === 429 || response.status >= 500) || attempt === policy.maxAttempts) {
      throw new Error(`Metadata lookup for supplied level ID ${id} failed: HTTP ${response.status}`);
    }
    const retryAfter = response.headers.get('retry-after');
    const seconds = retryAfter === null ? 0 : Number(retryAfter);
    const serverDelay = Number.isFinite(seconds) ? Math.min(seconds * 1000, 60000) : 0;
    await delay(Math.max(policy.retryDelayMs * attempt, serverDelay));
  }
  throw new Error(`Metadata attempts exhausted for ${id}`);
}

export async function enrich(context: Context, refresh: boolean): Promise<number> {
  const ids = [...new Set(Object.entries(context.config['level-ids'].levels)
    .filter(([key, id]) => id !== null && !context.config['demon-overrides'].levels[key]?.excludeReason)
    .map(([, id]) => id).filter(id => id !== null))];
  let fetched = 0;
  for (const id of ids) {
    if (!refresh && Object.hasOwn(context.cache, String(id))) {
      z.object({ id: z.literal(id) }).parse(context.cache[String(id)]);
      continue;
    }
    if (fetched > 0) await delay(context.config['metadata-policy'].requestDelayMs);
    const data = await fetchMetadata(id, context);
    await writeJson(resolve(context.configDirectory, context.config['metadata-policy'].cacheDirectory, `${id}.json`), data);
    fetched++;
    process.stdout.write(`Cached metadata for supplied ID ${id}\n`);
  }
  return fetched;
}
