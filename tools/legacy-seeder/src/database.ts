import { readFile } from 'node:fs/promises';
import { resolve } from 'node:path';
import pg from 'pg';
import { z } from 'zod';
import { canonical, hash } from './config.ts';
import type { Context } from './source.ts';
import type { Plan, Row } from './plan.ts';

export interface Database {
  query(sql: string, values?: unknown[]): Promise<{ rows: Record<string, unknown>[]; rowCount: number | null }>;
}
const tables = ['demons', 'players', 'record_submissions'] as const;
const jsonRow = z.record(z.string(), z.unknown());
const finiteNumber = z.coerce.number().finite();
const groups = (plan: Plan) => [plan.demons, plan.players, plan.records];

export async function connect(context: Context): Promise<pg.Client> {
  const config = context.config.database;
  const user = process.env[config.userEnvironmentVariable];
  const password = process.env[config.passwordEnvironmentVariable];
  if (!user || !password) throw new Error('Set the database credential environment variables named in database.json');
  const ssl = config.ssl === 'disable' ? false : {
    rejectUnauthorized: true,
    ...(config.caFile ? { ca: await readFile(resolve(context.configDirectory, config.caFile), 'utf8') } : {}),
  };
  const client = new pg.Client({
    host: config.host, port: config.port, database: config.database, user, password, ssl,
    connectionTimeoutMillis: 10000, application_name: 'bgdl-legacy-seeder',
    options: '-c search_path=public -c timezone=UTC',
  });
  await client.connect();
  return client;
}

async function checkDatabase(db: Database, context: Context): Promise<void> {
  const identity = await db.query('SELECT current_database() AS database, current_schema() AS schema');
  if (identity.rows[0]?.database !== context.config.database.database || identity.rows[0]?.schema !== 'public') {
    throw new Error('Connected database/schema does not match database.json');
  }
  const migration = await db.query("SELECT version FROM flyway_schema_history WHERE success AND version = '16'");
  if (migration.rowCount !== 1) throw new Error('Apply Flyway V16 with the application before using the seeder');
}

function normalizedDbValue(key: string, value: unknown): unknown {
  if (value !== null && ['created_at', 'updated_at', 'deleted_at'].includes(key)) {
    return new Date(`${z.string().parse(value)}Z`).toISOString();
  }
  if (value !== null && ['level_id', 'creator_id', 'music_id'].includes(key)) return finiteNumber.parse(value);
  return value;
}

export async function verifyRows(db: Database, plan: Plan, initial: boolean): Promise<void> {
  for (const [index, table] of tables.entries()) {
    const expected = groups(plan)[index];
    if (!expected) throw new Error('Missing plan table');
    const actual = await db.query(`SELECT to_jsonb(t) AS row FROM ${table} t`);
    if (actual.rows.length !== expected.length) throw new Error(`${table}: expected ${expected.length} rows, found ${actual.rows.length}`);
    const byId = new Map(actual.rows.map(item => {
      const row = jsonRow.parse(item.row);
      return [z.string().parse(row.id), row];
    }));
    for (const row of expected) {
      const current = byId.get(String(row.id));
      if (!current) throw new Error(`${table}: missing ${row.id}`);
      for (const [key, value] of Object.entries(row)) {
        // Hibernate updates derived player state and updated_at during startup repair.
        if (!initial && (key === 'updated_at' || table === 'players' && ['points', 'rank', 'hardest_demon_id'].includes(key))) continue;
        const found = normalizedDbValue(key, current[key]);
        if (typeof value === 'number' && typeof found === 'number' && Math.abs(value - found) < 1e-10) continue;
        if (canonical(value) !== canonical(found)) throw new Error(`${table}.${key}: imported row ${row.id} was changed`);
      }
    }
  }
  const owned = await db.query('SELECT id FROM users WHERE player_id IS NOT NULL');
  if (initial && owned.rowCount !== 0) throw new Error('Imported players must initially remain unclaimed');
}

export async function verifyDerived(db: Database): Promise<void> {
  const invalid = await db.query(`
    WITH completed AS (
      SELECT DISTINCT r.holder_id AS player_id, r.demon_id
      FROM record_submissions r JOIN demons d ON d.id = r.demon_id
      WHERE r.deleted_at IS NULL AND d.deleted_at IS NULL AND r.status = 'ACCEPTED'
    ), expected AS (
      SELECT p.id, COALESCE(SUM(d.points), 0) AS points,
        (array_agg(d.id ORDER BY d.position) FILTER (WHERE d.id IS NOT NULL))[1] AS hardest
      FROM players p LEFT JOIN completed c ON c.player_id = p.id
      LEFT JOIN demons d ON d.id = c.demon_id WHERE p.deleted_at IS NULL GROUP BY p.id
    ), missing_completion AS (
      (SELECT player_id, demon_id FROM completed EXCEPT SELECT player_id, demon_id FROM player_completed_demons)
      UNION ALL
      (SELECT player_id, demon_id FROM player_completed_demons EXCEPT SELECT player_id, demon_id FROM completed)
    )
    SELECT 'player' AS problem FROM expected e JOIN players p ON p.id = e.id
      WHERE ABS(e.points - p.points) > 0.00000001 OR e.hardest IS DISTINCT FROM p.hardest_demon_id
        OR (e.points = 0 AND p.rank IS NOT NULL) OR (e.points > 0 AND p.rank IS NULL)
    UNION ALL SELECT 'completion' FROM missing_completion
  `);
  if (invalid.rowCount !== 0) throw new Error('Leaderboard/completion state is stale; restart the API and wait for startup repair');
  const ranked = await db.query(`
    SELECT p.id::text, p.name, p.points, p.rank, d.position AS hardest_position
    FROM players p JOIN demons d ON d.id = p.hardest_demon_id
    WHERE p.deleted_at IS NULL AND p.points > 0
  `);
  const expected = [...ranked.rows].sort((a, b) =>
    finiteNumber.parse(b.points) - finiteNumber.parse(a.points) ||
    finiteNumber.parse(a.hardest_position) - finiteNumber.parse(b.hardest_position) ||
    javaCompareNames(z.string().parse(a.name), z.string().parse(b.name)) ||
    javaCompareUuid(z.string().parse(a.id), z.string().parse(b.id)));
  if (expected.some((row, index) => row.rank !== index + 1)) throw new Error('Player ranks do not match the Java leaderboard ordering');
}

