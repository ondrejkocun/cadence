import { useState, type FormEvent } from 'react';
import { api, ApiChyba, relacia } from '../api';
import { Chyba, PrepinacJazyka } from '../komponenty/spolocne';
import { t } from '../jazyk';

interface TokenDTO { token: string; id: number; meno: string; priezvisko: string }
type Rezim = 'prihlasenie' | 'registracia' | 'zabudnute' | 'noveHeslo';

/** Token z odkazu na obnovu hesla: #/obnova-hesla?token=… */
function tokenObnovy(): string | null {
  const h = window.location.hash;
  if (!h.startsWith('#/obnova-hesla')) return null;
  return new URLSearchParams(h.split('?')[1] ?? '').get('token');
}

/** UC01 Registrácia a UC02 Prihlásenie, obnova zabudnutého hesla. */
export default function Prihlasenie({ onPrihlaseny }: { onPrihlaseny: () => void }) {
  const [obnova] = useState(tokenObnovy);
  const [rezim, setRezim] = useState<Rezim>(obnova ? 'noveHeslo' : 'prihlasenie');
  const [udaje, setUdaje] = useState({ meno: '', priezvisko: '', email: '', heslo: '', heslo2: '' });
  const [chyba, setChyba] = useState<ApiChyba | null>(null);
  const [sprava, setSprava] = useState<string | null>(null);
  const [odosiela, setOdosiela] = useState(false);
  const zmen = (k: keyof typeof udaje) => (e: { target: { value: string } }) => setUdaje({ ...udaje, [k]: e.target.value });
  const prepni = (r: Rezim) => { setRezim(r); setChyba(null); setSprava(null); };

  function prihlas(tk: TokenDTO, cesta: string) {
    relacia.uloz(tk.token, tk.meno);
    window.location.hash = cesta;
    onPrihlaseny();
  }

  async function odosli(e: FormEvent) {
    e.preventDefault();
    setChyba(null);
    setSprava(null);
    if (rezim === 'noveHeslo' && udaje.heslo !== udaje.heslo2) {
      setChyba(new ApiChyba(t('Heslá sa nezhodujú.')));
      return;
    }
    setOdosiela(true);
    try {
      if (rezim === 'prihlasenie') {
        prihlas(await api<TokenDTO>('/auth/prihlasenie', { body: { email: udaje.email, heslo: udaje.heslo } }), '#/prehlad');
      } else if (rezim === 'registracia') {
        prihlas(await api<TokenDTO>('/auth/registracia', { body: udaje }), '#/profil');
      } else if (rezim === 'zabudnute') {
        await api('/auth/zabudnute-heslo', { body: { email: udaje.email } });
        setSprava(t('Ak je e-mail zaregistrovaný, poslali sme naň odkaz na nastavenie nového hesla. Odkaz platí 1 hodinu.'));
      } else {
        prihlas(await api<TokenDTO>('/auth/obnova-hesla', { body: { token: obnova, heslo: udaje.heslo } }), '#/prehlad');
      }
    } catch (err) {
      setChyba(err as ApiChyba);
    } finally {
      setOdosiela(false);
    }
  }

  const tlacidlo = { prihlasenie: t('Prihlásiť sa'), registracia: t('Vytvoriť účet'), zabudnute: t('Poslať odkaz'), noveHeslo: t('Nastaviť heslo') }[rezim];
  const noveHeslo = rezim === 'registracia' || rezim === 'noveHeslo';

  return (
    <div className="prihlasenie">
      <div className="prihlasenie-uvod">
        <div className="logo velke"><span className="logo-znak" />Cadence</div>
        <h1>{t('Plánovanie cyklistickej sezóny pre amatérov')}</h1>
        <ul>
          <li>{t('Zadajte preteky a dostupný čas – plán s periodizáciou sa vytvorí automaticky.')}</li>
          <li>{t('Tréningy zaznamenáte ručne, súborom FIT/GPX alebo synchronizáciou.')}</li>
          <li>{t('Kondícia, únava a forma ukážu, či smerujete k vrcholu formy.')}</li>
        </ul>
        <div className="jazyk-prihlasenie"><PrepinacJazyka /></div>
      </div>
      <form className="prihlasenie-formular karta" onSubmit={odosli}>
        {rezim === 'prihlasenie' || rezim === 'registracia' ? (
          <div className="prepinac">
            <button type="button" className={rezim === 'prihlasenie' ? 'aktivna' : ''} onClick={() => prepni('prihlasenie')}>{t('Prihlásenie')}</button>
            <button type="button" className={rezim === 'registracia' ? 'aktivna' : ''} onClick={() => prepni('registracia')}>{t('Registrácia')}</button>
          </div>
        ) : (
          <h2>{rezim === 'zabudnute' ? t('Zabudnuté heslo') : t('Nové heslo')}</h2>
        )}
        {rezim === 'registracia' && (
          <div className="riadok">
            <label>{t('Meno')}<input required maxLength={50} value={udaje.meno} onChange={zmen('meno')} autoComplete="given-name" /></label>
            <label>{t('Priezvisko')}<input required maxLength={50} value={udaje.priezvisko} onChange={zmen('priezvisko')} autoComplete="family-name" /></label>
          </div>
        )}
        {rezim !== 'noveHeslo' && (
          <label>E-mail<input type="email" required value={udaje.email} onChange={zmen('email')} autoComplete="email" /></label>
        )}
        {rezim === 'zabudnute' && <p className="napoveda">{t('Pošleme vám odkaz, cez ktorý si nastavíte nové heslo.')}</p>}
        {rezim !== 'zabudnute' && (
          <label>{rezim === 'noveHeslo' ? t('Nové heslo') : t('Heslo')}
            <input type="password" required minLength={noveHeslo ? 8 : 1} maxLength={100} value={udaje.heslo} onChange={zmen('heslo')}
              autoComplete={noveHeslo ? 'new-password' : 'current-password'} />
          </label>
        )}
        {rezim === 'noveHeslo' && (
          <label>{t('Nové heslo znova')}
            <input type="password" required minLength={8} maxLength={100} value={udaje.heslo2} onChange={zmen('heslo2')} autoComplete="new-password" />
          </label>
        )}
        {noveHeslo && <p className="napoveda">{t('Heslo musí mať aspoň 8 znakov.')}</p>}
        <Chyba chyba={chyba} />
        {sprava && <div className="hlasenie ok">{sprava}</div>}
        <button className="tlacidlo hlavne" disabled={odosiela}>{odosiela ? t('Čakajte…') : tlacidlo}</button>
        <div className="riadok medzi">
          {rezim === 'prihlasenie'
            ? <button type="button" className="odkaz" onClick={() => prepni('zabudnute')}>{t('Zabudli ste heslo?')}</button>
            : rezim !== 'registracia'
              ? <button type="button" className="odkaz" onClick={() => { window.location.hash = ''; prepni('prihlasenie'); }}>{t('← Späť na prihlásenie')}</button>
              : <span />}
          <a className="odkaz" href="#/sukromie">{t('Ochrana osobných údajov')}</a>
        </div>
        {rezim === 'prihlasenie' && <p className="napoveda">{t('Na predvedenie je pripravený ukážkový účet – prihlasovacie údaje sú v README projektu.')}</p>}
      </form>
    </div>
  );
}
