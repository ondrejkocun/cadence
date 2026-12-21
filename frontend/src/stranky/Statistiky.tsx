import { useState } from 'react';
import { api, type Preteky, type SezonaPorovnanie, type Statistiky as StatistikyDTO } from '../api';
import { Chyba, Hlavicka, Karta, Nacitavanie, StitokPriority, Ukazovatel, useNacitaj } from '../komponenty/spolocne';
import { FARBY, FARBY_SEZON, GrafFormy, GrafSezon, StlpcovyGraf } from '../komponenty/Grafy';
import { KartaKrivky } from '../komponenty/krivka';
import { KartaPredikcie } from '../komponenty/predikcia';
import { nacitajSezony } from '../komponenty/sezona';
import { cislo, datum, datumKratko, DISCIPLINY, popisFormy, znamienko } from '../format';
import { t } from '../jazyk';

const OBDOBIA = [{ dni: 42, nazov: t('6 týždňov') }, { dni: 90, nazov: t('3 mesiace') }, { dni: 180, nazov: t('6 mesiacov') }, { dni: 365, nazov: t('rok') }];
const METRIKY = { hodiny: t('Hodiny'), km: t('Kilometre'), tss: 'TSS' } as const;
const JEDNOTKY = { hodiny: 'h', km: 'km', tss: 'TSS' } as const;
const CIELE: Record<string, string> = { FTP: 'W', CTL: 'CTL', OBJEM_KM: 'km', UMIESTNENIE: '. miesto', INE: '' };

