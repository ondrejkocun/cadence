import { useState } from 'react';
import { api, ApiChyba, type DruhUpravy, type IcalOdber, type Plan as PlanDTO, type Preteky, type UpravaPlanu } from '../api';
import { Chyba, Hlavicka, Karta, Nacitavanie, StitokObdobia, StitokPriority, useNacitaj } from '../komponenty/spolocne';
import { nacitajSezony } from '../komponenty/sezona';
import { FARBY, StlpcovyGraf } from '../komponenty/Grafy';
import { cas, cislo, datum, datumKratko, denVTyzdni, iso, minuty, OBDOBIA, STAVY, TYPY, zIso } from '../format';

/** UC08 Vytvorenie tréningového plánu, UC09 Potvrdenie, UC11 Prepočet. */
export default function Plan() {
  const sezony = useNacitaj(nacitajSezony, []);
  const sezona = sezony.data?.aktualna ?? null;
  const plan = useNacitaj(() => (sezona ? api<PlanDTO | undefined>(`/plan?sezonaId=${sezona.id}`) : Promise.resolve(undefined)), [sezona?.id]);
  const preteky = useNacitaj(() => (sezona ? api<Preteky[]>(`/sezony/${sezona.id}/preteky`) : Promise.resolve([])), [sezona?.id]);
  const [chyba, setChyba] = useState<ApiChyba | null>(null);
  const [pracuje, setPracuje] = useState(false);
  const [otvorenyTyzden, setOtvorenyTyzden] = useState<string | null>(null);

  async function akcia(cesta: string, body?: unknown) {
    setPracuje(true);
    setChyba(null);
    try {
      plan.setData(await api<PlanDTO>(cesta, { method: 'POST', body }));
    } catch (e) {
      setChyba(e as ApiChyba);
    } finally {
      setPracuje(false);
    }
  }

  if (sezony.nacitava && !sezony.data) return <Nacitavanie />;
  if (!sezona) {
    return (
      <>
        <Hlavicka nadpis="Tréningový plán" />
        <Karta><p>Najprv založte sezónu a pridajte preteky v <a href="#/kalendar">kalendári</a>.</p></Karta>
      </>
    );
  }
  const p = plan.data;
  const dnes = iso(new Date());
  const pretekyPodlaId = new Map((preteky.data ?? []).map((x) => [x.id, x]));
  const zaciatok = p ? zIso(p.obdobia[0]?.datumOd ?? sezona.zaciatok).getTime() : 0;
  const koniec = p ? zIso(p.obdobia[p.obdobia.length - 1]?.datumDo ?? sezona.koniec).getTime() : 1;
  const pozicia = (d: string) => ((zIso(d).getTime() - zaciatok) / (koniec - zaciatok)) * 100;

  return (
    <>
      <Hlavicka nadpis="Tréningový plán" podnadpis={<>{sezona.nazov}{p && <> · <span className={'stav-planu ' + p.stav.toLowerCase()}>{p.stav === 'NAVRH' ? 'návrh – čaká na potvrdenie' : `potvrdený ${datum(p.potvrdeny)}`}</span></>}</>}>
        {!p && <button className="tlacidlo hlavne" disabled={pracuje} onClick={() => akcia('/plan/navrh', { sezonaId: sezona.id })}>Navrhnúť plán</button>}
        {p?.stav === 'NAVRH' && <>
          <button className="tlacidlo" disabled={pracuje} onClick={() => akcia('/plan/navrh', { sezonaId: sezona.id })}>Navrhnúť znova</button>
          <button className="tlacidlo hlavne" disabled={pracuje} onClick={() => akcia(`/plan/${p.id}/potvrd`)}>Potvrdiť plán</button>
        </>}
        {p?.stav === 'POTVRDENY' && <button className="tlacidlo" disabled={pracuje} onClick={() => akcia(`/plan/${p.id}/prepocitaj`)}>Prepočítať od zajtra</button>}
      </Hlavicka>
      <Chyba chyba={chyba ?? plan.chyba} />
      {chyba?.status === 422 && <p className="napoveda">Doplňte chýbajúce údaje v <a href="#/profil">profile</a> alebo v <a href="#/kalendar">kalendári</a> a skúste to znova.</p>}

      {plan.nacitava && !p ? <Nacitavanie /> : !p ? (
        <Karta nadpis="Plán zatiaľ nie je vytvorený">
          <p>Systém z vašich pretekov, výkonnosti (FTP) a týždennej časovej dostupnosti navrhne periodizáciu sezóny:
            obdobie <b>základné</b> → <b>budovanie</b> → <b>vrchol</b> pred pretekmi s prioritou A → <b>regenerácia</b> po nich.</p>
          <p>Návrh si pred potvrdením môžete prezrieť a vytvoriť znova.</p>
        </Karta>
      ) : (
        <>
          <Karta nadpis="Periodizácia sezóny">
            <div className="os-sezony">
              {p.obdobia.map((o) => (
                <div key={o.id} className={'usek obdobie-' + o.typ.toLowerCase()}
                  style={{ left: pozicia(o.datumOd) + '%', width: Math.max(0.6, pozicia(o.datumDo) - pozicia(o.datumOd) + 100 * 86400000 / (koniec - zaciatok)) + '%' }}
                  title={`${OBDOBIA[o.typ]}: ${datum(o.datumOd)} – ${datum(o.datumDo)}, ${cislo(o.objemHodTyzden, 1)} h/týždeň`}>
                  <span>{OBDOBIA[o.typ]}</span>
                </div>
              ))}
              {dnes >= iso(new Date(zaciatok)) && dnes <= iso(new Date(koniec)) && <div className="znacka-dnes" style={{ left: pozicia(dnes) + '%' }}><span>dnes</span></div>}
              {(preteky.data ?? []).filter((x) => x.priorita !== 'C').map((x) => (
                <div key={x.id} className="znacka-pretekov" style={{ left: pozicia(x.datum) + '%' }} title={`${x.nazov} (${datum(x.datum)})`}>
                  <StitokPriority p={x.priorita} />
                </div>
              ))}
            </div>
            <div className="os-popisy">
              <span>{datum(p.obdobia[0]?.datumOd)}</span>
              <span>{datum(p.obdobia[p.obdobia.length - 1]?.datumDo)}</span>
            </div>
            <table className="tabulka">
              <thead><tr><th>Obdobie</th><th>Od</th><th>Do</th><th>Cieľ</th><th className="cislo">Objem</th></tr></thead>
              <tbody>
                {p.obdobia.map((o) => (
                  <tr key={o.id}>
                    <td><StitokObdobia typ={o.typ} /></td><td>{datum(o.datumOd)}</td><td>{datum(o.datumDo)}</td>
                    <td>{o.cielPretekyId ? pretekyPodlaId.get(o.cielPretekyId)?.nazov ?? '–' : '–'}</td>
                    <td className="cislo">{cislo(o.objemHodTyzden, 1)} h/týž.</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </Karta>

          <Karta nadpis="Týždenná záťaž (TSS)">
            <StlpcovyGraf vyska={200} polozky={p.tyzdne.map((t) => ({
              popis: t.pondelok.slice(8, 10) === '01' || p.tyzdne.indexOf(t) % 4 === 0 ? datumKratko(t.pondelok) : '',
              hodnota: t.skutocnyTSS, plan: t.planovanyTSS, farba: FARBY.skutocnost,
              titulok: `Týždeň od ${datum(t.pondelok)}: plán ${cislo(t.planovanyTSS)} TSS (${cislo(t.hodiny, 1)} h), skutočnosť ${cislo(t.skutocnyTSS)} TSS`,
            }))} />
            <div className="legenda">
              <span><i style={{ background: FARBY.plan }} /> Plánovaný TSS</span>
              <span><i style={{ background: FARBY.skutocnost }} /> Skutočný TSS</span>
              <span className="napoveda">Každý 4. týždeň je odľahčený.</span>
            </div>
          </Karta>

          <div className="mriezka-2">
            <HistoriaUprav />
            <OdberKalendara />
          </div>

          <Karta nadpis="Tréningy po týždňoch">
            <div className="tyzdne">
              {p.tyzdne.map((t) => {
                const jednotky = p.jednotky.filter((j) => j.datum >= t.pondelok && j.datum < iso(new Date(zIso(t.pondelok).getTime() + 7 * 86400000)));
                const otvoreny = otvorenyTyzden === t.pondelok || (otvorenyTyzden === null && dnes >= t.pondelok && jednotky.length > 0 && dnes < iso(new Date(zIso(t.pondelok).getTime() + 7 * 86400000)));
                return (
                  <div key={t.pondelok} className={'tyzden' + (otvoreny ? ' otvoreny' : '')}>
                    <button className="tyzden-hlavicka" onClick={() => setOtvorenyTyzden(otvoreny ? '' : t.pondelok)}>
                      <span>{datum(t.pondelok)}</span>
                      {t.obdobie && <StitokObdobia typ={t.obdobie} />}
                      <span className="rast" />
                      <span>{cislo(t.hodiny, 1)} h</span>
                      <span><b>{cislo(t.planovanyTSS)}</b> TSS</span>
                      <span className="sipka">{otvoreny ? '▾' : '▸'}</span>
                    </button>
                    {otvoreny && (
                      <table className="tabulka">
                        <tbody>
                          {jednotky.map((j) => (
                            <tr key={j.id} className={'stav-riadok-' + j.stav.toLowerCase()}>
                              <td>{denVTyzdni(j.datum)} {datumKratko(j.datum)}</td>
                              <td><span className={'farebny-bod typ-' + j.typ.toLowerCase()} /> {TYPY[j.typ]}</td>
                              <td className="popis-jednotky">{j.popis}</td>
                              <td className="cislo">{minuty(j.planovaneTrvanieMin)}</td>
                              <td className="cislo">IF {cislo(j.intenzitaIF, 2)}</td>
                              <td className="cislo">{cislo(j.planovanyTSS)} TSS</td>
                              <td><span className={'stav stav-' + j.stav.toLowerCase()}>{STAVY[j.stav]}</span></td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    )}
                  </div>
                );
              })}
            </div>
          </Karta>
        </>
      )}
    </>
  );
}

const DRUHY_UPRAV: Record<DruhUpravy, string> = {
  INTENZITA: 'Intenzita', PRESUN_VYNECHANEHO: 'Presun vynechaného', PRESUN: 'Ručný presun', OBNOVA: 'Obnovenie',
  UPRAVA: 'Ručná úprava', ZRUSENIE: 'Zrušenie', PREPOCET: 'Prepočet plánu',
};

/** Čo sa v pláne zmenilo, kedy a prečo – pružné prispôsobenie, presuny vynechaných tréningov aj ručné zmeny. */
function HistoriaUprav() {
  const [dni, setDni] = useState(30);
  const upravy = useNacitaj(() => api<UpravaPlanu[]>('/plan/upravy?dni=' + dni), [dni]);
  return (
    <Karta nadpis="História úprav plánu" akcia={
      <select value={dni} style={{ width: 'auto' }} onChange={(e) => setDni(Number(e.target.value))} aria-label="Obdobie histórie">
        <option value={7}>7 dní</option><option value={30}>30 dní</option><option value={90}>90 dní</option>
      </select>}>
      {upravy.nacitava && !upravy.data ? <Nacitavanie /> : <Chyba chyba={upravy.chyba} />}
      {upravy.data && (upravy.data.length === 0
        ? <p className="prazdne">Plán sa za toto obdobie nemenil. Úpravy vznikajú po tréningoch (podľa záťaže a formy) a po vynechaní kľúčového tréningu.</p>
        : (
          <ul className="historia-uprav">
            {upravy.data.map((u) => (
              <li key={u.id}>
                <span className={'stitok-upravy uprava-' + u.druh.toLowerCase()}>{DRUHY_UPRAV[u.druh]}</span>
                <div>
                  <div>{u.popis}</div>
                  {u.dovod && <div className="napoveda">{u.dovod}</div>}
                </div>
                <span className="napoveda kedy">{datum(u.vytvorena)} {cas(u.vytvorena)}</span>
              </li>
            ))}
          </ul>
        ))}
    </Karta>
  );
}

/** Plán a preteky v kalendári telefónu či počítača (iCal) – odber adresy alebo jednorazové stiahnutie súboru .ics. */
function OdberKalendara() {
  const stav = useNacitaj(() => api<IcalOdber>('/plan/ical'));
  const [url, setUrl] = useState<string | null>(null);
  const [chyba, setChyba] = useState<ApiChyba | null>(null);
  const [skopirovane, setSkopirovane] = useState(false);
  async function vytvor() {
    setChyba(null);
    try { const o = await api<IcalOdber>('/plan/ical', { method: 'POST' }); setUrl(o.url ?? null); stav.obnov(); } catch (e) { setChyba(e as ApiChyba); }
  }
  async function zrus() {
    setChyba(null);
    try { await api('/plan/ical', { method: 'DELETE' }); setUrl(null); stav.obnov(); } catch (e) { setChyba(e as ApiChyba); }
  }
  async function kopiruj() {
    if (!url) return;
    await navigator.clipboard.writeText(url);
    setSkopirovane(true);
    setTimeout(() => setSkopirovane(false), 2000);
  }
  const aktivny = url !== null || stav.data?.aktivny;
  return (
    <Karta nadpis="Plán v kalendári">
      <p className="napoveda">
        Tréningy a preteky na rok dopredu ako celodenné udalosti v Google, Apple alebo Outlook kalendári. Zmeny plánu
        (presuny, úpravy intenzity) sa v odberanom kalendári prejavia pri ďalšej aktualizácii.
      </p>
      {url ? (
        <>
          <div className="riadok ical-adresa">
            <input readOnly value={url} onFocus={(e) => e.target.select()} aria-label="Adresa odberu kalendára" />
            <button className="tlacidlo" onClick={kopiruj}>{skopirovane ? 'Skopírované' : 'Kopírovať'}</button>
          </div>
          <p className="napoveda">
            Adresa sa ukáže len teraz – uložte si ju. V Google Kalendári: Ďalšie kalendáre → Z webovej adresy. Odber funguje,
            keď je server dostupný z internetu; na tomto počítači súbor stiahnite a importujte.
          </p>
          <div className="riadok">
            <a className="tlacidlo hlavne" href={url} download="cadence-plan.ics">Stiahnuť .ics</a>
            <button className="tlacidlo" onClick={zrus}>Zrušiť odber</button>
          </div>
        </>
      ) : aktivny ? (
        <>
          <p>Odber je zapnutý. Z bezpečnostných dôvodov sa adresa neukladá – ak ju potrebujete znova, vytvorte novú (stará prestane platiť).</p>
          <div className="riadok">
            <button className="tlacidlo" onClick={vytvor}>Nová adresa</button>
            <button className="tlacidlo" onClick={zrus}>Zrušiť odber</button>
          </div>
        </>
      ) : (
        <button className="tlacidlo hlavne" onClick={vytvor}>Vytvoriť adresu kalendára</button>
      )}
      <Chyba chyba={chyba ?? stav.chyba} />
    </Karta>
  );
}
