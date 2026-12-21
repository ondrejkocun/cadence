// Verzia aplikácie je na troch miestach (pom.xml, package.json, package-lock.json) a musí byť všade rovnaká.
//   npm run verzia                  skontroluje zhodu a záznam v CHANGELOG.md
//   npm run verzia -- 1.2.0         nastaví novú verziu a pripraví záznam v CHANGELOG.md
//   npm run verzia -- --poznamky    vypíše zmeny aktuálnej verzie (pre vydanie na GitHube)
//   npm run verzia -- --znacka v1.2.0   overí, že značka v gite zodpovedá verzii
import { readFileSync, writeFileSync } from 'node:fs';

const cesta = (s) => new URL('../../' + s, import.meta.url);
const citaj = (s) => readFileSync(cesta(s), 'utf8');
const POM = /(<artifactId>cadence<\/artifactId>\s*<version>)([^<]+)(<\/version>)/;
const SEMVER = /^\d+\.\d+\.\d+$/;
const koniec = (sprava) => { console.error(sprava); process.exit(1); };

const pom = citaj('backend/pom.xml');
const balik = JSON.parse(citaj('frontend/package.json'));
const zamok = JSON.parse(citaj('frontend/package-lock.json'));
const zmeny = citaj('CHANGELOG.md').replace(/\r\n/g, '\n');
const verzia = balik.version;
const [volba, hodnota] = process.argv.slice(2);

function poznamky(v) {
  const cast = zmeny.split(/^## /m).find((c) => c.startsWith(v + ' '));
  return cast?.slice(cast.indexOf('\n')).trim();
}

if (volba && SEMVER.test(volba)) {
  const cisla = (v) => v.split('.').map(Number);
  const [a, b] = [cisla(volba), cisla(verzia)];
  const i = a.findIndex((x, n) => x !== b[n]);
  if (i < 0 || a[i] < b[i]) koniec(`Nová verzia musí byť vyššia ako ${verzia}.`);
  balik.version = zamok.version = zamok.packages[''].version = volba;
  writeFileSync(cesta('backend/pom.xml'), pom.replace(POM, `$1${volba}$3`));
  writeFileSync(cesta('frontend/package.json'), JSON.stringify(balik, null, 2) + '\n');
  writeFileSync(cesta('frontend/package-lock.json'), JSON.stringify(zamok, null, 2) + '\n');
  if (!poznamky(volba)) {
    const dnes = new Date().toLocaleDateString('sv-SE');
    writeFileSync(cesta('CHANGELOG.md'), zmeny.replace(/^## /m, `## ${volba} – ${dnes}\n\n### Pridané\n- (doplňte)\n\n## `));
  }
  console.log(`Verzia ${verzia} → ${volba}. Doplňte zmeny v CHANGELOG.md.`);
} else {
  const v = { 'pom.xml': pom.match(POM)?.[2], 'package.json': verzia, 'package-lock.json': zamok.version, 'package-lock.json (balík)': zamok.packages[''].version };
  if (new Set(Object.values(v)).size !== 1 || !SEMVER.test(verzia)) koniec('Verzie sa nezhodujú: ' + JSON.stringify(v));
  if (!poznamky(verzia) || poznamky(verzia).includes('(doplňte)')) koniec(`V CHANGELOG.md chýbajú zmeny verzie ${verzia}.`);
  if (volba === '--znacka') {
    if (hodnota !== 'v' + verzia) koniec(`Značka ${hodnota} nezodpovedá verzii ${verzia}.`);
    console.log('Značka zodpovedá verzii.');
  } else if (volba === '--poznamky') console.log(poznamky(verzia));
  else if (volba) koniec('Neplatná verzia alebo voľba: ' + volba);
  else console.log(`Verzia ${verzia} je všade rovnaká.`);
}
