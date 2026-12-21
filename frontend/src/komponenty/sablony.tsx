import { useState, type FormEvent } from 'react';
import { api, ApiChyba, type BlokTreningu, type DruhUseku, type SablonaTreningu, type TypJednotky, type UsekSablony } from '../api';
import { cislo, iso, minuty, TYPY } from '../format';
import { t } from '../jazyk';
import { ProfilTreningu } from './profilTreningu';
import { Chyba, Karta, Modal, useNacitaj } from './spolocne';

const DRUHY: Record<DruhUseku, string> = {
  ROZCVICENIE: t('Rozcvičenie'), JAZDA: t('Ustálená jazda'), INTERVALY: t('Intervaly'), VYJAZDENIE: t('Vyjazdenie'),
};
const NOVY: Record<DruhUseku, UsekSablony> = {
  ROZCVICENIE: { druh: 'ROZCVICENIE', opakovania: 1, trvanieS: 600, vykonPct: 70, oddychS: 0, oddychPct: 0 },
  JAZDA: { druh: 'JAZDA', opakovania: 1, trvanieS: 1200, vykonPct: 65, oddychS: 0, oddychPct: 0 },
  INTERVALY: { druh: 'INTERVALY', opakovania: 5, trvanieS: 240, vykonPct: 105, oddychS: 180, oddychPct: 50 },
  VYJAZDENIE: { druh: 'VYJAZDENIE', opakovania: 1, trvanieS: 600, vykonPct: 60, oddychS: 0, oddychPct: 0 },
};
const TYPY_SABLONY: TypJednotky[] = ['VYTRVALOST', 'DLHA_JAZDA', 'TEMPO', 'INTERVALY', 'SILA', 'REGENERACIA'];

const naBlok = (u: UsekSablony): BlokTreningu => ({
  druh: u.druh, opakovania: u.opakovania, trvanieS: u.trvanieS,
  vykonOd: u.druh === 'ROZCVICENIE' ? 0.45 : u.vykonPct / 100, vykonDo: u.druh === 'VYJAZDENIE' ? 0.45 : u.vykonPct / 100,
  oddychS: u.oddychS, oddychVykon: u.oddychPct / 100,
});
export const dlzkaUsekov = (u: UsekSablony[]) =>
  Math.round(u.reduce((s, x) => s + (x.druh === 'INTERVALY' ? x.opakovania * (x.trvanieS + x.oddychS) : x.trvanieS), 0) / 60);

/** Zoznam vlastných šablón s úpravou (stránka Tréningový plán). */
export function KartaSablon() {
  const { data, chyba, obnov } = useNacitaj(() => api<SablonaTreningu[]>('/sablony'));
  const [upravovana, setUpravovana] = useState<SablonaTreningu | 'nova' | null>(null);
  const hotovo = () => { setUpravovana(null); obnov(); };
  return (
    <Karta nadpis={t('Vlastné šablóny tréningov')} akcia={<button className="tlacidlo male" onClick={() => setUpravovana('nova')}>{t('+ Nová šablóna')}</button>}>
      <Chyba chyba={chyba} />
      {data?.length === 0 && <p className="prazdne">{t('Poskladajte si vlastný tréning z úsekov a vkladajte ho do kalendára.')}</p>}
      <ul className="zoznam sablony">
        {data?.map((s) => (
          <li key={s.id}>
            <div className="sablona-popis">
              <strong>{s.nazov}</strong>
              <div className="napoveda">{TYPY[s.typ]} · {minuty(s.trvanieMin)} · IF {cislo(s.intenzitaIF, 2)} · {cislo(s.tss)} TSS</div>
            </div>
            <div className="rast"><ProfilTreningu bloky={s.useky.map(naBlok)} vyska={44} /></div>
            <button className="odkaz" onClick={() => setUpravovana(s)}>{t('Upraviť')}</button>
          </li>
        ))}
      </ul>
      {upravovana && <SablonaModal sablona={upravovana === 'nova' ? undefined : upravovana} zavri={() => setUpravovana(null)} ulozene={hotovo} />}
    </Karta>
  );
}

