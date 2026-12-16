import assert from 'node:assert/strict';
import { readFile, readdir } from 'node:fs/promises';
import { resolve } from 'node:path';
import test from 'node:test';
import pg from 'pg';
import { hash, toolRoot } from '../src/config.ts';
import { apply, applyInTransaction, verifyDerived, verifyRows } from '../src/database.ts';
import { buildPlan } from '../src/plan.ts';
import { fixture } from './fixture.ts';

const databaseUrl = process.env.BGDL_SEED_TEST_DATABASE_URL;
test('PostgreSQL import, constraints, idempotency, derived verification, and rollback', { skip: !databaseUrl }, async t => {
  const url = new URL(databaseUrl!);
  const database = decodeURIComponent(url.pathname.slice(1));
  assert.match(database, /^bgdl_seeder_test_[a-z0-9_]+$/, 'Use a disposable database with the required prefix');
  const client = new pg.Client({ connectionString: databaseUrl, options: '-c search_path=public -c timezone=UTC' });
  await client.connect();
  try {
    const existing = await client.query("SELECT tablename FROM pg_tables WHERE schemaname = 'public'");
    assert.equal(existing.rowCount, 0, 'Test database must be completely empty; tests never reset an existing database');
    const migrations = resolve(toolRoot, '../../src/main/resources/db/migration');
    const files = (await readdir(migrations)).filter(f => /^V\d+__.*\.sql$/.test(f))
      .sort((a, b) => Number(a.match(/^V(\d+)/)?.[1]) - Number(b.match(/^V(\d+)/)?.[1]));
    for (const file of files) await client.query(await readFile(resolve(migrations, file), 'utf8'));
    // The SQL is applied above; Java integration tests separately exercise actual Flyway validation.
    await client.query('CREATE TABLE flyway_schema_history (version VARCHAR(50), success BOOLEAN)');
    await client.query("INSERT INTO flyway_schema_history VALUES ('16', TRUE), ('17', TRUE), ('18', TRUE), ('19', TRUE)");
    const context = fixture();
    context.config.database.database = database;
    context.config.database.host = url.hostname;
    context.config.database.port = Number(url.port || 5432);
    context.config.database.maintenanceModeAcknowledged = true;
    const plan = buildPlan(context);

    await t.test('inserts one reconciled set, preserves null raw footage, and makes reruns read-only', async () => {
      await client.query('BEGIN');
      try {
        assert.equal(await applyInTransaction(client, context, plan), 'inserted');
        await verifyRows(client, plan, true);
        assert.equal(await applyInTransaction(client, context, plan), 'unchanged');
        await assert.rejects(verifyDerived(client), /stale/);
        await client.query(`INSERT INTO player_completed_demons (player_id, demon_id)
          SELECT DISTINCT holder_id, demon_id FROM record_submissions`);
        await client.query(`UPDATE players p SET
          points = COALESCE((SELECT SUM(d.points) FROM player_completed_demons c JOIN demons d ON d.id = c.demon_id WHERE c.player_id = p.id), 0),
          hardest_demon_id = (SELECT d.id FROM player_completed_demons c JOIN demons d ON d.id = c.demon_id WHERE c.player_id = p.id ORDER BY d.position LIMIT 1),
          rank = CASE name WHEN 'Bob' THEN 1 WHEN 'Alice' THEN 2 ELSE NULL END`);
        await verifyDerived(client);
        await verifyRows(client, plan, false);
        assert.equal(await applyInTransaction(client, context, plan), 'unchanged');
        await client.query("UPDATE players SET rank = 9 WHERE name = 'Bob'");
        await assert.rejects(verifyDerived(client), /ranks/);
      } finally { await client.query('ROLLBACK'); }
    });

    await t.test('unknown level passwords persist as null after V18', async () => {
      const nullable = fixture();
      nullable.config.database.database = database;
      nullable.config['demon-overrides'].defaults.levelPassword = null;
      const nullablePlan = buildPlan(nullable);
      assert.deepEqual(nullablePlan.report.errors, []);
      await client.query('BEGIN');
      try {
        await applyInTransaction(client, nullable, nullablePlan);
        await verifyRows(client, nullablePlan, true);
        assert.equal((await client.query('SELECT COUNT(*)::int AS count FROM demons WHERE level_password IS NULL')).rows[0].count, 2);
      } finally { await client.query('ROLLBACK'); }
    });

    await t.test('V19 preserves empty descriptions, null music fields, and official song zero', async () => {
      const nullable = fixture();
      nullable.config.database.database = database;
      nullable.config['demon-overrides'].defaults.description = '';
      nullable.config['demon-overrides'].defaults.musicId = null;
      nullable.config['demon-overrides'].defaults.musicUrl = null;
      nullable.config['demon-overrides'].levels.alpha = { metadata: { musicId: 0 } };
      const nullablePlan = buildPlan(nullable);
      assert.deepEqual(nullablePlan.report.errors, []);
      await client.query('BEGIN');
      try {
        await applyInTransaction(client, nullable, nullablePlan);
        await verifyRows(client, nullablePlan, true);
        const rows = await client.query('SELECT level_id::int, description, music_id::int, music_url FROM demons ORDER BY level_id');
        assert.deepEqual(rows.rows, [
          { level_id: 101, description: '', music_id: 0, music_url: null },
          { level_id: 102, description: '', music_id: null, music_url: null },
        ]);
        await client.query('SAVEPOINT negative_song');
        await assert.rejects(client.query('UPDATE demons SET music_id = -1'), /demons_music_id_check/);
        await client.query('ROLLBACK TO SAVEPOINT negative_song');
      } finally { await client.query('ROLLBACK'); }
    });

    await t.test('database rejects missing footage on ordinary records and blank footage on legacy records', async () => {
      await client.query('BEGIN');
      try {
        await applyInTransaction(client, context, plan);
        await client.query('SAVEPOINT required_raw');
        await assert.rejects(client.query('UPDATE record_submissions SET legacy_imported = FALSE WHERE id = $1', [plan.records[0]?.id]), /chk_records_raw_footage_required/);
        await client.query('ROLLBACK TO SAVEPOINT required_raw');
        await assert.rejects(client.query("UPDATE record_submissions SET raw_footage_url = ' ' WHERE id = $1", [plan.records[0]?.id]), /check constraint/);
      } finally { await client.query('ROLLBACK'); }
    });

    await t.test('refuses changed imports and target rows instead of updating existing data', async () => {
      await client.query('BEGIN');
      try {
        await applyInTransaction(client, context, plan);
        await assert.rejects(applyInTransaction(client, context, { ...plan, inputDigest: 'a'.repeat(64) }), /different legacy import/);
        await client.query("UPDATE demons SET level_title = 'Changed title'");
        await assert.rejects(applyInTransaction(client, context, plan), /was changed/);
      } finally { await client.query('ROLLBACK'); }
    });

    await t.test('application transaction rolls back earlier inserts when a record violates a constraint', async () => {
      const broken = structuredClone(plan);
      broken.records[0]!.progress = 101;
      const { planDigest: ignored, ...body } = broken;
      broken.planDigest = hash(body);
      const userVariable = context.config.database.userEnvironmentVariable;
      const passwordVariable = context.config.database.passwordEnvironmentVariable;
      const oldUser = process.env[userVariable], oldPassword = process.env[passwordVariable];
      process.env[userVariable] = decodeURIComponent(url.username);
      process.env[passwordVariable] = decodeURIComponent(url.password) || 'disposable-fixture-password';
      try {
        await assert.rejects(apply(context, broken), /check constraint/);
        for (const table of ['demons', 'players', 'record_submissions', 'legacy_seed_runs']) {
          assert.equal((await client.query(`SELECT COUNT(*)::int AS count FROM ${table}`)).rows[0].count, 0);
        }
      } finally {
        if (oldUser === undefined) delete process.env[userVariable]; else process.env[userVariable] = oldUser;
        if (oldPassword === undefined) delete process.env[passwordVariable]; else process.env[passwordVariable] = oldPassword;
      }
    });
  } finally { await client.end(); }
});
