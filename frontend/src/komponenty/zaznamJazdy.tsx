import { useState, type ReactNode } from 'react';
import { api, type Aktivita, type CasVZone, type ZaznamJazdy } from '../api';
import { cas, cislo, datum, SPORTY, trvanie } from '../format';
import { t, tr } from '../jazyk';
import { MapaTrasy } from './mapaTrasy';
import { Chyba, Modal, Nacitavanie, useNacitaj } from './spolocne';

const casJazdy = (s: number) => `${Math.floor(s / 3600)}:${String(Math.floor((s % 3600) / 60)).padStart(2, '0')}:${String(s % 60).padStart(2, '0')}`;

/** Detail zaznamenanej aktivity z histórie tréningov. */
export function DetailJazdy({ a, zavri }: { a: Aktivita; zavri: () => void }) {
  const udaje: [string, ReactNode][] = [
    [t('Trvanie'), trvanie(a.trvanieS)], [t('Vzdialenosť'), a.vzdialenostM ? `${cislo(a.vzdialenostM / 1000, 1)} km` : '–'],
    [t('Prevýšenie'), a.prevysenieM ? `${a.prevysenieM} m` : '–'], ['NP', a.normVykonW ? `${a.normVykonW} W` : '–'],
    [t('Tep'), a.priemTep ?? '–'], ['TSS', cislo(a.tss)],
  ];
  return (
    <Modal nadpis={a.nazov ? tr(a.nazov) : a.jednotkaPopis ? tr(a.jednotkaPopis) : SPORTY[a.sport]} zavri={zavri}>
      <p className="napoveda">{SPORTY[a.sport]} · {datum(a.zaciatok)} {cas(a.zaciatok)}</p>
      <div className="detail-cisla">{udaje.map(([n, h]) => <div key={n}><span>{n}</span><b>{h}</b></div>)}</div>
      <PriebehJazdy id={a.id} />
    </Modal>
  );
}

/** Graf výkonu a tepu, čas v zónach a trasa. */
export function PriebehJazdy({ id }: { id: number }) {
  const { data, chyba } = useNacitaj(() => api<ZaznamJazdy>(`/aktivity/${id}/zaznam`), [id]);
  if (!data) return chyba ? <Chyba chyba={chyba} /> : <Nacitavanie />;
  if (!data.dostupny) return <p className="napoveda">{t('Podrobný priebeh majú len jazdy zo súboru FIT/GPX a novo synchronizované jazdy.')}</p>;
  return (
    <>
      {(data.vykon.length > 1 || data.tep.length > 1) && <GrafPriebehu z={data} />}
      <Zony nadpis={t('Čas vo výkonových zónach')} zony={data.zonyVykonu} jednotka="W" />
      <Zony nadpis={t('Čas v tepových zónach')} zony={data.zonyTepu} jednotka={t('úd./min')} />
      <MapaTrasy trasa={data.trasa} />
    </>
  );
}

const RADY = [
  { kluc: 'vykon', nazov: t('Výkon'), farba: 'var(--graf-ctl)', jednotka: 'W' },
  { kluc: 'tep', nazov: t('Tep'), farba: 'var(--graf-atl)', jednotka: t('úd./min') },
] as const;

