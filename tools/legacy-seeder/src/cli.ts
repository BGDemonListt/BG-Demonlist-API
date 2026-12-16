import { resolve } from 'node:path';
import { parseArgs } from 'node:util';
import { canonical, readJson, toolRoot, writeJson, writeSchemas } from './config.ts';
import { enrich } from './enrich.ts';
import { buildPlan } from './plan.ts';
import { metadataAudit } from './metadata-audit.ts';
import { loadContext } from './source.ts';

async function main(): Promise<void> {
  const { positionals, values } = parseArgs({
    allowPositionals: true,
    options: {
      config: { type: 'string' }, source: { type: 'string' }, plan: { type: 'string' },
      refresh: { type: 'boolean', default: false }, help: { type: 'boolean', default: false },
    },
  });
  const command = positionals[0];
  if (values.help || !command) {
    console.log('Usage: node src/cli.ts <inspect|validate|enrich|plan|apply|verify|schemas> [--config DIR] [--source FILE] [--plan FILE] [--refresh]');
    return;
  }
  if (positionals.length !== 1 || !['inspect', 'validate', 'enrich', 'plan', 'apply', 'verify', 'schemas'].includes(command)) throw new Error('Unknown command or extra positional arguments; use --help');
  if (values.refresh && command !== 'enrich') throw new Error('--refresh is only supported by enrich');
  if (values.plan && !['apply', 'verify'].includes(command)) throw new Error('--plan is only supported by apply and verify');
  if (command === 'schemas') { await writeSchemas(); return; }
  const configDirectory = resolve(values.config ?? resolve(toolRoot, 'config'));
  const context = await loadContext(configDirectory, values.source);
  if (command === 'enrich') {
    const result = await enrich(context, values.refresh);
    console.log(JSON.stringify(result, null, 2));
    console.log('Metadata progress saved. No database connection was made.');
    const report = buildPlan(context).report;
    const output = resolve(configDirectory, context.config.source.outputDirectory);
    await writeJson(resolve(output, 'inspection-report.json'), report);
    await writeJson(resolve(output, 'metadata-audit.json'), metadataAudit(context, report));
    if (result.failed || result.pending || result.paused) process.exitCode = 2;
    return;
  }
  const plan = buildPlan(context);
  const output = resolve(configDirectory, context.config.source.outputDirectory);
  const save = async (name: string, data: unknown) => {
    const path = resolve(output, name);
    if (path === resolve(configDirectory, values.source ?? context.config.source.exportPath)) throw new Error('Output would overwrite the source export');
    await writeJson(path, data);
  };
  if (command === 'inspect') {
    await save('inspection-report.json', plan.report);
    await save('metadata-audit.json', metadataAudit(context, plan.report));
    await save('level-ids.template.json', {
      schemaVersion: 1,
      levels: Object.fromEntries(Object.keys(context.source.levels).sort().map(key => [key, null])),
    });
    console.log(JSON.stringify({ ...plan.report.counts, blockers: plan.report.errors.length, warnings: plan.report.warnings.length }, null, 2));
    console.log(`Report: ${resolve(output, 'inspection-report.json')}. No database connection was made.`);
    return;
  }
  if (['validate', 'plan'].includes(command)) {
    await save('validation-report.json', plan.report);
    if (plan.report.errors.length) throw new Error(`${plan.report.errors.length} unresolved issues; see ${resolve(output, 'validation-report.json')}`);
    if (command === 'plan') {
      await save('source-archive.json', context.rawSource);
      await save('import-plan.json', plan);
      console.log(`Plan written: ${resolve(output, 'import-plan.json')}. No database connection was made.`);
    } else console.log('All source/configuration checks passed. No database connection was made.');
    return;
  }
  if (!values.plan) throw new Error(`${command} requires --plan FILE; create and review a plan first`);
  const saved = await readJson(resolve(values.plan));
  if (canonical(saved) !== canonical(plan)) throw new Error('Saved plan differs from the current source, configs, metadata, or seeder; regenerate and review it');
  if (plan.report.errors.length) throw new Error('Resolve validation errors before database operations');
  const database = await import('./database.ts');
  if (command === 'apply') {
    const result = await database.apply(context, plan);
    console.log(`Import ${result}. Restart the API, wait for leaderboard repair, then run verify.`);
    await save('apply-result.json', { importId: plan.importId, planDigest: plan.planDigest, result });
  } else {
    await database.verify(context, plan);
    console.log('Imported rows, completion sets, points, hardest demons, and ranks verified.');
  }
}

main().catch((error: unknown) => {
  console.error(error instanceof Error ? error.message : 'Unexpected seeder failure');
  process.exitCode = 1;
});
