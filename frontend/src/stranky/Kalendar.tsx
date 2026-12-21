import { Fragment, useMemo, useState, type DragEvent, type FormEvent } from 'react';
import { api, ApiChyba, rezimTrenera, stiahni, type Aktivita, type BlokTreningu, type Disciplina, type Jednotka, type Preteky, type Priorita, type Sezona, type Vypadok } from '../api';
import { Chyba, Hlavicka, Karta, Modal, Nacitavanie, StitokObdobia, StitokPriority, useNacitaj } from '../komponenty/spolocne';
import { ProfilTreningu } from '../komponenty/profilTreningu';
import { PriebehJazdy } from '../komponenty/zaznamJazdy';
import { VlozTreningModal } from '../komponenty/sablony';
import { nacitajSezony } from '../komponenty/sezona';
import { UpravaAktivity, UpravaJednotky } from '../komponenty/upravaTreningu';
import { DRUHY_VYPADKU, VypadokModal } from '../komponenty/vypadok';
import { cas, cislo, datum, datumKratko, denVTyzdni, DISCIPLINY, DNI_SKRATKY, iso, MESIACE, minuty, pondelok, pridajDni, PRIORITY, SPORTY, STAVY, trvanie, TYPY, ZDROJE_AKTIVITY, zIso } from '../format';
import { t, tr } from '../jazyk';

/** Kalendár sezóny – preteky (UC04–UC06), tréningové jednotky plánu (UC10, UC11) a absolvované tréningy (UC12–UC14). */
type Zobrazenie = 'mesiac' | 'tyzden';
const KLUC_ZOBRAZENIA = 'cadence.kalendar';
/** Na úzkej obrazovke (mobil) je predvolený týždeň ako zoznam dní, inak mesačná mriežka; voľba sa pamätá. */
function predvoleneZobrazenie(): Zobrazenie {
  const ulozene = localStorage.getItem(KLUC_ZOBRAZENIA);
  if (ulozene === 'mesiac' || ulozene === 'tyzden') return ulozene;
  return typeof matchMedia === 'function' && matchMedia('(max-width: 640px)').matches ? 'tyzden' : 'mesiac';
}

