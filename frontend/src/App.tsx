import { useEffect, useState } from 'react';
import { odhlasSa, relacia, rezimTrenera } from './api';
import { spustiPripomienky, UDALOST_PRIPOMIENKY, zrusPush, type Pripomienka } from './pripomienky';
import { aplikujTemu, nastavRezim, ulozenyRezim, type RezimTemy } from './tema';
import Prihlasenie from './stranky/Prihlasenie';
import Prehlad from './stranky/Prehlad';
import Kalendar from './stranky/Kalendar';
import Plan from './stranky/Plan';
import Treningy from './stranky/Treningy';
import Statistiky from './stranky/Statistiky';
import Profil from './stranky/Profil';
import Sukromie from './stranky/Sukromie';
import { t } from './jazyk';
import { PrepinacJazyka } from './komponenty/spolocne';
import { NovaVerzia, Verzia } from './komponenty/verzia';
import { OdkazOverenia, VyzvaOverenia } from './komponenty/overenieEmailu';

const MENU = [
  { cesta: 'prehlad', nazov: t('Prehľad'), ikona: '◎' },
  { cesta: 'kalendar', nazov: t('Kalendár'), ikona: '▦' },
  { cesta: 'plan', nazov: t('Tréningový plán'), ikona: '≡' },
  { cesta: 'treningy', nazov: t('Tréningy'), ikona: '↻' },
  { cesta: 'statistiky', nazov: t('Štatistiky'), ikona: '∿' },
  { cesta: 'profil', nazov: t('Profil a ciele'), ikona: '○' },
];

// návrat z OAuth autorizácie (Strava, Garmin) prichádza na koreň aplikácie – spracuje ho obrazovka Profil
{
  const q = new URLSearchParams(window.location.search);
  if (q.get('state') && (q.get('code') || q.get('error'))) window.location.hash = '#/profil';
}

aplikujTemu();

const REZIMY: { rezim: RezimTemy; nazov: string; popis: string }[] = [
  { rezim: 'svetla', nazov: t('☀ Svetlý'), popis: t('Svetlý režim') },
  { rezim: 'tmava', nazov: t('☾ Tmavý'), popis: t('Tmavý režim') },
  { rezim: 'system', nazov: t('Auto'), popis: t('Podľa nastavenia systému') },
];

/** Prepínač svetlého a tmavého režimu v bočnom paneli. */
function PrepinacTemy() {
  const [rezim, setRezim] = useState<RezimTemy>(ulozenyRezim);
  return (
    <div className="prepinac-temy" role="group" aria-label={t('Farebný režim')}>
      {REZIMY.map((r) => (
        <button key={r.rezim} type="button" title={r.popis} aria-pressed={rezim === r.rezim} className={rezim === r.rezim ? 'aktivna' : ''}
          onClick={() => { nastavRezim(r.rezim); setRezim(r.rezim); }}>
          {r.nazov}
        </button>
      ))}
    </div>
  );
}

/** Tréner prezerajúci zverenca nemá prístup k jeho profilu a účtu. */
const zverenec = rezimTrenera.aktualny();
const POLOZKY = zverenec ? MENU.filter((m) => m.cesta !== 'profil') : MENU;

