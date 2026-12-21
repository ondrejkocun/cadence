// Komunikácia s REST API aplikačného servera (HTTPS + token JWT, NFR-03).
import { jazyk, t, tr } from './jazyk';

const KLUC_TOKENU = 'cadence.token';
const KLUC_MENA = 'cadence.meno';

export class ApiChyba extends Error {
  constructor(sprava: string, public detaily: string[] = [], public status = 0) {
    super(sprava);
  }
}

/** Zverenec, ktorého plán si tréner práve prezerá (len v tejto karte prehliadača). */
export interface OtvorenyZverenec { id: number; meno: string; mozeUpravovat: boolean }
const KLUC_ZVERENCA = 'cadence.zverenec';
export const rezimTrenera = {
  aktualny(): OtvorenyZverenec | null {
    const u = sessionStorage.getItem(KLUC_ZVERENCA);
    return u ? JSON.parse(u) as OtvorenyZverenec : null;
  },
  /** Prepnutie načíta aplikáciu nanovo, aby na obrazovke neostali údaje iného cyklistu. */
  prepni(z: OtvorenyZverenec | null) {
    if (z) sessionStorage.setItem(KLUC_ZVERENCA, JSON.stringify(z));
    else sessionStorage.removeItem(KLUC_ZVERENCA);
    window.location.hash = z ? '#/prehlad' : '#/profil';
    window.location.reload();
  },
};
/** Vlastný účet trénera sa netýka zverenca. */
const VLASTNE_CESTY = /^\/(auth|ucet|push|trener|profil|prepojenia|verzia)(\/|$)/;
function hlavickaZverenca(cesta: string): Record<string, string> {
  const z = rezimTrenera.aktualny();
  return z && !VLASTNE_CESTY.test(cesta) ? { 'X-Cyklista': String(z.id) } : {};
}

export const relacia = {
  token: () => localStorage.getItem(KLUC_TOKENU),
  meno: () => localStorage.getItem(KLUC_MENA) ?? '',
  uloz(token: string, meno: string) {
    localStorage.setItem(KLUC_TOKENU, token);
    localStorage.setItem(KLUC_MENA, meno);
  },
  odhlas() {
    localStorage.removeItem(KLUC_TOKENU);
    localStorage.removeItem(KLUC_MENA);
    sessionStorage.removeItem(KLUC_ZVERENCA);
    zabudniOfflineUdaje().catch(() => undefined);
    window.dispatchEvent(new Event('cadence-odhlasenie'));
  },
};

/** Kalendár a prehľad uložené na offline použitie nemajú po odhlásení ostať v prehliadači. */
async function zabudniOfflineUdaje() {
  if (!('caches' in window)) return;
  for (const nazov of await caches.keys()) {
    const ulozisko = await caches.open(nazov);
    for (const r of await ulozisko.keys()) {
      if (new URL(r.url).pathname.startsWith('/api/')) await ulozisko.delete(r, { ignoreVary: true });
    }
  }
}

/** Odhlásenie: token sa zneplatní aj na serveri, potom sa zabudne v prehliadači. */
export async function odhlasSa() {
  try {
    await api('/ucet/odhlasenie', { method: 'POST' });
  } catch {
    // server nedostupný alebo token už neplatí – lokálne odhlásenie stačí
  }
  relacia.odhlas();
}

