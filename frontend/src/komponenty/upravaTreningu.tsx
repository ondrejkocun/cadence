import { useState, type FormEvent } from 'react';
import { api, ApiChyba, type Aktivita, type DruhSportu, type Jednotka, type TypJednotky } from '../api';
import { Chyba } from './spolocne';
import { cislo, SPORTY, TYPY } from '../format';
import { t } from '../jazyk';

/** Lokálny dátum a čas pre <input type="datetime-local"> (bez sekúnd). */
const doVstupu = (s: string) => s.slice(0, 16);
const cisloAleboNull = (t: string) => (t.trim() === '' ? null : Number(t.replace(',', '.')));

/**
 * Úprava a zmazanie absolvovaného tréningu – oprava omylu (zlý dátum, šport, trvanie…). Po zmene sa záťaž, kondícia,
 * stav naplánovanej jednotky aj nadchádzajúce tréningy prepočítajú na serveri.
 */
export function UpravaAktivity({ a, zmenene }: { a: Aktivita; zmenene: (sprava: string) => void }) {
  const [rezim, setRezim] = useState<'nic' | 'uprava' | 'mazanie'>('nic');
  const [u, setU] = useState({
    zaciatok: doVstupu(a.zaciatok), trvanieMin: String(Math.round(a.trvanieS / 60)),
    vzdialenostKm: a.vzdialenostM ? String(Math.round(a.vzdialenostM / 100) / 10) : '', prevysenieM: a.prevysenieM ? String(a.prevysenieM) : '',
    normVykonW: a.normVykonW ? String(a.normVykonW) : '', priemTep: a.priemTep ? String(a.priemTep) : '',
    rpe: a.rpe ? String(a.rpe) : '', sport: a.sport, nazov: a.nazov ?? '',
  });
  const [chyba, setChyba] = useState<ApiChyba | null>(null);
  const [pracuje, setPracuje] = useState(false);

  async function uloz(e: FormEvent) {
    e.preventDefault();
    setPracuje(true);
    setChyba(null);
    const km = cisloAleboNull(u.vzdialenostKm);
    try {
      await api(`/aktivity/${a.id}`, { method: 'PUT', body: {
        zaciatok: u.zaciatok.length === 16 ? u.zaciatok + ':00' : u.zaciatok, trvanieS: Math.round(Number(u.trvanieMin) * 60),
        vzdialenostM: km === null ? null : Math.round(km * 1000), prevysenieM: cisloAleboNull(u.prevysenieM),
        normVykonW: cisloAleboNull(u.normVykonW), priemTep: cisloAleboNull(u.priemTep), rpe: cisloAleboNull(u.rpe),
        sport: u.sport, nazov: u.nazov || null,
      } });
      zmenene(t('Tréning je upravený, záťaž a plán sa prepočítali.'));
    } catch (err) { setChyba(err as ApiChyba); } finally { setPracuje(false); }
  }
  async function zmaz() {
    setPracuje(true);
    try {
      await api(`/aktivity/${a.id}`, { method: 'DELETE' });
      zmenene(t('Tréning je zmazaný, kondícia, forma a plán sa prepočítali.'));
    } catch (err) { setChyba(err as ApiChyba); setPracuje(false); }
  }

  if (rezim === 'nic') {
    return (
      <div className="modal-akcie">
        <button type="button" className="tlacidlo nebezpecne-obrys" onClick={() => setRezim('mazanie')}>{t('Zmazať tréning')}</button>
        <span className="rast" />
        <button type="button" className="tlacidlo" onClick={() => setRezim('uprava')}>{t('Upraviť tréning')}</button>
      </div>
    );
  }
  if (rezim === 'mazanie') {
    return (
      <div className="potvrdenie-zmazania">
        <p>{t('Naozaj zmazať tento tréning? Záťaž, kondícia a forma sa prepočítajú')}{a.jednotkaId ? t(' a naplánovaný tréning toho dňa sa vráti do stavu bez záznamu (v minulosti ako vynechaný)') : ''}.
          {a.zdroj === 'SYNCHRONIZACIA' && t(' Pri ďalšej synchronizácii sa už znova nenačíta.')}</p>
        <Chyba chyba={chyba} />
        <div className="modal-akcie">
          <button type="button" className="tlacidlo" onClick={() => setRezim('nic')} disabled={pracuje}>{t('Nie, ponechať')}</button>
          <button type="button" className="tlacidlo nebezpecne" onClick={zmaz} disabled={pracuje}>{t('Áno, zmazať')}</button>
        </div>
      </div>
    );
  }
  return (
    <form onSubmit={uloz} className="uprava-formular">
      <h3>{t('Úprava tréningu')}</h3>
      <div className="riadok">
        <label>{t('Začiatok')}<input type="datetime-local" required value={u.zaciatok} onChange={(e) => setU({ ...u, zaciatok: e.target.value })} /></label>
        <label>{t('Šport')}<select value={u.sport} onChange={(e) => setU({ ...u, sport: e.target.value as DruhSportu })}>
            {(Object.keys(SPORTY) as DruhSportu[]).map((s) => <option key={s} value={s}>{SPORTY[s]}</option>)}
          </select>
        </label>
      </div>
      <label>{t('Názov')}<input maxLength={120} value={u.nazov} onChange={(e) => setU({ ...u, nazov: e.target.value })} placeholder={t('nepovinné')} /></label>
      <div className="riadok">
        <label>{t('Trvanie (min)')}<input type="number" required min={1} max={1440} value={u.trvanieMin} onChange={(e) => setU({ ...u, trvanieMin: e.target.value })} /></label>
        <label>{t('Vzdialenosť (km)')}<input inputMode="decimal" value={u.vzdialenostKm} onChange={(e) => setU({ ...u, vzdialenostKm: e.target.value })} /></label>
        <label>{t('Prevýšenie (m)')}<input type="number" min={0} value={u.prevysenieM} onChange={(e) => setU({ ...u, prevysenieM: e.target.value })} /></label>
      </div>
      <div className="riadok">
        <label>NP (W)<input type="number" min={20} max={2000} value={u.normVykonW} onChange={(e) => setU({ ...u, normVykonW: e.target.value })} /></label>
        <label>{t('Priem. tep')}<input type="number" min={40} max={230} value={u.priemTep} onChange={(e) => setU({ ...u, priemTep: e.target.value })} /></label>
        <label>RPE (1–10)<input type="number" min={1} max={10} value={u.rpe} onChange={(e) => setU({ ...u, rpe: e.target.value })} /></label>
      </div>
      <p className="napoveda">{t('Ak zmeníte deň, tréning sa odpojí od pôvodného plánovaného tréningu a priradí sa k voľnému tréningu nového dňa.')}</p>
      <Chyba chyba={chyba} />
      <div className="modal-akcie">
        <button type="button" className="tlacidlo" onClick={() => setRezim('nic')} disabled={pracuje}>{t('Zrušiť')}</button>
        <button className="tlacidlo hlavne" disabled={pracuje}>{t('Uložiť zmeny')}</button>
      </div>
    </form>
  );
}

