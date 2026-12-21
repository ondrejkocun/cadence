import { useEffect, useState, type FormEvent } from 'react';
import { api, ApiChyba, type InfoPlatforiem, type OdhadVykonnosti, type Platforma, type Profil as ProfilDTO, type RezimPlatformy } from '../api';
import { Chyba, Hlavicka, Karta, Nacitavanie, useNacitaj } from '../komponenty/spolocne';
import UcetASukromie from '../komponenty/ucet';
import { KartaTrenera } from '../komponenty/trener';
import Pripomienky from '../komponenty/pripomienky';
import { cas, cislo, datum, DNI, minuty } from '../format';
import { t, tr } from '../jazyk';

const METRIKY: Record<string, string> = { FTP: 'FTP (W)', CTL: t('Kondícia CTL'), OBJEM_KM: t('Objem za sezónu (km)'), UMIESTNENIE: t('Umiestnenie'), INE: t('Iné') };

/** UC03 Správa profilu a cieľov, časová dostupnosť a prepojenie platforiem. */
export default function Profil() {
  const { data, setData, chyba, obnov } = useNacitaj(() => api<ProfilDTO>('/profil'));
  if (!data) return chyba ? <Chyba chyba={chyba} /> : <Nacitavanie />;
  const chybaFtp = data.vykonnost.ftpW === null;
  const chybaDostupnost = data.dostupnost.reduce((s, d) => s + d.minuty, 0) < 30;

  return (
    <>
      <Hlavicka nadpis={t('Profil a ciele')} podnadpis={data.email} />
      {(chybaFtp || chybaDostupnost) && (
        <div className="hlasenie upozornenie">
          {t('Na vytvorenie tréningového plánu ešte chýba:')}{' '}{[chybaFtp && 'FTP', chybaDostupnost && t('týždenná časová dostupnosť')].filter(Boolean).join(t(' a '))}.
        </div>
      )}
      <div className="mriezka-2">
        <OsobneUdaje p={data} ulozene={setData} />
        <Vykonnost p={data} ulozene={obnov} />
      </div>
      <div className="mriezka-2">
        <Dostupnost p={data} ulozene={obnov} />
        <Ciele p={data} zmenene={obnov} />
      </div>
      <Prepojenia p={data} zmenene={obnov} />
      <Pripomienky />
      <KartaTrenera />
      <UcetASukromie email={data.email} zmeneny={obnov} />
    </>
  );
}

function Uloz({ chyba, ok }: { chyba: ApiChyba | null; ok: boolean }) {
  return (
    <>
      <Chyba chyba={chyba} />
      <div className="riadok koniec">
        {ok && <span className="uspech">{t('Uložené ✓')}</span>}
        <button className="tlacidlo hlavne">{t('Uložiť')}</button>
      </div>
    </>
  );
}

function useUlozenie() {
  const [chyba, setChyba] = useState<ApiChyba | null>(null);
  const [ok, setOk] = useState(false);
  async function vykonaj(f: () => Promise<void>) {
    setChyba(null);
    setOk(false);
    try { await f(); setOk(true); setTimeout(() => setOk(false), 2500); } catch (e) { setChyba(e as ApiChyba); }
  }
  return { chyba, ok, vykonaj };
}

