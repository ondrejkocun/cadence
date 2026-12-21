import { useState, type FormEvent } from 'react';
import { api, ApiChyba, type DruhVypadku, type Vypadok } from '../api';
import { iso } from '../format';
import { t } from '../jazyk';
import { Chyba, Modal } from './spolocne';

export const DRUHY_VYPADKU: Record<DruhVypadku, string> = { CHOROBA: t('Choroba'), ZRANENIE: t('Zranenie'), DOVOLENKA: t('Dovolenka') };

const NAVRAT: Record<DruhVypadku, string> = {
  CHOROBA: t('Po chorobe bude toľko ľahkých dní, koľko trvala (3 až 10).'),
  ZRANENIE: t('Po zranení bude ľahkých dní polovica z jeho trvania (5 až 21).'),
  DOVOLENKA: t('Po dovolenke dlhšej ako týždeň budú tri ľahké dni.'),
};

/** Zápis choroby, zranenia alebo dovolenky – plán v týchto dňoch tréningy vynechá a po nich zaradí postupný návrat. */
export function VypadokModal({ vypadok, od, zavri, ulozene }: { vypadok?: Vypadok; od?: string; zavri: () => void; ulozene: (sprava: string) => void }) {
  const dnes = od ?? iso(new Date());
  const [u, setU] = useState({
    druh: vypadok?.druh ?? ('CHOROBA' as DruhVypadku), datumOd: vypadok?.datumOd ?? dnes, datumDo: vypadok?.datumDo ?? dnes, poznamka: vypadok?.poznamka ?? '',
  });
  const [chyba, setChyba] = useState<ApiChyba | null>(null);
  const [pracuje, setPracuje] = useState(false);

  async function vykonaj(volanie: () => Promise<unknown>, sprava: string) {
    setPracuje(true);
    setChyba(null);
    try { await volanie(); ulozene(sprava); } catch (e) { setChyba(e as ApiChyba); setPracuje(false); }
  }
  const uloz = (e: FormEvent) => {
    e.preventDefault();
    vykonaj(() => api(vypadok ? `/nedostupnost/${vypadok.id}` : '/nedostupnost', { method: vypadok ? 'PUT' : 'POST', body: { ...u, poznamka: u.poznamka || null } }),
      t('Uložené – plán je prepočítaný bez tréningov v týchto dňoch.'));
  };

  return (
    <Modal nadpis={t('Dni bez tréningu')} zavri={zavri}>
      <form onSubmit={uloz}>
        <div className="prepinac" role="group" aria-label={t('Dôvod')}>
          {(Object.keys(DRUHY_VYPADKU) as DruhVypadku[]).map((d) => (
            <button key={d} type="button" className={u.druh === d ? 'aktivna' : ''} aria-pressed={u.druh === d} onClick={() => setU({ ...u, druh: d })}>{DRUHY_VYPADKU[d]}</button>
          ))}
        </div>
        <div className="riadok">
          <label>{t('Od')}<input type="date" required value={u.datumOd}
            onChange={(e) => setU({ ...u, datumOd: e.target.value, datumDo: u.datumDo < e.target.value ? e.target.value : u.datumDo })} /></label>
          <label>{t('Do (vrátane)')}<input type="date" required min={u.datumOd} value={u.datumDo} onChange={(e) => setU({ ...u, datumDo: e.target.value })} /></label>
        </div>
        <label>{t('Poznámka')}<input maxLength={200} value={u.poznamka} placeholder={t('nepovinné')} onChange={(e) => setU({ ...u, poznamka: e.target.value })} /></label>
        <p className="napoveda">{t('Tréningy v týchto dňoch z plánu vypadnú, preteky ostanú.')} {NAVRAT[u.druh]} {t('Ak budete v poriadku skôr, stačí skrátiť koniec.')}</p>
        <Chyba chyba={chyba} />
        <div className="modal-akcie">
          {vypadok && <button type="button" className="tlacidlo nebezpecne-obrys" disabled={pracuje}
            onClick={() => vykonaj(() => api(`/nedostupnost/${vypadok.id}`, { method: 'DELETE' }), t('Výpadok je zrušený, tréningy sa vrátili do plánu.'))}>{t('Zrušiť výpadok')}</button>}
          <span className="rast" />
          <button type="button" className="tlacidlo" onClick={zavri}>{t('Zavrieť')}</button>
          <button className="tlacidlo hlavne" disabled={pracuje}>{t('Uložiť')}</button>
        </div>
      </form>
    </Modal>
  );
}
