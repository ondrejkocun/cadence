import { useState } from 'react';
import { cislo, datumKratko, zIso } from '../format';
import { t } from '../jazyk';

/** Farby grafov sú CSS premenné, aby sa prispôsobili svetlému aj tmavému režimu (styles.css). V SVG ich preto treba dávať cez style, nie atribúty. */
export const FARBY = { ctl: 'var(--graf-ctl)', atl: 'var(--graf-atl)', tsb: 'var(--graf-tsb)', plan: 'var(--graf-plan)', skutocnost: 'var(--graf-skutocnost)' };

type Bod = { datum: string; ctl: number; atl: number; tsb: number };

/** Graf kondície (CTL), únavy (ATL) a formy (TSB) – vlastné SVG bez knižníc. */
export function GrafFormy({ data, vyska = 260, preteky = [], predikciaOd }: {
  data: Bod[]; vyska?: number; preteky?: { datum: string; nazov: string }[];
  /** Index posledného skutočného dňa – ďalšie body sú predikcia a kreslia sa čiarkovane. */
  predikciaOd?: number;
}) {
  const [hover, setHover] = useState<number | null>(null);
  if (data.length < 2) return <p className="prazdne">{t('Zatiaľ nie je dosť údajov na graf.')}</p>;
  const sirka = 760;
  const okraj = { l: 36, r: 12, t: 12, b: 26 };
  const vnutroS = sirka - okraj.l - okraj.r;
  const vnutroV = vyska - okraj.t - okraj.b;
  const hodnoty = data.flatMap((d) => [d.ctl, d.atl, d.tsb]);
  const max = Math.ceil(Math.max(...hodnoty, 10) / 10) * 10;
  const min = Math.floor(Math.min(...hodnoty, 0) / 10) * 10;
  const x = (i: number) => okraj.l + (i / (data.length - 1)) * vnutroS;
  const y = (v: number) => okraj.t + ((max - v) / (max - min)) * vnutroV;
  const ciara = (k: 'ctl' | 'atl' | 'tsb', od = 0, po = data.length - 1) =>
    data.slice(od, po + 1).map((d, i) => `${i ? 'L' : 'M'}${x(od + i).toFixed(1)},${y(d[k]).toFixed(1)}`).join('');
  const hranica = predikciaOd ?? data.length - 1;
  const mriezka: number[] = [];
  const krok = (max - min) / 10 > 6 ? 20 : 10;
  for (let v = min; v <= max; v += krok) mriezka.push(v);
  const mesiace = data.map((d, i) => ({ d, i })).filter(({ d }) => zIso(d.datum).getDate() === 1);
  const od = zIso(data[0].datum).getTime();
  const den = 86400000;
  const h = hover !== null ? data[hover] : null;

  return (
    <div className="graf">
      <svg viewBox={`0 0 ${sirka} ${vyska}`} onMouseLeave={() => setHover(null)}
        onMouseMove={(e) => {
          const r = (e.currentTarget as SVGSVGElement).getBoundingClientRect();
          const px = ((e.clientX - r.left) / r.width) * sirka;
          const i = Math.round(((px - okraj.l) / vnutroS) * (data.length - 1));
          setHover(i >= 0 && i < data.length ? i : null);
        }}>
        {mriezka.map((v) => (
          <g key={v}>
            <line x1={okraj.l} x2={sirka - okraj.r} y1={y(v)} y2={y(v)} className={v === 0 ? 'os-nula' : 'mriezka'} />
            <text x={okraj.l - 6} y={y(v) + 4} className="popis-osi" textAnchor="end">{v}</text>
          </g>
        ))}
        {mesiace.map(({ d, i }) => (
          <text key={d.datum} x={x(i)} y={vyska - 8} className="popis-osi" textAnchor="middle">{datumKratko(d.datum)}</text>
        ))}
        {preteky.map((p) => {
          const i = (zIso(p.datum).getTime() - od) / den;
          if (i < 0 || i > data.length - 1) return null;
          return (
            <g key={p.datum + p.nazov}>
              <line x1={x(i)} x2={x(i)} y1={okraj.t} y2={vyska - okraj.b} className="ciara-pretekov" />
              <title>{p.nazov}</title>
            </g>
          );
        })}
        <path d={`${ciara('tsb')}L${x(data.length - 1)},${y(0)}L${x(0)},${y(0)}Z`} style={{ fill: FARBY.tsb }} opacity={0.12} />
        {([['tsb', 1.5], ['atl', 2], ['ctl', 3]] as const).map(([k, hrubka]) => (
          <g key={k}>
            <path d={ciara(k, 0, hranica)} style={{ stroke: FARBY[k] }} strokeWidth={hrubka} fill="none" />
            {hranica < data.length - 1 && (
              <path d={ciara(k, hranica)} style={{ stroke: FARBY[k] }} strokeWidth={hrubka} fill="none" strokeDasharray="6 4" />
            )}
          </g>
        ))}
        {hranica < data.length - 1 && (
          <>
            <line x1={x(hranica)} x2={x(hranica)} y1={okraj.t} y2={vyska - okraj.b} style={{ stroke: 'var(--text-2)' }} />
            <text x={x(hranica) + 5} y={okraj.t + 10} className="popis-osi">{t('dnes')}</text>
          </>
        )}
        {h && hover !== null && (
          <g>
            <line x1={x(hover)} x2={x(hover)} y1={okraj.t} y2={vyska - okraj.b} style={{ stroke: 'var(--text)' }} opacity={0.3} />
            {(['ctl', 'atl', 'tsb'] as const).map((k) => (
              <circle key={k} cx={x(hover)} cy={y(h[k])} r={4} style={{ fill: FARBY[k], stroke: 'var(--karta)' }} strokeWidth={1.5} />
            ))}
          </g>
        )}
      </svg>
      <div className="legenda">
        {h ? (
          <>
            <strong>{datumKratko(h.datum)}{hover !== null && hover > hranica && ` · ${t('predikcia')}`}</strong>
            <span style={{ color: FARBY.ctl }}>{t('Kondícia CTL')}{' '}{cislo(h.ctl, 1)}</span>
            <span style={{ color: FARBY.atl }}>{t('Únava ATL')}{' '}{cislo(h.atl, 1)}</span>
            <span style={{ color: FARBY.tsb }}>{t('Forma TSB')}{' '}{cislo(h.tsb, 1)}</span>
          </>
        ) : (
          <>
            <span><i style={{ background: FARBY.ctl }} /> {' '}{t('Kondícia (CTL)')}</span>
            <span><i style={{ background: FARBY.atl }} /> {' '}{t('Únava (ATL)')}</span>
            <span><i style={{ background: FARBY.tsb }} /> {' '}{t('Forma (TSB)')}</span>
            {preteky.length > 0 && <span><i className="ciarkovana" /> {' '}{t('Preteky')}</span>}
          </>
        )}
      </div>
    </div>
  );
}

