import { z } from 'zod';
import { demonData, hash, httpUrl, region } from './config.ts';
import { normalize, pairKey, stableUuid } from './source.ts';
import type { Context, Fingerprints } from './source.ts';

export type Issue = { code: string; key: string; message: string; fields?: string[] };
export type Row = Record<string, string | number | boolean | null>;
export type Plan = {
  schemaVersion: 1;
  importId: string;
  inputDigest: string;
  fingerprints: Fingerprints;
  planDigest: string;
  demons: Row[];
  players: Row[];
  records: Row[];
  report: {
    counts: Record<string, number>;
    errors: Issue[];
    warnings: Issue[];
    exclusions: Issue[];
    levelOrder: { levelKey: string; originalPosition: number; position: number }[];
  };
};
type Candidate = {
  playerKey: string; levelKey: string; videos: Set<string>; firsts: Set<boolean>;
  orders: Set<number>; origins: string[];
};
const own = (value: object, key: string) => Object.hasOwn(value, key);
export function normalizeVideo(value: string): string {
  const trimmed = value.trim();
  return /^(www\.)?(youtube\.com|youtu\.be)\//i.test(trimmed) ? `https://${trimmed}` : trimmed;
}
export function demonPoints(position: number, total: number): number {
  if (position < 1 || total < position) throw new Error('Invalid demon position');
  return position === 1 || total === 1 ? 323 : 1 + 322 * Math.exp(-Math.log(322) / (total - 1) * (position - 1));
}

export function metadataFromResponse(value: unknown, expectedId: number): Record<string, unknown> {
  const response = z.object({ id: z.literal(expectedId) }).passthrough().parse(value);
  const song = response.song == null ? {} : z.record(z.string(), z.unknown()).parse(response.song);
  const optional = (key: string, item: unknown) => item == null ? {} : { [key]: item };
  const downloadUrl = httpUrl.max(255).safeParse(song.downloadUrl);
  const songId = z.number().int().positive().max(Number.MAX_SAFE_INTEGER).safeParse(song.id);
  // The backend accepts a song page URL; the proxy sometimes returns "0" for unavailable downloads.
  const musicUrl = downloadUrl.success ? downloadUrl.data
    : song.fromNewgrounds === true && songId.success
      ? `https://www.newgrounds.com/audio/listen/${songId.data}` : song.downloadUrl;
  return {
    ...optional('levelTitle', response.name), ...optional('creatorName', response.creatorName),
    ...optional('creatorId', response.creatorPlayerId), ...optional('description', response.description),
    ...optional('levelPassword', response.levelPassword),
    ...optional('musicName', song.title), ...optional('musicId', song.id),
    ...optional('musicCreatorName', song.artist), ...optional('musicUrl', musicUrl),
    ...optional('difficulty', response.demonDifficulty), ...optional('length', response.length),
    ...optional('gameVersion', response.gameVersion),
  };
}

