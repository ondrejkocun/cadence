import type { BlokTreningu } from '../api';
import { minuty } from '../format';
import { t } from '../jazyk';

/** Farba podľa zóny výkonu (podiel FTP). */
const zona = (v: number) => (v <= 0.55 ? 'z1' : v <= 0.75 ? 'z2' : v <= 0.9 ? 'z3' : v <= 1.05 ? 'z4' : v <= 1.2 ? 'z5' : 'z6');

type Dielik = { trvanieS: number; od: number; po: number };
const rozbal = (b: BlokTreningu): Dielik[] => b.druh === 'INTERVALY'
  ? Array.from({ length: b.opakovania }).flatMap(() => [
    { trvanieS: b.trvanieS, od: b.vykonOd, po: b.vykonDo }, ...(b.oddychS > 0 ? [{ trvanieS: b.oddychS, od: b.oddychVykon, po: b.oddychVykon }] : [])])
  : [{ trvanieS: b.trvanieS, od: b.vykonOd, po: b.vykonDo }];

/** Obrázok tréningu – šírka je čas, výška a farba výkon v % FTP; čiarkovaná čiara je FTP. */
export function ProfilTreningu({ bloky, vyska = 90 }: { bloky: BlokTreningu[]; vyska?: number }) {
  const dieliky = bloky.flatMap(rozbal).filter((d) => d.trvanieS > 0);
  const spolu = dieliky.reduce((s, d) => s + d.trvanieS, 0);
  if (spolu === 0) return null;
  const max = Math.max(1.2, ...dieliky.map((d) => Math.max(d.od, d.po)));
  const y = (v: number) => vyska - (v / max) * vyska;
  let cas = 0;
  return (
    <svg className="profil-treningu" viewBox={`0 0 600 ${vyska}`} preserveAspectRatio="none" role="img" aria-label={t('Priebeh tréningu')}>
      {dieliky.map((d, i) => {
        const x = (cas / spolu) * 600;
        cas += d.trvanieS;
        const x2 = (cas / spolu) * 600;
        const medzera = dieliky.length > 60 ? 0 : 1;
        return (
          <polygon key={i} className={zona((d.od + d.po) / 2)} points={`${x},${vyska} ${x},${y(d.od)} ${x2 - medzera},${y(d.po)} ${x2 - medzera},${vyska}`}>
            <title>{`${d.trvanieS < 60 ? `${d.trvanieS} s` : minuty(Math.round(d.trvanieS / 60))} · ${Math.round(d.od * 100)}${d.od !== d.po ? `–${Math.round(d.po * 100)}` : ''} % FTP`}</title>
          </polygon>
        );
      })}
      <line x1={0} x2={600} y1={y(1)} y2={y(1)} className="ciara-ftp" />
    </svg>
  );
}
