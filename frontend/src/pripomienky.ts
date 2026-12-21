import { api, relacia, type Jednotka } from './api';
import { iso, minuty, TYPY } from './format';
import { t, tr } from './jazyk';

/**
 * Pripomienky tréningov – v nastavenom čase oznámenie prehliadača s dnešným tréningom. Ak prehliadač podporuje Web Push,
 * pošle ho server aj pri zavretej aplikácii. Inak príde, keď je aplikácia otvorená (aj na pozadí); ak v nastavenom čase
 * otvorená nebola, pripomenie sa pri najbližšom otvorení v ten deň. Ak prehliadač oznámenia nepovolí, pripomienka sa
 * ukáže ako hlásenie priamo v aplikácii (udalosť {@link UDALOST_PRIPOMIENKY}).
 */
export const UDALOST_PRIPOMIENKY = 'cadence-pripomienka';
export type Pripomienka = { nadpis: string; text: string };
const KLUC_CAS = 'cadence.pripomienky';
const KLUC_POSLEDNA = 'cadence.pripomienky.posledna';
/** Pripomienky posiela server – miestna kontrola ich už neduplikuje. */
const KLUC_PUSH = 'cadence.pripomienky.push';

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
  if (!cas || !relacia.token() || pushAktivny()) return false;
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

export const pushAktivny = () => localStorage.getItem(KLUC_PUSH) === '1' && povolenie() === 'granted';

const naBajty = (b64: string) => Uint8Array.from(atob(b64.replace(/-/g, '+').replace(/_/g, '/')), (z) => z.charCodeAt(0));
const naText = (b: ArrayBuffer | null) => btoa(String.fromCharCode(...new Uint8Array(b ?? new ArrayBuffer(0)))).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');

async function registraciaPush(): Promise<ServiceWorkerRegistration | undefined> {
  return 'serviceWorker' in navigator && 'PushManager' in window ? navigator.serviceWorker.getRegistration() : undefined;
}

/**
 * Prihlási prehliadač na pripomienky zo servera (alebo obnoví odber a čas). Vráti false, ak to prehliadač nepodporuje
 * alebo push služba nie je dostupná – vtedy ostávajú miestne pripomienky.
 */
export async function zosuladPush(): Promise<boolean> {
  const cas = casPripomienky();
  if (!cas || !relacia.token() || povolenie() !== 'granted') return false;
  try {
    const r = await registraciaPush();
    if (!r) return false;
    const { kluc } = await api<{ kluc: string }>('/push/kluc');
    let odber = await r.pushManager.getSubscription();
    if (odber && naText(odber.options.applicationServerKey) !== kluc) { // server má nový kľúč
      await odber.unsubscribe();
      odber = null;
    }
    odber ??= await r.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: naBajty(kluc) });
    await api('/push/odber', { method: 'PUT', body: {
      endpoint: odber.endpoint, p256dh: naText(odber.getKey('p256dh')), auth: naText(odber.getKey('auth')),
      cas, pasmo: Intl.DateTimeFormat().resolvedOptions().timeZone,
    } });
    localStorage.setItem(KLUC_PUSH, '1');
    return true;
  } catch {
    localStorage.removeItem(KLUC_PUSH);
    return false;
  }
}

/** Zruší odber tohto prehliadača – pri vypnutí pripomienok a pred odhlásením. */
export async function zrusPush() {
  if (localStorage.getItem(KLUC_PUSH) !== '1') return;
  localStorage.removeItem(KLUC_PUSH);
  try {
    const odber = await (await registraciaPush())?.pushManager.getSubscription();
    if (!odber) return;
    await odber.unsubscribe();
    await api('/push/zrusenie', { body: { endpoint: odber.endpoint } });
  } catch {
    // server zmaže zaniknutý odber pri najbližšom odoslaní
  }
}

export async function skusobneOznamenie(): Promise<boolean> {
  const odber = await (await registraciaPush())?.pushManager.getSubscription();
  if (!odber) return false;
  return (await api<{ odoslane: boolean }>('/push/skuska', { body: { endpoint: odber.endpoint } })).odoslane;
}

/** Kontrola každú minútu a pri návrate do aplikácie; vráti funkciu na zastavenie. */
export function spustiPripomienky(): () => void {
  const over = () => { skontroluj().catch(() => undefined); };
  zosuladPush().then(over);
  const casovac = window.setInterval(over, 60_000);
  document.addEventListener('visibilitychange', over);
  return () => {
    window.clearInterval(casovac);
    document.removeEventListener('visibilitychange', over);
  };
}