export default function Kalendar() {
  const [mesiac, setMesiac] = useState(() => { const d = new Date(); return new Date(d.getFullYear(), d.getMonth(), 1); });
  const [zobrazenie, setZobrazenie] = useState<Zobrazenie>(predvoleneZobrazenie);
  const [tyzden, setTyzden] = useState(() => pondelok(new Date()));
  const tyzdenne = zobrazenie === 'tyzden';
  function zmenZobrazenie(z: Zobrazenie) {
    localStorage.setItem(KLUC_ZOBRAZENIA, z);
    setZobrazenie(z);
    const d = new Date();
    if (z === 'tyzden') setTyzden(pondelok(d.getFullYear() === mesiac.getFullYear() && d.getMonth() === mesiac.getMonth() ? d : mesiac));
    else { const stred = pridajDni(tyzden, 3); setMesiac(new Date(stred.getFullYear(), stred.getMonth(), 1)); }
  }
  const [verzia, setVerzia] = useState(0);
  const sezonyData = useNacitaj(nacitajSezony, [verzia]);
  const [vybranaId, setVybranaId] = useState<number | null>(null);
  const sezona = sezonyData.data?.sezony.find((s) => s.id === vybranaId) ?? sezonyData.data?.aktualna ?? null;

  const od = tyzdenne ? tyzden : pondelok(mesiac);
  const pocetDni = tyzdenne ? 7 : 42;
  const doDna = pridajDni(od, pocetDni - 1);
  const preteky = useNacitaj(() => (sezona ? api<Preteky[]>(`/sezony/${sezona.id}/preteky`) : Promise.resolve([])), [sezona?.id, verzia]);
  const jednotky = useNacitaj(() => api<Jednotka[]>(`/plan/jednotky?od=${iso(od)}&do=${iso(doDna)}`), [iso(od), verzia]);
  const aktivity = useNacitaj(() => api<Aktivita[]>(`/aktivity?od=${iso(od)}&do=${iso(doDna)}`), [iso(od), verzia]);

  const vypadky = useNacitaj(() => api<Vypadok[]>(`/nedostupnost?od=${iso(od)}&do=${iso(doDna)}`), [iso(od), verzia]);
  const vypadokDna = (d: string) => vypadky.data?.find((v) => v.datumOd <= d && d <= v.datumDo);

  const [modal, setModal] = useState<{ typ: 'vypadok'; vypadok?: Vypadok } | { typ: 'novy-trening'; datum?: string } | { typ: 'preteky'; preteky?: Preteky; datum?: string } | { typ: 'jednotka'; j: Jednotka } | { typ: 'sezona'; sezona?: Sezona } | { typ: 'aktivita'; a: Aktivita } | null>(null);
  const obnov = () => setVerzia((v) => v + 1);
  const [sprava, setSprava] = useState<string | null>(null);
  const poZmene = (s: string) => { setModal(null); setSprava(s); obnov(); };
  // presúvanie tréningov ťahaním myšou (na dotykových zariadeniach cez detail tréningu)
  const [tahana, setTahana] = useState<Jednotka | null>(null);
  const [nadDnom, setNadDnom] = useState<string | null>(null);
  const [chybaPresunu, setChybaPresunu] = useState<ApiChyba | null>(null);
  const [tahanePreteky, setTahanePreteky] = useState<Preteky | null>(null);
  async function presunPretekyNa(p: Preteky, den: string) {
    setTahanePreteky(null);
    setNadDnom(null);
    if (den === p.datum) return;
    setChybaPresunu(null);
    try {
      await api('/sezony/preteky/' + p.id + '/presun', { method: 'PUT', body: { datum: den } });
      poZmene(t('Preteky {0} sú presunuté – plán od zajtra sa prepočítal (ladenie formy, aktivácia a regenerácia).', p.nazov));
    } catch (e) { setChybaPresunu(e as ApiChyba); }
  }
  async function presunNa(j: Jednotka, den: string) {
    setTahana(null);
    setNadDnom(null);
    if (den === j.datum) return;
    setChybaPresunu(null);
    try { await api('/plan/jednotky/' + j.id + '/presun', { method: 'PUT', body: { datum: den } }); obnov(); }
    catch (e) { setChybaPresunu(e as ApiChyba); }
  }

  const podlaDna = useMemo(() => {
    const m = new Map<string, { j: Jednotka[]; p: Preteky[]; a: Aktivita[] }>();
    const daj = (d: string) => m.get(d) ?? (m.set(d, { j: [], p: [], a: [] }), m.get(d)!);
    (jednotky.data ?? []).forEach((j) => daj(j.datum).j.push(j));
    (preteky.data ?? []).forEach((p) => daj(p.datum).p.push(p));
    // tréningy spárované s jednotkou plánu zobrazuje samotná jednotka (stav absolvovaná), ostatné majú vlastnú položku
    (aktivity.data ?? []).filter((a) => a.jednotkaId === null).forEach((a) => daj(a.zaciatok.slice(0, 10)).a.push(a));
    return m;
  }, [jednotky.data, preteky.data, aktivity.data]);

  /** Týždenný súhrn: plánovaný TSS jednotiek a skutočný TSS všetkých tréningov (aj mimo plánu a iných športov). */
  const tyzdne = useMemo(() => Array.from({ length: pocetDni / 7 }, (_, ti) => {
    const zaciatok = iso(pridajDni(od, ti * 7));
    const koniec = iso(pridajDni(od, ti * 7 + 6));
    const vTyzdni = (d: string) => d >= zaciatok && d <= koniec;
    const plan = (jednotky.data ?? []).filter((j) => vTyzdni(j.datum)).reduce((s, j) => s + (j.planovanyTSS ?? 0), 0);
    const skutocnost = (aktivity.data ?? []).filter((a) => vTyzdni(a.zaciatok.slice(0, 10))).reduce((s, a) => s + (a.tss ?? 0), 0);
    return { plan, skutocnost, minuly: koniec < iso(new Date()) };
  }), [jednotky.data, aktivity.data, iso(od)]);

  /** Preteky, tréningy plánu a tréningy mimo plánu jedného dňa; v týždennom zobrazení aj s popisom. */
  function udalostiDna(obsah: { j: Jednotka[]; p: Preteky[]; a: Aktivita[] }, detail: boolean) {
    const dnes = iso(new Date());
    return (
      <>
          {obsah.p.map((p) => (
            <button key={'p' + p.id} className={'udalost preteky-udalost priorita-pozadie-' + p.priorita.toLowerCase()
              + (tahanePreteky?.id === p.id ? ' tahana' : '')}
              draggable={p.datum >= dnes}
              onDragStart={(e) => { e.dataTransfer.effectAllowed = 'move'; e.dataTransfer.setData('text/plain', 'p' + p.id); setTahanePreteky(p); }}
              onDragEnd={() => { setTahanePreteky(null); setNadDnom(null); }}
              onClick={() => setModal({ typ: 'preteky', preteky: p })}>
              <StitokPriority p={p.priorita} /> {p.nazov}
            </button>
          ))}
          {obsah.j.filter((j) => j.typ !== 'PRETEKY').map((j) => (
            <button key={'j' + j.id} className={'udalost jednotka typ-' + j.typ.toLowerCase() + ' stav-' + j.stav.toLowerCase()
              + (tahana?.id === j.id ? ' tahana' : '')}
              draggable={(j.stav === 'NAPLANOVANA' || j.stav === 'UPRAVENA') && j.datum >= dnes}
              onDragStart={(e) => { e.dataTransfer.effectAllowed = 'move'; e.dataTransfer.setData('text/plain', String(j.id)); setTahana(j); }}
              onDragEnd={() => { setTahana(null); setNadDnom(null); }}
              onClick={() => setModal({ typ: 'jednotka', j })} title={`${tr(j.popis)} – ${STAVY[j.stav]}`}>
              <span className="znacka-stavu" />
              {TYPY[j.typ]} · {minuty(j.planovaneTrvanieMin)}
          {detail && <span className="udalost-detail">{tr(j.popis)} · {STAVY[j.stav]} · TSS {cislo(j.skutocnyTSS ?? j.planovanyTSS)}</span>}
            </button>
          ))}
          {obsah.a.map((a) => (
            <button key={'a' + a.id} className={'udalost aktivita-udalost aktivita-' + a.sport.toLowerCase()}
              onClick={() => setModal({ typ: 'aktivita', a })} title={`${a.nazov ? tr(a.nazov) : SPORTY[a.sport]} – ${trvanie(a.trvanieS)}, TSS ${cislo(a.tss)}`}>
              <span className="znacka-aktivity" />
              {KRATKO[a.sport]} · {trvanie(a.trvanieS)}
          {detail && <span className="udalost-detail">{a.nazov ? tr(a.nazov) : SPORTY[a.sport]} · TSS {cislo(a.tss)}</span>}
            </button>
          ))}
      </>
    );
  }

  if (sezonyData.nacitava && !sezonyData.data) return <Nacitavanie />;
  const zverenec = rezimTrenera.aktualny();
  const upravy = !zverenec || zverenec.mozeUpravovat;
  const dnes = iso(new Date());
  const dni = Array.from({ length: pocetDni }, (_, i) => pridajDni(od, i));

  return (
    <>
      <Hlavicka nadpis={t('Kalendár')} podnadpis={sezona ? `${sezona.nazov} · ${datum(sezona.zaciatok)} – ${datum(sezona.koniec)}` : t('Najprv založte sezónu.')}>
        {sezonyData.data && sezonyData.data.sezony.length > 1 && (
          <select value={sezona?.id} onChange={(e) => setVybranaId(Number(e.target.value))}>
            {sezonyData.data.sezony.map((s) => <option key={s.id} value={s.id}>{s.nazov}</option>)}
          </select>
        )}
        {!zverenec && <button className="tlacidlo" onClick={() => setModal({ typ: 'sezona', sezona: sezona ?? undefined })}>{sezona ? t('Upraviť sezónu') : t('Založiť sezónu')}</button>}
        {sezona && upravy && <button className="tlacidlo" onClick={() => setModal({ typ: 'novy-trening' })}>{t('+ Tréning')}</button>}
        {sezona && upravy && <button className="tlacidlo" onClick={() => setModal({ typ: 'vypadok' })}>{t('Choroba / voľno')}</button>}
        {sezona && !zverenec && <button className="tlacidlo hlavne" onClick={() => setModal({ typ: 'preteky' })}>{t('+ Pridať preteky')}</button>}
      </Hlavicka>
      <Chyba chyba={sezonyData.chyba ?? preteky.chyba ?? jednotky.chyba ?? aktivity.chyba ?? vypadky.chyba} />

      {!sezona ? (
        <Karta>
          <p>{t('Sezóna je obdobie, na ktoré sa plánuje – napríklad od novembra do októbra. Po založení sezóny pridáte preteky a vytvoríte tréningový plán.')}</p>
          <button className="tlacidlo hlavne" onClick={() => setModal({ typ: 'sezona' })}>{t('Založiť sezónu')}</button>
        </Karta>
      ) : (
        <Karta className="kalendar-karta">
          <div className="kalendar-navigacia">
            <button className="tlacidlo male" aria-label={tyzdenne ? t('Predchádzajúci týždeň') : t('Predchádzajúci mesiac')}
              onClick={() => tyzdenne ? setTyzden(pridajDni(tyzden, -7)) : setMesiac(new Date(mesiac.getFullYear(), mesiac.getMonth() - 1, 1))}>←</button>
            <h2>{tyzdenne ? `${datumKratko(iso(tyzden))} – ${datum(iso(pridajDni(tyzden, 6)))}` : `${MESIACE[mesiac.getMonth()]} ${mesiac.getFullYear()}`}</h2>
            <button className="tlacidlo male" aria-label={tyzdenne ? t('Nasledujúci týždeň') : t('Nasledujúci mesiac')}
              onClick={() => tyzdenne ? setTyzden(pridajDni(tyzden, 7)) : setMesiac(new Date(mesiac.getFullYear(), mesiac.getMonth() + 1, 1))}>→</button>
            <button className="tlacidlo male" onClick={() => { const d = new Date(); setTyzden(pondelok(d)); setMesiac(new Date(d.getFullYear(), d.getMonth(), 1)); }}>{t('Dnes')}</button>
            <div className="prepinac male kalendar-zobrazenie" role="group" aria-label={t('Zobrazenie')}>
              <button className={tyzdenne ? '' : 'aktivna'} aria-pressed={!tyzdenne} onClick={() => zmenZobrazenie('mesiac')}>{t('Mesiac')}</button>
              <button className={tyzdenne ? 'aktivna' : ''} aria-pressed={tyzdenne} onClick={() => zmenZobrazenie('tyzden')}>{t('Týždeň')}</button>
            </div>
          </div>
          {tyzdenne ? (
            <div className="tyzden-zoznam">
              <TyzdennySuhrn plan={tyzdne[0].plan} skutocnost={tyzdne[0].skutocnost} minuly={tyzdne[0].minuly} />
              {dni.map((d) => {
                const k = iso(d);
                const obsah = podlaDna.get(k);
                const vSezone = k >= sezona.zaciatok && k <= sezona.koniec;
                const vypadok = vypadokDna(k);
                const prazdny = !obsah || obsah.p.length + obsah.j.filter((j) => j.typ !== 'PRETEKY').length + obsah.a.length === 0;
                return (
                  <section key={k} className={'tyzden-den' + (k === dnes ? ' dnes' : '') + (!vSezone ? ' mimo' : '')} aria-label={`${denVTyzdni(k)} ${datum(k)}`}>
                    <div className="tyzden-den-hlavicka">
                      <b>{denVTyzdni(k)}</b> <span className="napoveda">{datumKratko(k)}</span>
                      {vSezone && k >= dnes && <button className="odkaz pridat-preteky" onClick={() => setModal({ typ: 'preteky', datum: k })}>{t('+ preteky')}</button>}
                    </div>
                    {vypadok && <StitokVypadku v={vypadok} otvor={() => setModal({ typ: 'vypadok', vypadok })} />}
                    {prazdny ? !vypadok && <p className="napoveda volny-den">{vSezone ? t('voľno') : t('mimo sezóny')}</p> : udalostiDna(obsah, true)}
                  </section>
                );
              })}
            </div>
          ) : (
          <div className="kalendar">
            {DNI_SKRATKY.map((d) => <div key={d} className="kalendar-den-nazov">{d}</div>)}
            <div className="kalendar-den-nazov kalendar-tyzden">{t('Týždeň (TSS)')}</div>
            {dni.map((d, i) => {
              const k = iso(d);
              const obsah = podlaDna.get(k);
              const iny = d.getMonth() !== mesiac.getMonth();
              const vSezone = k >= sezona.zaciatok && k <= sezona.koniec;
              const mozeCiel = (tahana !== null && k >= dnes) || (tahanePreteky !== null && k >= dnes && vSezone);
              const nadCielom = (e: DragEvent) => { if (mozeCiel) { e.preventDefault(); setNadDnom(k); } };
              const ty = tyzdne[Math.floor(i / 7)];
              const vypadok = vypadokDna(k);
              return (
                <Fragment key={k}>
                <div className={'kalendar-den' + (iny ? ' iny-mesiac' : '') + (k === dnes ? ' dnes' : '') + (!vSezone ? ' mimo' : '')
                  + (mozeCiel ? ' moze-ciel' : '') + (nadDnom === k && mozeCiel ? ' ciel-tahania' : '')}
                  onDoubleClick={() => vSezone && k >= dnes && setModal({ typ: 'preteky', datum: k })}
                  onDragOver={nadCielom} onDragEnter={nadCielom}
                  onDragLeave={() => setNadDnom((n) => (n === k ? null : n))}
                  onDrop={(e) => {
                    e.preventDefault();
                    if (!mozeCiel) return;
                    if (tahana) presunNa(tahana, k);
                    else if (tahanePreteky) presunPretekyNa(tahanePreteky, k);
                  }}>
                  <div className="cislo-dna">{d.getDate()}</div>
                  {vypadok && <StitokVypadku v={vypadok} otvor={() => setModal({ typ: 'vypadok', vypadok })} />}
                  {obsah && udalostiDna(obsah, false)}
                </div>
                {i % 7 === 6 && <TyzdennySuhrn plan={ty.plan} skutocnost={ty.skutocnost} minuly={ty.minuly} />}
                </Fragment>
              );
            })}
          </div>
          )}
          <Chyba chyba={chybaPresunu} />
          {sprava && <p className="uspech kalendar-sprava">{sprava}</p>}
          <div className="legenda">
            <span><i className="stav-ikona stav-naplanovana" /> {' '}{t('naplánovaná')}</span>
            <span><i className="stav-ikona stav-upravena" /> {' '}{t('upravená')}</span>
            <span><i className="stav-ikona stav-vyhodnotena" /> {' '}{t('absolvovaná')}</span>
            <span><i className="stav-ikona stav-ciastocne" /> {' '}{t('čiastočne')}</span>
            <span><i className="stav-ikona stav-vynechana" /> {' '}{t('vynechaná')}</span>
            <span><i className="legenda-aktivita" /> {' '}{t('tréning mimo plánu')}</span>
            <span className="napoveda">{tyzdenne
              ? t('Kliknutím na tréning alebo preteky ich upravíte, presuniete na iný deň alebo zmažete.')
              : t('Tréning aj preteky presuniete potiahnutím na iný deň, kliknutím ich upravíte alebo zmažete. Dvojklik na deň pridá preteky.')}</span>
          </div>
        </Karta>
      )}

      {modal?.typ === 'novy-trening' && <VlozTreningModal datum={modal.datum} zavri={() => setModal(null)} ulozene={poZmene} />}
      {modal?.typ === 'vypadok' && <VypadokModal vypadok={modal.vypadok} zavri={() => setModal(null)} ulozene={poZmene} />}
      {modal?.typ === 'sezona' && <SezonaModal sezona={modal.sezona} zavri={() => setModal(null)} ulozene={(s) => { setVybranaId(s.id); setModal(null); obnov(); }} />}
      {modal?.typ === 'preteky' && sezona && (
        <PretekyModal sezona={sezona} preteky={modal.preteky} datumPredvoleny={modal.datum} zavri={() => setModal(null)} ulozene={(s) => poZmene(s)} />
      )}
      {modal?.typ === 'jednotka' && <JednotkaModal j={modal.j} aktivita={aktivity.data?.find((a) => a.jednotkaId === modal.j.id)}
        zavri={() => setModal(null)} zmenene={() => poZmene(t('Kalendár je aktualizovaný.'))} poZmeneAktivity={poZmene} />}
      {modal?.typ === 'aktivita' && (
        <Modal nadpis={modal.a.nazov ?? SPORTY[modal.a.sport]} zavri={() => setModal(null)}>
          <p>{SPORTY[modal.a.sport]} · {datum(modal.a.zaciatok)} {cas(modal.a.zaciatok)}</p>
          <DetailAktivity a={modal.a} />
          {modal.a.sport === 'CYKLISTIKA'
            ? <p className="napoveda">{t('Jazda nie je spárovaná s plánom (v ten deň nebola voľná plánovaná jednotka). Započítala sa do záťaže a kondície.')}</p>
            : <p className="napoveda">{t('Iné športy sa s cyklistickým plánom nepárujú, ale započítajú sa do celkovej záťaže a formy.')}</p>}
          <UpravaAktivity a={modal.a} zmenene={poZmene} />
        </Modal>
      )}
    </>
  );
}

