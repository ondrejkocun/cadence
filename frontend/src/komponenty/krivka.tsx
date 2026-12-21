import { useState } from 'react';
import { api, type BodKrivky } from '../api';
import { datum } from '../format';
import { t } from '../jazyk';
import { FARBY } from './Grafy';
import { Chyba, Karta, Ukazovatel, useNacitaj } from './spolocne';

export const popisTrvania = (s: number) => (s < 60 ? `${s} s` : s < 3600 ? `${s / 60} min` : `${s / 3600} h`);
/** Trvania, ktoré sa zobrazia aj ako čísla. */
const HLAVNE = [5, 60, 300, 1200];

/** Výkonová krivka – najlepšie priemerné výkony za zvolené obdobie a za celú históriu. */
export function KartaKrivky({ dni, nazovObdobia }: { dni: number; nazovObdobia: string }) {
  const { data, chyba } = useNacitaj(() => api<BodKrivky[]>(`/statistiky/krivka?dni=${dni}`), [dni]);
  return (
    <Karta nadpis={t('Výkonová krivka')}>
      <Chyba chyba={chyba} />
      {data && (data.length < 2
        ? <p className="prazdne">{t('Krivka sa vytvorí z jázd s meračom výkonu importovaných zo súboru alebo synchronizáciou.')}</p>
        : (
          <>
            <div className="mriezka-4 krivka-cisla">
              {HLAVNE.map((s) => {
                const b = data.find((x) => x.trvanieS === s);
                return <Ukazovatel key={s} nazov={popisTrvania(s)} hodnota={b?.obdobie?.vykonW ?? '–'} jednotka={b?.obdobie ? 'W' : ''}
                  poznamka={b && (b.obdobie?.vykonW === b.celkovo.vykonW ? t('najlepší výkon · {0}', datum(b.celkovo.datum)) : t('najlepší {0} W · {1}', b.celkovo.vykonW, datum(b.celkovo.datum)))} />;
              })}
            </div>
            <GrafKrivky body={data} nazovObdobia={nazovObdobia} />
          </>
        ))}
    </Karta>
  );
}

function GrafKrivky({ body, nazovObdobia }: { body: BodKrivky[]; nazovObdobia: string }) {
  const [hover, setHover] = useState<number | null>(null);
  const sirka = 760;
  const vyska = 230;
  const okraj = { l: 44, r: 18, t: 12, b: 26 };
  const max = Math.ceil(Math.max(...body.map((b) => b.celkovo.vykonW)) / 100) * 100;
  const log = (s: number) => Math.log(s);
  const [od, po] = [log(body[0].trvanieS), log(body[body.length - 1].trvanieS)];
  const x = (s: number) => okraj.l + ((log(s) - od) / (po - od)) * (sirka - okraj.l - okraj.r);
  const y = (v: number) => okraj.t + ((max - v) / max) * (vyska - okraj.t - okraj.b);
  const krok = max > 800 ? 200 : 100;
  const rady = [
    { kluc: 'celkovo' as const, nazov: t('celá história'), farba: FARBY.plan },
    { kluc: 'obdobie' as const, nazov: nazovObdobia, farba: FARBY.ctl },
  ];
  const h = hover === null ? null : body[hover];
  return (
    <div className="graf">
      <svg viewBox={`0 0 ${sirka} ${vyska}`} onMouseLeave={() => setHover(null)}
        onMouseMove={(e) => {
          const r = e.currentTarget.getBoundingClientRect();
          const px = ((e.clientX - r.left) / r.width) * sirka;
          setHover(body.reduce((n, b, i) => (Math.abs(x(b.trvanieS) - px) < Math.abs(x(body[n].trvanieS) - px) ? i : n), 0));
        }}>
        {Array.from({ length: Math.floor(max / krok) + 1 }, (_, i) => i * krok).map((v) => (
          <g key={v}><line x1={okraj.l} x2={sirka - okraj.r} y1={y(v)} y2={y(v)} className={v === 0 ? 'os-nula' : 'mriezka'} /><text x={okraj.l - 6} y={y(v) + 4} className="popis-osi" textAnchor="end">{v}</text></g>
        ))}
        {body.map((b) => <text key={b.trvanieS} x={x(b.trvanieS)} y={vyska - 8} className="popis-osi" textAnchor="middle">{popisTrvania(b.trvanieS)}</text>)}
        {rady.map((r) => {
          const bodyRady = body.filter((b) => b[r.kluc]);
          return (
            <g key={r.kluc}>
              <path d={bodyRady.map((b, i) => `${i ? 'L' : 'M'}${x(b.trvanieS).toFixed(1)},${y(b[r.kluc]!.vykonW).toFixed(1)}`).join('')} style={{ stroke: r.farba }} strokeWidth={2.5} fill="none" strokeLinejoin="round" />
              {bodyRady.map((b) => <circle key={b.trvanieS} cx={x(b.trvanieS)} cy={y(b[r.kluc]!.vykonW)} r={h === b ? 5 : 3.5} style={{ fill: r.farba, stroke: 'var(--karta)' }} />)}
            </g>
          );
        })}
      </svg>
      <div className="legenda">
        {h && <strong>{popisTrvania(h.trvanieS)}</strong>}
        {[...rady].reverse().map((r) => <span key={r.kluc}><i style={{ background: r.farba }} /> {r.nazov}{h && ` · ${h[r.kluc] ? `${h[r.kluc]!.vykonW} W, ${datum(h[r.kluc]!.datum)}` : '–'}`}</span>)}
      </div>
    </div>
  );
}
