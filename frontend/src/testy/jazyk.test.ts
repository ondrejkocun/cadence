import { afterEach, describe, expect, it, vi } from 'vitest';
import { EN } from '../preklady/en';

/** Modul jazyka si jazyk prečíta pri načítaní – pre každý jazyk sa načíta znova. */
async function jazyk(j: 'sk' | 'en') {
  localStorage.setItem('cadence.jazyk', j);
  vi.resetModules();
  return import('../jazyk');
}

afterEach(() => localStorage.clear());

describe('preklad rozhrania', () => {
  it('predvolená je slovenčina, aj keď je prehliadač po anglicky', async () => {
    localStorage.clear();
    vi.resetModules();
    const { jazyk: j, t } = await import('../jazyk');
    expect(j).toBe('sk');
    expect(t('Sezóna {0}', 2027)).toBe('Sezóna 2027');
    expect(document.documentElement.lang).toBe('sk');
  });

  it('angličtina s dosadením argumentov a slovenčinou pre chýbajúci preklad', async () => {
    const { t } = await jazyk('en');
    expect(t('Plán {0} TSS, skutočnosť {1} TSS ({2} %)', 300, 250, 83)).toBe('Plan 300 TSS, actual 250 TSS (83 %)');
    expect(t('Text, ktorý nemá preklad')).toBe('Text, ktorý nemá preklad');
    expect(document.documentElement.lang).toBe('en');
  });

  it('každý preklad má rovnaké zástupné symboly {0}, {1}… ako slovenský text', () => {
    const symboly = (s: string) => (s.match(/\{\d+\}/g) ?? []).sort().join();
    for (const [sk, en] of Object.entries(EN)) {
      expect(en.trim(), sk).not.toBe('');
      expect(symboly(en), sk).toBe(symboly(sk));
    }
  });
});

describe('preklad textov zo servera', () => {
  it('v slovenčine sa texty nemenia', async () => {
    const { tr } = await jazyk('sk');
    expect(tr('Vytrvalostná jazda v Z2')).toBe('Vytrvalostná jazda v Z2');
    expect(tr(null)).toBe('');
  });

  it.each([
    ['Vytrvalostná jazda v Z2', 'Endurance ride in Z2'],
    ['Plán od 12. 12. prepočítaný – obdobia, preteky, aktivácia a regenerácia (tréningov: 140 → 143)',
      'Plan from 12 Dec recalculated – periods, races, activation and recovery (workouts: 140 → 143)'],
    ['presunuté preteky Zimný okruh (B, 27. 12. 2026), pôvodne 20. 12. 2026', 'race moved: Zimný okruh (B, 27 Dec 2026), originally 20 Dec 2026'],
    ['Intervaly 3 × 10 min (prah): presunuté z 3. 12. na 5. 12. namiesto „Regeneračná jazda v Z1“',
      'Intervals 3 × 10 min (threshold): moved from 3 Dec to 5 Dec instead of “Recovery ride in Z1”'],
    ['14. 12.: Vytrvalostná jazda v Z2 90 min, IF 0,65 → Tempo 2 × 20 min v Z3 60 min, IF 0,78',
      '14 Dec: Endurance ride in Z2 90 min, IF 0.65 → Tempo 2 × 20 min in Z3 60 min, IF 0.78'],
    ['záťaž za 7 dní 200 TSS oproti plánu 350 (-43 %), forma +12 – tréningy sú mierne náročnejšie',
      'load over 7 days 200 TSS vs plan 350 (-43 %), form +12 – workouts are slightly harder'],
    ['Príliš veľa neúspešných pokusov o prihlásenie. Skúste to znova o 12 min.', 'Too many failed login attempts. Try again in 12 min.'],
    ['Platforma STRAVA nie je na serveri nakonfigurovaná.', 'Platform STRAVA is not configured on the server.'],
    ['Neznámy text zo servera', 'Neznámy text zo servera'],
  ])('%s', async (sk, en) => {
    const { tr } = await jazyk('en');
    expect(tr(sk)).toBe(en);
  });
});