/** Stiahnutie súboru z API (s prihlasovacím tokenom) – uloží ho do priečinka stiahnutých súborov. */
export async function stiahni(cesta: string, nazovSuboru: string) {
  const token = relacia.token();
  const odpoved = await fetch('/api' + cesta, { headers: { 'Accept-Language': jazyk, ...hlavickaZverenca(cesta), ...(token ? { Authorization: 'Bearer ' + token } : {}) } })
    .catch(() => { throw new ApiChyba(t('Server je nedostupný – skontrolujte pripojenie.')); });
  if (!odpoved.ok) {
    const data = await odpoved.json().catch(() => undefined);
    throw new ApiChyba(data?.chyba ? tr(data.chyba) : t('Chyba servera ({0})', odpoved.status), [], odpoved.status);
  }
  const url = URL.createObjectURL(await odpoved.blob());
  const a = document.createElement('a');
  a.href = url;
  a.download = nazovSuboru;
  a.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

type Volby = { method?: string; body?: unknown; form?: FormData };

export async function api<T>(cesta: string, volby: Volby = {}): Promise<T> {
  const hlavicky: Record<string, string> = { 'Accept-Language': jazyk, ...hlavickaZverenca(cesta) };
  const token = relacia.token();
  if (token) hlavicky.Authorization = 'Bearer ' + token;
  let telo: BodyInit | undefined;
  if (volby.form) telo = volby.form;
  else if (volby.body !== undefined) {
    hlavicky['Content-Type'] = 'application/json';
    telo = JSON.stringify(volby.body);
  }
  let odpoved: Response;
  try {
    odpoved = await fetch('/api' + cesta, { method: volby.method ?? (telo ? 'POST' : 'GET'), headers: hlavicky, body: telo });
  } catch {
    throw new ApiChyba(t('Server je nedostupný – skontrolujte pripojenie.'));
  }
  if (odpoved.status === 401 && !cesta.startsWith('/auth')) {
    relacia.odhlas();
    throw new ApiChyba(t('Prihlásenie vypršalo, prihláste sa znova.'), [], 401);
  }
  if (odpoved.status === 204) return undefined as T;
  const text = await odpoved.text();
  const data = text ? JSON.parse(text) : undefined;
  if (!odpoved.ok) throw new ApiChyba(data?.chyba ? tr(data.chyba) : t('Chyba servera ({0})', odpoved.status), (data?.detaily ?? []).map(tr), odpoved.status);
  return data as T;
}

// ---- typy prenosových objektov (zodpovedajú DTO na serveri) ----

export type Priorita = 'A' | 'B' | 'C';
export type Disciplina = 'CESTA' | 'CASOVKA' | 'KRITERIUM' | 'XCO' | 'XCM' | 'GRAVEL' | 'CX';
export type TypObdobia = 'ZAKLADNE' | 'BUDOVANIE' | 'VRCHOL' | 'REGENERACIA';
export type StavJednotky = 'NAPLANOVANA' | 'UPRAVENA' | 'ABSOLVOVANA' | 'CIASTOCNE' | 'VYNECHANA' | 'VYHODNOTENA' | 'ZRUSENA';
export type TypJednotky = 'VYTRVALOST' | 'DLHA_JAZDA' | 'TEMPO' | 'INTERVALY' | 'SILA' | 'REGENERACIA' | 'AKTIVACIA' | 'PRETEKY';
export type Zdroj = 'MANUALNE' | 'SUBOR' | 'SYNCHRONIZACIA';
export type Platforma = 'STRAVA' | 'GARMIN';

export type RezimPlatformy = 'UKAZKA' | 'STAHOVANIE' | 'PUSH';
export type InfoPlatforiem = Partial<Record<Platforma, { rezim: RezimPlatformy; demo: boolean; automatickyHodin: number | null }>>;
/** Odber plánu v kalendári (iCal); url sa vráti len pri vytvorení novej adresy. */
export interface IcalOdber { aktivny: boolean; url?: string }

export interface Sezona { id: number; nazov: string; zaciatok: string; koniec: string }
export interface Vysledok { umiestnenie: number | null; casS: number | null; poznamka: string | null }
export interface Preteky {
  id: number; sezonaId: number; nazov: string; datum: string; disciplina: Disciplina; narocnost: number;
  priorita: Priorita; dlzkaKm: number | null; vysledok: Vysledok | null;
}
/** Záznam histórie úprav plánu (GET /plan/upravy). */
export type DruhUpravy = 'INTENZITA' | 'PRESUN_VYNECHANEHO' | 'PRESUN' | 'OBNOVA' | 'UPRAVA' | 'ZRUSENIE' | 'PREPOCET';
export interface UpravaPlanu {
  id: number; vytvorena: string; jednotkaId: number | null; datumJednotky: string | null; druh: DruhUpravy; popis: string; dovod: string | null; autor: string | null;
}
/** Vzťahy trénera (GET /trener). */
export interface Trener { id: number; meno: string; mozeUpravovat: boolean; od: string }
export interface Zverenec { id: number; meno: string; mozeUpravovat: boolean; ctl: number | null; tsb: number | null; plneniePct: number | null; poslednyTrening: string | null; dnes: string | null }
export interface Jednotka {
  id: number; datum: string; typ: TypJednotky; popis: string; planovaneTrvanieMin: number; intenzitaIF: number;
  planovanyTSS: number; povodnaIntenzitaIF: number | null; skutocnyTSS: number | null; stav: StavJednotky;
  obdobie: TypObdobia; splnena: boolean; vlastna: boolean;
}
/** Úsek tréningu s výkonom v podiele FTP (GET /plan/jednotky/{id}/struktura). */
export interface BlokTreningu { druh: string; opakovania: number; trvanieS: number; vykonOd: number; vykonDo: number; oddychS: number; oddychVykon: number }
export type DruhUseku = 'ROZCVICENIE' | 'JAZDA' | 'INTERVALY' | 'VYJAZDENIE';
export interface UsekSablony { druh: DruhUseku; opakovania: number; trvanieS: number; vykonPct: number; oddychS: number; oddychPct: number }
/** Vlastná šablóna tréningu (GET /sablony). */
export interface SablonaTreningu { id: number; nazov: string; typ: TypJednotky; useky: UsekSablony[]; trvanieMin: number; intenzitaIF: number; tss: number }
export interface Obdobie { id: number; typ: TypObdobia; datumOd: string; datumDo: string; cielPretekyId: number | null; objemHodTyzden: number }
export interface TyzdenPlanu { pondelok: string; planovanyTSS: number; hodiny: number; skutocnyTSS: number; obdobie: TypObdobia | null }
export interface Plan {
  id: number; sezonaId: number; stav: 'NAVRH' | 'POTVRDENY'; tyzdennyTSS: number; vytvoreny: string; potvrdeny: string | null;
  obdobia: Obdobie[]; tyzdne: TyzdenPlanu[]; jednotky: Jednotka[];
}
export type DruhSportu = 'CYKLISTIKA' | 'BEH' | 'POSILNOVNA' | 'INE';
export interface Aktivita {
  id: number; zaciatok: string; trvanieS: number; vzdialenostM: number | null; prevysenieM: number | null; normVykonW: number | null;
  priemTep: number | null; rpe: number | null; tss: number | null; zdroj: Zdroj; externeId: string | null;
  jednotkaId: number | null; jednotkaPopis: string | null; sport: DruhSportu; nazov: string | null;
}
export interface Nahlad {
  zdroj: Zdroj; zaciatok: string; trvanieS: number; vzdialenostM: number | null; prevysenieM: number | null; normVykonW: number | null;
  priemTep: number | null; rpe: number | null; odhadTSS: number; duplicita: boolean;
  jednotka: { id: number; datum: string; popis: string; planovaneTrvanieMin: number; planovanyTSS: number } | null;
  suborToken: string | null;
}
export interface Vyhodnotenie { skutocnyTSS: number; planovanyTSS: number | null; odchylkaPct: number | null; formaTSB: number; upravenychJednotiek: number }
export interface Zaznam { aktivita: Aktivita; vyhodnotenie: Vyhodnotenie }
export interface Synchronizacia { platforma: Platforma; nove: Zaznam[]; preskocene: number; demo: boolean }

export interface Prehlad {
  meno: string; dnes: string; sezona: { id: number; nazov: string } | null;
  obdobie: { typ: TypObdobia; tyzden: number; od: string; doDna: string } | null;
  forma: { ctl: number; atl: number; tsb: number; ctlZmena7: number | null; atlZmena7: number | null };
  plneniePlanuPct: number | null; dnesneTreningy: Jednotka[];
  najblizsiePreteky: { id: number; nazov: string; datum: string; priorita: Priorita; disciplina: Disciplina; dni: number }[];
  dniDoAPretekov: number | null; hlavnePreteky: string | null; tyzden: { datum: string; planovanyTSS: number; skutocnyTSS: number | null }[];
  poslednyTrening: string | null;
}

export interface Statistiky {
  aktualne: { ctl: number; atl: number; tsb: number; tyzdennyTSS: number; plneniePlanuPct: number | null };
  priebeh: { datum: string; ctl: number; atl: number; tsb: number; tss: number }[];
  tyzdne: { pondelok: string; hodiny: number; km: number; tss: number; pocet: number; planovanyTSS: number; plneniePct: number | null }[];
  vysledky: { pretekyId: number; nazov: string; datum: string; disciplina: Disciplina; priorita: Priorita; umiestnenie: number | null; casS: number | null }[];
  ciele: { id: number; popis: string; metrika: string; cielovaHodnota: number; aktualnaHodnota: number | null; termin: string | null; splneny: boolean }[];
}

/** Dni bez tréningu (GET /nedostupnost); dniNavratu = počet ľahkých dní po nich. */
export type DruhVypadku = 'CHOROBA' | 'ZRANENIE' | 'DOVOLENKA';
export interface Vypadok { id: number; datumOd: string; datumDo: string; druh: DruhVypadku; poznamka: string | null; dniNavratu: number }

/** Ranný dotazník (GET /dotaznik, PUT /dotaznik/dnes); odpovede 1 (najhoršie) – 5 (najlepšie). */
export type Pripravenost = 'DOBRA' | 'ZNIZENA' | 'NIZKA';
export interface Dotaznik {
  datum: string; spanok: number; energia: number; svaly: number; nalada: number; skore: number; pripravenost: Pripravenost; upravene: number;
}

/** Predikcia formy podľa plánu (GET /statistiky/predikcia); hodnoty pre preteky platia ráno pred štartom. */
export type HodnotenieFormy = 'UNAVENY' | 'IDEALNA' | 'PRILIS_ODPOCINUTY' | 'BEZ_VYLADENIA';
export interface Predikcia {
  plneniePct: number | null;
  priebeh: { datum: string; ctl: number; atl: number; tsb: number; tss: number }[];
  preteky: { pretekyId: number; nazov: string; datum: string; priorita: Priorita; dni: number; ctl: number; atl: number; tsb: number;
    hodnotenie: HodnotenieFormy; ctlPriPlneni: number | null; tsbPriPlneni: number | null }[];
}

/** Stav e-mailu účtu (GET /ucet/email); moznoOverit = server má nastavené odosielanie pošty. */
export interface StavEmailu { email: string; overeny: boolean; moznoOverit: boolean }
export interface CasVZone { nazov: string; od: number; do: number | null; sekundy: number }
/** Priebeh jazdy (GET /aktivity/{id}/zaznam); jeden bod je priemer za krokS sekúnd. */
export interface ZaznamJazdy { dostupny: boolean; krokS: number; vykon: number[]; tep: number[]; zonyVykonu: CasVZone[]; zonyTepu: CasVZone[]; trasa: [number, number][] }
interface NajlepsiVykon { vykonW: number; datum: string; aktivitaId: number }
/** Výkonová krivka (GET /statistiky/krivka). */
export interface BodKrivky { trvanieS: number; obdobie: NajlepsiVykon | null; celkovo: NajlepsiVykon }
/** Porovnanie sezón (GET /statistiky/sezony): súčty a kumulatívny priebeh podľa týždňa sezóny. */
export interface SezonaPorovnanie {
  id: number; nazov: string; zaciatok: string; koniec: string; prebieha: boolean; tyzdnov: number;
  hodiny: number; km: number; tss: number; treningov: number; odjazdenychPretekov: number; pretekov: number;
  priebeh: { tyzden: number; hodiny: number; km: number; tss: number }[];
}

/** Odhad výkonnostného profilu z tréningov (GET /profil/odhad). */
export interface OdhadVykonnosti {
  ftpW: number | null; najlepsich20MinW: number | null; ftpDatum: string | null; ftpTrening: string | null;
  maxTep: number | null; maxTepDatum: string | null; maxTepTrening: string | null;
  prahovyTep: number | null; najlepsich20MinTep: number | null; prahDatum: string | null; prahTrening: string | null;
  pokojovyTep: number | null; pokojovyTepDni: number;
  aktivitSVykonom: number; aktivitSTepom: number;
}
export interface Profil {
  id: number; meno: string; priezvisko: string; email: string; datumNarodenia: string | null; hmotnostKg: number | null;
  vykonnost: { ftpW: number | null; maxTep: number | null; pokojovyTep: number | null; aktualizovany: string; zony: { nazov: string; odW: number; doW: number | null }[];
    ftpAutomaticky: boolean; maxTepAutomaticky: boolean; prahovyTep: number | null; prahovyTepAutomaticky: boolean; pouzityPrahovyTep: number | null; pokojovyTepAutomaticky: boolean };
  dostupnost: { den: number; minuty: number }[];
  ciele: { id: number; popis: string; metrika: string; cielovaHodnota: number; termin: string | null }[];
  prepojenia: { platforma: Platforma; aktivne: boolean; synchronizovane: string | null }[];
}
