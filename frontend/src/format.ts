import type { Disciplina, Priorita, StavJednotky, TypJednotky, TypObdobia } from './api';
import { LOKALIZACIA, jazyk, t } from './jazyk';

export const DNI = [t('Pondelok'), t('Utorok'), t('Streda'), t('Štvrtok'), t('Piatok'), t('Sobota'), t('Nedeľa')];
export const DNI_SKRATKY = [t('Po'), t('Ut'), t('St'), t('Št'), t('Pi'), t('So'), t('Ne')];
export const MESIACE = [t('január'), t('február'), t('marec'), t('apríl'), t('máj'), t('jún'), t('júl'), t('august'), t('september'), t('október'), t('november'), t('december')];

export const OBDOBIA: Record<TypObdobia, string> = {
  ZAKLADNE: t('Základné'), BUDOVANIE: t('Budovanie'), VRCHOL: t('Vrchol'), REGENERACIA: t('Regenerácia'),
};
export const TYPY: Record<TypJednotky, string> = {
  VYTRVALOST: t('Vytrvalosť'), DLHA_JAZDA: t('Dlhá jazda'), TEMPO: t('Tempo'), INTERVALY: t('Intervaly'), SILA: t('Sila'),
  REGENERACIA: t('Regenerácia'), AKTIVACIA: t('Aktivácia'), PRETEKY: t('Preteky'),
};
export const STAVY: Record<StavJednotky, string> = {
  NAPLANOVANA: t('naplánovaná'), UPRAVENA: t('upravená'), ABSOLVOVANA: t('absolvovaná'), CIASTOCNE: t('čiastočne absolvovaná'),
  VYNECHANA: t('vynechaná'), VYHODNOTENA: t('absolvovaná'), ZRUSENA: t('zrušená'),
};
export const DISCIPLINY: Record<Disciplina, string> = {
  CESTA: t('Cestné preteky'), CASOVKA: t('Časovka'), KRITERIUM: t('Kritérium'), XCO: t('XCO (horské kolo)'), XCM: t('XCM (maratón)'),
  GRAVEL: t('Gravel'), CX: t('Cyklokros'),
};
export const PRIORITY: Record<Priorita, string> = {
  A: t('hlavné preteky – plán smeruje k vrcholu formy'),
  B: t('dôležité preteky – krátke odľahčenie pred nimi'),
  C: t('tréningové preteky – bez zmeny plánu'),
};

/** ISO dátum v miestnom čase. */
export function iso(d: Date): string {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}
export function zIso(s: string): Date {
  const [r, m, d] = s.slice(0, 10).split('-').map(Number);
  return new Date(r, m - 1, d);
}
export function pridajDni(d: Date, n: number): Date {
  const x = new Date(d);
  x.setDate(x.getDate() + n);
  return x;
}
export function pondelok(d: Date): Date {
  return pridajDni(d, -((d.getDay() + 6) % 7));
}
export function datum(s: string | null | undefined): string {
  if (!s) return '–';
  const d = zIso(s);
  return jazyk === 'en' ? `${d.getDate()} ${MESIACE[d.getMonth()].slice(0, 3)} ${d.getFullYear()}` : `${d.getDate()}. ${d.getMonth() + 1}. ${d.getFullYear()}`;
}
export function datumKratko(s: string): string {
  const d = zIso(s);
  return jazyk === 'en' ? `${d.getDate()} ${MESIACE[d.getMonth()].slice(0, 3)}` : `${d.getDate()}. ${d.getMonth() + 1}.`;
}
export function denVTyzdni(s: string): string {
  return DNI[(zIso(s).getDay() + 6) % 7];
}
export function cas(s: string): string {
  return s.slice(11, 16);
}
export function trvanie(sekundy: number): string {
  const spolu = Math.round(sekundy / 60); // najprv zaokrúhliť na minúty, inak 2 h 59,6 min → „2 h 60 min“
  const h = Math.floor(spolu / 60);
  const m = spolu % 60;
  return h > 0 ? `${h} h ${String(m).padStart(2, '0')} min` : `${m} min`;
}
export function minuty(min: number): string {
  return trvanie(min * 60);
}
export function cislo(n: number | null | undefined, miesta = 0): string {
  if (n === null || n === undefined) return '–';
  return n.toLocaleString(LOKALIZACIA, { minimumFractionDigits: miesta, maximumFractionDigits: miesta });
}
export function znamienko(n: number | null | undefined, miesta = 1): string {
  if (n === null || n === undefined) return '';
  return (n > 0 ? '+' : n < 0 ? '−' : '±') + cislo(Math.abs(n), miesta);
}
/** Slovný popis formy TSB. */
export function popisFormy(tsb: number): string {
  if (tsb > 25) return t('odpočinutý – vhodné na preteky, kondícia klesá');
  if (tsb > 5) return t('čerstvý – pripravený na preteky');
  if (tsb > -10) return t('neutrálna – optimálny tréning');
  if (tsb > -30) return t('produktívna únava');
  return t('vysoká únava – zvážte odpočinok');
}

export const SPORTY: Record<'CYKLISTIKA' | 'BEH' | 'POSILNOVNA' | 'INE', string> = {
  CYKLISTIKA: t('Cyklistika'), BEH: t('Beh'), POSILNOVNA: t('Posilňovňa'), INE: t('Iný šport'),
};
export const ZDROJE_AKTIVITY: Record<'MANUALNE' | 'SUBOR' | 'SYNCHRONIZACIA', string> = {
  MANUALNE: t('Ručne'), SUBOR: t('Súbor'), SYNCHRONIZACIA: t('Synchronizácia'),
};