function StitokVypadku({ v, otvor }: { v: Vypadok; otvor: () => void }) {
  return (
    <button className={'udalost vypadok-udalost vypadok-' + v.druh.toLowerCase()} onClick={otvor} title={v.poznamka ?? DRUHY_VYPADKU[v.druh]}>
      {DRUHY_VYPADKU[v.druh]}
    </button>
  );
}

function SezonaModal({ sezona, zavri, ulozene }: { sezona?: Sezona; zavri: () => void; ulozene: (s: Sezona) => void }) {
  const rok = new Date().getFullYear();
  const [u, setU] = useState({ nazov: sezona?.nazov ?? t('Sezóna {0}', rok + 1), zaciatok: sezona?.zaciatok ?? iso(new Date()), koniec: sezona?.koniec ?? `${rok + 1}-10-31` });
  const [chyba, setChyba] = useState<ApiChyba | null>(null);
  async function odosli(e: FormEvent) {
    e.preventDefault();
    try {
      ulozene(await api<Sezona>(sezona ? `/sezony/${sezona.id}` : '/sezony', { method: sezona ? 'PUT' : 'POST', body: u }));
    } catch (err) { setChyba(err as ApiChyba); }
  }
  return (
    <Modal nadpis={sezona ? t('Upraviť sezónu') : t('Založiť sezónu')} zavri={zavri}>
      <form onSubmit={odosli}>
        <label>{t('Názov')}<input required maxLength={80} value={u.nazov} onChange={(e) => setU({ ...u, nazov: e.target.value })} /></label>
        <div className="riadok">
          <label>{t('Začiatok')}<input type="date" required value={u.zaciatok} onChange={(e) => setU({ ...u, zaciatok: e.target.value })} /></label>
          <label>{t('Koniec')}<input type="date" required value={u.koniec} onChange={(e) => setU({ ...u, koniec: e.target.value })} /></label>
        </div>
        <Chyba chyba={chyba} />
        <div className="modal-akcie">
          <button type="button" className="tlacidlo" onClick={zavri}>{t('Zrušiť')}</button>
          <button className="tlacidlo hlavne">{t('Uložiť')}</button>
        </div>
      </form>
    </Modal>
  );
}

