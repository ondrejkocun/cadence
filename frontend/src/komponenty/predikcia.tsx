import { api, type HodnotenieFormy, type Predikcia, type Statistiky } from '../api';
import { cislo, datum, znamienko } from '../format';
import { t } from '../jazyk';
import { GrafFormy } from './Grafy';
import { Chyba, Karta, StitokPriority, useNacitaj } from './spolocne';

const HODNOTENIA: Record<HodnotenieFormy, string> = {
  IDEALNA: t('Ideálna forma na štart'),
  UNAVENY: t('Na štarte budete ešte unavený – pomôže ľahší posledný týždeň.'),
  PRILIS_ODPOCINUTY: t('Príliš dlhý odpočinok – kondícia už klesá.'),
  BEZ_VYLADENIA: t('Tréningové preteky – forma sa na ne neladí.'),
};

/** Koľko dní minulosti sa ukáže pred predikciou, aby bolo vidieť, z čoho vychádza. */
const DNI_MINULOSTI = 21;

/** Predikcia kondície, únavy a formy podľa plánu a forma na štarte nadchádzajúcich pretekov. */
export function KartaPredikcie({ minulost }: { minulost: Statistiky['priebeh'] }) {
  const { data, chyba } = useNacitaj(() => api<Predikcia>('/statistiky/predikcia'));
  if (!data) return chyba ? <Chyba chyba={chyba} /> : null;
  if (data.preteky.length === 0) return null; // bez plánu alebo pretekov niet čo predpovedať
  const skutocne = minulost.slice(-DNI_MINULOSTI);
  const body = [...skutocne, ...data.priebeh.filter((b) => !skutocne.some((s) => s.datum === b.datum))];
  const v = data.plneniePct !== null;

  return (
    <Karta nadpis={t('Predikcia formy na preteky')}>
      <p className="napoveda">{t('Takto sa bude forma vyvíjať, ak odjazdíte tréningy podľa plánu. Hodnoty pri pretekoch platia ráno pred štartom.')}</p>
      <GrafFormy data={body} predikciaOd={skutocne.length - 1} preteky={data.preteky.filter((p) => p.priorita !== 'C')} />
      <div className="tabulka-obal">
        <table className="tabulka">
          <thead>
            <tr>
              <th /><th>{t('Preteky')}</th><th className="cislo">{t('Do pretekov')}</th><th className="cislo">{t('Kondícia')}</th>
              <th className="cislo">{t('Forma (TSB)')}</th><th>{t('Hodnotenie')}</th>
            </tr>
          </thead>
          <tbody>
            {data.preteky.map((p) => (
              <tr key={p.pretekyId}>
                <td><StitokPriority p={p.priorita} /></td>
                <td>{p.nazov}<div className="napoveda">{datum(p.datum)}</div></td>
                <td className="cislo">{t('{0} dní', p.dni)}</td>
                <td className="cislo">{cislo(p.ctl)}{v && ` (${cislo(p.ctlPriPlneni)})`}</td>
                <td className="cislo">{znamienko(p.tsb, 0)}{v && ` (${znamienko(p.tsbPriPlneni, 0)})`}</td>
                <td className={'hodnotenie-formy ' + p.hodnotenie.toLowerCase()}>{HODNOTENIA[p.hodnotenie]}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      {v && <p className="napoveda">{t('Plán za posledných 28 dní plníte na {0} %. V zátvorke je hodnota, ak budete rovnako pokračovať.', cislo(data.plneniePct))}</p>}
    </Karta>
  );
}
