import { useState } from 'react';
import { t } from '../jazyk';

const SIRKA = 600;
const VYSKA = 320;
const DLAZDICA = 256;
const OKRAJ = 18;

/** Webové Mercatorovo zobrazenie – poloha v pixeloch mapy sveta pri danom priblížení. */
export function naPixely([sirka, dlzka]: [number, number], priblizenie: number): [number, number] {
  const svet = DLAZDICA * 2 ** priblizenie;
  const s = Math.sin((sirka * Math.PI) / 180);
  return [((dlzka + 180) / 360) * svet, (0.5 - Math.log((1 + s) / (1 - s)) / (4 * Math.PI)) * svet];
}

/** Najväčšie priblíženie, pri ktorom sa celá trasa zmestí do okna, a poloha ľavého horného rohu. */
export function vyrez(trasa: [number, number][], sirka = SIRKA, vyska = VYSKA) {
  for (let z = 17; z >= 1; z--) {
    const body = trasa.map((b) => naPixely(b, z));
    const xs = body.map((b) => b[0]);
    const ys = body.map((b) => b[1]);
    const [x1, x2, y1, y2] = [Math.min(...xs), Math.max(...xs), Math.min(...ys), Math.max(...ys)];
    if ((x2 - x1 <= sirka - 2 * OKRAJ && y2 - y1 <= vyska - 2 * OKRAJ) || z === 1) {
      return { z, x: (x1 + x2 - sirka) / 2, y: (y1 + y2 - vyska) / 2, body };
    }
  }
  throw new Error('nedosiahnuteľné');
}

/** Trasa jazdy. Mapový podklad sa načíta z openstreetmap.org až po kliknutí – inak by server videl, kde cyklista jazdí. */
export function MapaTrasy({ trasa }: { trasa: [number, number][] }) {
  const [podklad, setPodklad] = useState(false);
  if (trasa.length < 2) return null;
  const { z, x, y, body } = vyrez(trasa);
  const dlazdice: [number, number][] = [];
  if (podklad) {
    for (let i = Math.floor(x / DLAZDICA); i * DLAZDICA < x + SIRKA; i++) {
      for (let j = Math.floor(y / DLAZDICA); j * DLAZDICA < y + VYSKA; j++) if (j >= 0 && j < 2 ** z) dlazdice.push([i, j]);
    }
  }
  const bod = (i: number) => ({ cx: body[i][0] - x, cy: body[i][1] - y });
  return (
    <div className="mapa-trasy">
      <svg viewBox={`0 0 ${SIRKA} ${VYSKA}`} role="img" aria-label={t('Trasa jazdy')}>
        {dlazdice.map(([i, j]) => (
          <image key={`${i}/${j}`} href={`https://tile.openstreetmap.org/${z}/${((i % 2 ** z) + 2 ** z) % 2 ** z}/${j}.png`}
            x={i * DLAZDICA - x} y={j * DLAZDICA - y} width={DLAZDICA} height={DLAZDICA} />
        ))}
        <polyline points={body.map((b) => `${(b[0] - x).toFixed(1)},${(b[1] - y).toFixed(1)}`).join(' ')} className="trasa" />
        <circle {...bod(0)} r={6} className="trasa-start"><title>{t('Štart')}</title></circle>
        <circle {...bod(body.length - 1)} r={6} className="trasa-ciel"><title>{t('Koniec trasy')}</title></circle>
      </svg>
      {podklad
        ? <span className="napoveda">© <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noreferrer">OpenStreetMap contributors</a></span>
        : <button type="button" className="odkaz" title={t('Mapa sa načíta z openstreetmap.org, ktorý tak uvidí približnú oblasť jazdy.')} onClick={() => setPodklad(true)}>{t('Zobraziť mapový podklad')}</button>}
    </div>
  );
}
