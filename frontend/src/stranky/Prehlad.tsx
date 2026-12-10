import { api, type Jednotka, type Prehlad as PrehladDTO } from '../api';
import { prejdi } from '../App';
import { Chyba, Hlavicka, Karta, Nacitavanie, StitokObdobia, StitokPriority, Ukazovatel, useNacitaj } from '../komponenty/spolocne';
import { FARBY, Prstenec, StlpcovyGraf } from '../komponenty/Grafy';
import { cislo, datum, DISCIPLINY, DNI_SKRATKY, minuty, OBDOBIA, popisFormy, STAVY, TYPY, znamienko } from '../format';

/** Úvodná obrazovka – stav formy, dnešný tréning a najbližšie preteky. */
export default function Prehlad() {
  const { data, chyba, nacitava } = useNacitaj(() => api<PrehladDTO>('/prehlad'));
  if (nacitava && !data) return <Nacitavanie />;
  if (!data) return <Chyba chyba={chyba} />;
  const f = data.forma;

  return (
    <>
      <Hlavicka nadpis={`Ahoj, ${data.meno}`}
        podnadpis={data.obdobie
          ? <>Obdobie <StitokObdobia typ={data.obdobie.typ} /> – {data.obdobie.tyzden}. týždeň · {data.sezona?.nazov}</>
          : data.sezona ? data.sezona.nazov : 'Zatiaľ nemáte sezónu – začnite v kalendári.'}>
        <button className="tlacidlo hlavne" onClick={() => prejdi('treningy')}>+ Zaznamenať tréning</button>
      </Hlavicka>
      <Chyba chyba={chyba} />

      <div className="mriezka-4">
        <Karta><Ukazovatel nazov="Kondícia (CTL)" hodnota={cislo(f.ctl, 0)} farba={FARBY.ctl}
          poznamka={f.ctlZmena7 !== null ? `${znamienko(f.ctlZmena7)} za 7 dní` : 'dlhodobá záťaž (42 dní)'} /></Karta>
        <Karta><Ukazovatel nazov="Únava (ATL)" hodnota={cislo(f.atl, 0)} farba={FARBY.atl}
          poznamka={f.atlZmena7 !== null ? `${znamienko(f.atlZmena7)} za 7 dní` : 'krátkodobá záťaž (7 dní)'} /></Karta>
        <Karta><Ukazovatel nazov="Forma (TSB)" hodnota={znamienko(f.tsb, 0) || '0'} farba={FARBY.tsb} poznamka={popisFormy(f.tsb)} /></Karta>
        <Karta><Ukazovatel nazov="Do hlavných pretekov" hodnota={data.dniDoAPretekov ?? '–'} jednotka={data.dniDoAPretekov !== null ? 'dní' : ''}
          poznamka={data.hlavnePreteky ?? 'bez pretekov s prioritou A'} /></Karta>
      </div>

      <div className="mriezka-2">
        <Karta nadpis="Dnešný tréning" akcia={<a href="#/kalendar" className="odkaz">Kalendár →</a>}>
          {data.dnesneTreningy.length === 0 ? (
            <p className="prazdne">Dnes nemáte naplánovaný tréning – deň voľna.</p>
          ) : data.dnesneTreningy.map((j) => <DnesnaJednotka key={j.id} j={j} />)}
          {data.poslednyTrening && <p className="napoveda">Posledný zaznamenaný tréning: {datum(data.poslednyTrening)}</p>}
        </Karta>

        <Karta nadpis="Najbližšie preteky" akcia={<a href="#/kalendar" className="odkaz">Všetky →</a>}>
          {data.najblizsiePreteky.length === 0 ? <p className="prazdne">Žiadne nadchádzajúce preteky.</p> : (
            <ul className="zoznam">
              {data.najblizsiePreteky.map((p) => (
                <li key={p.id}>
                  <StitokPriority p={p.priorita} />
                  <div className="rast">
                    <strong>{p.nazov}</strong>
                    <div className="napoveda">{datum(p.datum)} · {DISCIPLINY[p.disciplina]}</div>
                  </div>
                  <div className="odpocet"><strong>{p.dni}</strong> dní</div>
                </li>
              ))}
            </ul>
          )}
        </Karta>
      </div>

      <div className="mriezka-2 sirsi-prvy">
        <Karta nadpis="Tento týždeň – plán a skutočnosť (TSS)">
          <StlpcovyGraf jednotka="TSS" polozky={data.tyzden.map((d, i) => ({
            popis: DNI_SKRATKY[i], hodnota: d.skutocnyTSS ?? 0, plan: d.planovanyTSS, farba: FARBY.skutocnost,
            titulok: `${DNI_SKRATKY[i]}: plán ${cislo(d.planovanyTSS)} TSS, skutočnosť ${d.skutocnyTSS === null ? '–' : cislo(d.skutocnyTSS)} TSS`,
          }))} />
          <div className="legenda">
            <span><i style={{ background: FARBY.plan }} /> Plánovaný TSS</span>
            <span><i style={{ background: FARBY.skutocnost }} /> Skutočný TSS</span>
          </div>
        </Karta>
        <Karta nadpis="Plnenie plánu">
          <Prstenec pct={data.plneniePlanuPct} popis="za posledných 28 dní" />
          {data.obdobie && (
            <p className="napoveda stred">Obdobie {OBDOBIA[data.obdobie.typ].toLowerCase()} do {datum(data.obdobie.doDna)}</p>
          )}
        </Karta>
      </div>
    </>
  );
}

function DnesnaJednotka({ j }: { j: Jednotka }) {
  return (
    <div className={'dnesna typ-' + j.typ.toLowerCase()}>
      <div className="dnesna-typ">{TYPY[j.typ]}</div>
      <div className="dnesna-popis">{j.popis}</div>
      <div className="dnesna-udaje">
        <span><strong>{minuty(j.planovaneTrvanieMin)}</strong> trvanie</span>
        <span><strong>{cislo(j.intenzitaIF, 2)}</strong> IF</span>
        <span><strong>{cislo(j.planovanyTSS)}</strong> TSS</span>
      </div>
      <div className="napoveda">
        Stav: {STAVY[j.stav]}
        {j.povodnaIntenzitaIF !== null && ` · intenzita upravená z ${cislo(j.povodnaIntenzitaIF, 2)} podľa únavy`}
      </div>
    </div>
  );
}