/** Farby sezón v porovnaní – najnovšia sezóna má farbu kondície, staršie postupne tlmenejšie. */
export const FARBY_SEZON = [FARBY.ctl, FARBY.atl, FARBY.tsb, 'var(--graf-plan)', 'var(--text-2)', 'var(--ciara)'];

/** Kumulatívny priebeh sezón podľa týždňa sezóny (porovnanie sezón). */
export function GrafSezon({ rady, jednotka, vyska = 240 }: {
  rady: { nazov: string; farba: string; hrubka?: number; body: { tyzden: number; hodnota: number }[] }[]; jednotka: string; vyska?: number;
}) {
  const [hover, setHover] = useState<number | null>(null);
  const tyzdnov = Math.max(2, ...rady.flatMap((r) => r.body.map((b) => b.tyzden)));
  const maxH = Math.max(1, ...rady.flatMap((r) => r.body.map((b) => b.hodnota)));
  const rad = 10 ** Math.floor(Math.log10(maxH));
  const krok = maxH / rad > 5 ? rad : maxH / rad > 2 ? rad / 2 : rad / 5;
  const max = Math.ceil(maxH / krok) * krok;
  const sirka = 760;
  const okraj = { l: 52, r: 12, t: 12, b: 26 };
  const x = (ty: number) => okraj.l + ((ty - 1) / (tyzdnov - 1)) * (sirka - okraj.l - okraj.r);
  const y = (v: number) => okraj.t + ((max - v) / max) * (vyska - okraj.t - okraj.b);
  const mriezka: number[] = [];
  for (let v = 0; v <= max + krok / 2; v += krok) mriezka.push(v);
  const popisy = Array.from({ length: tyzdnov }, (_, i) => i + 1).filter((ty) => ty === 1 || ty % (tyzdnov > 26 ? 8 : 4) === 0);

  return (
    <div className="graf">
      <svg viewBox={`0 0 ${sirka} ${vyska}`} onMouseLeave={() => setHover(null)}
        onMouseMove={(e) => {
          const r = (e.currentTarget as SVGSVGElement).getBoundingClientRect();
          const px = ((e.clientX - r.left) / r.width) * sirka;
          const ty = Math.round(((px - okraj.l) / (sirka - okraj.l - okraj.r)) * (tyzdnov - 1)) + 1;
          setHover(ty >= 1 && ty <= tyzdnov ? ty : null);
        }}>
        {mriezka.map((v) => (
          <g key={v}>
            <line x1={okraj.l} x2={sirka - okraj.r} y1={y(v)} y2={y(v)} className={v === 0 ? 'os-nula' : 'mriezka'} />
            <text x={okraj.l - 6} y={y(v) + 4} className="popis-osi" textAnchor="end">{cislo(v, krok < 1 ? 1 : 0)}</text>
          </g>
        ))}
        {popisy.map((ty) => <text key={ty} x={x(ty)} y={vyska - 8} className="popis-osi" textAnchor="middle">{t('{0}. týž.', ty)}</text>)}
        {[...rady].reverse().map((r) => (
          <path key={r.nazov} d={r.body.map((b, i) => `${i ? 'L' : 'M'}${x(b.tyzden).toFixed(1)},${y(b.hodnota).toFixed(1)}`).join('')}
            style={{ stroke: r.farba }} strokeWidth={r.hrubka ?? 2} fill="none" strokeLinejoin="round" />
        ))}
        {hover !== null && <line x1={x(hover)} x2={x(hover)} y1={okraj.t} y2={vyska - okraj.b} style={{ stroke: 'var(--text)' }} opacity={0.3} />}
        {hover !== null && rady.map((r) => {
          const b = r.body.find((b) => b.tyzden === hover);
          return b && <circle key={r.nazov} cx={x(hover)} cy={y(b.hodnota)} r={4} style={{ fill: r.farba, stroke: 'var(--karta)' }} strokeWidth={1.5} />;
        })}
      </svg>
      <div className="legenda">
        {hover !== null && <strong>{t('{0}. týždeň', hover)}</strong>}
        {rady.map((r) => {
          const b = hover !== null ? r.body.find((b) => b.tyzden === hover) : undefined;
          return (
            <span key={r.nazov}><i style={{ background: r.farba }} /> {r.nazov}{hover !== null && <> · {b ? `${cislo(b.hodnota)} ${jednotka}` : '–'}</>}</span>
          );
        })}
      </div>
    </div>
  );
}

