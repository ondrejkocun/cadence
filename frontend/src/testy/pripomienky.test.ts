import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { Jednotka } from '../api';
import { skontroluj, textPripomienky, UDALOST_PRIPOMIENKY, type Pripomienka } from '../pripomienky';

const jednotka = (c: Partial<Jednotka>) => ({
  id: 1, datum: '2026-12-14', typ: 'VYTRVALOST', popis: 'Vytrvalostná jazda v Z2', planovaneTrvanieMin: 90, stav: 'NAPLANOVANA', ...c,
}) as Jednotka;

describe('pripomienky tréningov', () => {
  const zobrazene: { nadpis: string; moznosti: NotificationOptions }[] = [];

  beforeEach(() => {
    zobrazene.length = 0;
    class FalosneOznamenie {
      static permission: NotificationPermission = 'granted';
      static requestPermission = async () => 'granted' as NotificationPermission;
      constructor(nadpis: string, moznosti: NotificationOptions) { zobrazene.push({ nadpis, moznosti }); }
    }
    vi.stubGlobal('Notification', FalosneOznamenie);
    localStorage.setItem('cadence.token', 'token');
    localStorage.setItem('cadence.pripomienky', '07:00');
    vi.stubGlobal('fetch', vi.fn().mockImplementation(async () => new Response(JSON.stringify([
      jednotka({}), jednotka({ id: 2, stav: 'VYHODNOTENA', popis: 'Už absolvovaná' }),
    ]), { status: 200, headers: { 'Content-Type': 'application/json' } })));
  });
  afterEach(() => { vi.unstubAllGlobals(); localStorage.clear(); });

  it('text obsahuje len tréningy, ktoré ešte treba odjazdiť', () => {
    expect(textPripomienky([jednotka({ stav: 'VYNECHANA' })])).toBeNull();
    expect(textPripomienky([jednotka({})])).toEqual({ nadpis: 'Dnešný tréning', text: 'Vytrvalosť · 1 h 30 min – Vytrvalostná jazda v Z2' });
    expect(textPripomienky([jednotka({ typ: 'PRETEKY', popis: 'Preteky' })])?.nadpis).toBe('Dnes sú preteky');
  });

  it('pred nastaveným časom nepripomína, potom raz za deň', async () => {
    expect(await skontroluj(new Date(2026, 11, 14, 6, 59))).toBe(false);
    expect(await skontroluj(new Date(2026, 11, 14, 7, 0))).toBe(true);
    expect(zobrazene).toHaveLength(1);
    expect(zobrazene[0].moznosti.body).toBe('Vytrvalosť · 1 h 30 min – Vytrvalostná jazda v Z2');
    expect(await skontroluj(new Date(2026, 11, 14, 18, 0))).toBe(false);
    expect(await skontroluj(new Date(2026, 11, 15, 7, 30))).toBe(true);
    expect(zobrazene).toHaveLength(2);
  });

  it('po vypnutí nič nezobrazí', async () => {
    localStorage.removeItem('cadence.pripomienky');
    expect(await skontroluj(new Date(2026, 11, 14, 9, 0))).toBe(false);
    expect(zobrazene).toHaveLength(0);
  });

  it('keď prehliadač oznámenia blokuje, pripomienka príde ako hlásenie v aplikácii', async () => {
    (Notification as unknown as { permission: NotificationPermission }).permission = 'denied';
    const vAplikacii: Pripomienka[] = [];
    const zachyt = (e: Event) => vAplikacii.push((e as CustomEvent<Pripomienka>).detail);
    window.addEventListener(UDALOST_PRIPOMIENKY, zachyt);
    try {
      expect(await skontroluj(new Date(2026, 11, 14, 7, 5))).toBe(true);
    } finally {
      window.removeEventListener(UDALOST_PRIPOMIENKY, zachyt);
    }
    expect(zobrazene).toHaveLength(0);
    expect(vAplikacii).toEqual([{ nadpis: 'Dnešný tréning', text: 'Vytrvalosť · 1 h 30 min – Vytrvalostná jazda v Z2' }]);
  });
});
