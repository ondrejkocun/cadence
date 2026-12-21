import { useEffect, useState } from 'react';
import { api, ApiChyba, type StavEmailu } from '../api';
import { t } from '../jazyk';
import { Chyba, useNacitaj } from './spolocne';

const CESTA = '#/overenie-emailu';

/** Spracuje odkaz z e-mailu (#/overenie-emailu?token=…) – funguje s prihlásením aj bez neho. */
export function OdkazOverenia() {
  const [vysledok, setVysledok] = useState<'ok' | ApiChyba | null>(null);
  useEffect(() => {
    const over = () => {
      if (!window.location.hash.startsWith(CESTA)) return;
      const token = new URLSearchParams(window.location.hash.split('?')[1] ?? '').get('token') ?? '';
      window.history.replaceState(null, '', '#/prehlad'); // token nemá ostať v adrese ani v histórii
      api('/auth/overenie-emailu', { body: { token } }).then(() => {
        setVysledok('ok');
        window.dispatchEvent(new Event('cadence-email-overeny'));
      }, (e) => setVysledok(e as ApiChyba));
    };
    over();
    window.addEventListener('hashchange', over);
    return () => window.removeEventListener('hashchange', over);
  }, []);
  if (!vysledok) return null;
  return vysledok === 'ok'
    ? <div className="hlasenie ok pas-overenia" role="status">{t('E-mail je overený, ďakujeme.')}</div>
    : <div className="pas-overenia"><Chyba chyba={vysledok} /></div>;
}

/** Výzva prihlásenému cyklistovi s neovereným e-mailom. */
export function VyzvaOverenia() {
  const { data, obnov } = useNacitaj(() => api<StavEmailu>('/ucet/email'));
  const [stav, setStav] = useState<'poslane' | ApiChyba | null>(null);
  useEffect(() => {
    window.addEventListener('cadence-email-overeny', obnov);
    return () => window.removeEventListener('cadence-email-overeny', obnov);
  }, [obnov]);
  if (!data || data.overeny || !data.moznoOverit) return null;
  return (
    <div className="hlasenie info pripomienka">
      <div className="rast">
        {stav === 'poslane' ? t('Odkaz na overenie sme poslali na {0}.', data.email)
          : t('Overte svoj e-mail {0} odkazom, ktorý sme vám poslali. Bez neho sa nemusíte dostať k účtu, ak zabudnete heslo.', data.email)}
        {stav instanceof ApiChyba && <Chyba chyba={stav} />}
      </div>
      {stav !== 'poslane' && (
        <button className="odkaz" onClick={() => api('/ucet/overenie-emailu', { method: 'POST' }).then(() => setStav('poslane'), (e) => setStav(e as ApiChyba))}>
          {t('Poslať znova')}
        </button>
      )}
    </div>
  );
}
