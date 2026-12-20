import assert from 'node:assert/strict';
import test from 'node:test';
import { configSchemas, hash, httpUrl } from '../src/config.ts';
import { javaCompareNames, javaCompareUuid } from '../src/database.ts';
import { fetchMetadata } from '../src/enrich.ts';
import { buildPlan, demonPoints } from '../src/plan.ts';
import { pairKey, stableUuid } from '../src/source.ts';
import { fixture } from './fixture.ts';

test('reconciles mirrored completions, compacts ordering, and preserves unclaimed players', () => {
  const plan = buildPlan(fixture());
  assert.deepEqual(plan.report.errors, []);
  assert.equal(plan.records.length, 3);
  assert.equal(plan.players.length, 3);
  assert.deepEqual(plan.demons.map(d => [d.level_title, d.position]), [['Beta', 1], ['Alpha', 2]]);
  assert.equal(plan.demons[0]?.points, 323);
  assert.ok(Math.abs(Number(plan.demons[1]?.points) - demonPoints(2)) < 1e-12);
  assert.ok(plan.records.every(r => r.legacy_imported && r.raw_footage_url === null && r.status === 'ACCEPTED' && r.progress === 100));
  assert.ok(plan.players.every(p => p.rank === null && p.points === 0));
  assert.equal(plan.players.find(p => p.name === 'Alice')?.region, 'SOFIA_CITY');
  assert.equal(plan.players.find(p => p.name === 'Bob')?.region, null);
});

test('null IDs remain unresolved and prevent a valid import plan', () => {
  const context = fixture();
  context.config['level-ids'].levels.alpha = null;
  assert.ok(buildPlan(context).report.errors.some(e => e.code === 'MISSING_LEVEL_ID' && e.key === 'alpha'));
});

test('ambiguous case variants require an explicit alias and never merge automatically', () => {
  const context = fixture();
  context.source.users.alice = { name: 'alice', records: {} };
  const blocked = buildPlan(context);
  assert.ok(blocked.report.errors.some(e => e.code === 'AMBIGUOUS_PLAYER'));
  assert.equal(blocked.players.length, 4);
  context.config['player-aliases'].aliases.alice = { playerKey: 'Alice', reason: 'Reviewed duplicate identity' };
  const resolved = buildPlan(context);
  assert.deepEqual(resolved.report.errors, []);
  assert.equal(resolved.players.length, 3);
});

test('source-key identity is stable and record pairs cannot collide through delimiters', () => {
  const context = fixture();
  const before = buildPlan(context);
  context.source.users.Alice!.name = 'Renamed Alice';
  const after = buildPlan(context);
  assert.equal(before.players[0]?.id, after.players[0]?.id);
  assert.notEqual(before.planDigest, after.planDigest);
  assert.notEqual(pairKey('a/b', 'c'), pairKey('a', 'b/c'));
  assert.equal(stableUuid(context.config['import-policy'].uuidNamespace, ['player', 'Alice']), stableUuid(context.config['import-policy'].uuidNamespace, ['player', 'Alice']));
});

test('fills incomplete mirror records but refuses conflicting nonempty evidence', () => {
  const context = fixture();
  delete context.source.users.Alice!.records.alpha!.video;
  assert.deepEqual(buildPlan(context).report.errors, []);
  context.source.users.Alice!.records.alpha!.video = 'https://youtu.be/different';
  assert.ok(buildPlan(context).report.errors.some(e => e.code === 'CONFLICTING_VIDEO'));
  context.config['record-overrides'].records = [{ playerKey: 'Alice', levelKey: 'alpha', action: 'resolve', reason: 'Reviewed original run', youtubeUrl: 'https://youtu.be/run-a' }];
  assert.deepEqual(buildPlan(context).report.errors, []);
});

test('invalid evidence needs correction or explicit exclusion, never fabricated URLs', () => {
  const context = fixture();
  context.source.levels.alpha!.records.alice!.video = 'legacy note instead of video';
  context.source.users.Alice!.records.alpha!.video = 'legacy note instead of video';
  const result = buildPlan(context);
  assert.ok(result.report.errors.some(e => e.code === 'INVALID_RECORD_VIDEO'));
  assert.equal(httpUrl.safeParse('just a note').success, false);
  context.config['record-overrides'].records = [{ playerKey: 'Alice', levelKey: 'alpha', action: 'resolve', reason: 'Evidence recovered', youtubeUrl: 'https://youtu.be/recovered' }];
  assert.deepEqual(buildPlan(context).report.errors, []);
});