function SablonaModal({ sablona, zavri, ulozene }: { sablona?: SablonaTreningu; zavri: () => void; ulozene: () => void }) {
  const [nazov, setNazov] = useState(sablona?.nazov ?? '');
  const [typ, setTyp] = useState<TypJednotky>(sablona?.typ ?? 'INTERVALY');
  const [useky, setUseky] = useState<UsekSablony[]>(sablona?.useky ?? [NOVY.ROZCVICENIE, NOVY.INTERVALY, NOVY.VYJAZDENIE]);
  const [chyba, setChyba] = useState<ApiChyba | null>(null);
  const [pracuje, setPracuje] = useState(false);
  const zmen = (i: number, z: Partial<UsekSablony>) => setUseky(useky.map((u, k) => (k === i ? { ...u, ...z } : u)));
  const posun = (i: number, o: number) => { const n = [...useky]; [n[i], n[i + o]] = [n[i + o], n[i]]; setUseky(n); };

  async function vykonaj(volanie: () => Promise<unknown>) {
    setPracuje(true);
    setChyba(null);
    try { await volanie(); ulozene(); } catch (e) { setChyba(e as ApiChyba); setPracuje(false); }
  }
  const uloz = (e: FormEvent) => {
    e.preventDefault();
    vykonaj(() => api(sablona ? `/sablony/${sablona.id}` : '/sablony', { method: sablona ? 'PUT' : 'POST', body: { nazov, typ, useky } }));
  };

  return (
    <Modal nadpis={sablona ? t('Upraviť šablónu') : t('Nová šablóna')} zavri={zavri}>
      <form onSubmit={uloz}>
        <div className="riadok">
          <label>{t('Názov')}<input required maxLength={80} value={nazov} onChange={(e) => setNazov(e.target.value)} /></label>
          <label>{t('Typ')}<select value={typ} onChange={(e) => setTyp(e.target.value as TypJednotky)}>{TYPY_SABLONY.map((x) => <option key={x} value={x}>{TYPY[x]}</option>)}</select></label>
        </div>
        <ProfilTreningu bloky={useky.map(naBlok)} />
        <p className="napoveda">{t('Spolu {0}. Výkon je v % FTP.', minuty(dlzkaUsekov(useky)))}</p>
        {useky.map((u, i) => (
          <fieldset key={i} className="usek-sablony">
            <legend>{DRUHY[u.druh]}</legend>
            {u.druh === 'INTERVALY' && <Cislo nazov={t('Počet')} hodnota={u.opakovania} min={1} max={50} zmen={(v) => zmen(i, { opakovania: v })} />}
            <Cas nazov={u.druh === 'INTERVALY' ? t('Záťaž (min:s)') : t('Trvanie (min:s)')} hodnota={u.trvanieS} zmen={(v) => zmen(i, { trvanieS: v })} />
            <Cislo nazov={t('Výkon %')} hodnota={u.vykonPct} min={30} max={250} zmen={(v) => zmen(i, { vykonPct: v })} />
            {u.druh === 'INTERVALY' && <Cas nazov={t('Oddych (min:s)')} hodnota={u.oddychS} nula zmen={(v) => zmen(i, { oddychS: v })} />}
            {u.druh === 'INTERVALY' && <Cislo nazov={t('Oddych %')} hodnota={u.oddychPct} min={0} max={120} zmen={(v) => zmen(i, { oddychPct: v })} />}
            <div className="usek-akcie">
              <button type="button" className="tlacidlo male" disabled={i === 0} aria-label={t('Posunúť vyššie')} onClick={() => posun(i, -1)}>↑</button>
              <button type="button" className="tlacidlo male" disabled={i === useky.length - 1} aria-label={t('Posunúť nižšie')} onClick={() => posun(i, 1)}>↓</button>
              <button type="button" className="tlacidlo male" disabled={useky.length === 1} aria-label={t('Odstrániť úsek')} onClick={() => setUseky(useky.filter((_, k) => k !== i))}>×</button>
            </div>
          </fieldset>
        ))}
        <div className="akcie-zoznam">
          {(Object.keys(DRUHY) as DruhUseku[]).map((d) => <button key={d} type="button" className="tlacidlo male" onClick={() => setUseky([...useky, NOVY[d]])}>+ {DRUHY[d]}</button>)}
        </div>
        <Chyba chyba={chyba} />
        <div className="modal-akcie">
          {sablona && <button type="button" className="tlacidlo nebezpecne-obrys" disabled={pracuje}
            onClick={() => vykonaj(() => api(`/sablony/${sablona.id}`, { method: 'DELETE' }))}>{t('Zmazať šablónu')}</button>}
          <span className="rast" />
          <button type="button" className="tlacidlo" onClick={zavri}>{t('Zrušiť')}</button>
          <button className="tlacidlo hlavne" disabled={pracuje}>{t('Uložiť')}</button>
        </div>
      </form>
    </Modal>
  );
}

