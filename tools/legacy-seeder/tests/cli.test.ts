import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { mkdtemp, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { resolve } from 'node:path';
import test from 'node:test';
import { configNames, readJson, toolRoot, writeJson } from '../src/config.ts';
import { fixture } from './fixture.ts';

test('offline CLI produces a plan; stale plans and unacknowledged writes fail before connecting', async () => {
  const directory = await mkdtemp(resolve(tmpdir(), 'bgdl-seeder-cli-'));
  try {
    const context = fixture();
    context.config.source = { schemaVersion: 1, exportPath: '../source.json', outputDirectory: '../output' };
    context.config['metadata-policy'].cacheDirectory = '../cache';
    context.config.database.host = 'invalid-host-never-connect.example';
    const configDirectory = resolve(directory, 'config');
    for (const name of configNames) await writeJson(resolve(configDirectory, `${name}.json`), context.config[name]);
    await writeJson(resolve(directory, 'source.json'), context.rawSource);
    const run = (...args: string[]) => spawnSync(process.execPath, [resolve(toolRoot, 'src/cli.ts'), ...args, '--config', configDirectory], {
      encoding: 'utf8', env: { ...process.env, BGDL_SEED_DB_USER: '', BGDL_SEED_DB_PASSWORD: '' },
    });
    assert.equal(run('inspect').status, 0);
    assert.equal(run('validate').status, 0);
    assert.equal(run('plan').status, 0);
    const planFile = resolve(directory, 'output/import-plan.json');
    assert.deepEqual(await readJson(resolve(directory, 'output/source-archive.json')), context.rawSource);
    const blocked = run('apply', '--plan', planFile);
    assert.equal(blocked.status, 1);
    assert.match(blocked.stderr, /maintenance mode/);
    context.config['level-ids'].levels.alpha = 999;
    await writeJson(resolve(configDirectory, 'level-ids.json'), context.config['level-ids']);
    const stale = run('apply', '--plan', planFile);
    assert.equal(stale.status, 1);
    assert.match(stale.stderr, /Saved plan differs/);
    assert.equal(run('apply').status, 1);
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
});