/** Výkon a tep pod sebou so spoločnou časovou osou – každý má vlastnú mierku, preto nezdieľajú jeden graf. */
function GrafPriebehu({ z }: { z: ZaznamJazdy }) {
  const [hover, setHover] = useState<number | null>(null);
  const sirka = 600;
  const okrajL = 34;
  const panel = 104;
  const rady = RADY.filter((r) => z[r.kluc].length > 1);
  const bodov = Math.max(...rady.map((r) => z[r.kluc].length));
  const x = (i: number) => okrajL + (i / (bodov - 1)) * (sirka - okrajL - 4);
  const spolu = bodov * z.krokS;
  const krokCasu = [300, 600, 900, 1800, 3600, 7200].find((k) => spolu / k <= 7) ?? 14400;
  const znacky = Array.from({ length: Math.floor(spolu / krokCasu) + 1 }, (_, i) => i * krokCasu);
  return (
    <div className="graf">
      <svg viewBox={`0 0 ${sirka} ${rady.length * panel + 20}`} onMouseLeave={() => setHover(null)}
        onMouseMove={(e) => {
          const r = e.currentTarget.getBoundingClientRect();
          const i = Math.round(((((e.clientX - r.left) / r.width) * sirka - okrajL) / (sirka - okrajL - 4)) * (bodov - 1));
          setHover(i >= 0 && i < bodov ? i : null);
        }}>
        {rady.map((r, k) => {
          const hodnoty = z[r.kluc];
          const kladne = hodnoty.filter((h) => h > 0);
          const max = Math.ceil((Math.max(...hodnoty, 1) * 1.05) / 20) * 20;
          const min = r.kluc === 'tep' ? Math.max(0, Math.floor(Math.min(...kladne, max - 20) / 20) * 20) : 0;
          const y = (v: number) => k * panel + 8 + ((max - Math.max(v, min)) / (max - min)) * (panel - 20);
          return (
            <g key={r.kluc}>
              {[min, (min + max) / 2, max].map((v) => (
                <g key={v}><line x1={okrajL} x2={sirka - 4} y1={y(v)} y2={y(v)} className="mriezka" /><text x={okrajL - 5} y={y(v) + 4} className="popis-osi" textAnchor="end">{Math.round(v)}</text></g>
              ))}
              <path d={hodnoty.map((h, i) => `${i ? 'L' : 'M'}${x(i).toFixed(1)},${y(h).toFixed(1)}`).join('')} style={{ stroke: r.farba }} strokeWidth={1.4} fill="none" strokeLinejoin="round" />
              {hover !== null && hover < hodnoty.length && <circle cx={x(hover)} cy={y(hodnoty[hover])} r={3.5} style={{ fill: r.farba, stroke: 'var(--karta)' }} />}
            </g>
          );
        })}
        {znacky.map((s) => <text key={s} x={x(s / z.krokS)} y={rady.length * panel + 14} className="popis-osi" textAnchor={s === 0 ? 'start' : x(s / z.krokS) > sirka - 20 ? 'end' : 'middle'}>{casJazdy(s).slice(0, -3)}</text>)}
        {hover !== null && <line x1={x(hover)} x2={x(hover)} y1={4} y2={rady.length * panel} style={{ stroke: 'var(--text)' }} opacity={0.3} />}
      </svg>
      <div className="legenda">
        {hover !== null && <strong>{casJazdy(hover * z.krokS)}</strong>}
        {rady.map((r) => <span key={r.kluc}><i style={{ background: r.farba }} /> {r.nazov}{hover !== null && hover < z[r.kluc].length ? ` ${z[r.kluc][hover]} ${r.jednotka}` : ` (${r.jednotka})`}</span>)}
      </div>
    </div>
  );
}

function Zony({ nadpis, zony, jednotka }: { nadpis: string; zony: CasVZone[]; jednotka: string }) {
  const spolu = zony.reduce((s, z) => s + z.sekundy, 0);
  if (spolu === 0) return null;
  return (
    <>
      <h3 className="nadpis-zon">{nadpis}</h3>
      <ul className="cas-v-zonach">
        {zony.map((z, i) => (
          <li key={z.nazov}>
            <span title={`${z.od}${z.do === null ? '+' : `–${z.do}`} ${jednotka}`}>{tr(z.nazov)}</span>
            <div className="pruh"><div className={`pozadie-z${i + 1}`} style={{ width: `${(z.sekundy / spolu) * 100}%` }} /></div>
            <span className="cislo">{casJazdy(z.sekundy)}</span>
            <span className="cislo napoveda">{Math.round((z.sekundy / spolu) * 100)} %</span>
          </li>
        ))}
      </ul>
    </>
  );
}