test('orphan records can be excluded with a reason without creating a fake level', () => {
  const context = fixture();
  context.source.users.Alice!.records.missing = { first: true };
  assert.ok(buildPlan(context).report.errors.some(e => e.code === 'UNKNOWN_LEVEL'));
  context.config['record-overrides'].records = [{ playerKey: 'Alice', levelKey: 'missing', action: 'exclude', reason: 'Level absent from export; archived for later review' }];
  const result = buildPlan(context);
  assert.deepEqual(result.report.errors, []);
  assert.equal(result.report.exclusions.length, 1);
  assert.equal(result.demons.length, 2);
});

test('excluding an invalid first-victor record keeps valid records but blocks an invented replacement victor', () => {
  const context = fixture();
  context.source.users.Alice!.records.alpha!.video = 'Missing evidence';
  context.source.levels.alpha!.records.alice!.video = 'Missing evidence';
  context.source.users.Empty!.records = { alpha: { first: false, video: 'https://youtu.be/run-d' } };
  context.source.levels.alpha!.records.empty = { name: 'Empty', recordNum: 2, video: 'https://youtu.be/run-d' };
  context.config['record-overrides'].records = [{
    playerKey: 'Alice', levelKey: 'alpha', action: 'exclude', reason: 'Missing evidence; preserved for staff review',
  }];
  const plan = buildPlan(context);
  assert.deepEqual(plan.report.errors.map(issue => [issue.code, issue.key]), [['UNKNOWN_FIRST_VICTOR', 'alpha']]);
  const alpha = plan.demons.find(demon => demon.level_id === 101)!;
  assert.equal(plan.records.filter(record => record.demon_id === alpha.id).length, 2);
  assert.ok(plan.report.exclusions.some(issue => issue.key === pairKey('Alice', 'alpha')));
  for (const playerKey of ['Bob', 'Empty']) {
    context.config['record-overrides'].records.push({
      playerKey, levelKey: 'alpha', action: 'exclude', reason: 'Retain level; archive remaining records for staff review',
    });
  }
  const resolved = buildPlan(context);
  assert.deepEqual(resolved.report.errors, []);
  assert.deepEqual(resolved.demons, plan.demons);
  assert.equal(resolved.records.filter(record => record.demon_id === alpha.id).length, 0);
  assert.equal(resolved.records.length, 1);
});

test('first-victor decisions control synthetic timestamps even when record numbers tie', () => {
  const context = fixture();
  context.source.levels.alpha!.records.bob!.recordNum = 0;
  const result = buildPlan(context);
  assert.deepEqual(result.report.errors, []);
  const alice = result.players.find(p => p.name === 'Alice')!;
  const first = result.records.find(r => r.holder_id === alice.id)!;
  const second = result.records.find(r => r.demon_id === first.demon_id && r.holder_id !== alice.id)!;
  assert.ok(String(first.created_at) < String(second.created_at));
  context.source.users.Bob!.records.alpha!.first = true;
  assert.ok(buildPlan(context).report.errors.some(e => e.code === 'MULTIPLE_FIRST_VICTORS'));
});

test('duplicate IDs, unknown provinces, unused overrides, and metadata gaps are blockers', () => {
  const context = fixture();
  context.config['level-ids'].levels.beta = 101;
  context.source.users.Alice!.province = 'UNKNOWN';
  delete context.config['demon-overrides'].defaults.description;
  context.config['record-overrides'].records = [{ playerKey: 'Nobody', levelKey: 'alpha', action: 'exclude', reason: 'Typo' }];
  const codes = new Set(buildPlan(context).report.errors.map(e => e.code));
  for (const code of ['DUPLICATE_LEVEL_ID', 'UNKNOWN_REGION', 'MISSING_OR_INVALID_METADATA', 'UNUSED_RECORD_OVERRIDE']) assert.ok(codes.has(code), code);
});

test('strict raw-footage policy blocks legacy omissions while nullable legacy mode preserves them', () => {
  const context = fixture();
  context.config['record-policy'].rawFootage = 'require';
  assert.equal(buildPlan(context).report.errors.filter(e => e.code === 'MISSING_RAW_FOOTAGE').length, 3);
});

