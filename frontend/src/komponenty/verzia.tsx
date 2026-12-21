import { useEffect, useState } from 'react';
import { api } from '../api';
import { t } from '../jazyk';

/** Verzia, z ktorej bol zostavený tento klient (z package.json cez vite.config.ts). */
declare const __VERZIA__: string;
export const VERZIA = __VERZIA__;

const INTERVAL_MS = 30 * 60_000;

/** Verzia v menu s odkazom na zoznam zmien. */
export function Verzia() {
  return (
    <a className="verzia" href="https://github.com/ondrejkocun/cadence/blob/main/CHANGELOG.md" target="_blank" rel="noopener noreferrer"
      title={t('Čo je nové')}>v{VERZIA}</a>
  );
}

/** Po aktualizácii servera ponúkne obnovenie stránky – otvorená karta inak používa starého klienta. */
export function NovaVerzia() {
  const [nova, setNova] = useState<string | null>(null);
  useEffect(() => {
    const skontroluj = () => {
      if (document.visibilityState !== 'visible') return;
      api<{ verzia: string }>('/verzia').then((s) => setNova(s.verzia !== VERZIA ? s.verzia : null), () => { /* offline */ });
    };
    skontroluj();
    const casovac = setInterval(skontroluj, INTERVAL_MS);
    document.addEventListener('visibilitychange', skontroluj);
    return () => { clearInterval(casovac); document.removeEventListener('visibilitychange', skontroluj); };
  }, []);
  if (!nova) return null;
  return (
    <div className="hlasenie info pripomienka" role="status">
      <div className="rast">{t('Je dostupná nová verzia aplikácie ({0}).', nova)}</div>
      <button className="odkaz" onClick={() => window.location.reload()}>{t('Obnoviť stránku')}</button>
    </div>
  );
}
