/**
 * Svetlý / tmavý režim. Voľba sa ukladá v prehliadači; „systém“ sa riadi nastavením operačného systému
 * (prefers-color-scheme) a mení sa spolu s ním. Samotné farby sú CSS premenné v styles.css.
 */
export type RezimTemy = 'system' | 'svetla' | 'tmava';

const KLUC = 'cadence.tema';
const TMAVY_SYSTEM = window.matchMedia('(prefers-color-scheme: dark)');
const FARBA_LISTY = { svetla: '#18212b', tmava: '#0b1218' };

export function ulozenyRezim(): RezimTemy {
  const r = localStorage.getItem(KLUC);
  return r === 'svetla' || r === 'tmava' ? r : 'system';
}

export function skutocnaTema(rezim: RezimTemy = ulozenyRezim()): 'svetla' | 'tmava' {
  if (rezim !== 'system') return rezim;
  return TMAVY_SYSTEM.matches ? 'tmava' : 'svetla';
}

export function aplikujTemu(rezim: RezimTemy = ulozenyRezim()) {
  const tema = skutocnaTema(rezim);
  document.documentElement.dataset.tema = tema;
  document.querySelector('meta[name="theme-color"]')?.setAttribute('content', FARBA_LISTY[tema]);
}

export function nastavRezim(rezim: RezimTemy) {
  if (rezim === 'system') localStorage.removeItem(KLUC);
  else localStorage.setItem(KLUC, rezim);
  aplikujTemu(rezim);
}

// pri režime „systém“ reagovať na zmenu nastavenia OS za behu
TMAVY_SYSTEM.addEventListener('change', () => {
  if (ulozenyRezim() === 'system') aplikujTemu('system');
});
