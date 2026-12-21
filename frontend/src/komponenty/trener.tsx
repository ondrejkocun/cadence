import { useState, type FormEvent } from 'react';
import { api, ApiChyba, rezimTrenera, type Trener, type Zverenec } from '../api';
import { cislo, datum, znamienko } from '../format';
import { t, tr } from '../jazyk';
import { Chyba, Karta, useNacitaj } from './spolocne';

interface Vztahy { treneri: Trener[]; zverenci: Zverenec[] }
interface Pozvanka { kod: string; platiDo: string }

/** Môj tréner (pozvánka a práva) a moji zverenci (kód a otvorenie plánu). */
export function KartaTrenera() {
  const { data, chyba, obnov } = useNacitaj(() => api<Vztahy>('/trener'));
  const [chybaAkcie, setChybaAkcie] = useState<ApiChyba | null>(null);
  const [upravy, setUpravy] = useState(true);
  const [pozvanka, setPozvanka] = useState<Pozvanka | null>(null);
  const [kod, setKod] = useState('');

  async function vykonaj(volanie: () => Promise<unknown>) {
    setChybaAkcie(null);
    try { await volanie(); obnov(); } catch (e) { setChybaAkcie(e as ApiChyba); }
  }
  const pridaj = (e: FormEvent) => {
    e.preventDefault();
    vykonaj(async () => { await api('/trener/prijatie', { body: { kod } }); setKod(''); });
  };
  const ukonci = (meno: string, cesta: string) => {
    if (window.confirm(t('Naozaj ukončiť spoluprácu s {0}?', meno))) vykonaj(() => api(cesta, { method: 'DELETE' }));
  };

  return (
    <Karta nadpis={t('Tréner')}>
      <Chyba chyba={chyba ?? chybaAkcie} />
      <div className="mriezka-2 vztahy-trenera">
        <div>
          <h3>{t('Môj tréner')}</h3>
          <ul className="zoznam">
            {data?.treneri.map((tn) => (
              <li key={tn.id}>
                <div className="rast"><strong>{tn.meno}</strong> <span className="napoveda">{t('od {0}', datum(tn.od))}</span>
                  <label className="zaskrtavacie"><input type="checkbox" checked={tn.mozeUpravovat}
                    onChange={(e) => vykonaj(() => api(`/trener/treneri/${tn.id}`, { method: 'PUT', body: { mozeUpravovat: e.target.checked } }))} />{t('môže upravovať plán')}</label>
                </div>
                <button className="odkaz" onClick={() => ukonci(tn.meno, `/trener/treneri/${tn.id}`)}>{t('Odobrať prístup')}</button>
              </li>
            ))}
          </ul>
          <p className="napoveda">{t('Pozvite trénera kódom. Uvidí váš plán, preteky, tréningy vrátane trasy, štatistiky, ranný dotazník a výpadky, nie však profil a účet.')}</p>
          {pozvanka ? (
            <div className="hlasenie info"><strong className="kod-trenera">{pozvanka.kod}</strong><br />{t('Pošlite kód trénerovi. Platí jeden raz do {0}.', datum(pozvanka.platiDo))}</div>
          ) : (
            <>
              <label className="zaskrtavacie"><input type="checkbox" checked={upravy} onChange={(e) => setUpravy(e.target.checked)} />{t('Tréner môže plán aj upravovať')}</label>
              <button className="tlacidlo" onClick={() => vykonaj(async () => setPozvanka(await api<Pozvanka>('/trener/pozvanka', { body: { mozeUpravovat: upravy } })))}>{t('Vytvoriť kód pre trénera')}</button>
            </>
          )}
        </div>
        <div>
          <h3>{t('Moji zverenci')}</h3>
          {data?.zverenci.length === 0 && <p className="napoveda">{t('Zatiaľ nemáte zverencov. Ak ste tréner, zadajte kód, ktorý vám cyklista pošle.')}</p>}
          <ul className="zoznam">
            {data?.zverenci.map((z) => (
              <li key={z.id}>
                <div className="rast">
                  <strong>{z.meno}</strong>{!z.mozeUpravovat && <span className="napoveda"> · {t('len na čítanie')}</span>}
                  <div className="napoveda">{[
                    z.ctl !== null && t('kondícia {0}', cislo(z.ctl)), z.tsb !== null && t('forma {0}', znamienko(z.tsb, 0) || '0'),
                    z.plneniePct !== null && t('plnenie {0} %', cislo(z.plneniePct)),
                  ].filter(Boolean).join(' · ')}</div>
                  <div className="napoveda">{z.dnes ? t('dnes: {0}', tr(z.dnes)) : t('dnes voľno')}{z.poslednyTrening && ` · ${t('posledný tréning {0}', datum(z.poslednyTrening))}`}</div>
                </div>
                <button className="tlacidlo male" onClick={() => rezimTrenera.prepni({ id: z.id, meno: z.meno, mozeUpravovat: z.mozeUpravovat })}>{t('Otvoriť plán')}</button>
                <button className="odkaz" onClick={() => ukonci(z.meno, `/trener/zverenci/${z.id}`)}>{t('Ukončiť')}</button>
              </li>
            ))}
          </ul>
          <form className="riadok" onSubmit={pridaj}>
            <label>{t('Kód od cyklistu')}<input required maxLength={30} value={kod} placeholder="ABCDE-23456" autoComplete="off" onChange={(e) => setKod(e.target.value)} /></label>
            <button className="tlacidlo">{t('Pridať zverenca')}</button>
          </form>
        </div>
      </div>
    </Karta>
  );
}
