import { api, relacia, type Jednotka } from './api';
import { iso, minuty, TYPY } from './format';
import { t, tr } from './jazyk';

/**
 * Pripomienky tréningov – v nastavenom čase oznámenie prehliadača s dnešným tréningom. Server nemá push službu,
 * preto pripomienka príde, keď je aplikácia otvorená (aj na pozadí alebo nainštalovaná ako PWA); ak v nastavenom čase
 * otvorená nebola, pripomenie sa pri najbližšom otvorení v ten deň. Ak prehliadač oznámenia nepovolí, pripomienka sa
 * ukáže ako hlásenie priamo v aplikácii (udalosť {@link UDALOST_PRIPOMIENKY}).
 */
export const UDALOST_PRIPOMIENKY = 'cadence-pripomienka';
export type Pripomienka = { nadpis: string; text: string };
const KLUC_CAS = 'cadence.pripomienky';
const KLUC_POSLEDNA = 'cadence.pripomienky.posledna';

export const podporovane = () => typeof window !== 'undefined' && 'Notification' in window;
export const casPripomienky = () => localStorage.getItem(KLUC_CAS);
export const povolenie = (): NotificationPermission => (podporovane() ? Notification.permission : 'denied');

/**
 * Zapne pripomienky (nastavenie sa uloží vždy) a ak prehliadač ešte nerozhodol, požiada o povolenie oznámení.
 * Vráti výsledný stav povolenia – bez povolenia sa pripomienka ukáže len v aplikácii.
 */
export async function zapni(cas: string): Promise<NotificationPermission> {
  nastavCas(cas);
  // pri zapnutí po nastavenom čase nepripomínať hneď dnešok, ak používateľ práve vidí aplikáciu
  if (aktualnyCas(new Date()) >= cas) localStorage.setItem(KLUC_POSLEDNA, iso(new Date()));
  return poziadajOPovolenie();
}

export function nastavCas(cas: string) {
  localStorage.setItem(KLUC_CAS, cas);
}

export async function poziadajOPovolenie(): Promise<NotificationPermission> {
  if (!podporovane()) return 'denied';
  if (Notification.permission !== 'default') return Notification.permission;
  try {
    return await Notification.requestPermission();
  } catch {
    return Notification.permission;
  }
}

export function vypni() {
  localStorage.removeItem(KLUC_CAS);
}

const aktualnyCas = (d: Date) => `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;

/** Text oznámenia z dnešných jednotiek plánu; null, ak dnes nie je čo pripomínať. */
export function textPripomienky(jednotky: Jednotka[]): Pripomienka | null {
  const aktivne = jednotky.filter((j) => j.stav === 'NAPLANOVANA' || j.stav === 'UPRAVENA');
  if (aktivne.length === 0) return null;
  const preteky = aktivne.find((j) => j.typ === 'PRETEKY');
  return {
    nadpis: preteky ? t('Dnes sú preteky') : t('Dnešný tréning'),
    text: aktivne.map((j) => `${TYPY[j.typ]} · ${minuty(j.planovaneTrvanieMin)} – ${tr(j.popis)}`).join('\n'),
  };
}

/** Skontroluje, či je čas pripomenúť dnešný tréning, a ak áno, zobrazí oznámenie (najviac raz za deň). */
export async function skontroluj(teraz = new Date()): Promise<boolean> {
  const cas = casPripomienky();
  const dnes = iso(teraz);
  if (!cas || !relacia.token()) return false;
  if (aktualnyCas(teraz) < cas || localStorage.getItem(KLUC_POSLEDNA) === dnes) return false;
  localStorage.setItem(KLUC_POSLEDNA, dnes);
  const obsah = textPripomienky(await api<Jednotka[]>(`/plan/jednotky?od=${dnes}&do=${dnes}`));
  if (!obsah) return false;
  if (povolenie() === 'granted') {
    const moznosti: NotificationOptions = { body: obsah.text, icon: '/icon-512.png', tag: 'cadence-' + dnes, data: { url: '/#/kalendar' } };
    const registracia = 'serviceWorker' in navigator ? await navigator.serviceWorker.getRegistration() : undefined;
    if (registracia) await registracia.showNotification(obsah.nadpis, moznosti);
    else new Notification(obsah.nadpis, moznosti);
  } else {
    window.dispatchEvent(new CustomEvent<Pripomienka>(UDALOST_PRIPOMIENKY, { detail: obsah }));
  }
  return true;
}

/** Kontrola každú minútu a pri návrate do aplikácie; vráti funkciu na zastavenie. */
export function spustiPripomienky(): () => void {
  const over = () => { skontroluj().catch(() => undefined); };
  over();
  const casovac = window.setInterval(over, 60_000);
  document.addEventListener('visibilitychange', over);
  return () => {
    window.clearInterval(casovac);
    document.removeEventListener('visibilitychange', over);
  };
}
