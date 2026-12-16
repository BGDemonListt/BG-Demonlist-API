import { z } from 'zod';
import { httpUrl } from './config.ts';
import { metadataFromResponse } from './plan.ts';
import type { Plan } from './plan.ts';
import { normalize } from './source.ts';
import type { Context } from './source.ts';

const payload = z.object({ id: z.number(), name: z.string() }).passthrough();
const baseName = (name: string) => normalize(name.replace(/\s*\([^()]+\)\s*$/, ''));

export function metadataAudit(context: Context, report: Plan['report']) {
  const fieldCounts: Record<string, number> = {};
  const metadataIssues = report.errors.filter(issue => issue.code === 'MISSING_OR_INVALID_METADATA');
  for (const issue of metadataIssues) {
    for (const field of issue.fields ?? []) fieldCounts[field] = (fieldCounts[field] ?? 0) + 1;
  }
  const nameDifferences: { levelKey: string; levelId: number; sourceName: string; apiName: string }[] = [];
  const approvedNameDifferences: {
    levelKey: string; levelId: number; sourceName: string; apiName: string; importedName: string;
  }[] = [];
  const nonClassicDemons: { levelKey: string; levelId: number; isDemon: unknown; length: unknown }[] = [];
  const songPageFallbacks: { levelKey: string; levelId: number; musicUrl: string }[] = [];
  let collected = 0;
  const unprocessed: { levelKey: string; levelId: number | null }[] = [];
  for (const [levelKey, levelId] of Object.entries(context.config['level-ids'].levels)) {
    if (context.config['demon-overrides'].levels[levelKey]?.excludeReason) continue;
    const parsed = payload.safeParse(levelId === null ? undefined : context.cache[String(levelId)]);
    if (levelId === null || !parsed.success || parsed.data.id !== levelId) {
      unprocessed.push({ levelKey, levelId });
      continue;
    }
    collected++;
    const source = context.source.levels[levelKey];
    const data = parsed.data;
    if (source && baseName(source.name) !== baseName(data.name)) {
      const difference = { levelKey, levelId, sourceName: source.name, apiName: data.name };
      const curatedTitle = context.config['demon-overrides'].levels[levelKey]?.metadata.levelTitle;
      if (curatedTitle !== undefined) approvedNameDifferences.push({ ...difference, importedName: curatedTitle });
      else nameDifferences.push(difference);
    }
    if (data.isDemon === false || data.length === 'PLATFORMER') {
      nonClassicDemons.push({ levelKey, levelId, isDemon: data.isDemon ?? null, length: data.length ?? null });
    }
    const song = z.record(z.string(), z.unknown()).safeParse(data.song);
    const projected = metadataFromResponse(data, levelId);
    if (song.success && song.data.fromNewgrounds === true && !httpUrl.max(255).safeParse(song.data.downloadUrl).success
        && typeof projected.musicUrl === 'string') {
      songPageFallbacks.push({ levelKey, levelId, musicUrl: projected.musicUrl });
    }
  }
  return {
    schemaVersion: 1, updatedAt: new Date().toISOString(), apiBaseUrl: context.config['metadata-policy'].apiBaseUrl,
    summary: {
      sourceLevels: Object.keys(context.source.levels).length, collected, unprocessed: unprocessed.length,
      levelsNeedingMetadata: metadataIssues.length, metadataFieldIssues: fieldCounts,
      nameDifferences: nameDifferences.length, approvedNameDifferences: approvedNameDifferences.length,
      inferredFirstVictors: report.warnings.filter(issue => issue.code === 'SOLE_RECORD_FIRST_VICTOR').length,
      nonClassicDemons: nonClassicDemons.length,
      derivedNewgroundsSongPages: songPageFallbacks.length,
    },
    passwordAvailability: 'Level passwords are optional; values absent from the GD proxy are stored as null.',
    metadataIssues, unprocessed, nameDifferences, approvedNameDifferences, nonClassicDemons, songPageFallbacks,
    inferredFirstVictors: report.warnings.filter(issue => issue.code === 'SOLE_RECORD_FIRST_VICTOR'),
    recordIssues: report.errors.filter(issue => !['MISSING_OR_INVALID_METADATA', 'MISSING_LEVEL_ID'].includes(issue.code)),
    exclusions: report.exclusions,
  };
}