function OsobneUdaje({ p, ulozene }: { p: ProfilDTO; ulozene: (p: ProfilDTO) => void }) {
  const [u, setU] = useState({ meno: p.meno, priezvisko: p.priezvisko, datumNarodenia: p.datumNarodenia ?? '', hmotnostKg: p.hmotnostKg?.toString() ?? '' });
  const s = useUlozenie();
  const odosli = (e: FormEvent) => {
    e.preventDefault();
    s.vykonaj(async () => ulozene(await api<ProfilDTO>('/profil', { method: 'PUT', body: {
      meno: u.meno, priezvisko: u.priezvisko, datumNarodenia: u.datumNarodenia || null, hmotnostKg: u.hmotnostKg ? Number(u.hmotnostKg.replace(',', '.')) : null,
    } })));
  };
  return (
    <Karta nadpis={t('Osobné údaje')}>
      <form onSubmit={odosli}>
        <div className="riadok">
          <label>{t('Meno')}<input required value={u.meno} onChange={(e) => setU({ ...u, meno: e.target.value })} /></label>
          <label>{t('Priezvisko')}<input required value={u.priezvisko} onChange={(e) => setU({ ...u, priezvisko: e.target.value })} /></label>
        </div>
        <div className="riadok">
          <label>{t('Dátum narodenia')}<input type="date" value={u.datumNarodenia} onChange={(e) => setU({ ...u, datumNarodenia: e.target.value })} /></label>
          <label>{t('Hmotnosť (kg)')}<input inputMode="decimal" value={u.hmotnostKg} onChange={(e) => setU({ ...u, hmotnostKg: e.target.value })} /></label>
        </div>
        <Uloz {...s} />
      </form>
    </Karta>
  );
}

function Vykonnost({ p, ulozene }: { p: ProfilDTO; ulozene: () => void }) {
  const v = p.vykonnost;
  const [u, setU] = useState({ ftpW: v.ftpW?.toString() ?? '', maxTep: v.maxTep?.toString() ?? '', pokojovyTep: v.pokojovyTep?.toString() ?? '', prahovyTep: v.prahovyTep?.toString() ?? '' });
  // po použití odhadu alebo automatickej aktualizácii z tréningov sa formulár naplní novými hodnotami
  useEffect(() => setU({ ftpW: v.ftpW?.toString() ?? '', maxTep: v.maxTep?.toString() ?? '', pokojovyTep: v.pokojovyTep?.toString() ?? '', prahovyTep: v.prahovyTep?.toString() ?? '' }),
    [v.ftpW, v.maxTep, v.pokojovyTep, v.prahovyTep]);
  const s = useUlozenie();
  const n = (x: string) => (x ? Number(x) : null);
  const odosli = (e: FormEvent) => {
    e.preventDefault();
    s.vykonaj(async () => { await api('/profil/vykonnost', { method: 'PUT', body: { ftpW: n(u.ftpW), maxTep: n(u.maxTep), pokojovyTep: n(u.pokojovyTep), prahovyTep: n(u.prahovyTep) } }); ulozene(); });
  };
  return (
    <Karta nadpis={t('Výkonnostný profil')}>
      <form onSubmit={odosli}>
        <div className="riadok">
          <label><span>FTP (W) {v.ftpAutomaticky && <span className="stav stav-upravena">{t('z tréningov')}</span>}</span><input type="number" min={50} max={600} value={u.ftpW} onChange={(e) => setU({ ...u, ftpW: e.target.value })} /></label>
          <label><span>{t('Max. tep')}{' '}{v.maxTepAutomaticky && <span className="stav stav-upravena">{t('z tréningov')}</span>}</span><input type="number" min={100} max={230} value={u.maxTep} onChange={(e) => setU({ ...u, maxTep: e.target.value })} /></label>
          <label><span>{t('Pokojový tep')}{' '}{v.pokojovyTepAutomaticky && <span className="stav stav-upravena">{t('z Garminu')}</span>}</span><input type="number" min={30} max={100} value={u.pokojovyTep} onChange={(e) => setU({ ...u, pokojovyTep: e.target.value })} /></label>
          <label><span>{t('Prahový tep')}{' '}{v.prahovyTepAutomaticky && <span className="stav stav-upravena">{t('z tréningov')}</span>}</span>
            <input type="number" min={80} max={220} value={u.prahovyTep} placeholder={v.pouzityPrahovyTep ? '≈ ' + v.pouzityPrahovyTep : ''}
              onChange={(e) => setU({ ...u, prahovyTep: e.target.value })} /></label>
        </div>
        <p className="napoveda">{t('FTP je výkon, ktorý udržíte približne hodinu. Ak ho nepoznáte, použite 95 % z priemeru 20-minútového testu. Prahový tep určuje záťaž tréningov bez wattmetra; ak je prázdny, použije sa 90 % max. tepu.')}{p.hmotnostKg && v.ftpW && <> {' '}{t('Pomer výkonu k hmotnosti:')}{' '}<b>{cislo(v.ftpW / p.hmotnostKg, 2)} W/kg</b>.</>}</p>
        <Uloz {...s} />
      </form>
      <OdhadZTreningov p={p} zmenene={ulozene} />
      {v.zony.length > 0 && (
        <table className="tabulka zony">
          <thead><tr><th>{t('Výkonnostná zóna')}</th><th className="cislo">{t('Výkon')}</th></tr></thead>
          <tbody>
            {v.zony.map((z, i) => (
              <tr key={z.nazov}><td><span className={'zona-bod z' + (i + 1)} />{tr(z.nazov)}</td><td className="cislo">{z.odW} – {z.doW ?? '∞'} W</td></tr>
            ))}
          </tbody>
        </table>
      )}
    </Karta>
  );
}

