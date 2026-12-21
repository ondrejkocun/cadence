import { useRef, useState, type FormEvent } from 'react';
import { api, ApiChyba, rezimTrenera, type InfoPlatforiem, type Aktivita, type Nahlad, type Platforma, type Profil, type Synchronizacia, type Zaznam, type Zdroj } from '../api';
import { Chyba, Hlavicka, Karta, Nacitavanie, useNacitaj } from '../komponenty/spolocne';
import { DetailJazdy } from '../komponenty/zaznamJazdy';
import { cas, cislo, datum, iso, pridajDni, SPORTY, trvanie, ZDROJE_AKTIVITY, znamienko } from '../format';
import { t, tr } from '../jazyk';

const ZDROJE: Record<Zdroj, string> = ZDROJE_AKTIVITY;

/** Hlásenie o pružnej úprave plánu – po každom tréningu sa plán na najbližší týždeň prispôsobí skutočnej záťaži. */
function popisUpravy(nove: Zaznam[]): string {
  const upravene = Math.max(0, ...nove.map((z) => z.vyhodnotenie.upravenychJednotiek));
  return upravene > 0 ? t(' Plán na najbližších 7 dní sa prispôsobil skutočnej záťaži (zmenené tréningy: {0}).', upravene) : '';
}

/**
 * Pri behu, posilňovni a iných športoch tep záťaž skresľuje – cyklista doplní námahu RPE 1–10 a TSS sa prepočíta
 * (aj kondícia a prispôsobenie plánu).
 */
export function RpeVolba({ a, zmenene }: { a: Aktivita; zmenene: () => void }) {
  const [uklada, setUklada] = useState(false);
  async function nastav(rpe: number) {
    setUklada(true);
    try { await api('/aktivity/' + a.id + '/rpe', { method: 'PUT', body: { rpe } }); zmenene(); } finally { setUklada(false); }
  }
  return (
    <select className={'rpe-volba' + (a.rpe ? '' : ' chyba-rpe')} value={a.rpe ?? ''} disabled={uklada} title={t('Subjektívna námaha RPE 1–10')}
      onChange={(e) => nastav(Number(e.target.value))}>
      {!a.rpe && <option value="">RPE?</option>}
      {[1, 2, 3, 4, 5, 6, 7, 8, 9, 10].map((r) => <option key={r} value={r}>RPE {r}</option>)}
    </select>
  );
}

/** Popis tréningu: jazda → jednotka plánu (alebo názov z platformy), iný šport → štítok športu a názov. */
function PopisTreningu({ a }: { a: Aktivita }) {
  if (a.sport && a.sport !== 'CYKLISTIKA') {
    return <><span className={'sport-stitok sport-' + a.sport.toLowerCase()}>{SPORTY[a.sport]}</span> {a.nazov && <span className="napoveda">{tr(a.nazov)}</span>}</>;
  }
  if (a.jednotkaPopis) return <>{tr(a.jednotkaPopis)}</>;
  return <span className="napoveda">{a.nazov ? t('{0} · bez párovania', tr(a.nazov)) : t('bez párovania')}</span>;
}