// Match Java String.CASE_INSENSITIVE_ORDER and UUID.compareTo, not SQL collation.
export function javaCompareNames(a: string, b: string): number {
  const simpleCase = (s: string, upper: boolean) => {
    const mapped = upper ? s.toUpperCase() : s.toLowerCase();
    return mapped.length === 1 ? mapped : s;
  };
  for (let i = 0; i < Math.min(a.length, b.length); i++) {
    if (a[i] === b[i]) continue;
    const x = simpleCase(simpleCase(a.charAt(i), true), false).charCodeAt(0);
    const y = simpleCase(simpleCase(b.charAt(i), true), false).charCodeAt(0);
    if (x !== y) return x - y;
  }
  return a.length - b.length;
}
export function javaCompareUuid(a: string, b: string): number {
  const left = Buffer.from(a.replaceAll('-', ''), 'hex'), right = Buffer.from(b.replaceAll('-', ''), 'hex');
  for (const offset of [0, 8]) {
    const x = left.readBigInt64BE(offset), y = right.readBigInt64BE(offset);
    if (x !== y) return x < y ? -1 : 1;
  }
  return 0;
}

async function insertRows(db: Database, table: string, rows: Row[]): Promise<void> {
  for (const row of rows) {
    const columns = Object.keys(row);
    // Columns come exclusively from buildPlan; apply never executes caller-supplied SQL.
    await db.query(`INSERT INTO ${table} (${columns.join(', ')}) VALUES (${columns.map((_, i) => `$${i + 1}`).join(', ')})`, Object.values(row));
  }
}

export async function applyInTransaction(db: Database, context: Context, plan: Plan): Promise<'inserted' | 'unchanged'> {
  if (plan.report.errors.length) throw new Error('Cannot apply a plan containing validation errors');
  await checkDatabase(db, context);
  await db.query('SELECT pg_advisory_xact_lock(81270416)');
  await db.query('LOCK TABLE demons, players, record_submissions, player_completed_demons, users, legacy_seed_runs IN SHARE ROW EXCLUSIVE MODE');
  const runs = await db.query('SELECT import_id, input_digest, plan_digest FROM legacy_seed_runs');
  if (runs.rowCount !== 0) {
    if (runs.rowCount !== 1 || runs.rows[0]?.import_id !== plan.importId ||
        runs.rows[0]?.input_digest !== plan.inputDigest || runs.rows[0]?.plan_digest !== plan.planDigest) {
      throw new Error('Target contains a different legacy import; refusing to merge or overwrite');
    }
    await verifyRows(db, plan, false);
    return 'unchanged';
  }
  for (const table of [...tables, 'player_completed_demons']) {
    const count = await db.query(`SELECT COUNT(*)::int AS count FROM ${table}`);
    if (count.rows[0]?.count !== 0) throw new Error(`${table} must be empty, including soft-deleted rows`);
  }
  for (const [index, table] of tables.entries()) await insertRows(db, table, groups(plan)[index] ?? []);
  await verifyRows(db, plan, true);
  await db.query('INSERT INTO legacy_seed_runs (import_id, input_digest, plan_digest) VALUES ($1, $2, $3)', [plan.importId, plan.inputDigest, plan.planDigest]);
  return 'inserted';
}

export async function apply(context: Context, plan: Plan): Promise<string> {
  if (!context.config.database.maintenanceModeAcknowledged) throw new Error('Stop all API instances, then acknowledge maintenance mode in database.json');
  const { planDigest, ...body } = plan;
  if (plan.inputDigest !== context.inputDigest || hash(body) !== planDigest) {
    throw new Error('Plan inputs have changed');
  }
  const client = await connect(context);
  try {
    await client.query('BEGIN');
    try {
      await client.query("SET LOCAL lock_timeout = '10s'");
      await client.query("SET LOCAL statement_timeout = '60s'");
      const result = await applyInTransaction(client, context, plan);
      await client.query('COMMIT');
      return result;
    } catch (error) {
      await client.query('ROLLBACK');
      throw error;
    }
  } finally {
    await client.end();
  }
}

export async function verify(context: Context, plan: Plan): Promise<void> {
  const client = await connect(context);
  try {
    await client.query('BEGIN ISOLATION LEVEL REPEATABLE READ READ ONLY');
    await checkDatabase(client, context);
    const run = await client.query('SELECT input_digest, plan_digest FROM legacy_seed_runs WHERE import_id = $1', [plan.importId]);
    if (run.rows[0]?.input_digest !== plan.inputDigest || run.rows[0]?.plan_digest !== plan.planDigest) throw new Error('Import audit does not match the plan');
    await verifyRows(client, plan, false);
    await verifyDerived(client);
    await client.query('COMMIT');
  } finally {
    await client.end();
  }
}
