import { useCallback, useEffect, useState, type ReactNode } from 'react';
import { ApiChyba } from '../api';
import { jazyk, nastavJazyk, t } from '../jazyk';

/** Načítanie údajov z API so stavom načítavania a chyby. */
export function useNacitaj<T>(nacitaj: () => Promise<T>, zavislosti: unknown[] = []) {
  const [data, setData] = useState<T | undefined>();
  const [chyba, setChyba] = useState<ApiChyba | null>(null);
  const [nacitava, setNacitava] = useState(true);
  const obnov = useCallback(() => {
    setNacitava(true);
    nacitaj()
      .then((d) => {
        setData(d);
        setChyba(null);
      })
      .catch((e) => setChyba(e instanceof ApiChyba ? e : new ApiChyba(String(e))))
      .finally(() => setNacitava(false));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, zavislosti);
  useEffect(() => {
    obnov();
  }, [obnov]);
  return { data, setData, chyba, nacitava, obnov };
}

export function Hlavicka({ nadpis, podnadpis, children }: { nadpis: string; podnadpis?: ReactNode; children?: ReactNode }) {
  return (
    <header className="hlavicka">
      <div>
        <h1>{nadpis}</h1>
        {podnadpis && <p className="podnadpis">{podnadpis}</p>}
      </div>
      {children && <div className="akcie">{children}</div>}
    </header>
  );
}

export function Karta({ nadpis, children, className = '', akcia }: { nadpis?: ReactNode; children: ReactNode; className?: string; akcia?: ReactNode }) {
  return (
    <section className={'karta ' + className}>
      {(nadpis || akcia) && (
        <div className="karta-hlavicka">
          {nadpis && <h2>{nadpis}</h2>}
          {akcia}
        </div>
      )}
      {children}
    </section>
  );
}

export function Chyba({ chyba }: { chyba: ApiChyba | null }) {
  if (!chyba) return null;
  return (
    <div className="hlasenie chyba" role="alert">
      <strong>{chyba.message}</strong>
      {chyba.detaily.length > 0 && (
        <ul>
          {chyba.detaily.map((d) => (
            <li key={d}>{d}</li>
          ))}
        </ul>
      )}
    </div>
  );
}

export function Nacitavanie() {
  return <div className="nacitavanie">{t('Načítavam…')}</div>;
}

export function Modal({ nadpis, children, zavri }: { nadpis: string; children: ReactNode; zavri: () => void }) {
  useEffect(() => {
    const esc = (e: KeyboardEvent) => e.key === 'Escape' && zavri();
    window.addEventListener('keydown', esc);
    return () => window.removeEventListener('keydown', esc);
  }, [zavri]);
  return (
    <div className="modal-pozadie" onMouseDown={(e) => e.target === e.currentTarget && zavri()}>
      <div className="modal" role="dialog" aria-label={nadpis}>
        <div className="modal-hlavicka">
          <h2>{nadpis}</h2>
          <button className="zavriet" onClick={zavri} aria-label={t('Zavrieť')}>×</button>
        </div>
        {children}
      </div>
    </div>
  );
}

export function Ukazovatel({ nazov, hodnota, jednotka, poznamka, farba }: { nazov: string; hodnota: ReactNode; jednotka?: string; poznamka?: ReactNode; farba?: string }) {
  return (
    <div className="ukazovatel">
      <div className="ukazovatel-nazov">{nazov}</div>
      <div className="ukazovatel-hodnota" style={farba ? { color: farba } : undefined}>
        {hodnota}
        {jednotka && <span className="jednotka"> {jednotka}</span>}
      </div>
      {poznamka && <div className="ukazovatel-poznamka">{poznamka}</div>}
    </div>
  );
}

export function StitokObdobia({ typ }: { typ: string }) {
  const nazvy: Record<string, string> = { ZAKLADNE: t('Základné'), BUDOVANIE: t('Budovanie'), VRCHOL: t('Vrchol'), REGENERACIA: t('Regenerácia') };
  return <span className={'stitok obdobie-' + typ.toLowerCase()}>{nazvy[typ] ?? typ}</span>;
}

export function StitokPriority({ p }: { p: string }) {
  return <span className={'priorita priorita-' + p.toLowerCase()}>{p}</span>;
}

/** Prepínač jazyka rozhrania (slovenčina / angličtina); voľba sa uloží v prehliadači. */
export function PrepinacJazyka() {
  return (
    <div className="prepinac-temy prepinac-jazyka" role="group" aria-label={t('Jazyk')}>
      {(['sk', 'en'] as const).map((j) => (
        <button key={j} type="button" lang={j} title={j === 'sk' ? 'Slovenčina' : 'English'} aria-pressed={jazyk === j}
          className={jazyk === j ? 'aktivna' : ''} onClick={() => jazyk !== j && nastavJazyk(j)}>
          {j === 'sk' ? 'SK' : 'EN'}
        </button>
      ))}
    </div>
  );
}
