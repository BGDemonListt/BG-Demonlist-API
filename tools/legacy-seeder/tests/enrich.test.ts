import assert from 'node:assert/strict';
import { mkdtemp, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { resolve } from 'node:path';
import test from 'node:test';
import { readJson, writeJson } from '../src/config.ts';
import { enrich, retryAfterMs } from '../src/enrich.ts';
import { fixture } from './fixture.ts';
import { z } from 'zod';

const progressSchema = z.object({
  resumeAfter: z.string().optional(),
  processedIds: z.array(z.number()), pendingIds: z.array(z.number()), failedIds: z.array(z.number()),
  levels: z.record(z.string(), z.object({ attempts: z.number(), status: z.string() }).passthrough()),
}).passthrough();
async function setup() {
  const directory = await mkdtemp(resolve(tmpdir(), 'bgdl-enrich-'));
  const context = fixture();
  context.configDirectory = resolve(directory, 'config');
  return { directory, context, progressPath: resolve(directory, 'cache/enrichment-progress.json') };
}

test('Retry-After supports seconds and HTTP dates without shortening server cooldowns', () => {
  assert.equal(retryAfterMs('3600', 0), 3600000);
  assert.equal(retryAfterMs('Thu, 01 Jan 1970 00:01:00 GMT', 0), 60000);
  assert.equal(retryAfterMs('Thu, 01 Jan 1970 00:01:00 GMT', 120000), 0);
  assert.equal(retryAfterMs('invalid', 0), 0);
  assert.equal(retryAfterMs(null, 0), 0);
});

test('rate-limit checkpoint survives a restart and completed IDs are not fetched again', async () => {
  const { directory, context, progressPath } = await setup();
  try {
    const calls: number[] = [];
    const first = await enrich(context, false, async input => {
      const id = Number(String(input).split('/').at(-1)); calls.push(id);
      return id === 101 ? Response.json({ id, name: 'Alpha' })
        : new Response('', { status: 429, headers: { 'Retry-After': '3600' } });
    });
    assert.equal(first.processed, 1);
    assert.equal(first.pending, 1);
    assert.equal(first.paused, true);
    const saved = progressSchema.parse(await readJson(progressPath));
    assert.deepEqual(saved.processedIds, [101]);
    assert.deepEqual(saved.pendingIds, [102]);
    assert.ok(Date.parse(saved.resumeAfter!) > Date.now());
    const restarted = fixture();
    restarted.configDirectory = context.configDirectory;
    restarted.cache['101'] = await readJson(resolve(directory, 'cache/101.json'));
    let requests = 0;
    const cooling = await enrich(restarted, false, async () => { requests++; return Response.json({}); });
    assert.equal(cooling.paused, true);
    assert.equal(requests, 0);
    saved.resumeAfter = new Date(0).toISOString();
    await writeJson(progressPath, saved);
    const resumed = await enrich(restarted, false, async input => {
      const id = Number(String(input).split('/').at(-1)); calls.push(id);
      return Response.json({ id, name: 'Beta' });
    });
    assert.equal(resumed.processed, 2);
    assert.equal(resumed.cached, 1);
    assert.equal(resumed.fetched, 1);
    assert.equal(resumed.pending, 0);
    assert.deepEqual(calls, [101, 102, 102]);
    assert.equal(progressSchema.parse(await readJson(progressPath)).levels['102']?.attempts, 2);
  } finally { await rm(directory, { recursive: true, force: true }); }
});

test('one invalid level is recorded as failed while the rest of the batch continues', async () => {
  const { directory, context, progressPath } = await setup();
  try {
    const calls: number[] = [];
    const result = await enrich(context, false, async input => {
      const id = Number(String(input).split('/').at(-1)); calls.push(id);
      return id === 101 ? new Response('', { status: 404 }) : Response.json({ id, name: 'Beta' });
    });
    assert.equal(result.failed, 1);
    assert.equal(result.processed, 1);
    assert.equal(result.paused, false);
    assert.deepEqual(calls, [101, 102]);
    const saved = progressSchema.parse(await readJson(progressPath));
    assert.deepEqual(saved.failedIds, [101]);
    assert.deepEqual(saved.processedIds, [102]);
    const retried: number[] = [];
    const resumed = await enrich(context, false, async input => {
      const id = Number(String(input).split('/').at(-1)); retried.push(id);
      return Response.json({ id, name: 'Recovered' });
    });
    assert.deepEqual(retried, [101]);
    assert.equal(resumed.processed, 2);
    assert.equal(resumed.failed, 0);
  } finally { await rm(directory, { recursive: true, force: true }); }
});

test('long Retry-After on HTTP 503 also checkpoints and pauses the whole batch', async () => {
  const { directory, context, progressPath } = await setup();
  try {
    const result = await enrich(context, false,
      async () => new Response('', { status: 503, headers: { 'Retry-After': '3600' } }));
    assert.equal(result.paused, true);
    assert.equal(result.failed, 1);
    assert.equal(result.pending, 1);
    assert.ok(Date.parse(progressSchema.parse(await readJson(progressPath)).resumeAfter!) > Date.now());
  } finally { await rm(directory, { recursive: true, force: true }); }
});

test('repeated server failures pause before consuming the whole list', async () => {
  const { directory, context, progressPath } = await setup();
  try {
    context.config['metadata-policy'].maxAttempts = 1;
    context.config['metadata-policy'].maxConsecutiveFailures = 1;
    const result = await enrich(context, false, async () => new Response('', { status: 503 }));
    assert.equal(result.failed, 1);
    assert.equal(result.pending, 1);
    assert.equal(result.paused, true);
    const saved = progressSchema.parse(await readJson(progressPath));
    assert.equal(saved.levels['102']?.attempts, 0);
  } finally { await rm(directory, { recursive: true, force: true }); }
});

test('wrong IDs and malformed responses never become reusable metadata caches', async () => {
  const { directory, context, progressPath } = await setup();
  try {
    const result = await enrich(context, false, async input => String(input).endsWith('/101')
      ? Response.json({ id: 999, name: 'Wrong' }) : new Response('not JSON', { status: 200 }));
    assert.equal(result.failed, 2);
    assert.equal(result.processed, 0);
    const saved = progressSchema.parse(await readJson(progressPath));
    assert.deepEqual(saved.processedIds, []);
    await assert.rejects(readJson(resolve(directory, 'cache/101.json')));
  } finally { await rm(directory, { recursive: true, force: true }); }
});

test('network retries persist actual attempts and unresolved IDs are never requested', async () => {
  const { directory, context, progressPath } = await setup();
  try {
    context.config['level-ids'].levels.beta = null;
    let calls = 0;
    const result = await enrich(context, false, async () => {
      if (++calls === 1) throw new TypeError('temporary network failure');
      return Response.json({ id: 101, name: 'Alpha' });
    });
    assert.equal(result.unresolved, 1);
    assert.equal(result.processed, 1);
    assert.equal(calls, 2);
    assert.equal(progressSchema.parse(await readJson(progressPath)).levels['101']?.attempts, 2);
  } finally { await rm(directory, { recursive: true, force: true }); }
});
