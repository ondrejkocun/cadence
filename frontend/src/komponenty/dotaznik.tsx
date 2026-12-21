import { useState } from 'react';
import { api, ApiChyba, type Dotaznik, type Pripravenost } from '../api';
import { datumKratko, iso, pridajDni } from '../format';
import { t } from '../jazyk';
import { Chyba, Karta, useNacitaj } from './spolocne';

type Otazka = 'spanok' | 'energia' | 'svaly' | 'nalada';
/** Krajné odpovede – 1 je vždy najhoršie, 5 najlepšie. */
const OTAZKY: { kluc: Otazka; nazov: string; zle: string; dobre: string }[] = [
  { kluc: 'spanok', nazov: t('Spánok'), zle: t('veľmi zlý'), dobre: t('výborný') },
  { kluc: 'energia', nazov: t('Energia'), zle: t('vyčerpaný'), dobre: t('plný síl') },
  { kluc: 'svaly', nazov: t('Svaly'), zle: t('veľmi bolia'), dobre: t('bez bolesti') },
  { kluc: 'nalada', nazov: t('Nálada'), zle: t('v strese'), dobre: t('v pohode') },
];
const STAVY: Record<Pripravenost, string> = {
  DOBRA: t('Ste pripravený – trénujte podľa plánu.'),
  ZNIZENA: t('Znížená pripravenosť – dnešný tréning má nižšiu intenzitu.'),
  NIZKA: t('Nízka pripravenosť – tréning je výrazne ľahší. Ak sa necítite dobre ani po rozjazdení, radšej oddychujte.'),
};
const DNI_TRENDU = 14;

/** Ranný dotazník: štyri otázky na pár klikov; odpoveď upraví intenzitu dnešného tréningu. */
export function RannyDotaznik({ zmenene }: { zmenene: () => void }) {
  const { data, setData, chyba } = useNacitaj(() => api<Dotaznik[]>(`/dotaznik?dni=${DNI_TRENDU}`));
  const [u, setU] = useState<Partial<Record<Otazka, number>>>({});
  const [upravuje, setUpravuje] = useState(false);
  const [chybaUlozenia, setChybaUlozenia] = useState<ApiChyba | null>(null);
  if (!data) return chyba ? <Chyba chyba={chyba} /> : null;
  const dnes = iso(new Date());
  const dnesny = data.find((d) => d.datum === dnes);

  async function odpovedz(kluc: Otazka, hodnota: number) {
    const nove = { ...u, [kluc]: hodnota };
    setU(nove);
    if (!OTAZKY.every((o) => nove[o.kluc])) return; // odošle sa po poslednej odpovedi
    setChybaUlozenia(null);
    try {
      const d = await api<Dotaznik>('/dotaznik/dnes', { method: 'PUT', body: nove });
      setData([...data!.filter((x) => x.datum !== dnes), d]);
      setUpravuje(false);
      if (d.upravene > 0) zmenene();
    } catch (e) { setChybaUlozenia(e as ApiChyba); }
  }

  if (dnesny && !upravuje) {
    return (
      <Karta nadpis={t('Ranný dotazník')} akcia={
        <button className="odkaz" onClick={() => { setU({ spanok: dnesny.spanok, energia: dnesny.energia, svaly: dnesny.svaly, nalada: dnesny.nalada }); setUpravuje(true); }}>{t('Zmeniť odpovede')}</button>}>
        <div className="dotaznik-suhrn">
          <div className={'dotaznik-skore pripravenost-' + dnesny.pripravenost.toLowerCase()}><b>{dnesny.skore}</b><span>/ 100</span></div>
          <p className="rast">{STAVY[dnesny.pripravenost]}</p>
          <div className="dotaznik-trend" role="img" aria-label={t('Pripravenosť za posledných {0} dní', DNI_TRENDU)}>
            {Array.from({ length: DNI_TRENDU }, (_, i) => iso(pridajDni(new Date(), i - DNI_TRENDU + 1))).map((den) => {
              const d = data.find((x) => x.datum === den);
              return <i key={den} title={`${datumKratko(den)}: ${d ? d.skore : '–'}`} className={d ? 'pripravenost-' + d.pripravenost.toLowerCase() : 'bez'}
                style={{ height: d ? `${Math.max(8, d.skore)}%` : '4%' }} />;
            })}
          </div>
        </div>
      </Karta>
    );
  }
  return (
    <Karta nadpis={t('Ako sa dnes cítite?')} akcia={upravuje ? <button className="odkaz" onClick={() => setUpravuje(false)}>{t('Zrušiť')}</button> : undefined}>
      <div className="dotaznik">
        {OTAZKY.map((o) => (
          <div key={o.kluc} className="dotaznik-otazka" role="group" aria-label={o.nazov}>
            <strong>{o.nazov}</strong>
            <div className="dotaznik-volby">
              {[1, 2, 3, 4, 5].map((h) => (
                <button key={h} type="button" aria-pressed={u[o.kluc] === h} className={u[o.kluc] === h ? 'aktivna' : ''} onClick={() => odpovedz(o.kluc, h)}>{h}</button>
              ))}
            </div>
            <div className="dotaznik-kraje napoveda"><span>{o.zle}</span><span>{o.dobre}</span></div>
          </div>
        ))}
      </div>
      <p className="napoveda">{t('Po poslednej odpovedi sa dnešný tréning prispôsobí vášmu stavu.')}</p>
      <Chyba chyba={chybaUlozenia} />
    </Karta>
  );
}