/** Odhad FTP a max. tepu zo zaznamenaných a synchronizovaných tréningov; použitie je na cyklistovi, hodnoty ostávajú upraviteľné. */
function OdhadZTreningov({ p, zmenene }: { p: ProfilDTO; zmenene: () => void }) {
  const v = p.vykonnost;
  const odhad = useNacitaj(() => api<OdhadVykonnosti>('/profil/odhad'), [v.ftpW, v.maxTep, v.prahovyTep, v.pokojovyTep, v.ftpAutomaticky, v.maxTepAutomaticky, v.prahovyTepAutomaticky, v.pokojovyTepAutomaticky]);
  const [chyba, setChyba] = useState<ApiChyba | null>(null);
  const o = odhad.data;
  if (!o) return null;
  async function pouzi(ftp: boolean, maxTep: boolean, prahovyTep = false, pokojovyTep = false) {
    setChyba(null);
    try { await api('/profil/odhad', { body: { ftp, maxTep, prahovyTep, pokojovyTep } }); zmenene(); } catch (e) { setChyba(e as ApiChyba); }
  }
  const ftpInak = o.ftpW !== null && (!v.ftpAutomaticky || o.ftpW !== v.ftpW);
  const tepInak = o.maxTep !== null && (!v.maxTepAutomaticky || o.maxTep !== v.maxTep);
  const prahInak = o.prahovyTep !== null && (!v.prahovyTepAutomaticky || o.prahovyTep !== v.prahovyTep);
  const pokojInak = o.pokojovyTep !== null && (!v.pokojovyTepAutomaticky || o.pokojovyTep !== v.pokojovyTep);
  return (
    <div className="hlasenie info">
      <strong>{t('Odhad z vašich tréningov')}</strong>
      <table className="tabulka">
        <tbody>
          <tr>
            <th>FTP</th>
            <td>{o.ftpW !== null
              ? <><b>{o.ftpW} W</b> <span className="napoveda">{t('= 95 % z najlepších 20 min (')}{o.najlepsich20MinW} W, {o.ftpTrening}, {datum(o.ftpDatum!)})</span></>
              : <span className="napoveda">{t('na odhad treba jazdu s wattmetrom dlhšiu ako 20 min za posledných 90 dní')}</span>}</td>
            <td className="cislo">{v.ftpAutomaticky && o.ftpW === v.ftpW ? <span className="napoveda">{t('používa sa')}</span>
              : ftpInak && <button className="tlacidlo male" onClick={() => pouzi(true, false)}>{t('Použiť')}</button>}</td>
          </tr>
          <tr>
            <th>{t('Max. tep')}</th>
            <td>{o.maxTep !== null
              ? <><b>{o.maxTep}</b> <span className="napoveda">{t('najvyšší nameraný (')}{o.maxTepTrening}, {datum(o.maxTepDatum!)})</span></>
              : <span className="napoveda">{t('tréningy zatiaľ nemajú záznam tepu')}</span>}</td>
            <td className="cislo">{v.maxTepAutomaticky && o.maxTep === v.maxTep ? <span className="napoveda">{t('používa sa')}</span>
              : tepInak && <button className="tlacidlo male" onClick={() => pouzi(false, true)}>{t('Použiť')}</button>}</td>
          </tr>
          <tr>
            <th>{t('Prahový tep')}</th>
            <td>{o.prahovyTep !== null
              ? <><b>{o.prahovyTep}</b> <span className="napoveda">{t('= 95 % z najvyššieho 20-min priemeru (')}{o.najlepsich20MinTep}, {o.prahTrening}, {datum(o.prahDatum!)})</span></>
              : <span className="napoveda">{t('na odhad treba jazdu so záznamom tepu dlhšiu ako 20 min za posledných 90 dní')}</span>}</td>
            <td className="cislo">{v.prahovyTepAutomaticky && o.prahovyTep === v.prahovyTep ? <span className="napoveda">{t('používa sa')}</span>
              : prahInak && <button className="tlacidlo male" onClick={() => pouzi(false, false, true)}>{t('Použiť')}</button>}</td>
          </tr>
          <tr>
            <th>{t('Pokojový tep')}</th>
            <td>{o.pokojovyTep !== null
              ? <><b>{o.pokojovyTep}</b> <span className="napoveda">{t('medián denných hodnôt z Garmin Connect za 14 dní (')}{o.pokojovyTepDni} {' '}{t('dní)')}</span></>
              : <span className="napoveda">{t('z tréningov sa určiť nedá – prepojte Garmin Connect alebo ho zmerajte ráno po prebudení')}</span>}</td>
            <td className="cislo">{v.pokojovyTepAutomaticky && o.pokojovyTep === v.pokojovyTep ? <span className="napoveda">{t('používa sa')}</span>
              : pokojInak && <button className="tlacidlo male" onClick={() => pouzi(false, false, false, true)}>{t('Použiť')}</button>}</td>
          </tr>
        </tbody>
      </table>
      <p className="napoveda">
        {t('Hodnoty označené „z tréningov“ sa po každej synchronizácii aktualizujú samé. Keď hodnotu prepíšete vo formulári, ostane vaša, kým znova nezvolíte Použiť. Pokojový tep prichádza z denných súhrnov Garmin Connect alebo ho zmerajte ráno po prebudení. Po zmene profilu sa prepočíta záťaž (TSS) tréningov aj kondícia.')}</p>
      <Chyba chyba={chyba} />
    </div>
  );
}