const DISCIPLINY_ZOZNAM = Object.keys(DISCIPLINY) as Disciplina[];

/** Formulár Pridať preteky z wireframu – aj úprava, zmazanie a zápis výsledku (UC04–UC07). */
const PREPOCET = t('Preteky sú uložené – plán od zajtra sa prepočítal: tréningové obdobia, aktivácia pred pretekmi a regenerácia po nich (zmena je v histórii úprav plánu).');

function PretekyModal({ sezona, preteky, datumPredvoleny, zavri, ulozene }: { sezona: Sezona; preteky?: Preteky; datumPredvoleny?: string; zavri: () => void; ulozene: (sprava: string) => void }) {
  const [u, setU] = useState({
    nazov: preteky?.nazov ?? '', datum: preteky?.datum ?? datumPredvoleny ?? '', disciplina: preteky?.disciplina ?? ('CESTA' as Disciplina),
    narocnost: preteky?.narocnost ?? 3, priorita: preteky?.priorita ?? ('B' as Priorita), dlzkaKm: preteky?.dlzkaKm?.toString() ?? '',
  });
  const [vysledok, setVysledok] = useState({ umiestnenie: preteky?.vysledok?.umiestnenie?.toString() ?? '', cas: preteky?.vysledok?.casS ? casText(preteky.vysledok.casS) : '', poznamka: preteky?.vysledok?.poznamka ?? '' });
  const [chyba, setChyba] = useState<ApiChyba | null>(null);
  const [potvrdZmazanie, setPotvrdZmazanie] = useState(false);
  const odbehnute = preteky && preteky.datum <= iso(new Date());

  async function odosli(e: FormEvent) {
    e.preventDefault();
    const telo = { ...u, dlzkaKm: u.dlzkaKm ? Number(u.dlzkaKm.replace(',', '.')) : null };
    try {
      if (preteky) await api(`/sezony/preteky/${preteky.id}`, { method: 'PUT', body: telo });
      else await api(`/sezony/${sezona.id}/preteky`, { body: telo });
      ulozene(PREPOCET);
    } catch (err) { setChyba(err as ApiChyba); }
  }
  async function zmaz() {
    try { await api(`/sezony/preteky/${preteky!.id}`, { method: 'DELETE' }); ulozene(t('Preteky sú odstránené – plán od zajtra sa prepočítal bez nich.')); } catch (err) { setChyba(err as ApiChyba); }
  }
  async function ulozVysledok() {
    try {
      await api(`/sezony/preteky/${preteky!.id}/vysledok`, { method: 'PUT', body: {
        umiestnenie: vysledok.umiestnenie ? Number(vysledok.umiestnenie) : null, casS: casSekundy(vysledok.cas), poznamka: vysledok.poznamka || null,
      } });
      ulozene(t('Výsledok pretekov je uložený.'));
    } catch (err) { setChyba(err as ApiChyba); }
  }

  return (
    <Modal nadpis={preteky ? t('Preteky') : t('Pridať preteky')} zavri={zavri}>
      <form onSubmit={odosli}>
        <label>{t('Názov pretekov')}<input required maxLength={100} value={u.nazov} onChange={(e) => setU({ ...u, nazov: e.target.value })} placeholder="napr. Gravel 200 Kysuce" /></label>
        <div className="riadok">
          <label>{t('Dátum')}<input type="date" required min={sezona.zaciatok} max={sezona.koniec} value={u.datum} onChange={(e) => setU({ ...u, datum: e.target.value })} /></label>
          <label>{t('Disciplína')}<select value={u.disciplina} onChange={(e) => setU({ ...u, disciplina: e.target.value as Disciplina })}>
              {DISCIPLINY_ZOZNAM.map((d) => <option key={d} value={d}>{DISCIPLINY[d]}</option>)}
            </select>
          </label>
        </div>
        <div className="riadok">
          <label>{t('Dĺžka (km)')}<input inputMode="decimal" value={u.dlzkaKm} onChange={(e) => setU({ ...u, dlzkaKm: e.target.value })} /></label>
          <label>{t('Náročnosť:')}{' '}{u.narocnost} / 5
            <input type="range" min={1} max={5} value={u.narocnost} onChange={(e) => setU({ ...u, narocnost: Number(e.target.value) })} />
          </label>
        </div>
        <fieldset className="priority">
          <legend>{t('Priorita')}</legend>
          {(['A', 'B', 'C'] as Priorita[]).map((p) => (
            <label key={p} className={'volba-priority' + (u.priorita === p ? ' vybrana' : '')}>
              <input type="radio" name="priorita" checked={u.priorita === p} onChange={() => setU({ ...u, priorita: p })} />
              <StitokPriority p={p} /> <span>{PRIORITY[p]}</span>
            </label>
          ))}
        </fieldset>
        <p className="napoveda">{t('Po uložení sa potvrdený plán automaticky prepočíta od zajtrajška.')}</p>
        <Chyba chyba={chyba} />
        <div className="modal-akcie">
          {preteky && (potvrdZmazanie
            ? <><span className="napoveda">{t('Naozaj zmazať?')}</span><button type="button" className="tlacidlo nebezpecne" onClick={zmaz}>{t('Áno, zmazať')}</button></>
            : <button type="button" className="tlacidlo nebezpecne-obrys" onClick={() => setPotvrdZmazanie(true)}>{t('Zmazať')}</button>)}
          <span className="rast" />
          <button type="button" className="tlacidlo" onClick={zavri}>{t('Zrušiť')}</button>
          <button className="tlacidlo hlavne">{preteky ? t('Uložiť zmeny') : t('Pridať preteky')}</button>
        </div>
      </form>
      {odbehnute && (
        <div className="vysledok-formular">
          <h3>{t('Výsledok pretekov')}</h3>
          <div className="riadok">
            <label>{t('Umiestnenie')}<input type="number" min={1} value={vysledok.umiestnenie} onChange={(e) => setVysledok({ ...vysledok, umiestnenie: e.target.value })} /></label>
            <label>{t('Čas (h:mm:ss)')}<input value={vysledok.cas} placeholder="1:02:00" onChange={(e) => setVysledok({ ...vysledok, cas: e.target.value })} /></label>
          </div>
          <label>{t('Poznámka')}<input maxLength={200} value={vysledok.poznamka} onChange={(e) => setVysledok({ ...vysledok, poznamka: e.target.value })} /></label>
          <button type="button" className="tlacidlo" onClick={ulozVysledok}>{t('Uložiť výsledok')}</button>
        </div>
      )}
    </Modal>
  );
}