test('unknown level passwords default to null and known values remain intact', () => {
  const context = fixture();
  delete context.config['demon-overrides'].defaults.levelPassword;
  let plan = buildPlan(context);
  assert.deepEqual(plan.report.errors, []);
  assert.ok(plan.demons.every(d => d.level_password === null));
  context.config['demon-overrides'].levels.alpha = { metadata: { levelPassword: '123456' } };
  plan = buildPlan(context);
  assert.equal(plan.demons.find(d => d.level_id === 101)?.level_password, '123456');
  assert.equal(plan.demons.find(d => d.level_id === 102)?.level_password, null);
  context.config['demon-overrides'].levels.alpha.metadata.levelPassword = '';
  assert.ok(buildPlan(context).report.errors.some(e => e.fields?.includes('levelPassword')));
});

test('a sole completion is first victor even when its historical flag is false or absent', () => {
  for (const flag of [false, undefined]) {
    const context = fixture();
    if (flag === undefined) delete context.source.users.Bob!.records.beta!.first;
    else context.source.users.Bob!.records.beta!.first = flag;
    context.source.levels.beta!.records.bob!.recordNum = 1;
    const plan = buildPlan(context);
    assert.deepEqual(plan.report.errors, []);
    const inferred = plan.report.warnings.filter(e => e.code === 'SOLE_RECORD_FIRST_VICTOR');
    assert.deepEqual(inferred.map(e => e.key), [pairKey('Bob', 'beta')]);
    const beta = plan.demons.find(d => d.level_id === 102)!;
    assert.equal(plan.records.find(r => r.demon_id === beta.id)?.created_at, context.config['import-policy'].syntheticTimestamp);
  }
});

test('sole-victor inference uses deduplicated included records and does not guess among multiple players', () => {
  const context = fixture();
  context.source.users.Alice!.records.alpha!.first = false;
  assert.ok(buildPlan(context).report.errors.some(e => e.code === 'UNKNOWN_FIRST_VICTOR' && e.key === 'alpha'));
  context.config['record-overrides'].records = [{
    playerKey: 'Bob', levelKey: 'alpha', action: 'exclude', reason: 'Reviewed exclusion',
  }];
  const plan = buildPlan(context);
  assert.deepEqual(plan.report.errors, []);
  assert.ok(plan.report.warnings.some(e => e.code === 'SOLE_RECORD_FIRST_VICTOR' && e.key === pairKey('Alice', 'alpha')));
  context.config['record-policy'].singleRecordIsFirstVictor = false;
  assert.ok(buildPlan(context).report.errors.some(e => e.code === 'UNKNOWN_FIRST_VICTOR' && e.key === 'alpha'));
});

test('config schemas reject typos, unsafe numeric IDs, and embedded credentials', () => {
  assert.equal(configSchemas['record-policy'].safeParse({ ...fixture().config['record-policy'], rawFootagee: 'legacy-null' }).success, false);
  assert.equal(configSchemas['level-ids'].safeParse({ schemaVersion: 1, levels: { alpha: Number.MAX_SAFE_INTEGER + 1 } }).success, false);
  assert.equal(httpUrl.safeParse('https://user:secret@example.com').success, false);
  assert.equal(hash({ b: 2, a: 1 }), hash({ a: 1, b: 2 }));
});

test('metadata cache IDs are checked and explicit overrides take precedence', () => {
  const context = fixture();
  context.cache['101'] = { id: 101, description: 'Cached description', name: 'Cached name' };
  context.config['demon-overrides'].levels.alpha = { metadata: { description: 'Reviewed description' } };
  assert.equal(buildPlan(context).demons.find(d => d.level_id === 101)?.description, 'Reviewed description');
  context.cache['101'] = { id: 999 };
  assert.throws(() => buildPlan(context));
});

test('scoring and tie-breaking match Java endpoint and leaderboard conventions', () => {
  assert.equal(demonPoints(1), 323);
  assert.ok(Math.abs(demonPoints(20) - (322.2 * 0.945 ** 19 + 0.8)) < 1e-12);
  assert.ok(Math.abs(demonPoints(21) - (106.2 * 0.9882)) < 1e-12);
  assert.ok(Math.abs(demonPoints(400) - (106.2 * 0.9882 ** 380)) < 1e-12);
  assert.equal(demonPoints(401), 1);
  assert.equal(demonPoints(549), 1);
  assert.equal(javaCompareNames('ALICE', 'alice'), 0);
  assert.ok(javaCompareNames('Боби', 'Виктор') < 0);
  assert.ok(javaCompareUuid('ffffffff-ffff-ffff-ffff-ffffffffffff', '00000000-0000-0000-0000-000000000001') < 0);
});

