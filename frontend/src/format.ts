import type { Disciplina, Priorita, StavJednotky, TypJednotky, TypObdobia } from './api';

export const DNI = ['Pondelok', 'Utorok', 'Streda', 'Štvrtok', 'Piatok', 'Sobota', 'Nedeľa'];
export const DNI_SKRATKY = ['Po', 'Ut', 'St', 'Št', 'Pi', 'So', 'Ne'];
export const MESIACE = ['január', 'február', 'marec', 'apríl', 'máj', 'jún', 'júl', 'august', 'september', 'október', 'november', 'december'];

export const OBDOBIA: Record<TypObdobia, string> = {
  ZAKLADNE: 'Základné', BUDOVANIE: 'Budovanie', VRCHOL: 'Vrchol', REGENERACIA: 'Regenerácia',
};
export const TYPY: Record<TypJednotky, string> = {
  VYTRVALOST: 'Vytrvalosť', DLHA_JAZDA: 'Dlhá jazda', TEMPO: 'Tempo', INTERVALY: 'Intervaly', SILA: 'Sila',
  REGENERACIA: 'Regenerácia', AKTIVACIA: 'Aktivácia', PRETEKY: 'Preteky',
};
export const STAVY: Record<StavJednotky, string> = {
  NAPLANOVANA: 'naplánovaná', UPRAVENA: 'upravená', ABSOLVOVANA: 'absolvovaná', CIASTOCNE: 'čiastočne absolvovaná',
  VYNECHANA: 'vynechaná', VYHODNOTENA: 'absolvovaná', ZRUSENA: 'zrušená',
};
export const DISCIPLINY: Record<Disciplina, string> = {
  CESTA: 'Cestné preteky', CASOVKA: 'Časovka', KRITERIUM: 'Kritérium', XCO: 'XCO (horské kolo)', XCM: 'XCM (maratón)',
  GRAVEL: 'Gravel', CX: 'Cyklokros',
};
export const PRIORITY: Record<Priorita, string> = {
  A: 'hlavné preteky – plán smeruje k vrcholu formy',
  B: 'dôležité preteky – krátke odľahčenie pred nimi',
  C: 'tréningové preteky – bez zmeny plánu',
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
  return `${d.getDate()}. ${d.getMonth() + 1}. ${d.getFullYear()}`;
}
export function datumKratko(s: string): string {
  const d = zIso(s);
  return `${d.getDate()}. ${d.getMonth() + 1}.`;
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
  return n.toLocaleString('sk-SK', { minimumFractionDigits: miesta, maximumFractionDigits: miesta });
}
export function znamienko(n: number | null | undefined, miesta = 1): string {
  if (n === null || n === undefined) return '';
  return (n > 0 ? '+' : n < 0 ? '−' : '±') + cislo(Math.abs(n), miesta);
}
/** Slovný popis formy TSB. */
export function popisFormy(tsb: number): string {
  if (tsb > 25) return 'odpočinutý – vhodné na preteky, kondícia klesá';
  if (tsb > 5) return 'čerstvý – pripravený na preteky';
  if (tsb > -10) return 'neutrálna – optimálny tréning';
  if (tsb > -30) return 'produktívna únava';
  return 'vysoká únava – zvážte odpočinok';
}

export const SPORTY: Record<'CYKLISTIKA' | 'BEH' | 'POSILNOVNA' | 'INE', string> = {
  CYKLISTIKA: 'Cyklistika', BEH: 'Beh', POSILNOVNA: 'Posilňovňa', INE: 'Iný šport',
};
export const ZDROJE_AKTIVITY: Record<'MANUALNE' | 'SUBOR' | 'SYNCHRONIZACIA', string> = {
  MANUALNE: 'Ručne', SUBOR: 'Súbor', SYNCHRONIZACIA: 'Synchronizácia',
};