/** UC12 Manuálny záznam, UC13 Import súboru FIT/GPX, UC14 Synchronizácia, UC15 Vyhodnotenie. */
export default function Treningy() {
  const [zalozka, setZalozka] = useState<Zdroj>('MANUALNE');
  const [nahlad, setNahlad] = useState<Nahlad | null>(null);
  const [vysledok, setVysledok] = useState<Zaznam[] | null>(null);
  const [info, setInfo] = useState<string | null>(null);
  const [verzia, setVerzia] = useState(0);
  const [detail, setDetail] = useState<Aktivita | null>(null);
  const historia = useNacitaj(() => api<Aktivita[]>(`/aktivity?od=${iso(pridajDni(new Date(), -60))}&do=${iso(new Date())}`), [verzia]);

  const zverenec = rezimTrenera.aktualny();

  function ulozene(z: Zaznam[], sprava?: string) {
    setNahlad(null);
    setVysledok(z);
    setInfo(sprava ?? null);
    setVerzia((v) => v + 1);
  }

  return (
    <>
      <Hlavicka nadpis={t('Tréningy')} podnadpis={zverenec ? undefined : t('Zaznamenajte absolvovaný tréning – systém vypočíta záťaž a porovná ju s plánom.')} />
      {!zverenec && <div className="mriezka-2 sirsi-prvy">
        <Karta>
          <div className="prepinac">
            {(Object.keys(ZDROJE) as Zdroj[]).map((z) => (
              <button key={z} className={zalozka === z ? 'aktivna' : ''} onClick={() => { setZalozka(z); setNahlad(null); setVysledok(null); }}>
                {z === 'MANUALNE' ? t('Manuálny záznam') : z === 'SUBOR' ? t('Import súboru') : t('Synchronizácia')}
              </button>
            ))}
          </div>
          {nahlad ? <Potvrdenie nahlad={nahlad} zrus={() => setNahlad(null)} ulozene={(z) => ulozene([z])} />
            : zalozka === 'MANUALNE' ? <ManualnyZaznam nahlad={setNahlad} />
            : zalozka === 'SUBOR' ? <ImportSuboru nahlad={setNahlad} />
            : <SynchronizaciaPanel hotovo={(s) => ulozene(s.nove, s.nove.length === 0
                ? t('Žiadne nové aktivity (preskočené duplicity: {0}).', s.preskocene)
                : t('Stiahnuté {0} nové aktivity, preskočené duplicity: {1}.{2}{3}', s.nove.length, s.preskocene, s.demo ? t(' (ukážkový klient platformy)') : '', popisUpravy(s.nove)))} />}
        </Karta>
        <Karta nadpis={t('Vyhodnotenie')}>
          {info && <div className="hlasenie info">{info}</div>}
          {!vysledok || vysledok.length === 0 ? <p className="prazdne">{t('Po uložení tréningu sa tu zobrazí porovnanie s plánom a vplyv na formu.')}</p>
            : vysledok.map((z) => <VyhodnotenieKarta key={z.aktivita.id} z={z} />)}
        </Karta>
      </div>}

      {detail && <DetailJazdy a={detail} zavri={() => setDetail(null)} />}
      <Karta nadpis={t('História tréningov – posledných 60 dní')}>
        {historia.nacitava && !historia.data ? <Nacitavanie /> : <Chyba chyba={historia.chyba} />}
        {historia.data && (historia.data.length === 0 ? <p className="prazdne">{t('Zatiaľ žiadne tréningy.')}</p> : (
          <div className="tabulka-obal">
            <table className="tabulka">
              <thead>
                <tr><th>{t('Dátum')}</th><th>{t('Tréning')}</th><th className="cislo">{t('Trvanie')}</th><th className="cislo">{t('Vzdialenosť')}</th>
                  <th className="cislo">{t('Prevýšenie')}</th><th className="cislo">NP</th><th className="cislo">{t('Tep')}</th><th className="cislo">TSS</th><th>{t('Zdroj')}</th></tr>
              </thead>
              <tbody>
                {[...historia.data].reverse().map((a) => (
                  <tr key={a.id}>
                    <td>{datum(a.zaciatok)} <span className="napoveda">{cas(a.zaciatok)}</span></td>
                    <td><button className="riadok-odkaz" title={t('Zobraziť detail')} onClick={() => setDetail(a)}><PopisTreningu a={a} /></button></td>
                    <td className="cislo">{trvanie(a.trvanieS)}</td>
                    <td className="cislo">{a.vzdialenostM ? `${cislo(a.vzdialenostM / 1000, 1)} km` : '–'}</td>
                    <td className="cislo">{a.prevysenieM ? `${a.prevysenieM} m` : '–'}</td>
                    <td className="cislo">{a.normVykonW ? `${a.normVykonW} W` : '–'}</td>
                    <td className="cislo">{a.priemTep ?? '–'}</td>
                    <td className="cislo"><b>{cislo(a.tss)}</b>{a.sport !== 'CYKLISTIKA' && !zverenec && <RpeVolba a={a} zmenene={() => setVerzia((v) => v + 1)} />}</td>
                    <td><span className={'zdroj zdroj-' + a.zdroj.toLowerCase()}>{ZDROJE[a.zdroj]}</span></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ))}
      </Karta>
    </>
  );
}

function ManualnyZaznam({ nahlad }: { nahlad: (n: Nahlad) => void }) {
  const teraz = new Date();
  const [u, setU] = useState({ datum: iso(teraz), cas: '17:30', trvanieMin: '90', vzdialenostKm: '', prevysenieM: '', rpe: 6, normVykonW: '', priemTep: '' });
  const [chyba, setChyba] = useState<ApiChyba | null>(null);
  const n = (s: string) => (s.trim() ? Number(s.replace(',', '.')) : null);
  async function odosli(e: FormEvent) {
    e.preventDefault();
    try {
      nahlad(await api<Nahlad>('/aktivity/manualne/nahlad', { body: {
        zaciatok: `${u.datum}T${u.cas}`, trvanieMin: n(u.trvanieMin), vzdialenostKm: n(u.vzdialenostKm), prevysenieM: n(u.prevysenieM),
        rpe: u.rpe, normVykonW: n(u.normVykonW), priemTep: n(u.priemTep),
      } }));
    } catch (err) { setChyba(err as ApiChyba); }
  }
  const zmen = (k: keyof typeof u) => (e: { target: { value: string } }) => setU({ ...u, [k]: e.target.value });
  return (
    <form onSubmit={odosli}>
      <div className="riadok">
        <label>{t('Dátum')}<input type="date" required max={iso(teraz)} value={u.datum} onChange={zmen('datum')} /></label>
        <label>{t('Začiatok')}<input type="time" required value={u.cas} onChange={zmen('cas')} /></label>
        <label>{t('Trvanie (min)')}<input type="number" required min={1} max={1440} value={u.trvanieMin} onChange={zmen('trvanieMin')} /></label>
      </div>
      <div className="riadok">
        <label>{t('Vzdialenosť (km)')}<input inputMode="decimal" value={u.vzdialenostKm} onChange={zmen('vzdialenostKm')} /></label>
        <label>{t('Prevýšenie (m)')}<input type="number" min={0} value={u.prevysenieM} onChange={zmen('prevysenieM')} /></label>
      </div>
      <label>{t('Subjektívna námaha RPE:')}{' '}<b>{u.rpe}</b> / 10
        <input type="range" min={1} max={10} value={u.rpe} onChange={(e) => setU({ ...u, rpe: Number(e.target.value) })} />
      </label>
      <div className="riadok">
        <label>{t('Normalizovaný výkon (W)')}<input type="number" min={20} max={2000} value={u.normVykonW} onChange={zmen('normVykonW')} placeholder={t('nepovinné')} /></label>
        <label>{t('Priemerný tep')}<input type="number" min={40} max={230} value={u.priemTep} onChange={zmen('priemTep')} placeholder={t('nepovinné')} /></label>
      </div>
      <p className="napoveda">{t('Ak nezadáte výkon, záťaž sa odhadne z tepu alebo z RPE.')}</p>
      <Chyba chyba={chyba} />
      <button className="tlacidlo hlavne">{t('Pokračovať')}</button>
    </form>
  );
}

function ImportSuboru({ nahlad }: { nahlad: (n: Nahlad) => void }) {
  const vstup = useRef<HTMLInputElement>(null);
  const [chyba, setChyba] = useState<ApiChyba | null>(null);
  const [nahrava, setNahrava] = useState(false);
  const [tahanie, setTahanie] = useState(false);
  async function nahraj(subor: File | undefined) {
    if (!subor) return;
    setChyba(null);
    setNahrava(true);
    const form = new FormData();
    form.append('subor', subor);
    try { nahlad(await api<Nahlad>('/aktivity/subor/nahlad', { form })); } catch (err) { setChyba(err as ApiChyba); } finally { setNahrava(false); }
  }
  return (
    <div>
      <div className={'zona-suboru' + (tahanie ? ' tahanie' : '')} onClick={() => vstup.current?.click()}
        onDragOver={(e) => { e.preventDefault(); setTahanie(true); }} onDragLeave={() => setTahanie(false)}
        onDrop={(e) => { e.preventDefault(); setTahanie(false); nahraj(e.dataTransfer.files[0]); }}>
        <div className="zona-ikona">⤓</div>
        <strong>{nahrava ? t('Spracúvam súbor…') : t('Pretiahnite sem súbor alebo kliknite')}</strong>
        <div className="napoveda">{t('FIT (Garmin, Wahoo …) alebo GPX, najviac 25 MB')}</div>
      </div>
      <input ref={vstup} type="file" accept=".fit,.gpx" hidden onChange={(e) => nahraj(e.target.files?.[0])} />
      <Chyba chyba={chyba} />
    </div>
  );
}

function SynchronizaciaPanel({ hotovo }: { hotovo: (s: Synchronizacia) => void }) {
  const profil = useNacitaj(() => api<Profil>('/profil'));
  const info = useNacitaj(() => api<InfoPlatforiem>('/prepojenia/platformy'));
  const [chyba, setChyba] = useState<ApiChyba | null>(null);
  const [bezi, setBezi] = useState<Platforma | null>(null);
  async function synchronizuj(p: Platforma) {
    setBezi(p);
    setChyba(null);
    try { hotovo(await api<Synchronizacia>(`/aktivity/synchronizacia/${p}`, { method: 'POST' })); } catch (e) { setChyba(e as ApiChyba); } finally { setBezi(null); }
  }
  if (!profil.data) return <Nacitavanie />;
  return (
    <div>
      {(['STRAVA', 'GARMIN'] as Platforma[]).map((p) => {
        const pr = profil.data!.prepojenia.find((x) => x.platforma === p && x.aktivne);
        return (
          <div key={p} className="platforma">
            <div className={'platforma-logo ' + p.toLowerCase()}>{p === 'STRAVA' ? 'S' : 'G'}</div>
            <div className="rast">
              <strong>{p === 'STRAVA' ? 'Strava' : 'Garmin Connect'}</strong>
              <div className="napoveda">{pr ? t('Prepojené · naposledy {0}', pr.synchronizovane ? datum(pr.synchronizovane) + ' ' + cas(pr.synchronizovane) : t('nikdy')) : t('Neprepojené')}
                {pr && info.data?.[p]?.automatickyHodin ? t(' · automaticky každé {0} h', info.data[p]!.automatickyHodin) : ''}</div>
            </div>
            {pr && info.data?.[p]?.rezim === 'PUSH' ? <span className="napoveda">{t('automaticky po uložení jazdy')}</span>
              : pr ? <button className="tlacidlo hlavne" disabled={bezi !== null} onClick={() => synchronizuj(p)}>{bezi === p ? t('Sťahujem…') : t('Synchronizovať')}</button>
              : <a className="tlacidlo" href="#/profil">{t('Prepojiť v profile')}</a>}
          </div>
        );
      })}
      <Chyba chyba={chyba} />
    </div>
  );
}

function Potvrdenie({ nahlad, zrus, ulozene }: { nahlad: Nahlad; zrus: () => void; ulozene: (z: Zaznam) => void }) {
  const [parovat, setParovat] = useState(nahlad.jednotka !== null);
  const [rpe, setRpe] = useState<number | null>(nahlad.rpe);
  const [chyba, setChyba] = useState<ApiChyba | null>(null);
  async function uloz() {
    try {
      ulozene(await api<Zaznam>('/aktivity', { body: {
        zdroj: nahlad.zdroj, zaciatok: nahlad.zaciatok, trvanieS: nahlad.trvanieS, vzdialenostM: nahlad.vzdialenostM, prevysenieM: nahlad.prevysenieM,
        normVykonW: nahlad.normVykonW, priemTep: nahlad.priemTep, rpe, jednotkaId: parovat ? nahlad.jednotka?.id ?? null : null,
        bezParovania: !parovat, suborToken: nahlad.suborToken,
      } }));
    } catch (e) { setChyba(e as ApiChyba); }
  }
  return (
    <div className="potvrdenie">
      <h3>{t('Skontrolujte údaje')}</h3>
      {nahlad.duplicita && <div className="hlasenie chyba">{t('Tento tréning už je zaznamenaný – v rovnakom čase už existuje záznam (napr. zo Stravy alebo Garminu). Uloženie bude odmietnuté.')}</div>}
      <table className="tabulka">
        <tbody>
          <tr><th>{t('Začiatok')}</th><td>{datum(nahlad.zaciatok)} {cas(nahlad.zaciatok)}</td></tr>
          <tr><th>{t('Trvanie')}</th><td>{trvanie(nahlad.trvanieS)}</td></tr>
          <tr><th>{t('Vzdialenosť')}</th><td>{nahlad.vzdialenostM ? `${cislo(nahlad.vzdialenostM / 1000, 1)} km` : "–"}{nahlad.prevysenieM ? t(' · {0} m prevýšenie', nahlad.prevysenieM) : ""}</td></tr>
          <tr><th>{t('Normalizovaný výkon')}</th><td>{nahlad.normVykonW ? `${nahlad.normVykonW} W` : '–'}</td></tr>
          <tr><th>{t('Priemerný tep')}</th><td>{nahlad.priemTep ?? '–'}</td></tr>
          <tr><th>{t('Odhad záťaže')}</th><td><b>{cislo(nahlad.odhadTSS)} TSS</b></td></tr>
        </tbody>
      </table>
      {nahlad.zdroj === 'SUBOR' && !nahlad.normVykonW && !nahlad.priemTep && (
        <label>{t('Súbor neobsahuje výkon ani tep – zadajte RPE:')}{' '}<b>{rpe ?? '–'}</b>
          <input type="range" min={1} max={10} value={rpe ?? 5} onChange={(e) => setRpe(Number(e.target.value))} />
        </label>
      )}
      {nahlad.jednotka ? (
        <label className="zaskrtavacie">
          <input type="checkbox" checked={parovat} onChange={(e) => setParovat(e.target.checked)} />
          {t('Priradiť k plánovanému tréningu')}{' '}<b>{tr(nahlad.jednotka.popis)}</b> ({datum(nahlad.jednotka.datum)}, {cislo(nahlad.jednotka.planovanyTSS)} TSS)
        </label>
      ) : <p className="napoveda">{t('V tento deň nie je naplánovaný tréning – aktivita sa uloží bez párovania.')}</p>}
      <Chyba chyba={chyba} />
      <div className="modal-akcie">
        <button className="tlacidlo" onClick={zrus}>{t('Späť')}</button>
        <button className="tlacidlo hlavne" disabled={nahlad.duplicita} onClick={uloz}>{t('Uložiť tréning')}</button>
      </div>
    </div>
  );
}

function VyhodnotenieKarta({ z }: { z: Zaznam }) {
  const v = z.vyhodnotenie;
  return (
    <div className="vyhodnotenie">
      <div className="napoveda">{datum(z.aktivita.zaciatok)} · <PopisTreningu a={z.aktivita} /></div>
      <div className="vyhodnotenie-cisla">
        <div><span>{t('Skutočný TSS')}</span><b>{cislo(v.skutocnyTSS)}</b></div>
        <div><span>{t('Plánovaný TSS')}</span><b>{cislo(v.planovanyTSS)}</b></div>
        <div><span>{t('Odchýlka')}</span><b className={v.odchylkaPct !== null && Math.abs(v.odchylkaPct) > 20 ? 'varovanie' : ''}>{v.odchylkaPct === null ? '–' : `${znamienko(v.odchylkaPct, 0)} %`}</b></div>
        <div><span>{t('Forma TSB')}</span><b>{znamienko(v.formaTSB, 0) || '0'}</b></div>
      </div>
      {v.upravenychJednotiek > 0 ? (
        <div className="hlasenie upozornenie">{t('Odchýlka od plánu alebo únava prekročili prah – intenzita')}{' '}{v.upravenychJednotiek} {' '}{t('náročných tréningov na najbližší týždeň bola znížená.')}</div>
      ) : <div className="hlasenie ok">{t('Plán ostáva bez zmeny.')}</div>}
    </div>
  );
}