/** UC17 Prehľad štatistík a progresu, UC18 Vyhodnotenie cieľov. */
export default function Statistiky() {
  const [dni, setDni] = useState(90);
  const [metrika, setMetrika] = useState<keyof typeof METRIKY>('hodiny');
  const { data, chyba, nacitava } = useNacitaj(() => api<StatistikyDTO>(`/statistiky?dni=${dni}`), [dni]);
  const preteky = useNacitaj(async () => {
    const { aktualna } = await nacitajSezony();
    return aktualna ? api<Preteky[]>(`/sezony/${aktualna.id}/preteky`) : [];
  });
  if (nacitava && !data) return <Nacitavanie />;
  if (!data) return <Chyba chyba={chyba} />;
  const a = data.aktualne;

  return (
    <>
      <Hlavicka nadpis={t('Štatistiky')} podnadpis={t('Vývoj kondície, únavy a formy, objem tréningu a plnenie cieľov.')} />
      <div className="mriezka-4">
        <Karta><Ukazovatel nazov={t('Kondícia (CTL)')} hodnota={cislo(a.ctl, 1)} farba={FARBY.ctl} poznamka={t('priemer TSS za 42 dní')} /></Karta>
        <Karta><Ukazovatel nazov={t('Únava (ATL)')} hodnota={cislo(a.atl, 1)} farba={FARBY.atl} poznamka={t('priemer TSS za 7 dní')} /></Karta>
        <Karta><Ukazovatel nazov={t('Forma (TSB)')} hodnota={znamienko(a.tsb, 1) || '0'} farba={FARBY.tsb} poznamka={popisFormy(a.tsb)} /></Karta>
        <Karta><Ukazovatel nazov={t('Plnenie plánu')} hodnota={a.plneniePlanuPct === null ? '–' : cislo(a.plneniePlanuPct, 0)} jednotka={a.plneniePlanuPct === null ? '' : '%'}
          poznamka={t('za 28 dní · {0} TSS za 7 dní', cislo(a.tyzdennyTSS))} /></Karta>
      </div>

      <Karta nadpis={t('Kondícia, únava a forma')} akcia={
        <div className="prepinac male">
          {OBDOBIA.map((o) => <button key={o.dni} className={dni === o.dni ? 'aktivna' : ''} onClick={() => setDni(o.dni)}>{o.nazov}</button>)}
        </div>}>
        <GrafFormy data={data.priebeh} preteky={(preteky.data ?? []).filter((p) => p.priorita !== 'C')} />
      </Karta>

      <KartaPredikcie minulost={data.priebeh} />
      <KartaKrivky dni={dni} nazovObdobia={OBDOBIA.find((o) => o.dni === dni)!.nazov} />

      <div className="mriezka-2 sirsi-prvy">
        <Karta nadpis={t('Týždenný objem – posledných 12 týždňov')} akcia={
          <div className="prepinac male">
            {(Object.keys(METRIKY) as (keyof typeof METRIKY)[]).map((m) => <button key={m} className={metrika === m ? 'aktivna' : ''} onClick={() => setMetrika(m)}>{METRIKY[m]}</button>)}
          </div>}>
          <StlpcovyGraf polozky={data.tyzdne.map((ty) => ({
            popis: datumKratko(ty.pondelok), hodnota: ty[metrika], plan: metrika === 'tss' ? ty.planovanyTSS : undefined, farba: FARBY.ctl,
            titulok: t('Týždeň od {0}: {1} h, {2} km, {3} TSS, {4} tréningov', datum(ty.pondelok), cislo(ty.hodiny, 1), cislo(ty.km), cislo(ty.tss), ty.pocet),
          }))} />
          {metrika === 'tss' && <div className="legenda"><span><i style={{ background: FARBY.plan }} /> {' '}{t('Plánovaný TSS')}</span><span><i style={{ background: FARBY.ctl }} /> {' '}{t('Skutočný TSS')}</span></div>}
        </Karta>
        <Karta nadpis={t('Plnenie plánu po týždňoch')}>
          <ul className="zoznam plnenie">
            {data.tyzdne.slice(-8).reverse().map((ty) => (
              <li key={ty.pondelok}>
                <span className="plnenie-datum">{datumKratko(ty.pondelok)}</span>
                <div className="pruh"><div style={{ width: `${Math.min(100, ty.plneniePct ?? 0)}%`, background: (ty.plneniePct ?? 0) >= 80 ? FARBY.ctl : FARBY.atl }} /></div>
                <span className="cislo">{ty.plneniePct === null ? '–' : `${cislo(ty.plneniePct)} %`}</span>
              </li>
            ))}
          </ul>
        </Karta>
      </div>

      <PorovnanieSezon />

      <div className="mriezka-2">
        <Karta nadpis={t('Ciele')} akcia={<a href="#/profil" className="odkaz">{t('Upraviť →')}</a>}>
          {data.ciele.length === 0 ? <p className="prazdne">{t('Nemáte nastavené ciele.')}</p> : (
            <ul className="zoznam ciele">
              {data.ciele.map((c) => {
                const pct = c.aktualnaHodnota !== null && c.cielovaHodnota > 0 && c.metrika !== 'UMIESTNENIE'
                  ? Math.min(100, (c.aktualnaHodnota / c.cielovaHodnota) * 100) : null;
                return (
                  <li key={c.id}>
                    <div className="rast">
                      <div className="ciel-nadpis"><strong>{c.popis}</strong>{c.splneny && <span className="stitok splneny">{t('splnený')}</span>}</div>
                      {pct !== null && <div className="pruh"><div style={{ width: `${pct}%`, background: c.splneny ? FARBY.ctl : FARBY.atl }} /></div>}
                      <div className="napoveda">
                        {c.aktualnaHodnota !== null ? `${cislo(c.aktualnaHodnota)} / ` : t('cieľ ')}{cislo(c.cielovaHodnota)} {CIELE[c.metrika]}
                        {c.termin && t(' · do {0}', datum(c.termin))}
                      </div>
                    </div>
                  </li>
                );
              })}
            </ul>
          )}
        </Karta>
        <Karta nadpis={t('Výsledky pretekov')}>
          {data.vysledky.length === 0 ? <p className="prazdne">{t('Zatiaľ žiadne odjazdené preteky.')}</p> : (
            <table className="tabulka">
              <thead><tr><th /><th>{t('Preteky')}</th><th>{t('Dátum')}</th><th className="cislo">{t('Umiestnenie')}</th><th className="cislo">{t('Čas')}</th></tr></thead>
              <tbody>
                {data.vysledky.map((v) => (
                  <tr key={v.pretekyId}>
                    <td><StitokPriority p={v.priorita} /></td>
                    <td>{v.nazov}<div className="napoveda">{DISCIPLINY[v.disciplina]}</div></td>
                    <td>{datum(v.datum)}</td>
                    <td className="cislo">{v.umiestnenie ? `${v.umiestnenie}.` : '–'}</td>
                    <td className="cislo">{v.casS ? `${Math.floor(v.casS / 3600)}:${String(Math.floor((v.casS % 3600) / 60)).padStart(2, '0')}:${String(v.casS % 60).padStart(2, '0')}` : '–'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </Karta>
      </div>
    </>
  );
}

/** Porovnanie sezón – kumulatívny objem podľa týždňa sezóny a súčty; staršie sezóny aj k rovnakému týždňu ako prebiehajúca. */
function PorovnanieSezon() {
  const [metrika, setMetrika] = useState<keyof typeof METRIKY>('hodiny');
  const { data, chyba } = useNacitaj(() => api<SezonaPorovnanie[]>('/statistiky/sezony'));
  if (!data) return chyba ? <Chyba chyba={chyba} /> : null;
  if (data.length === 0) return null;
  const prebiehajuca = data.find((s) => s.prebieha);
  const tyzden = prebiehajuca?.tyzdnov;
  const kTyzdnu = (s: SezonaPorovnanie) => tyzden === undefined ? null : s.priebeh[Math.min(tyzden, s.priebeh.length) - 1]?.[metrika] ?? 0;
  const hodnota = (v: number) => metrika === 'hodiny' ? cislo(v, 1) : cislo(v);

  return (
    <Karta nadpis={t('Porovnanie sezón')} akcia={
      <div className="prepinac male">
        {(Object.keys(METRIKY) as (keyof typeof METRIKY)[]).map((m) => <button key={m} className={metrika === m ? 'aktivna' : ''} onClick={() => setMetrika(m)}>{METRIKY[m]}</button>)}
      </div>}>
      <GrafSezon jednotka={JEDNOTKY[metrika]} rady={data.map((s, i) => ({
        nazov: s.nazov, farba: FARBY_SEZON[i % FARBY_SEZON.length], hrubka: i === 0 ? 3 : 2,
        body: s.priebeh.map((b) => ({ tyzden: b.tyzden, hodnota: b[metrika] })),
      }))} />
      {data.length < 2 && <p className="napoveda">{t('Po skončení tejto sezóny a založení ďalšej tu uvidíte, ako sa sezóny líšia týždeň po týždni.')}</p>}
      <table className="tabulka">
        <thead>
          <tr>
            <th>{t('Sezóna')}</th><th className="cislo">{t('Hodiny')}</th><th className="cislo">km</th><th className="cislo">TSS</th>
            <th className="cislo">{t('Tréningy')}</th><th className="cislo">{t('Preteky')}</th>
            {tyzden !== undefined && data.length > 1 && <th className="cislo">{t('{0} k {1}. týždňu', METRIKY[metrika], tyzden)}</th>}
          </tr>
        </thead>
        <tbody>
          {data.map((s, i) => (
            <tr key={s.id}>
              <td>
                <span className="bodka-sezony" style={{ background: FARBY_SEZON[i % FARBY_SEZON.length] }} />{s.nazov}
                <div className="napoveda">{datum(s.zaciatok)} – {datum(s.koniec)}{s.prebieha && <> · {t('prebieha, {0}. týždeň', s.tyzdnov)}</>}</div>
              </td>
              <td className="cislo">{cislo(s.hodiny, 1)}</td>
              <td className="cislo">{cislo(s.km)}</td>
              <td className="cislo">{cislo(s.tss)}</td>
              <td className="cislo">{s.treningov}</td>
              <td className="cislo">{s.prebieha ? `${s.odjazdenychPretekov} / ${s.pretekov}` : s.odjazdenychPretekov}</td>
              {tyzden !== undefined && data.length > 1 && <td className="cislo">{hodnota(kTyzdnu(s) ?? 0)}</td>}
            </tr>
          ))}
        </tbody>
      </table>
    </Karta>
  );
}