function aktualnaCesta(): string {
  const h = window.location.hash.replace(/^#\/?/, '').split('?')[0];
  return POLOZKY.some((m) => m.cesta === h) || h === 'sukromie' ? h : 'prehlad';
}

export function prejdi(cesta: string) {
  window.location.hash = '#/' + cesta;
}

export default function App() {
  const [prihlaseny, setPrihlaseny] = useState(!!relacia.token());
  const [cesta, setCesta] = useState(aktualnaCesta());
  const [online, setOnline] = useState(navigator.onLine);
  const [menuOtvorene, setMenuOtvorene] = useState(false);

  const [pripomienka, setPripomienka] = useState<Pripomienka | null>(null);
  useEffect(() => {
    if (!prihlaseny || zverenec) return undefined;
    const zobraz = (e: Event) => setPripomienka((e as CustomEvent<Pripomienka>).detail);
    window.addEventListener(UDALOST_PRIPOMIENKY, zobraz);
    const zastav = spustiPripomienky();
    return () => { window.removeEventListener(UDALOST_PRIPOMIENKY, zobraz); zastav(); };
  }, [prihlaseny]);

  useEffect(() => {
    const zmena = () => {
      setCesta(aktualnaCesta());
      setMenuOtvorene(false);
      window.scrollTo(0, 0);
    };
    const odhlasenie = () => setPrihlaseny(false);
    const siet = () => setOnline(navigator.onLine);
    window.addEventListener('hashchange', zmena);
    window.addEventListener('cadence-odhlasenie', odhlasenie);
    window.addEventListener('online', siet);
    window.addEventListener('offline', siet);
    return () => {
      window.removeEventListener('hashchange', zmena);
      window.removeEventListener('cadence-odhlasenie', odhlasenie);
      window.removeEventListener('online', siet);
      window.removeEventListener('offline', siet);
    };
  }, []);

  if (!prihlaseny) {
    return cesta === 'sukromie'
      ? <div className="samostatna-stranka"><Sukromie /></div>
      : <><OdkazOverenia /><Prihlasenie onPrihlaseny={() => setPrihlaseny(true)} /></>;
  }

  const stranka = {
    prehlad: <Prehlad />,
    kalendar: <Kalendar />,
    plan: <Plan />,
    treningy: <Treningy />,
    statistiky: <Statistiky />,
    profil: <Profil />,
    sukromie: <Sukromie />,
  }[cesta];

  return (
    <div className="aplikacia">
      <aside className={'bocny-panel' + (menuOtvorene ? ' otvorene' : '')}>
        <div className="logo">
          <span className="logo-znak" />
          Cadence
        </div>
        <nav>
          {POLOZKY.map((m) => (
            <a key={m.cesta} href={'#/' + m.cesta} className={cesta === m.cesta ? 'aktivna' : ''}>
              <span className="ikona">{m.ikona}</span>
              {m.nazov}
            </a>
          ))}
        </nav>
        <PrepinacTemy />
        <PrepinacJazyka />
        <div className="pouzivatel">
          <div className="avatar">{relacia.meno().slice(0, 1)}</div>
          <div>
            <div>{relacia.meno()}</div>
            <button className="odkaz" onClick={() => zrusPush().finally(odhlasSa)}>{t('Odhlásiť sa')}</button>
          </div>
          <Verzia />
        </div>
      </aside>
      <div className="obsah">
        <button className="hamburger" onClick={() => setMenuOtvorene(!menuOtvorene)} aria-label={t('Menu')}>☰</button>
        {!online && <div className="offline">{t('Ste offline – zobrazujú sa naposledy načítané údaje, zmeny sa neuložia.')}</div>}
        <NovaVerzia />
        <OdkazOverenia />
        {!zverenec && <VyzvaOverenia />}
        {zverenec && (
          <div className="hlasenie info pripomienka pas-trenera" role="status">
            <div className="rast">{t('Pozeráte plán cyklistu')}{' '}<strong>{zverenec.meno}</strong>{!zverenec.mozeUpravovat && <> · {t('len na čítanie')}</>}</div>
            <button className="odkaz" onClick={() => rezimTrenera.prepni(null)}>{t('Späť do môjho účtu')}</button>
          </div>
        )}
        {pripomienka && (
          <div className="hlasenie info pripomienka" role="status">
            <div className="rast"><strong>{pripomienka.nadpis}</strong><div className="pripomienka-text">{pripomienka.text}</div></div>
            <a href="#/kalendar" className="odkaz" onClick={() => setPripomienka(null)}>{t('Kalendár →')}</a>
            <button className="zavriet-hlasenie" aria-label={t('Zavrieť')} onClick={() => setPripomienka(null)}>×</button>
          </div>
        )}
        {stranka}
      </div>
    </div>
  );
}
