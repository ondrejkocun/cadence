/**
 * Jazyk rozhrania: slovenčina (predvolená) alebo voliteľne angličtina. Voľba sa ukladá v prehliadači.
 * Kľúčom prekladu je slovenský text – chýbajúci preklad sa zobrazí po slovensky.
 */
import { EN, VZORY } from './preklady/en';

export type Jazyk = 'sk' | 'en';
const KLUC = 'cadence.jazyk';

export const jazyk: Jazyk = localStorage.getItem(KLUC) === 'en' ? 'en' : 'sk';
export const LOKALIZACIA = jazyk === 'en' ? 'en-GB' : 'sk-SK';
document.documentElement.lang = jazyk;
if (jazyk === 'en') document.title = 'Cadence – cycling season planning';

type Arg = string | number | null | undefined;
const dosad = (s: string, arg: Arg[]) => (arg.length ? s.replace(/\{(\d+)\}/g, (_, i) => String(arg[Number(i)] ?? '')) : s);

/** Text rozhrania; {0}, {1}… sa nahradia argumentmi. */
export function t(sk: string, ...arg: Arg[]): string {
  return dosad(jazyk === 'en' ? EN[sk] ?? sk : sk, arg);
}

/** Text zo servera (popis tréningu, chybové hlásenie, história úprav) – presná zhoda alebo vzor s číslami. */
export function tr(text: string | null | undefined): string {
  if (!text || jazyk !== 'en') return text ?? '';
  if (EN[text]) return EN[text];
  for (const [vzor, preklad] of VZORY) {
    const m = text.match(vzor);
    if (m) return preklad(m);
  }
  return text;
}

export function nastavJazyk(j: Jazyk) {
  localStorage.setItem(KLUC, j);
  window.location.reload();
}
