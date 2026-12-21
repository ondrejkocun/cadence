import { api, rezimTrenera, type Jednotka, type Prehlad as PrehladDTO } from '../api';
import { prejdi } from '../App';
import { Chyba, Hlavicka, Karta, Nacitavanie, StitokObdobia, StitokPriority, Ukazovatel, useNacitaj } from '../komponenty/spolocne';
import { RannyDotaznik } from '../komponenty/dotaznik';
import { FARBY, Prstenec, StlpcovyGraf } from '../komponenty/Grafy';
import { cislo, datum, DISCIPLINY, DNI_SKRATKY, minuty, OBDOBIA, popisFormy, STAVY, TYPY, znamienko } from '../format';
import { t, tr } from '../jazyk';

/** Úvodná obrazovka – stav formy, dnešný tréning a najbližšie preteky. */
export default function Prehlad() {
  const { data, chyba, nacitava, obnov } = useNacitaj(() => api<PrehladDTO>('/prehlad'));
  if (nacitava && !data) return <Nacitavanie />;
  if (!data) return <Chyba chyba={chyba} />;
  const f = data.forma;

  return (
    <>
      <Hlavicka nadpis={rezimTrenera.aktualny()?.meno ?? t('Ahoj, {0}', data.meno)}
        podnadpis={data.obdobie
          ? <>{t('Obdobie')}{' '}<StitokObdobia typ={data.obdobie.typ} /> – {t('{0}. týždeň', data.obdobie.tyzden)} · {data.sezona?.nazov}</>
          : data.sezona ? data.sezona.nazov : t('Zatiaľ nemáte sezónu – začnite v kalendári.')}>
        {!rezimTrenera.aktualny() && <button className="tlacidlo hlavne" onClick={() => prejdi('treningy')}>{t('+ Zaznamenať tréning')}</button>}
      </Hlavicka>
      <Chyba chyba={chyba} />

      <div className="mriezka-4">
        <Karta><Ukazovatel nazov={t('Kondícia (CTL)')} hodnota={cislo(f.ctl, 0)} farba={FARBY.ctl}
          poznamka={f.ctlZmena7 !== null ? t('{0} za 7 dní', znamienko(f.ctlZmena7)) : t('dlhodobá záťaž (42 dní)')} /></Karta>
        <Karta><Ukazovatel nazov={t('Únava (ATL)')} hodnota={cislo(f.atl, 0)} farba={FARBY.atl}
          poznamka={f.atlZmena7 !== null ? t('{0} za 7 dní', znamienko(f.atlZmena7)) : t('krátkodobá záťaž (7 dní)')} /></Karta>
        <Karta><Ukazovatel nazov={t('Forma (TSB)')} hodnota={znamienko(f.tsb, 0) || '0'} farba={FARBY.tsb} poznamka={popisFormy(f.tsb)} /></Karta>
        <Karta><Ukazovatel nazov={t('Do hlavných pretekov')} hodnota={data.dniDoAPretekov ?? '–'} jednotka={data.dniDoAPretekov !== null ? t('dní') : ''}
          poznamka={data.hlavnePreteky ?? t('bez pretekov s prioritou A')} /></Karta>
      </div>

      {!rezimTrenera.aktualny() && <RannyDotaznik zmenene={obnov} />}

      <div className="mriezka-2">
        <Karta nadpis={t('Dnešný tréning')} akcia={<a href="#/kalendar" className="odkaz">{t('Kalendár →')}</a>}>
          {data.dnesneTreningy.length === 0 ? (
            <p className="prazdne">{t('Dnes nemáte naplánovaný tréning – deň voľna.')}</p>
          ) : data.dnesneTreningy.map((j) => <DnesnaJednotka key={j.id} j={j} />)}
          {data.poslednyTrening && <p className="napoveda">{t('Posledný zaznamenaný tréning:')}{' '}{datum(data.poslednyTrening)}</p>}
        </Karta>

        <Karta nadpis={t('Najbližšie preteky')} akcia={<a href="#/kalendar" className="odkaz">{t('Všetky →')}</a>}>
          {data.najblizsiePreteky.length === 0 ? <p className="prazdne">{t('Žiadne nadchádzajúce preteky.')}</p> : (
            <ul className="zoznam">
              {data.najblizsiePreteky.map((p) => (
                <li key={p.id}>
                  <StitokPriority p={p.priorita} />
                  <div className="rast">
                    <strong>{p.nazov}</strong>
                    <div className="napoveda">{datum(p.datum)} · {DISCIPLINY[p.disciplina]}</div>
                  </div>
                  <div className="odpocet"><strong>{p.dni}</strong> {' '}{t('dní')}</div>
                </li>
              ))}
            </ul>
          )}
        </Karta>
      </div>

      <div className="mriezka-2 sirsi-prvy">
        <Karta nadpis={t('Tento týždeň – plán a skutočnosť (TSS)')}>
          <StlpcovyGraf jednotka="TSS" polozky={data.tyzden.map((d, i) => ({
            popis: DNI_SKRATKY[i], hodnota: d.skutocnyTSS ?? 0, plan: d.planovanyTSS, farba: FARBY.skutocnost,
            titulok: t('{0}: plán {1} TSS, skutočnosť {2} TSS', DNI_SKRATKY[i], cislo(d.planovanyTSS), d.skutocnyTSS === null ? '–' : cislo(d.skutocnyTSS)),
          }))} />
          <div className="legenda">
            <span><i style={{ background: FARBY.plan }} /> {' '}{t('Plánovaný TSS')}</span>
            <span><i style={{ background: FARBY.skutocnost }} /> {' '}{t('Skutočný TSS')}</span>
          </div>
        </Karta>
        <Karta nadpis={t('Plnenie plánu')}>
          <Prstenec pct={data.plneniePlanuPct} popis={t('za posledných 28 dní')} />
          {data.obdobie && (
            <p className="napoveda stred">{t('Obdobie')}{' '}{t('{0} do {1}', OBDOBIA[data.obdobie.typ].toLowerCase(), datum(data.obdobie.doDna))}</p>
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
      <div className="dnesna-popis">{tr(j.popis)}</div>
      <div className="dnesna-udaje">
        <span><strong>{minuty(j.planovaneTrvanieMin)}</strong> {t('trvanie')}</span>
        <span><strong>{cislo(j.intenzitaIF, 2)}</strong> IF</span>
        <span><strong>{cislo(j.planovanyTSS)}</strong> TSS</span>
      </div>
      <div className="napoveda">
        {t('Stav:')}{' '}{STAVY[j.stav]}
        {j.povodnaIntenzitaIF !== null && t(' · intenzita upravená z {0} podľa vášho stavu', cislo(j.povodnaIntenzitaIF, 2))}
      </div>
    </div>
  );
}