const TYPY_UPRAVY = (Object.keys(TYPY) as TypJednotky[]).filter((t) => t !== 'PRETEKY');

/** Úprava a zrušenie naplánovaného tréningu (jednotky plánu) v kalendári. */
export function UpravaJednotky({ j, zmenene }: { j: Jednotka; zmenene: () => void }) {
  const aktivna = j.stav === 'NAPLANOVANA' || j.stav === 'UPRAVENA';
  const [rezim, setRezim] = useState<'nic' | 'uprava' | 'mazanie'>('nic');
  const [u, setU] = useState({ typ: j.typ, popis: j.popis, trvanieMin: String(j.planovaneTrvanieMin), intenzitaIF: String(j.intenzitaIF) });
  const [chyba, setChyba] = useState<ApiChyba | null>(null);
  const [pracuje, setPracuje] = useState(false);
  if (j.typ === 'PRETEKY' || (!aktivna && j.stav !== 'VYNECHANA')) return null;

  async function uloz(e: FormEvent) {
    e.preventDefault();
    setPracuje(true);
    try {
      await api(`/plan/jednotky/${j.id}`, { method: 'PUT', body: {
        typ: u.typ, popis: u.popis, trvanieMin: Number(u.trvanieMin), intenzitaIF: Number(u.intenzitaIF.replace(',', '.')),
      } });
      zmenene();
    } catch (err) { setChyba(err as ApiChyba); setPracuje(false); }
  }
  async function zrus() {
    setPracuje(true);
    try { await api(`/plan/jednotky/${j.id}`, { method: 'DELETE' }); zmenene(); } catch (err) { setChyba(err as ApiChyba); setPracuje(false); }
  }

  if (rezim === 'mazanie') {
    return (
      <div className="potvrdenie-zmazania">
        <p>{t('Odstrániť tento tréning z kalendára? Zmena sa zapíše do histórie úprav plánu a plnenie plánu aj nadchádzajúce tréningy sa prepočítajú.')}</p>
        <Chyba chyba={chyba} />
        <div className="modal-akcie">
          <button type="button" className="tlacidlo" onClick={() => setRezim('nic')} disabled={pracuje}>{t('Nie, ponechať')}</button>
          <button type="button" className="tlacidlo nebezpecne" onClick={zrus} disabled={pracuje}>{t('Áno, odstrániť')}</button>
        </div>
      </div>
    );
  }
  if (rezim === 'uprava') {
    const tss = Math.round(Number(u.trvanieMin) / 60 * Number(u.intenzitaIF.replace(',', '.')) ** 2 * 1000) / 10;
    return (
      <form onSubmit={uloz} className="uprava-formular">
        <h3>{t('Úprava tréningu')}</h3>
        <div className="riadok">
          <label>{t('Typ')}<select value={u.typ} onChange={(e) => setU({ ...u, typ: e.target.value as TypJednotky })}>
              {TYPY_UPRAVY.map((t) => <option key={t} value={t}>{TYPY[t]}</option>)}
            </select>
          </label>
          <label>{t('Trvanie (min)')}<input type="number" required min={15} max={600} value={u.trvanieMin} onChange={(e) => setU({ ...u, trvanieMin: e.target.value })} /></label>
          <label>{t('Intenzita (IF)')}<input type="number" required step={0.01} min={0.4} max={1.2} value={u.intenzitaIF} onChange={(e) => setU({ ...u, intenzitaIF: e.target.value })} /></label>
        </div>
        <label>{t('Popis')}<input required maxLength={200} value={u.popis} onChange={(e) => setU({ ...u, popis: e.target.value })} /></label>
        <p className="napoveda">{t('Plánovaný TSS po zmene:')}{' '}<b>{isNaN(tss) ? '–' : cislo(tss, 1)}</b>. {t('Ručná úprava nahradí aj prípadnú automatickú zmenu intenzity.')}</p>
        <Chyba chyba={chyba} />
        <div className="modal-akcie">
          <button type="button" className="tlacidlo" onClick={() => setRezim('nic')} disabled={pracuje}>{t('Zrušiť')}</button>
          <button className="tlacidlo hlavne" disabled={pracuje}>{t('Uložiť zmeny')}</button>
        </div>
      </form>
    );
  }
  return (
    <div className="modal-akcie">
      <button type="button" className="tlacidlo nebezpecne-obrys" onClick={() => setRezim('mazanie')}>
        {aktivna ? t('Zrušiť tréning') : t('Odstrániť z kalendára')}
      </button>
      <span className="rast" />
      {aktivna && <button type="button" className="tlacidlo" onClick={() => setRezim('uprava')}>{t('Upraviť tréning')}</button>}
    </div>
  );
}
