import { useState } from 'react';
import { Karta } from './spolocne';
import { casPripomienky, nastavCas, podporovane, povolenie, poziadajOPovolenie, pushAktivny, skusobneOznamenie, vypni, zapni, zosuladPush, zrusPush } from '../pripomienky';
import { t } from '../jazyk';

/** Nastavenie pripomienok tréningov v profile. Zapnúť sa dajú vždy; povolenie prehliadača určuje len, či príde aj systémové oznámenie. */
export default function Pripomienky() {
  const [cas, setCas] = useState(() => casPripomienky() ?? '07:00');
  const [zapnute, setZapnute] = useState(() => !!casPripomienky());
  const [stav, setStav] = useState<NotificationPermission>(povolenie);
  const [push, setPush] = useState(pushAktivny);
  const [skuska, setSkuska] = useState<string | null>(null);

  async function prepni(zapnut: boolean) {
    setZapnute(zapnut);
    if (!zapnut) { vypni(); setPush(false); await zrusPush(); return; }
    setStav(await zapni(cas));
    setPush(await zosuladPush());
  }
  return (
    <Karta nadpis={t('Pripomienky tréningov')}>
      <div className="riadok pripomienky">
        <label className="prepinac-volba">
          <input type="checkbox" checked={zapnute} onChange={(e) => prepni(e.target.checked)} />
          {t('Pripomenúť dnešný tréning o')}
        </label>
        <input type="time" value={cas} aria-label={t('Čas pripomienky')} onChange={(e) => {
          setCas(e.target.value);
          if (zapnute && e.target.value) { nastavCas(e.target.value); zosuladPush().then(setPush); }
        }} />
      </div>
      {!zapnute ? (
        <p className="napoveda">{t('Pripomienka ukáže dnešné naplánované tréningy – ako oznámenie prehliadača alebo hlásenie v aplikácii.')}</p>
      ) : push ? (
        <>
          <p className="napoveda">{t('Oznámenie príde aj vtedy, keď je Cadence zavretá.')}{' '}
            <button className="odkaz" onClick={async () => setSkuska(await skusobneOznamenie().catch(() => false) ? t('Skúšobné oznámenie je odoslané.') : t('Oznámenie sa nepodarilo odoslať.'))}>{t('Poslať skúšobné oznámenie')}</button></p>
          {skuska && <p className="napoveda" role="status">{skuska}</p>}
        </>
      ) : stav === 'granted' ? (
        <p className="napoveda">{t('Oznámenie príde, keď je Cadence otvorená alebo nainštalovaná ako aplikácia; ak v tom čase otvorená nebola, pripomenie sa pri najbližšom otvorení v ten deň.')}</p>
      ) : stav === 'default' && podporovane() ? (
        <div className="hlasenie info">
          {t('Pripomienka sa zatiaľ ukáže len v aplikácii. Ak chcete aj oznámenie prehliadača, povoľte ho.')}{' '}
          <button className="tlacidlo male" onClick={async () => { setStav(await poziadajOPovolenie()); setPush(await zosuladPush()); }}>{t('Povoliť oznámenia')}</button>
        </div>
      ) : (
        <p className="hlasenie info">{t('Prehliadač oznámenia nepovoľuje, preto sa pripomienka ukáže ako hlásenie v aplikácii pri jej otvorení. Oznámenia môžete povoliť v nastaveniach stránky (ikona vedľa adresy).')}</p>
      )}
    </Karta>
  );
}