/** Stĺpcový graf – plán vs. skutočnosť alebo jedna rada hodnôt. */
export function StlpcovyGraf({ polozky, vyska = 180, jednotka = '' }: {
  polozky: { popis: string; hodnota: number; plan?: number; farba?: string; titulok?: string }[]; vyska?: number; jednotka?: string;
}) {
  const max = Math.max(1, ...polozky.flatMap((p) => [p.hodnota, p.plan ?? 0]));
  const sirka = 760;
  const okrajB = 22;
  const s = sirka / polozky.length;
  const v = (h: number) => (h / max) * (vyska - okrajB - 16);
  return (
    <svg viewBox={`0 0 ${sirka} ${vyska}`} className="graf-stlpce">
      {polozky.map((p, i) => {
        const x = i * s;
        const sirkaStlpca = Math.min(44, s * 0.55);
        return (
          <g key={i}>
            <title>{p.titulok ?? `${p.popis}: ${cislo(p.hodnota)} ${jednotka}`}</title>
            {p.plan !== undefined && (
              <rect x={x + (s - sirkaStlpca) / 2 - 4} y={vyska - okrajB - v(p.plan)} width={sirkaStlpca + 8} height={v(p.plan)} style={{ fill: FARBY.plan }} rx={3} />
            )}
            <rect x={x + (s - sirkaStlpca) / 2} y={vyska - okrajB - v(p.hodnota)} width={sirkaStlpca} height={v(p.hodnota)}
              style={{ fill: p.farba ?? FARBY.ctl }} rx={3} />
            {p.hodnota > 0 && polozky.length <= 16 && (
              <text x={x + s / 2} y={vyska - okrajB - v(Math.max(p.hodnota, p.plan ?? 0)) - 4} textAnchor="middle" className="popis-hodnoty">
                {cislo(p.hodnota)}
              </text>
            )}
            <text x={x + s / 2} y={vyska - 6} textAnchor="middle" className="popis-osi">{p.popis}</text>
          </g>
        );
      })}
    </svg>
  );
}

/** Kruhový ukazovateľ percent (plnenie plánu). */
export function Prstenec({ pct, popis }: { pct: number | null; popis: string }) {
  const r = 42;
  const obvod = 2 * Math.PI * r;
  const p = Math.max(0, Math.min(100, pct ?? 0));
  return (
    <div className="prstenec">
      <svg viewBox="0 0 100 100">
        <circle cx={50} cy={50} r={r} fill="none" style={{ stroke: 'var(--pruh)' }} strokeWidth={10} />
        <circle cx={50} cy={50} r={r} fill="none" style={{ stroke: p >= 80 ? FARBY.ctl : FARBY.atl }} strokeWidth={10} strokeLinecap="round"
          strokeDasharray={`${(p / 100) * obvod} ${obvod}`} transform="rotate(-90 50 50)" />
        <text x={50} y={55} textAnchor="middle" className="prstenec-text">{pct === null ? '–' : `${Math.round(p)} %`}</text>
      </svg>
      <div className="prstenec-popis">{popis}</div>
    </div>
  );
}