function casText(s: number) {
  return `${Math.floor(s / 3600)}:${String(Math.floor((s % 3600) / 60)).padStart(2, '0')}:${String(s % 60).padStart(2, '0')}`;
}
function casSekundy(t: string): number | null {
  if (!t.trim()) return null;
  const c = t.split(':').map(Number);
  if (c.some(isNaN)) return null;
  return c.reduce((a, b) => a * 60 + b, 0);
}

const KRATKO: Record<Aktivita['sport'], string> = { CYKLISTIKA: t('Jazda'), BEH: t('Beh'), POSILNOVNA: t('Fitko'), INE: t('Šport') };

function DetailAktivity({ a }: { a: Aktivita }) {
  return (
    <>
    <table className="tabulka">
      <tbody>
        <tr><th>{t('Trvanie')}</th><td>{trvanie(a.trvanieS)}</td></tr>
        {a.vzdialenostM ? <tr><th>{t('Vzdialenosť')}</th><td>{cislo(a.vzdialenostM / 1000, 1)} km</td></tr> : null}
        {a.prevysenieM ? <tr><th>{t('Prevýšenie')}</th><td>{a.prevysenieM} m</td></tr> : null}
        {a.normVykonW ? <tr><th>{t('Normalizovaný výkon')}</th><td>{a.normVykonW} W</td></tr> : null}
        {a.priemTep ? <tr><th>{t('Priemerný tep')}</th><td>{a.priemTep}</td></tr> : null}
        <tr><th>TSS</th><td><b>{cislo(a.tss)}</b></td></tr>
        <tr><th>{t('Zdroj')}</th><td>{ZDROJE_AKTIVITY[a.zdroj]}</td></tr>
      </tbody>
    </table>
    <PriebehJazdy id={a.id} />
    </>
  );
}

