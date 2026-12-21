import { relacia } from '../api';
import { Hlavicka, Karta, PrepinacJazyka } from '../komponenty/spolocne';
import { t } from '../jazyk';

/**
 * Prevádzkovateľ aplikácie (GDPR čl. 13) – pred verejným spustením doplňte meno alebo názov a kontaktný e-mail.
 * Kým je prázdny, stránka namiesto neho zobrazí upozornenie.
 */
const PREVADZKOVATEL = '';

/** Zásady ochrany osobných údajov (GDPR čl. 13). Dostupné aj bez prihlásenia. */
export default function Sukromie() {
  const sekcie: [string, string[]][] = [
    [t('Aké údaje spracúvame'), [
      t('Účet: meno, priezvisko, e-mail a odtlačok hesla (samotné heslo sa neukladá).'),
      t('Profil: dátum narodenia, hmotnosť, výkonnostné údaje (FTP, tep), časová dostupnosť a ciele.'),
      t('Sezóny, preteky a ich výsledky, tréningový plán a jeho história úprav.'),
      t('Tréningy: čas, trvanie, vzdialenosť, výkon, tep, trasa a nahraté súbory FIT/GPX. Pri prepojení so Stravou alebo Garmin Connect aj aktivity a denný pokojový tep z týchto platforiem.'),
    ]],
    [t('Na čo ich používame'), [
      t('Výhradne na poskytovanie aplikácie: tvorbu a úpravu tréningového plánu, výpočet záťaže, kondície a formy a štatistiky. Údaje nepredávame, nepoužívame na reklamu a neposielame tretím stranám.'),
      t('Trasu jazdy zobrazujeme bez mapy. Ak si mapový podklad zapnete, prehliadač ho stiahne z openstreetmap.org, ktorý tak uvidí vašu IP adresu a približnú oblasť jazdy.'),
      t('Trénerovi údaje sprístupníme, len ak ho sami pozvete kódom. Uvidí plán, preteky, tréningy vrátane trasy, štatistiky, ranný dotazník a výpadky; prístup môžete kedykoľvek zrušiť.'),
      t('Právnym základom je plnenie zmluvy – používanie aplikácie, o ktoré ste požiadali registráciou (GDPR čl. 6 ods. 1 písm. b).'),
    ]],
    [t('Prepojenie so Stravou a Garmin Connect'), [
      t('Prepojenie je dobrovoľné. Aplikácia dostane len oprávnenie čítať aktivity, ktoré ste na platforme povolili, a nikdy nevidí vaše heslo. Prístupové tokeny sú uložené šifrované. Zrušením prepojenia sa prístup odvolá aj na platforme.'),
    ]],
    [t('Ako dlho ich uchovávame'), [
      t('Kým máte účet. Po zmazaní účtu sa všetky údaje vrátane nahratých súborov okamžite odstránia; v zálohách databázy zaniknú najneskôr po 14 dňoch.'),
    ]],
    [t('Vaše práva'), [
      t('Údaje si môžete kedykoľvek stiahnuť (Profil a ciele → Stiahnuť moje údaje), opraviť v profile alebo účet so všetkými údajmi zmazať (Profil a ciele → Zmazať účet).'),
      t('Máte tiež právo namietať, obmedziť spracúvanie a podať sťažnosť na Úrad na ochranu osobných údajov Slovenskej republiky (dataprotection.gov.sk).'),
    ]],
    [t('Zabezpečenie'), [
      t('Komunikácia prebieha šifrovane (HTTPS), heslá sú uložené ako odtlačok bcrypt a databáza nie je dostupná z internetu. Prihlásenie sa po zmene hesla alebo odhlásení zo všetkých zariadení zruší na všetkých zariadeniach.'),
    ]],
  ];
  return (
    <div className="sukromie">
      <Hlavicka nadpis={t('Ochrana osobných údajov')}>
        {!relacia.token() && <><PrepinacJazyka /><a className="tlacidlo" href="#/">{t('← Späť na prihlásenie')}</a></>}
      </Hlavicka>
      <Karta>
        <p><strong>{t('Prevádzkovateľ:')}</strong>{' '}
          {PREVADZKOVATEL || <span className="varovanie">{t('nie je uvedený – pred verejným spustením ho doplňte v súbore Sukromie.tsx.')}</span>}</p>
        {sekcie.map(([nadpis, odseky]) => (
          <section key={nadpis}>
            <h2>{nadpis}</h2>
            {odseky.map((o) => <p key={o}>{o}</p>)}
          </section>
        ))}
      </Karta>
    </div>
  );
}