test('Newgrounds placeholders use the fetched song ID without inventing official song URLs', () => {
  const context = fixture();
  context.cache['101'] = { id: 101, name: 'Alpha', song: {
    id: 945695, title: 'Track', artist: 'Artist', downloadUrl: '0', fromNewgrounds: true,
  } };
  const valid = buildPlan(context);
  assert.deepEqual(valid.report.errors, []);
  assert.equal(valid.demons.find(d => d.level_id === 101)?.music_url, 'https://www.newgrounds.com/audio/listen/945695');
  context.cache['101'] = { id: 101, song: { id: 1, downloadUrl: '0', fromNewgrounds: false } };
  const official = buildPlan(context);
  assert.deepEqual(official.report.errors, []);
  assert.equal(official.demons.find(d => d.level_id === 101)?.music_url, null);
});

test('empty descriptions remain unchanged and unknown music fields become null while official ID zero remains zero', () => {
  const context = fixture();
  delete context.config['demon-overrides'].defaults.musicId;
  delete context.config['demon-overrides'].defaults.musicUrl;
  context.config['demon-overrides'].defaults.description = '';
  let plan = buildPlan(context);
  assert.deepEqual(plan.report.errors, []);
  assert.ok(plan.demons.every(d => d.description === '' && d.music_id === null && d.music_url === null));
  context.cache['101'] = { id: 101, description: '  ', isDemon: false,
    song: { id: 0, title: 'Official track', artist: 'Artist', fromNewgrounds: false, downloadUrl: '0' } };
  plan = buildPlan(context);
  assert.deepEqual(plan.report.errors, []);
  assert.equal(plan.demons.find(d => d.level_id === 101)?.description, '  ');
  assert.equal(plan.demons.find(d => d.level_id === 101)?.music_id, 0);
  assert.equal(plan.demons.find(d => d.level_id === 101)?.music_url, null);
  context.config['demon-overrides'].levels.alpha = { metadata: { musicId: -1 } };
  assert.ok(buildPlan(context).report.errors.some(e => e.fields?.includes('musicId')));
});

test('excluding every record retains the level without inventing its first victor, and level exclusion removes its records', () => {
  const context = fixture();
  context.config['record-overrides'].records = ['Alice', 'Bob'].map(playerKey => ({
    playerKey, levelKey: 'alpha', action: 'exclude' as const, reason: 'First victor needs staff review',
  }));
  let plan = buildPlan(context);
  assert.deepEqual(plan.report.errors, []);
  const alpha = plan.demons.find(d => d.level_id === 101)!;
  assert.equal(plan.records.filter(r => r.demon_id === alpha.id).length, 0);
  assert.equal(plan.demons.length, 2);
  context.config['demon-overrides'].levels.beta = { metadata: {}, excludeReason: 'Administrator removed level' };
  plan = buildPlan(context);
  assert.deepEqual(plan.report.errors, []);
  assert.equal(plan.demons.length, 1);
  assert.equal(plan.records.length, 0);
  assert.equal(plan.demons[0]?.position, 1);
});

test('thumbnail metadata defaults to disabled and enabled overrides require a valid URL', () => {
  const context = fixture();
  const initial = buildPlan(context);
  assert.ok(initial.demons.every(d => d.override_thumbnail === null && d.override_thumbnail_enabled === false));
  context.config['demon-overrides'].defaults.overrideThumbnailEnabled = true;
  assert.ok(buildPlan(context).report.errors.some(e => e.fields?.includes('overrideThumbnail')));
  context.config['demon-overrides'].defaults.overrideThumbnail = 'https://example.com/image.png';
  assert.deepEqual(buildPlan(context).report.errors, []);
});

test('metadata fetch retries transient failures and rejects the wrong level ID', async () => {
  const context = fixture();
  context.config['metadata-policy'].retryDelayMs = 1;
  let attempts = 0;
  const fetcher: typeof fetch = async () => ++attempts === 1 ? new Response('', { status: 503 }) : Response.json({ id: 101, name: 'Alpha' });
  assert.deepEqual(await fetchMetadata(101, context, fetcher), { id: 101, name: 'Alpha' });
  assert.equal(attempts, 2);
  await assert.rejects(fetchMetadata(101, context, async () => Response.json({ id: 999 })));
  attempts = 0;
  await assert.rejects(fetchMetadata(101, context, async () => { attempts++; return new Response('', { status: 404 }); }), /HTTP 404/);
  assert.equal(attempts, 1);
});
