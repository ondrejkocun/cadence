import { useState } from 'react';
import { Karta } from './spolocne';
import { casPripomienky, podporovane, povolenie, vypni, zapni } from '../pripomienky';
import { t } from '../jazyk';

/** Nastavenie pripomienok tréningov v profile. */
export default function Pripomienky() {
  const [cas, setCas] = useState(() => casPripomienky() ?? '07:00');
  const [zapnute, setZapnute] = useState(() => !!casPripomienky() && povolenie() === 'granted');
  const [stav, setStav] = useState<NotificationPermission>(povolenie);

  if (!podporovane()) {
    return <Karta nadpis={t('Pripomienky tréningov')}><p className="napoveda">{t('Tento prehliadač nepodporuje oznámenia.')}</p></Karta>;
  }
  async function prepni(zapnut: boolean) {
    if (!zapnut) { vypni(); setZapnute(false); return; }
    const p = await zapni(cas);
    setStav(p);
    setZapnute(p === 'granted');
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
          if (zapnute && e.target.value) zapni(e.target.value);
        }} />
      </div>
      {stav === 'denied'
        ? <p className="hlasenie upozornenie">{t('Oznámenia sú v prehliadači zablokované – povoľte ich v nastaveniach stránky a skúste to znova.')}</p>
        : <p className="napoveda">{t('Oznámenie príde, keď je Cadence otvorená alebo nainštalovaná ako aplikácia; ak v tom čase otvorená nebola, pripomenie sa pri najbližšom otvorení v ten deň.')}</p>}
    </Karta>
  );
}
