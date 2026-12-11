import { describe, expect, it } from 'vitest';
import { cislo, datum, datumKratko, iso, minuty, pondelok, popisFormy, pridajDni, trvanie, zIso, znamienko } from '../format';

describe('formát dátumov a čísel (slovenčina)', () => {
  it('ISO dátum v miestnom čase tam a späť', () => {
    expect(iso(new Date(2027, 2, 5))).toBe('2027-03-05');
    expect(iso(zIso('2026-12-31'))).toBe('2026-12-31');
    expect(iso(zIso('2026-12-31T23:59:00'))).toBe('2026-12-31');
  });

  it('pondelok týždňa aj cez prelom mesiaca a pre nedeľu', () => {
    expect(iso(pondelok(zIso('2026-12-13')))).toBe('2026-12-07'); // nedeľa
    expect(iso(pondelok(zIso('2026-12-07')))).toBe('2026-12-07'); // pondelok
    expect(iso(pondelok(zIso('2027-01-01')))).toBe('2026-12-28');
    expect(iso(pridajDni(zIso('2026-12-31'), 1))).toBe('2027-01-01');
  });

  it('dátum po slovensky', () => {
    expect(datum('2027-03-05')).toBe('5. 3. 2027');
    expect(datumKratko('2027-03-05')).toBe('5. 3.');
    expect(datum(null)).toBe('–');
  });

  it('trvanie sa zaokrúhli na minúty skôr, ako sa rozdelí na hodiny', () => {
    expect(trvanie(2 * 3600 + 59 * 60 + 36)).toBe('3 h 00 min');
    expect(trvanie(45 * 60)).toBe('45 min');
    expect(minuty(90)).toBe('1 h 30 min');
  });

  it('čísla s desatinnou čiarkou a znamienkom', () => {
    expect(cislo(5.7, 1)).toBe('5,7');
    expect(cislo(null)).toBe('–');
    expect(znamienko(-5.7)).toBe('−5,7');
    expect(znamienko(12, 0)).toBe('+12');
    expect(znamienko(0)).toBe('±0,0');
  });

  it('slovný popis formy podľa TSB', () => {
    expect(popisFormy(30)).toMatch(/^odpočinutý/);
    expect(popisFormy(10)).toMatch(/^čerstvý/);
    expect(popisFormy(0)).toMatch(/^neutrálna/);
    expect(popisFormy(-20)).toBe('produktívna únava');
    expect(popisFormy(-40)).toMatch(/^vysoká únava/);
  });
});
