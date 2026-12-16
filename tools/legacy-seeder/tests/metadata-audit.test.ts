import assert from 'node:assert/strict';
import test from 'node:test';
import { metadataAudit } from '../src/metadata-audit.ts';
import { buildPlan } from '../src/plan.ts';
import { fixture } from './fixture.ts';

test('audit separates fetched responses from missing database fields and flags name/category differences', () => {
  const context = fixture();
  delete context.config['demon-overrides'].defaults.levelPassword;
  context.cache['101'] = { id: 101, name: 'Renamed Alpha', isDemon: false, length: 'PLATFORMER' };
  const audit = metadataAudit(context, buildPlan(context).report);
  assert.equal(audit.summary.collected, 1);
  assert.equal(audit.summary.unprocessed, 1);
  assert.equal(audit.summary.levelsNeedingMetadata, 2);
  assert.equal(audit.summary.metadataFieldIssues.levelPassword, 2);
  assert.equal(audit.nameDifferences[0]?.levelKey, 'alpha');
  assert.equal(audit.nonClassicDemons[0]?.levelId, 101);
  assert.deepEqual(audit.unprocessed, [{ levelKey: 'beta', levelId: 102 }]);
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
