import { useState, type FormEvent } from 'react';
import { api, ApiChyba, relacia, stiahni } from '../api';
import { Chyba, Karta } from './spolocne';
import { t } from '../jazyk';

interface TokenDTO { token: string; meno: string }

/** Účet a súkromie: zmena e-mailu a hesla, odhlásenie zo všetkých zariadení, export a zmazanie údajov (GDPR). */
export default function UcetASukromie({ email, zmeneny }: { email: string; zmeneny: () => void }) {
  return (
    <div className="mriezka-2">
      <Karta nadpis={t('Prihlasovacie údaje')}>
        <ZmenaEmailu email={email} zmeneny={zmeneny} />
        <hr className="oddelovac" />
        <ZmenaHesla />
      </Karta>
      <Karta nadpis={t('Súkromie a údaje')}>
        <Sukromie />
      </Karta>
    </div>
  );
}

function useAkcia() {
  const [chyba, setChyba] = useState<ApiChyba | null>(null);
  const [sprava, setSprava] = useState<string | null>(null);
  const [bezi, setBezi] = useState(false);
  async function vykonaj(f: () => Promise<string | void>) {
    setChyba(null);
    setSprava(null);
    setBezi(true);
    try {
      const s = await f();
      if (s) setSprava(s);
    } catch (e) {
      setChyba(e as ApiChyba);
    } finally {
      setBezi(false);
    }
  }
  return { chyba, sprava, bezi, vykonaj };
}

function ZmenaEmailu({ email, zmeneny }: { email: string; zmeneny: () => void }) {
  const [u, setU] = useState({ email, heslo: '' });
  const a = useAkcia();
  const odosli = (e: FormEvent) => {
    e.preventDefault();
    a.vykonaj(async () => {
      await api('/ucet/email', { method: 'PUT', body: u });
      setU({ ...u, heslo: '' });
      zmeneny();
      return t('E-mail je zmenený.');
    });
  };
  return (
    <form onSubmit={odosli}>
      <div className="riadok">
        <label>E-mail<input type="email" required maxLength={120} value={u.email} onChange={(e) => setU({ ...u, email: e.target.value })} autoComplete="email" /></label>
        <label>{t('Súčasné heslo')}<input type="password" required value={u.heslo} onChange={(e) => setU({ ...u, heslo: e.target.value })} autoComplete="current-password" /></label>
      </div>
      <Chyba chyba={a.chyba} />
      <div className="riadok koniec">
        {a.sprava && <span className="uspech">{a.sprava}</span>}
        <button className="tlacidlo" disabled={a.bezi || u.email.trim().toLowerCase() === email.toLowerCase()}>{t('Zmeniť e-mail')}</button>
      </div>
    </form>
  );
}

function ZmenaHesla() {
  const prazdne = { stareHeslo: '', noveHeslo: '', znova: '' };
  const [u, setU] = useState(prazdne);
  const a = useAkcia();
  const odosli = (e: FormEvent) => {
    e.preventDefault();
    a.vykonaj(async () => {
      if (u.noveHeslo !== u.znova) throw new ApiChyba(t('Heslá sa nezhodujú.'));
      const tk = await api<TokenDTO>('/ucet/heslo', { method: 'PUT', body: { stareHeslo: u.stareHeslo, noveHeslo: u.noveHeslo } });
      relacia.uloz(tk.token, tk.meno);
      setU(prazdne);
      return t('Heslo je zmenené. Na ostatných zariadeniach sa treba prihlásiť znova.');
    });
  };
  return (
    <form onSubmit={odosli}>
      <label>{t('Súčasné heslo')}<input type="password" required value={u.stareHeslo} onChange={(e) => setU({ ...u, stareHeslo: e.target.value })} autoComplete="current-password" /></label>
      <div className="riadok">
        <label>{t('Nové heslo')}<input type="password" required minLength={8} maxLength={100} value={u.noveHeslo} onChange={(e) => setU({ ...u, noveHeslo: e.target.value })} autoComplete="new-password" /></label>
        <label>{t('Nové heslo znova')}<input type="password" required minLength={8} maxLength={100} value={u.znova} onChange={(e) => setU({ ...u, znova: e.target.value })} autoComplete="new-password" /></label>
      </div>
      <Chyba chyba={a.chyba} />
      <div className="riadok koniec">
        {a.sprava && <span className="uspech">{a.sprava}</span>}
        <button className="tlacidlo" disabled={a.bezi}>{t('Zmeniť heslo')}</button>
      </div>
    </form>
  );
}

function Sukromie() {
  const [mazanie, setMazanie] = useState(false);
  const [heslo, setHeslo] = useState('');
  const a = useAkcia();
  const zmaz = (e: FormEvent) => {
    e.preventDefault();
    a.vykonaj(async () => {
      await api('/ucet/zmazanie', { body: { heslo } });
      relacia.odhlas();
    });
  };
  return (
    <>
      <p className="napoveda">{t('Všetky vaše údaje si môžete stiahnuť v strojovo čitateľnom formáte JSON alebo účet natrvalo zmazať.')}{' '}
        <a className="odkaz" href="#/sukromie">{t('Ochrana osobných údajov')}</a></p>
      <div className="akcie-zoznam">
        <button className="tlacidlo" disabled={a.bezi} onClick={() => a.vykonaj(async () => {
          await stiahni('/ucet/export', `cadence-udaje-${new Date().toISOString().slice(0, 10)}.json`);
        })}>{t('Stiahnuť moje údaje')}</button>
        <button className="tlacidlo" disabled={a.bezi} onClick={() => a.vykonaj(async () => {
          await api('/ucet/odhlasenie-vsade', { method: 'POST' });
          relacia.odhlas();
        })}>{t('Odhlásiť zo všetkých zariadení')}</button>
        {!mazanie && <button className="tlacidlo nebezpecne-obrys" onClick={() => setMazanie(true)}>{t('Zmazať účet…')}</button>}
      </div>
      {mazanie && (
        <form className="potvrdenie-mazania" onSubmit={zmaz}>
          <p><strong>{t('Účet a všetky údaje sa natrvalo zmažú: profil, sezóny, plány, tréningy aj nahraté súbory. Prepojenia so Stravou a Garminom sa zrušia. Zmazanie sa nedá vrátiť.')}</strong></p>
          <label>{t('Pre potvrdenie zadajte heslo')}<input type="password" required value={heslo} onChange={(e) => setHeslo(e.target.value)} autoComplete="current-password" /></label>
          <div className="riadok koniec">
            <button type="button" className="tlacidlo" onClick={() => { setMazanie(false); setHeslo(''); }}>{t('Zrušiť')}</button>
            <button className="tlacidlo nebezpecne" disabled={a.bezi}>{t('Natrvalo zmazať účet')}</button>
          </div>
        </form>
      )}
      <Chyba chyba={a.chyba} />
      {a.sprava && <div className="hlasenie ok">{a.sprava}</div>}
    </>
  );
}
