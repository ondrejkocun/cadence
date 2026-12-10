import { useState } from 'react';
import { api, type Preteky, type Statistiky as StatistikyDTO } from '../api';
import { Chyba, Hlavicka, Karta, Nacitavanie, StitokPriority, Ukazovatel, useNacitaj } from '../komponenty/spolocne';
import { FARBY, GrafFormy, StlpcovyGraf } from '../komponenty/Grafy';
import { nacitajSezony } from '../komponenty/sezona';
import { cislo, datum, datumKratko, DISCIPLINY, popisFormy, znamienko } from '../format';

const OBDOBIA = [{ dni: 42, nazov: '6 týždňov' }, { dni: 90, nazov: '3 mesiace' }, { dni: 180, nazov: '6 mesiacov' }, { dni: 365, nazov: 'rok' }];
const METRIKY = { hodiny: 'Hodiny', km: 'Kilometre', tss: 'TSS' } as const;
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
      <Hlavicka nadpis="Štatistiky" podnadpis="Vývoj kondície, únavy a formy, objem tréningu a plnenie cieľov." />
      <div className="mriezka-4">
        <Karta><Ukazovatel nazov="Kondícia (CTL)" hodnota={cislo(a.ctl, 1)} farba={FARBY.ctl} poznamka="priemer TSS za 42 dní" /></Karta>
        <Karta><Ukazovatel nazov="Únava (ATL)" hodnota={cislo(a.atl, 1)} farba={FARBY.atl} poznamka="priemer TSS za 7 dní" /></Karta>
        <Karta><Ukazovatel nazov="Forma (TSB)" hodnota={znamienko(a.tsb, 1) || '0'} farba={FARBY.tsb} poznamka={popisFormy(a.tsb)} /></Karta>
        <Karta><Ukazovatel nazov="Plnenie plánu" hodnota={a.plneniePlanuPct === null ? '–' : cislo(a.plneniePlanuPct, 0)} jednotka={a.plneniePlanuPct === null ? '' : '%'}
          poznamka={`za 28 dní · ${cislo(a.tyzdennyTSS)} TSS za 7 dní`} /></Karta>
      </div>

      <Karta nadpis="Kondícia, únava a forma" akcia={
        <div className="prepinac male">
          {OBDOBIA.map((o) => <button key={o.dni} className={dni === o.dni ? 'aktivna' : ''} onClick={() => setDni(o.dni)}>{o.nazov}</button>)}
        </div>}>
        <GrafFormy data={data.priebeh} preteky={(preteky.data ?? []).filter((p) => p.priorita !== 'C')} />
      </Karta>

      <div className="mriezka-2 sirsi-prvy">
        <Karta nadpis="Týždenný objem – posledných 12 týždňov" akcia={
          <div className="prepinac male">
            {(Object.keys(METRIKY) as (keyof typeof METRIKY)[]).map((m) => <button key={m} className={metrika === m ? 'aktivna' : ''} onClick={() => setMetrika(m)}>{METRIKY[m]}</button>)}
          </div>}>
          <StlpcovyGraf polozky={data.tyzdne.map((t) => ({
            popis: datumKratko(t.pondelok), hodnota: t[metrika], plan: metrika === 'tss' ? t.planovanyTSS : undefined, farba: FARBY.ctl,
            titulok: `Týždeň od ${datum(t.pondelok)}: ${cislo(t.hodiny, 1)} h, ${cislo(t.km)} km, ${cislo(t.tss)} TSS, ${t.pocet} tréningov`,
          }))} />
          {metrika === 'tss' && <div className="legenda"><span><i style={{ background: FARBY.plan }} /> Plánovaný TSS</span><span><i style={{ background: FARBY.ctl }} /> Skutočný TSS</span></div>}
        </Karta>
        <Karta nadpis="Plnenie plánu po týždňoch">
          <ul className="zoznam plnenie">
            {data.tyzdne.slice(-8).reverse().map((t) => (
              <li key={t.pondelok}>
                <span className="plnenie-datum">{datumKratko(t.pondelok)}</span>
                <div className="pruh"><div style={{ width: `${Math.min(100, t.plneniePct ?? 0)}%`, background: (t.plneniePct ?? 0) >= 80 ? FARBY.ctl : FARBY.atl }} /></div>
                <span className="cislo">{t.plneniePct === null ? '–' : `${cislo(t.plneniePct)} %`}</span>
              </li>
            ))}
          </ul>
        </Karta>
      </div>

      <div className="mriezka-2">
        <Karta nadpis="Ciele" akcia={<a href="#/profil" className="odkaz">Upraviť →</a>}>
          {data.ciele.length === 0 ? <p className="prazdne">Nemáte nastavené ciele.</p> : (
            <ul className="zoznam ciele">
              {data.ciele.map((c) => {
                const pct = c.aktualnaHodnota !== null && c.cielovaHodnota > 0 && c.metrika !== 'UMIESTNENIE'
                  ? Math.min(100, (c.aktualnaHodnota / c.cielovaHodnota) * 100) : null;
                return (
                  <li key={c.id}>
                    <div className="rast">
                      <div className="ciel-nadpis"><strong>{c.popis}</strong>{c.splneny && <span className="stitok splneny">splnený</span>}</div>
                      {pct !== null && <div className="pruh"><div style={{ width: `${pct}%`, background: c.splneny ? FARBY.ctl : FARBY.atl }} /></div>}
                      <div className="napoveda">
                        {c.aktualnaHodnota !== null ? `${cislo(c.aktualnaHodnota)} / ` : 'cieľ '}{cislo(c.cielovaHodnota)} {CIELE[c.metrika]}
                        {c.termin && ` · do ${datum(c.termin)}`}
                      </div>
                    </div>
                  </li>
                );
              })}
            </ul>
          )}
        </Karta>
        <Karta nadpis="Výsledky pretekov">
          {data.vysledky.length === 0 ? <p className="prazdne">Zatiaľ žiadne odjazdené preteky.</p> : (
            <table className="tabulka">
              <thead><tr><th /><th>Preteky</th><th>Dátum</th><th className="cislo">Umiestnenie</th><th className="cislo">Čas</th></tr></thead>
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
