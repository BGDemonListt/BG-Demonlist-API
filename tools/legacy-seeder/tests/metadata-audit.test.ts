import assert from 'node:assert/strict';
import test from 'node:test';
import { metadataAudit } from '../src/metadata-audit.ts';
import { buildPlan } from '../src/plan.ts';
import { fixture } from './fixture.ts';

test('audit separates fetched responses from missing database fields and flags name/category differences', () => {
  const context = fixture();
  delete context.config['demon-overrides'].defaults.description;
  context.cache['101'] = { id: 101, name: 'Renamed Alpha', isDemon: false, length: 'PLATFORMER' };
  const audit = metadataAudit(context, buildPlan(context).report);
  assert.equal(audit.summary.collected, 1);
  assert.equal(audit.summary.unprocessed, 1);
  assert.equal(audit.summary.levelsNeedingMetadata, 2);
  assert.equal(audit.summary.metadataFieldIssues.description, 2);
  assert.equal(audit.summary.metadataFieldIssues.levelPassword, undefined);
  assert.equal(audit.nameDifferences[0]?.levelKey, 'alpha');
  assert.equal(audit.unratedLevels[0]?.levelId, 101);
  assert.equal(audit.platformerLevels[0]?.levelId, 101);
  assert.deepEqual(audit.unprocessed, [{ levelKey: 'beta', levelId: 102 }]);
});

test('optional metadata gaps remain available to staff even on excluded levels; unrated levels are informational', () => {
  const context = fixture();
  context.cache['101'] = { id: 101, name: 'Alpha', description: '', isDemon: false,
    song: { id: 0, title: 'Official track', artist: 'Artist', downloadUrl: '0', fromNewgrounds: false } };
  context.config['demon-overrides'].levels.alpha = { metadata: {}, excludeReason: 'Administrator exclusion' };
  const plan = buildPlan(context);
  const audit = metadataAudit(context, plan.report);
  assert.deepEqual(plan.report.errors, []);
  assert.deepEqual(audit.metadataGaps, [{ levelKey: 'alpha', levelId: 101, included: false, fields: ['description', 'musicUrl'] }]);
  assert.equal(audit.summary.levelsNeedingMetadata, 0);
  assert.equal(audit.summary.reviewableFieldGaps.musicId, undefined);
  assert.equal(audit.unratedLevels.length, 1);
});

test('explicit title decisions resolve name differences while preserving API provenance', () => {
  const context = fixture();
  context.cache['101'] = { id: 101, name: 'API name' };
  context.config['demon-overrides'].levels.alpha = { metadata: { levelTitle: 'Inside joke' } };
  const plan = buildPlan(context);
  const audit = metadataAudit(context, plan.report);
  assert.equal(plan.demons.find(d => d.level_id === 101)?.level_title, 'Inside joke');
  assert.equal(audit.summary.nameDifferences, 0);
  assert.equal(audit.summary.approvedNameDifferences, 1);
  assert.equal(audit.approvedNameDifferences[0]?.apiName, 'API name');
  assert.equal(audit.approvedNameDifferences[0]?.importedName, 'Inside joke');
});

test('audit records canonical Newgrounds URLs derived from fetched song IDs', () => {
  const context = fixture();
  context.cache['101'] = { id: 101, name: 'Alpha', song: {
    id: 945695, title: 'Track', artist: 'Artist', downloadUrl: '0', fromNewgrounds: true,
  } };
  const audit = metadataAudit(context, buildPlan(context).report);
  assert.equal(audit.summary.derivedNewgroundsSongPages, 1);
  assert.equal(audit.songPageFallbacks[0]?.musicUrl, 'https://www.newgrounds.com/audio/listen/945695');
  assert.equal(audit.nameDifferences.length, 0);
});