function Cislo({ nazov, hodnota, min, max, zmen }: { nazov: string; hodnota: number; min: number; max: number; zmen: (v: number) => void }) {
  return <label>{nazov}<input type="number" required min={min} max={max} value={Number.isNaN(hodnota) ? '' : hodnota} onChange={(e) => zmen(e.target.valueAsNumber)} /></label>;
}

const casText = (s: number) => `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`;
/** „5“ = 5 minút, „1:30“ = 90 sekúnd; neplatný zápis vráti null. */
export function casNaSekundy(text: string): number | null {
  const m = text.trim().match(/^(\d{1,3})(?::([0-5]?\d))?$/);
  return m ? Number(m[1]) * 60 + Number(m[2] ?? 0) : null;
}
function Cas({ nazov, hodnota, zmen, nula = false }: { nazov: string; hodnota: number; zmen: (v: number) => void; nula?: boolean }) {
  const [text, setText] = useState(casText(hodnota));
  // úsek sa mohol posunúť alebo nahradiť iným – text sa zosúladí s hodnotou
  if (casNaSekundy(text) !== hodnota && casNaSekundy(text) !== null) setText(casText(hodnota));
  return (
    <label>{nazov}<input required value={text} inputMode="numeric" pattern="\d{1,3}(:[0-5]?\d)?" title={t('minúty alebo minúty:sekundy, napr. 1:30')}
      onChange={(e) => { const s = casNaSekundy(e.target.value); setText(e.target.value); if (s !== null && (nula || s >= 10)) zmen(s); }}
      onBlur={() => setText(casText(hodnota))} /></label>
  );
}

/** Vloženie tréningu zo šablóny na zvolený deň. */
export function VlozTreningModal({ datum, zavri, ulozene }: { datum?: string; zavri: () => void; ulozene: (sprava: string) => void }) {
  const { data, chyba } = useNacitaj(() => api<SablonaTreningu[]>('/sablony'));
  const dnes = iso(new Date());
  const [u, setU] = useState({ sablonaId: 0, datum: datum ?? dnes, nahradit: true });
  const [chybaUlozenia, setChybaUlozenia] = useState<ApiChyba | null>(null);
  const vybrana = data?.find((s) => s.id === u.sablonaId) ?? data?.[0];
  async function vloz(e: FormEvent) {
    e.preventDefault();
    try {
      await api('/plan/jednotky', { body: { ...u, sablonaId: vybrana!.id } });
      ulozene(t('Tréning {0} je v kalendári.', vybrana!.nazov));
    } catch (err) { setChybaUlozenia(err as ApiChyba); }
  }
  return (
    <Modal nadpis={t('Pridať tréning')} zavri={zavri}>
      <Chyba chyba={chyba} />
      {data?.length === 0 && <p>{t('Zatiaľ nemáte žiadnu šablónu.')} <a href="#/plan">{t('Vytvoriť v Tréningovom pláne →')}</a></p>}
      {vybrana && (
        <form onSubmit={vloz}>
          <div className="riadok">
            <label>{t('Šablóna')}<select value={vybrana.id} onChange={(e) => setU({ ...u, sablonaId: Number(e.target.value) })}>{data!.map((s) => <option key={s.id} value={s.id}>{s.nazov}</option>)}</select></label>
            <label>{t('Dátum')}<input type="date" required min={dnes} value={u.datum} onChange={(e) => setU({ ...u, datum: e.target.value })} /></label>
          </div>
          <ProfilTreningu bloky={vybrana.useky.map(naBlok)} />
          <p className="napoveda">{TYPY[vybrana.typ]} · {minuty(vybrana.trvanieMin)} · IF {cislo(vybrana.intenzitaIF, 2)} · {cislo(vybrana.tss)} TSS</p>
          <label className="zaskrtavacie"><input type="checkbox" checked={u.nahradit} onChange={(e) => setU({ ...u, nahradit: e.target.checked })} />{t('Nahradiť tréning, ktorý je na tento deň naplánovaný')}</label>
          <Chyba chyba={chybaUlozenia} />
          <div className="modal-akcie">
            <button type="button" className="tlacidlo" onClick={zavri}>{t('Zrušiť')}</button>
            <button className="tlacidlo hlavne">{t('Vložiť do kalendára')}</button>
          </div>
        </form>
      )}
    </Modal>
  );
}
