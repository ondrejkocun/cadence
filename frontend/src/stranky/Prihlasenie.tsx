import { useState, type FormEvent } from 'react';
import { api, ApiChyba, relacia } from '../api';
import { Chyba, PrepinacJazyka } from '../komponenty/spolocne';
import { t } from '../jazyk';

interface TokenDTO { token: string; id: number; meno: string; priezvisko: string }

/** UC01 Registrácia a UC02 Prihlásenie. */
export default function Prihlasenie({ onPrihlaseny }: { onPrihlaseny: () => void }) {
  const [rezim, setRezim] = useState<'prihlasenie' | 'registracia'>('prihlasenie');
  const [udaje, setUdaje] = useState({ meno: '', priezvisko: '', email: '', heslo: '' });
  const [chyba, setChyba] = useState<ApiChyba | null>(null);
  const [odosiela, setOdosiela] = useState(false);
  const zmen = (k: keyof typeof udaje) => (e: { target: { value: string } }) => setUdaje({ ...udaje, [k]: e.target.value });

  async function odosli(e: FormEvent) {
    e.preventDefault();
    setOdosiela(true);
    setChyba(null);
    try {
      const t = rezim === 'prihlasenie'
        ? await api<TokenDTO>('/auth/prihlasenie', { body: { email: udaje.email, heslo: udaje.heslo } })
        : await api<TokenDTO>('/auth/registracia', { body: udaje });
      relacia.uloz(t.token, t.meno);
      window.location.hash = rezim === 'registracia' ? '#/profil' : '#/prehlad';
      onPrihlaseny();
    } catch (err) {
      setChyba(err as ApiChyba);
    } finally {
      setOdosiela(false);
    }
  }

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
        <div className="prepinac">
          <button type="button" className={rezim === 'prihlasenie' ? 'aktivna' : ''} onClick={() => setRezim('prihlasenie')}>{t('Prihlásenie')}</button>
          <button type="button" className={rezim === 'registracia' ? 'aktivna' : ''} onClick={() => setRezim('registracia')}>{t('Registrácia')}</button>
        </div>
        {rezim === 'registracia' && (
          <div className="riadok">
            <label>{t('Meno')}<input required maxLength={50} value={udaje.meno} onChange={zmen('meno')} autoComplete="given-name" /></label>
            <label>{t('Priezvisko')}<input required maxLength={50} value={udaje.priezvisko} onChange={zmen('priezvisko')} autoComplete="family-name" /></label>
          </div>
        )}
        <label>E-mail<input type="email" required value={udaje.email} onChange={zmen('email')} autoComplete="email" /></label>
        <label>{t('Heslo')}<input type="password" required minLength={rezim === 'registracia' ? 8 : 1} value={udaje.heslo} onChange={zmen('heslo')}
            autoComplete={rezim === 'registracia' ? 'new-password' : 'current-password'} />
        </label>
        {rezim === 'registracia' && <p className="napoveda">{t('Heslo musí mať aspoň 8 znakov.')}</p>}
        <Chyba chyba={chyba} />
        <button className="tlacidlo hlavne" disabled={odosiela}>
          {odosiela ? t('Čakajte…') : rezim === 'prihlasenie' ? t('Prihlásiť sa') : t('Vytvoriť účet')}
        </button>
        <p className="napoveda">{t('Na predvedenie je pripravený ukážkový účet – prihlasovacie údaje sú v README projektu.')}</p>
      </form>
    </div>
  );
}