export function buildPlan(context: Context): Plan {
  const { config, source } = context;
  const errors: Issue[] = [], warnings: Issue[] = [], exclusions: Issue[] = [];
  const add = (code: string, key: string, message: string, fields?: string[]) =>
    errors.push({ code, key, message, ...(fields ? { fields } : {}) });
  const namespace = config['import-policy'].uuidNamespace;
  const uuid = (kind: string, ...keys: string[]) => stableUuid(namespace, [config['import-policy'].importId, kind, ...keys]);
  const baseTime = config['import-policy'].syntheticTimestamp;
  const baseRow = (id: string, time = baseTime): Row => ({ id, created_at: time, updated_at: time, deleted_at: null });
  const aliases = config['player-aliases'].aliases;
  const foldedPlayers = new Map<string, Set<string>>();
  for (const [key, value] of Object.entries(source.users)) {
    for (const name of [key, value.name ?? key]) {
      const folded = normalize(name);
      if (!foldedPlayers.has(folded)) foldedPlayers.set(folded, new Set());
      foldedPlayers.get(folded)?.add(key);
    }
  }
  for (const [key, alias] of Object.entries(aliases)) {
    if (!own(source.users, alias.playerKey)) add('UNKNOWN_ALIAS_TARGET', key, `Unknown player ${alias.playerKey}`);
    if (own(aliases, alias.playerKey) && aliases[alias.playerKey]?.playerKey !== alias.playerKey) {
      add('ALIAS_CHAIN', key, 'Point aliases directly to their final player key');
    }
  }
  const resolvePlayer = (key: string, reference: boolean): string | undefined => {
    const alias = aliases[key];
    if (alias) return own(source.users, alias.playerKey) ? alias.playerKey : undefined;
    const matches = foldedPlayers.get(normalize(key));
    if (reference && matches && matches.size > 1) {
      add('AMBIGUOUS_PLAYER', key, 'Add an explicit player-aliases.json entry; case variants are distinct');
      return;
    }
    if (own(source.users, key)) return key;
    if (matches?.size === 1) return [...matches][0];
    add('UNKNOWN_PLAYER', key, 'No unique legacy player matches this reference');
  };
  const foldedLevels = new Map<string, Set<string>>();
  for (const [key, value] of Object.entries(source.levels)) {
    for (const name of [key, value.name]) {
      const folded = normalize(name);
      if (!foldedLevels.has(folded)) foldedLevels.set(folded, new Set());
      foldedLevels.get(folded)?.add(key);
    }
  }
  const resolveLevel = (key: string, recordKey: string): string | undefined => {
    if (own(source.levels, key)) return key;
    const matches = foldedLevels.get(normalize(key));
    if (matches?.size === 1) return [...matches][0];
    add('UNKNOWN_LEVEL', recordKey, `Restore source level ${key} or explicitly exclude this orphan record`);
  };
  const checkKeys = (name: string, keys: string[], allowed: object) => {
    for (const key of keys) if (!own(allowed, key)) add('UNKNOWN_CONFIG_KEY', key, `Unknown source key in ${name}`);
  };
  checkKeys('level-ids.json', Object.keys(config['level-ids'].levels), source.levels);
  checkKeys('demon-overrides.json', Object.keys(config['demon-overrides'].levels), source.levels);
  checkKeys('player-overrides.json', Object.keys(config['player-overrides'].players), source.users);

  const playerMap = new Map<string, Row>();
  for (const [sourceKey, value] of Object.entries(source.users)) {
    const key = resolvePlayer(sourceKey, false);
    if (!key || key !== sourceKey) continue;
    const override = config['player-overrides'].players[key];
    if (override?.excludeReason) {
      exclusions.push({ code: 'PLAYER_EXCLUDED', key, message: override.excludeReason });
      continue;
    }
    const name = override?.name ?? value.name ?? key;
    const regionCode = override && own(override, 'region') ? override.region
      : value.province === undefined ? null : config.regions.codes[value.province];
    if (regionCode === undefined) add('UNKNOWN_REGION', key, `Map province ${value.province} in regions.json`);
    const parsed = z.object({ name: z.string().trim().min(2).max(255), region: region.nullable() })
      .safeParse({ name, region: regionCode });
    if (!parsed.success) { add('INVALID_PLAYER', key, z.prettifyError(parsed.error)); continue; }
    playerMap.set(key, {
      ...baseRow(uuid('player', key)), name: parsed.data.name, region: parsed.data.region,
      points: 0, rank: null, hardest_demon_id: null,
    });
  }

  const orderedLevels = Object.entries(source.levels)
    .filter(([key]) => {
      const reason = config['demon-overrides'].levels[key]?.excludeReason;
      if (reason) exclusions.push({ code: 'LEVEL_EXCLUDED', key, message: reason });
      return !reason;
    }).sort(([a, x], [b, y]) =>
      (config['demon-overrides'].levels[a]?.position ?? x.pos) -
      (config['demon-overrides'].levels[b]?.position ?? y.pos) || (a < b ? -1 : a > b ? 1 : 0));
  if (orderedLevels.length === 0) add('EMPTY_IMPORT', 'levels', 'At least one included level is required');
  const demons: Row[] = [];
  const usedIds = new Set<number>(), usedPositions = new Set<number>();
  const levelOrder: Plan['report']['levelOrder'] = [];
  const includedLevels = new Set(orderedLevels.map(([key]) => key));
  for (const [index, [key, value]] of orderedLevels.entries()) {
    const position = index + 1;
    levelOrder.push({ levelKey: key, originalPosition: value.pos, position });
    const requested = config['demon-overrides'].levels[key]?.position ?? value.pos;
    if (usedPositions.has(requested)) add('DUPLICATE_POSITION', key, `Duplicate ordering position ${requested}`);
    usedPositions.add(requested);
    const levelId = config['level-ids'].levels[key];
    if (levelId == null) { add('MISSING_LEVEL_ID', key, 'Fill in level-ids.json'); continue; }
    if (usedIds.has(levelId)) add('DUPLICATE_LEVEL_ID', key, `Level ID ${levelId} is already mapped`);
    usedIds.add(levelId);
    let cached: Record<string, unknown> = {};
    if (own(context.cache, String(levelId))) {
      cached = metadataFromResponse(context.cache[String(levelId)], levelId);
    }
    const data = demonData.safeParse({
      levelTitle: value.name, creatorName: value.creator, youtubeUrl: normalizeVideo(value.video) || null,
      levelPassword: null,
      overrideThumbnail: null, overrideThumbnailEnabled: false,
      length: null, durationLabel: null, gameVersion: null,
      ...config['demon-overrides'].defaults, ...cached,
      ...config['demon-overrides'].levels[key]?.metadata,
    });
    if (!data.success) {
      add('MISSING_OR_INVALID_METADATA', key, z.prettifyError(data.error),
        [...new Set(data.error.issues.map(issue => issue.path.join('.')))]);
      continue;
    }
    demons.push({
      ...baseRow(uuid('demon', key)), level_id: levelId, position, points: demonPoints(position, orderedLevels.length),
      ...Object.fromEntries(Object.entries(data.data).map(([field, item]) => [field.replace(/[A-Z]/g, c => `_${c.toLowerCase()}`), item])),
    });
  }

  const overrides = new Map(config['record-overrides'].records.map(item => [pairKey(item.playerKey, item.levelKey), item]));
  if (overrides.size !== config['record-overrides'].records.length) add('DUPLICATE_RECORD_OVERRIDE', 'records', 'Each pair may have one override');
  const consumedOverrides = new Set<string>();
  const candidates = new Map<string, Candidate>();
  const collect = (playerKey: string, levelKey: string, data: { video?: string | undefined; first?: boolean | undefined; order?: number }, origin: string) => {
    const rawKey = pairKey(playerKey, levelKey);
    const rawOverride = overrides.get(rawKey);
    if (rawOverride?.action === 'exclude') {
      consumedOverrides.add(rawKey);
      exclusions.push({ code: 'RECORD_EXCLUDED', key: rawKey, message: rawOverride.reason });
      return;
    }
    const player = resolvePlayer(playerKey, origin === 'levels');
    const level = resolveLevel(levelKey, rawKey);
    if (!player || !level) return;
    if (!playerMap.has(player) || !includedLevels.has(level)) return;
    const key = pairKey(player, level);
    const existing = candidates.get(key) ?? {
      playerKey: player, levelKey: level, videos: new Set<string>(), firsts: new Set<boolean>(),
      orders: new Set<number>(), origins: [],
    };
    if (data.video?.trim()) existing.videos.add(normalizeVideo(data.video));
    if (data.first !== undefined) existing.firsts.add(data.first);
    if (data.order !== undefined) existing.orders.add(data.order);
    existing.origins.push(`${origin}:${rawKey}`);
    candidates.set(key, existing);
  };
  for (const [levelKey, level] of Object.entries(source.levels)) {
    if (!includedLevels.has(levelKey)) continue;
    for (const [key, record] of Object.entries(level.records)) {
      collect(key, levelKey, { video: record.video, order: record.recordNum }, 'levels');
    }
  }
  for (const [playerKey, player] of Object.entries(source.users)) {
    for (const [levelKey, record] of Object.entries(player.records)) collect(playerKey, levelKey, record, 'users');
  }
  const recordsByLevel = new Map<string, { row: Row; key: string; first: boolean | undefined; order: number | undefined }[]>();
  for (const [key, candidate] of candidates) {
    const override = overrides.get(key);
    if (override) consumedOverrides.add(key);
    if (override?.action === 'exclude') {
      exclusions.push({ code: 'RECORD_EXCLUDED', key, message: override.reason });
      continue;
    }
    if (candidate.videos.size > 1 && override?.youtubeUrl == null) add('CONFLICTING_VIDEO', key, `Resolve videos: ${JSON.stringify([...candidate.videos])}`);
    if (candidate.firsts.size > 1 && override?.first === undefined) add('CONFLICTING_FIRST_FLAG', key, 'Resolve differing first-victor flags');
    if (candidate.orders.size > 1 && override?.order === undefined) add('CONFLICTING_RECORD_ORDER', key, 'Resolve differing record numbers');
    const video = override && own(override, 'youtubeUrl') ? override.youtubeUrl : [...candidate.videos][0];
    if (!httpUrl.max(255).safeParse(video).success) add('INVALID_RECORD_VIDEO', key, 'Supply a valid evidence URL or explicitly exclude this record');
    const raw = override?.rawFootageUrl ?? null;
    if (raw === null && config['record-policy'].rawFootage === 'require') add('MISSING_RAW_FOOTAGE', key, 'Supply rawFootageUrl in record-overrides.json');
    const demonId = uuid('demon', candidate.levelKey);
    const group = recordsByLevel.get(candidate.levelKey) ?? [];
    group.push({
      key, first: override?.first ?? [...candidate.firsts][0], order: override?.order ?? [...candidate.orders][0],
      row: {
        ...baseRow(uuid('record', candidate.playerKey, candidate.levelKey)), demon_id: demonId,
        holder_id: uuid('player', candidate.playerKey), progress: config['record-policy'].progress,
        status: config['record-policy'].status, youtube_url: video ?? null, raw_footage_url: raw,
        legacy_imported: true,
        description: `Imported from ${config['import-policy'].importId}. Timestamp is synthetic legacy ordering, not a completion date.`,
      },
    });
    recordsByLevel.set(candidate.levelKey, group);
  }
  for (const key of overrides.keys()) if (!consumedOverrides.has(key)) add('UNUSED_RECORD_OVERRIDE', key, 'Use canonical player/level keys; exclusion keys may reference orphan source records');
  const records: Row[] = [];
  for (const [levelKey, group] of recordsByLevel) {
    const firsts = group.filter(item => item.first === true);
    const zeroes = group.filter(item => item.order === 0);
    let first = firsts[0];
    if (firsts.length > 1) add('MULTIPLE_FIRST_VICTORS', levelKey, 'Resolve first flags in record-overrides.json');
    if (firsts.length === 0) {
      if (group.length === 1 && config['record-policy'].singleRecordIsFirstVictor) {
        first = group[0];
        if (first) {
          first.first = true;
          warnings.push({
            code: 'SOLE_RECORD_FIRST_VICTOR', key: first.key,
            message: 'Marked the only imported accepted completion as first victor',
          });
        }
      } else if (zeroes.length === 1 && zeroes[0]?.first === undefined) first = zeroes[0];
      else add('UNKNOWN_FIRST_VICTOR', levelKey, 'Set exactly one first=true record override');
    } else if (zeroes.length === 1 && first?.key !== zeroes[0]?.key) {
      add('FIRST_ORDER_DISAGREEMENT', levelKey, 'First flag disagrees with recordNum=0; explicitly correct first/order');
    }
    group.sort((a, b) => Number(b === first) - Number(a === first) ||
      (a.order ?? Number.MAX_SAFE_INTEGER) - (b.order ?? Number.MAX_SAFE_INTEGER) ||
      (a.key < b.key ? -1 : a.key > b.key ? 1 : 0));
    const orders = group.map(item => item.order).filter(item => item !== undefined);
    if (new Set(orders).size !== orders.length) warnings.push({ code: 'TIED_RECORD_NUMBERS', key: levelKey, message: 'Ties use canonical source keys after the resolved first victor' });
    group.forEach((item, index) => {
      const time = new Date(Date.parse(baseTime) + index).toISOString();
      records.push({ ...item.row, created_at: time, updated_at: time });
    });
  }
  const unique = (items: Issue[]) => [...new Map(items.map(item => [JSON.stringify(item), item])).values()];
  const report: Plan['report'] = {
    counts: {
      sourceLevels: Object.keys(source.levels).length, sourcePlayers: Object.keys(source.users).length,
      levelBranchRecords: Object.values(source.levels).reduce((n, value) => n + Object.keys(value.records).length, 0),
      userBranchRecords: Object.values(source.users).reduce((n, value) => n + Object.keys(value.records).length, 0),
      demons: demons.length, players: playerMap.size, records: records.length,
    },
    errors: unique(errors), warnings: unique(warnings), exclusions: unique(exclusions), levelOrder,
  };
  const body = {
    schemaVersion: 1 as const, importId: config['import-policy'].importId,
    inputDigest: context.inputDigest, fingerprints: context.fingerprints,
    demons, players: [...playerMap.values()], records, report,
  };
  return { ...body, planDigest: hash(body) };
}