function JednotkaModal({ j, aktivita, zavri, zmenene, poZmeneAktivity }: { j: Jednotka; aktivita?: Aktivita; zavri: () => void; zmenene: () => void; poZmeneAktivity: (s: string) => void }) {
  const [novyDatum, setNovyDatum] = useState(j.datum);
  const [chyba, setChyba] = useState<ApiChyba | null>(null);
  const aktivna = j.stav === 'NAPLANOVANA' || j.stav === 'UPRAVENA';
  const struktura = useNacitaj(() => api<BlokTreningu[]>(`/plan/jednotky/${j.id}/struktura`), [j.id]);
  async function presun() {
    try { await api(`/plan/jednotky/${j.id}/presun`, { method: 'PUT', body: { datum: novyDatum } }); zmenene(); } catch (e) { setChyba(e as ApiChyba); }
  }
  async function obnov() {
    try { await api(`/plan/jednotky/${j.id}/obnov`, { method: 'POST' }); zmenene(); } catch (e) { setChyba(e as ApiChyba); }
  }
  return (
    <Modal nadpis={TYPY[j.typ]} zavri={zavri}>
      <p><StitokObdobia typ={j.obdobie} /> · {datum(j.datum)}</p>
      <p>{tr(j.popis)}{j.vlastna && <span className="napoveda"> · {t('vlastný tréning')}</span>}</p>
      {struktura.data && <ProfilTreningu bloky={struktura.data} />}
      <table className="tabulka">
        <tbody>
          <tr><th>{t('Trvanie')}</th><td>{minuty(j.planovaneTrvanieMin)}</td></tr>
          <tr><th>{t('Intenzita (IF)')}</th><td>{cislo(j.intenzitaIF, 2)}{j.povodnaIntenzitaIF !== null && <span className="napoveda"> {' '}{t('(pôvodne')}{' '}{cislo(j.povodnaIntenzitaIF, 2)})</span>}</td></tr>
          <tr><th>{t('Plánovaný TSS')}</th><td>{cislo(j.planovanyTSS)}</td></tr>
          <tr><th>{t('Skutočný TSS')}</th><td>{cislo(j.skutocnyTSS)}</td></tr>
          <tr><th>{t('Stav')}</th><td><span className={'stav stav-' + j.stav.toLowerCase()}>{STAVY[j.stav]}</span></td></tr>
        </tbody>
      </table>
      {aktivna && j.typ !== 'PRETEKY' && (
        <div className="export-treningu">
          <span className="napoveda">{t('Stiahnuť tréning s intervalmi a výkonom v % FTP:')}</span>
          <button className="tlacidlo male" onClick={() => stiahni(`/plan/jednotky/${j.id}/export?format=zwo`, `cadence-${j.datum}.zwo`).catch((e) => setChyba(e as ApiChyba))}
            title={t('Súbor .zwo skopírujte do priečinka Documents/Zwift/Workouts/<ID>')}>{t('Zwift (.zwo)')}</button>
          <button className="tlacidlo male" onClick={() => stiahni(`/plan/jednotky/${j.id}/export?format=fit`, `cadence-${j.datum}.fit`).catch((e) => setChyba(e as ApiChyba))}
            title={t('Súbor .fit skopírujte cez USB do priečinka Garmin/NewFiles alebo ho importujte v Garmin Connect')}>{t('Garmin (.fit)')}</button>
        </div>
      )}
      {aktivna && (
        <div className="riadok koniec">
          <label>{t('Presunúť na deň')}<input type="date" min={iso(new Date())} value={novyDatum} onChange={(e) => setNovyDatum(e.target.value)} /></label>
          <button className="tlacidlo" disabled={novyDatum === j.datum} onClick={presun}>{t('Presunúť')}</button>
        </div>
      )}
      {j.stav === 'UPRAVENA' && (
        <p className="napoveda">
          {t('Intenzita je prispôsobená skutočnej záťaži za posledných 7 dní (všetky tréningy vrátane synchronizovaných behov a posilňovne) a forme. Ak ste trénovali viac ako plán alebo ste unavení, tréning je ľahší; ak menej a ste oddýchnutí, mierne náročnejší.')}</p>
      )}
      {j.stav === 'UPRAVENA' && <button className="tlacidlo" onClick={obnov}>{t('Obnoviť pôvodnú intenzitu')}</button>}
      {aktivita && <><h3>{t('Absolvovaný tréning ·')}{' '}{cas(aktivita.zaciatok)}{aktivita.nazov ? ` · ${aktivita.nazov}` : ''}</h3><DetailAktivity a={aktivita} />
        <UpravaAktivity a={aktivita} zmenene={poZmeneAktivity} /></>}
      {!aktivita && !aktivna && j.stav !== 'VYNECHANA' && zIso(j.datum) <= new Date() && <p className="napoveda">{t('Tréning je zaznamenaný – detail nájdete v histórii tréningov.')}</p>}
      {j.stav === 'VYNECHANA' && <p className="napoveda">{t('Tréning bol vynechaný. Ak ste ho absolvovali, zaznamenajte ho v časti Tréningy.')}</p>}
      <Chyba chyba={chyba} />
      <UpravaJednotky j={j} zmenene={zmenene} />
    </Modal>
  );
}

