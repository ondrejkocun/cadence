import { api, relacia, type Jednotka } from './api';
import { iso, minuty, TYPY } from './format';
import { t, tr } from './jazyk';

/**
 * Pripomienky tréningov – oznámenie prehliadača s dnešným tréningom v nastavenom čase. Server nemá push službu,
 * preto pripomienka príde, keď je aplikácia otvorená (aj na pozadí alebo nainštalovaná ako PWA); ak v nastavenom čase
 * otvorená nebola, pripomenie sa pri najbližšom otvorení v ten deň.
 */
const KLUC_CAS = 'cadence.pripomienky';
const KLUC_POSLEDNA = 'cadence.pripomienky.posledna';

export const podporovane = () => typeof window !== 'undefined' && 'Notification' in window;
export const casPripomienky = () => localStorage.getItem(KLUC_CAS);
export const povolenie = (): NotificationPermission => (podporovane() ? Notification.permission : 'denied');

export async function zapni(cas: string): Promise<NotificationPermission> {
  const p = Notification.permission === 'default' ? await Notification.requestPermission() : Notification.permission;
  if (p === 'granted') {
    localStorage.setItem(KLUC_CAS, cas);
    // pri zapnutí po nastavenom čase nepripomínať hneď dnešok, ak používateľ práve vidí aplikáciu
    if (aktualnyCas(new Date()) >= cas) localStorage.setItem(KLUC_POSLEDNA, iso(new Date()));
  }
  return p;
}

export function vypni() {
  localStorage.removeItem(KLUC_CAS);
}

const aktualnyCas = (d: Date) => `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;

/** Text oznámenia z dnešných jednotiek plánu; null, ak dnes nie je čo pripomínať. */
export function textPripomienky(jednotky: Jednotka[]): { nadpis: string; text: string } | null {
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
  if (!cas || !podporovane() || Notification.permission !== 'granted' || !relacia.token()) return false;
  if (aktualnyCas(teraz) < cas || localStorage.getItem(KLUC_POSLEDNA) === dnes) return false;
  localStorage.setItem(KLUC_POSLEDNA, dnes);
  const obsah = textPripomienky(await api<Jednotka[]>(`/plan/jednotky?od=${dnes}&do=${dnes}`));
  if (!obsah) return false;
  const moznosti: NotificationOptions = { body: obsah.text, icon: '/icon-512.png', tag: 'cadence-' + dnes, data: { url: '/#/kalendar' } };
  const registracia = 'serviceWorker' in navigator ? await navigator.serviceWorker.getRegistration() : undefined;
  if (registracia) await registracia.showNotification(obsah.nadpis, moznosti);
  else new Notification(obsah.nadpis, moznosti);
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