function Dostupnost({ p, ulozene }: { p: ProfilDTO; ulozene: () => void }) {
  const [minutyDna, setMinuty] = useState<number[]>(() => DNI.map((_, i) => p.dostupnost.find((d) => d.den === i + 1)?.minuty ?? 0));
  useEffect(() => setMinuty(DNI.map((_, i) => p.dostupnost.find((d) => d.den === i + 1)?.minuty ?? 0)), [p.dostupnost]);
  const s = useUlozenie();
  const spolu = minutyDna.reduce((a, b) => a + b, 0);
  const odosli = (e: FormEvent) => {
    e.preventDefault();
    s.vykonaj(async () => { await api('/profil/dostupnost', { method: 'PUT', body: minutyDna.map((m, i) => ({ den: i + 1, minuty: m })) }); ulozene(); });
  };
  return (
    <Karta nadpis={t('Časová dostupnosť')} akcia={<span className="napoveda">{t('spolu {0} týždenne', minuty(spolu))}</span>}>
      <form onSubmit={odosli}>
        <div className="dostupnost">
          {DNI.map((d, i) => (
            <label key={d} className="dostupnost-den">
              <span>{d}</span>
              <input type="range" min={0} max={300} step={15} value={minutyDna[i]} onChange={(e) => setMinuty(minutyDna.map((m, j) => (j === i ? Number(e.target.value) : m)))} />
              <span className="cislo">{minutyDna[i] ? minuty(minutyDna[i]) : t('voľno')}</span>
            </label>
          ))}
        </div>
        <p className="napoveda">{t('Plán rozloží tréningy podľa dostupného času – najdlhšie jazdy pripadnú na dni s najviac časom.')}</p>
        <Uloz {...s} />
      </form>
    </Karta>
  );
}