/** Posledný stĺpec kalendára: plánovaná a skutočná záťaž týždňa. */
function TyzdennySuhrn({ plan, skutocnost, minuly }: { plan: number; skutocnost: number; minuly: boolean }) {
  const pomer = plan > 0 ? skutocnost / plan : null;
  const trieda = pomer === null ? '' : pomer > 1.2 ? ' nad' : pomer < 0.8 && minuly ? ' pod' : ' v-norme';
  return (
    <div className={'kalendar-den kalendar-tyzden' + trieda}
      title={plan > 0 ? t('Plán {0} TSS, skutočnosť {1} TSS ({2} %)', cislo(plan), cislo(skutocnost), cislo((pomer ?? 0) * 100)) : t('Skutočnosť {0} TSS', cislo(skutocnost))}>
      <div className="tyzden-hodnoty"><b>{cislo(skutocnost)}</b><span className="napoveda"> / {plan > 0 ? cislo(plan) : '–'}</span></div>
      {plan > 0 && (
        <div className="tyzden-pruh" aria-hidden>
          <i style={{ width: Math.min(100, (pomer ?? 0) * 100 / 1.3) + '%' }} />
          <span className="tyzden-plan" style={{ left: 100 / 1.3 + '%' }} />
        </div>
      )}
      {pomer !== null && <div className="napoveda">{cislo(pomer * 100)} {' '}{t('% plánu')}</div>}
    </div>
  );
}
