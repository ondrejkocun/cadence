// Overí, že každý text rozhrania t('…') má anglický preklad v src/preklady/en.ts (npm run preklady).
import { readdirSync, readFileSync } from 'node:fs';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';

const SRC = fileURLToPath(new URL('../src/', import.meta.url));
const subory = (d) => readdirSync(d, { withFileTypes: true })
  .flatMap((e) => (e.isDirectory() ? (e.name === 'preklady' || e.name === 'testy' ? [] : subory(join(d, e.name))) : [join(d, e.name)]));
const odescapuj = (s) => s.replace(/\\(.)/g, '$1');

const kluce = new Set();
for (const f of subory(SRC).filter((f) => /\.tsx?$/.test(f))) {
  for (const m of readFileSync(f, 'utf8').matchAll(/\bt\(\s*'((?:[^'\\]|\\.)*)'/g)) kluce.add(odescapuj(m[1]));
}
const en = readFileSync(join(SRC, 'preklady', 'en.ts'), 'utf8');
const preklady = new Set([...en.matchAll(/'((?:[^'\\]|\\.)*)'\s*:/g)].map((m) => odescapuj(m[1])));
const chybajuce = [...kluce].filter((k) => !preklady.has(k));
if (chybajuce.length) {
  console.error(`Chýba anglický preklad (${chybajuce.length}):\n` + chybajuce.map((k) => '  ' + JSON.stringify(k)).join('\n'));
  process.exit(1);
}
console.log(`Preklady sú úplné (${kluce.size} textov).`);