function Ciele({ p, zmenene }: { p: ProfilDTO; zmenene: () => void }) {
  const [u, setU] = useState({ popis: '', metrika: 'FTP', cielovaHodnota: '', termin: '' });
  const [chyba, setChyba] = useState<ApiChyba | null>(null);
  async function pridaj(e: FormEvent) {
    e.preventDefault();
    try {
      await api('/profil/ciele', { body: { popis: u.popis, metrika: u.metrika, cielovaHodnota: Number(u.cielovaHodnota.replace(',', '.')), termin: u.termin || null } });
      setU({ popis: '', metrika: 'FTP', cielovaHodnota: '', termin: '' });
      setChyba(null);
      zmenene();
    } catch (err) { setChyba(err as ApiChyba); }
  }
  async function zmaz(id: number) {
    try { await api(`/profil/ciele/${id}`, { method: 'DELETE' }); zmenene(); } catch (err) { setChyba(err as ApiChyba); }
  }
  return (
    <Karta nadpis={t('Tréningové ciele')}>
      {p.ciele.length > 0 && (
        <ul className="zoznam">
          {p.ciele.map((c) => (
            <li key={c.id}>
              <div className="rast"><strong>{c.popis}</strong><div className="napoveda">{METRIKY[c.metrika]}: {cislo(c.cielovaHodnota)}{c.termin && t(' · do {0}', datum(c.termin))}</div></div>
              <button className="tlacidlo male nebezpecne-obrys" onClick={() => zmaz(c.id)} aria-label={t('Zmazať cieľ')}>×</button>
            </li>
          ))}
        </ul>
      )}
      <form onSubmit={pridaj} className="novy-ciel">
        <label>{t('Nový cieľ')}<input required maxLength={200} value={u.popis} placeholder={t('napr. Zvýšiť FTP na 270 W')} onChange={(e) => setU({ ...u, popis: e.target.value })} /></label>
        <div className="riadok">
          <label>{t('Metrika')}<select value={u.metrika} onChange={(e) => setU({ ...u, metrika: e.target.value })}>
            {Object.entries(METRIKY).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
          </select></label>
          <label>{t('Hodnota')}<input required inputMode="decimal" value={u.cielovaHodnota} onChange={(e) => setU({ ...u, cielovaHodnota: e.target.value })} /></label>
          <label>{t('Termín')}<input type="date" value={u.termin} onChange={(e) => setU({ ...u, termin: e.target.value })} /></label>
        </div>
        <Chyba chyba={chyba} />
        <button className="tlacidlo">{t('+ Pridať cieľ')}</button>
      </form>
    </Karta>
  );
}

// návrat z autorizácie sa spracuje len raz (React v režime StrictMode spúšťa efekty dvakrát)
let navratSpracovany = false;

function Prepojenia({ p, zmenene }: { p: ProfilDTO; zmenene: () => void }) {
  const info = useNacitaj(() => api<InfoPlatforiem>('/prepojenia/platformy'));
  const [chyba, setChyba] = useState<ApiChyba | null>(null);
  const [sprava, setSprava] = useState<string | null>(null);
  const [presmerovanie, setPresmerovanie] = useState<Platforma | null>(null);

  // návrat z autorizácie platformy: ?code=…&state=STRAVA.xyz&scope=… alebo ?error=access_denied
  useEffect(() => {
    const q = new URLSearchParams(window.location.search);
    const stav = q.get('state');
    if (navratSpracovany || !stav || (!q.get('code') && !q.get('error'))) return;
    navratSpracovany = true;
    window.history.replaceState(null, '', window.location.pathname + '#/profil');
    const platforma = stav.split('.')[0] as Platforma;
    if (q.get('error')) {
      setChyba(new ApiChyba(t('Prístup na platforme ') + nazov(platforma) + t(' ste nepovolili – účet nie je prepojený.')));
      return;
    }
    api(`/prepojenia/${platforma}`, { body: { kod: q.get('code'), stav, scope: q.get('scope') } })
      .then(() => { setSprava(t('Účet {0} je prepojený.', nazov(platforma))); zmenene(); })
      .catch((e) => setChyba(e as ApiChyba));
  }, [zmenene]);

  async function prepoj(platforma: Platforma) {
    setChyba(null);
    try {
      if (info.data?.[platforma]?.demo) {
        await api(`/prepojenia/${platforma}`, { body: {} });
        zmenene();
        return;
      }
      setPresmerovanie(platforma);
      const { url } = await api<{ url: string }>(`/prepojenia/${platforma}/autorizacia`, { method: 'POST' });
      window.location.href = url;
    } catch (e) {
      setPresmerovanie(null);
      setChyba(e as ApiChyba);
    }
  }
  async function zrus(platforma: Platforma) {
    try { await api(`/prepojenia/${platforma}`, { method: 'DELETE' }); setSprava(null); zmenene(); } catch (e) { setChyba(e as ApiChyba); }
  }
  return (
    <Karta nadpis={t('Prepojenie s platformami')}>
      {sprava && <div className="hlasenie ok">{sprava}</div>}
      <div className="mriezka-2 bez-medzery">
        {(['STRAVA', 'GARMIN'] as Platforma[]).map((pl) => {
          const pr = p.prepojenia.find((x) => x.platforma === pl && x.aktivne);
          const i = info.data?.[pl];
          return (
            <div key={pl} className="platforma">
              <div className={'platforma-logo ' + pl.toLowerCase()}>{pl === 'STRAVA' ? 'S' : 'G'}</div>
              <div className="rast">
                <strong>{nazov(pl)}</strong>
                <div className="napoveda">
                  {pr ? t('Prepojené{0}', pr.synchronizovane ? t(' · posledné údaje {0}', datum(pr.synchronizovane) + ' ' + cas(pr.synchronizovane)) : '') : t('Neprepojené')}
                  {i && ` · ${POPIS_REZIMU[i.rezim]}`}
                  {!i && info.data && t(' · na serveri nie je nastavená')}
                </div>
              </div>
              {pr ? <button className="tlacidlo nebezpecne-obrys" onClick={() => zrus(pl)}>{t('Zrušiť')}</button>
                : <button className="tlacidlo hlavne" disabled={!i || presmerovanie !== null} onClick={() => prepoj(pl)}>
                    {presmerovanie === pl ? t('Presmerúvam…') : t('Prepojiť')}
                  </button>}
            </div>
          );
        })}
      </div>
      <p className="napoveda">
        {t('Po kliknutí na Prepojiť vás presmerujeme na stránku platformy, kde povolíte čítanie aktivít; Cadence nikdy nevidí vaše heslo. Prístupové tokeny sa ukladajú šifrované a zrušením prepojenia sa prístup odvolá aj na platforme.')}</p>
      <Chyba chyba={chyba} />
    </Karta>
  );
}

const POPIS_REZIMU: Record<RezimPlatformy, string> = {
  UKAZKA: t('ukážkový režim (vzorové jazdy)'),
  STAHOVANIE: t('synchronizácia na požiadanie'),
  PUSH: t('aktivity prichádzajú automaticky'),
};

function nazov(p: Platforma) {
  return p === 'STRAVA' ? 'Strava' : 'Garmin Connect';
}
