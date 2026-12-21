package sk.uniza.fri.cadence.ucet;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sk.uniza.fri.cadence.evidencia.OdpojeniePlatforiem;
import sk.uniza.fri.cadence.evidencia.UloziskoSuborov;
import sk.uniza.fri.cadence.profil.Cyklista;
import sk.uniza.fri.cadence.profil.CyklistaRepository;
import sk.uniza.fri.cadence.profil.PrepojeniePlatformyRepository;
import sk.uniza.fri.cadence.spolocne.KonfliktException;
import sk.uniza.fri.cadence.spolocne.NenajdeneException;
import sk.uniza.fri.cadence.spolocne.NeplatnaPoziadavkaException;
import sk.uniza.fri.cadence.spolocne.ObmedzeniePokusov;

/**
 * Správa účtu: zmena hesla a e-mailu, odhlásenie, obnova zabudnutého hesla e-mailom a práva podľa GDPR
 * (export všetkých údajov, zmazanie účtu).
 */
@Service
@Transactional
public class UcetService {

    private static final Logger LOG = LoggerFactory.getLogger(UcetService.class);
    static final Duration PLATNOST_ODKAZU = Duration.ofHours(1);

    private final CyklistaRepository cyklisti;
    private final PasswordEncoder hesla;
    private final JdbcTemplate db;
    private final Relacie relacie;
    private final PostovaSluzba posta;
    private final PrepojeniePlatformyRepository prepojenia;
    private final OdpojeniePlatforiem odpojenie;
    private final UloziskoSuborov ulozisko;
    private final String verejnaAdresa;
    private final boolean vypisatOdkaz;
    private final ObmedzeniePokusov pokusy;
    private final org.springframework.context.ApplicationEventPublisher udalosti;
    private final SecureRandom nahoda = new SecureRandom();

    public UcetService(CyklistaRepository cyklisti, PasswordEncoder hesla, JdbcTemplate db, Relacie relacie, PostovaSluzba posta,
                       PrepojeniePlatformyRepository prepojenia, OdpojeniePlatforiem odpojenie, UloziskoSuborov ulozisko,
                       ObmedzeniePokusov pokusy, org.springframework.context.ApplicationEventPublisher udalosti,
                       @Value("${cadence.verejna-adresa}") String verejnaAdresa,
                       @Value("${cadence.mail.vypisat-odkaz-bez-posty:false}") boolean vypisatOdkaz) {
        this.cyklisti = cyklisti;
        this.hesla = hesla;
        this.db = db;
        this.relacie = relacie;
        this.posta = posta;
        this.prepojenia = prepojenia;
        this.odpojenie = odpojenie;
        this.ulozisko = ulozisko;
        this.pokusy = pokusy;
        this.udalosti = udalosti;
        this.verejnaAdresa = verejnaAdresa.replaceAll("/+$", "");
        this.vypisatOdkaz = vypisatOdkaz;
    }

    public Cyklista zmenHeslo(Long id, String stare, String nove) {
        Cyklista c = cyklista(id);
        overHeslo(c, stare);
        c.zmenHeslo(hesla.encode(nove));
        zrusOznamenia(id);
        return c;
    }

    public Cyklista zmenEmail(Long id, String heslo, String email) {
        Cyklista c = cyklista(id);
        overHeslo(c, heslo);
        String novy = email.trim().toLowerCase();
        if (novy.equalsIgnoreCase(c.getEmail())) {
            return c;
        }
        if (cyklisti.existsByEmailIgnoreCase(novy)) {
            throw new KonfliktException("Účet s týmto e-mailom už existuje.");
        }
        c.zmenEmail(novy);
        udalosti.publishEvent(new sk.uniza.fri.cadence.profil.EmailNaOvereneEvent(id));
        return c;
    }

    /** Odhlásenie tohto zariadenia – token prestane platiť ešte pred uplynutím platnosti. */
    public void odhlas(Jwt jwt) {
        if (jwt.getId() != null && jwt.getExpiresAt() != null) {
            relacie.odhlas(jwt.getId(), jwt.getExpiresAt());
        }
    }

    public void odhlasVsade(Long id) {
        cyklista(id).zrusPrihlasenia();
        zrusOznamenia(id);
    }

    /** Odhlásené zariadenia už nemajú dostávať pripomienky; prihlásené si odber samy obnovia. */
    private void zrusOznamenia(Long id) {
        db.update("DELETE FROM push_odber WHERE cyklista_id = ?", id);
    }

    /**
     * Žiadosť o obnovu hesla. Odpoveď je rovnaká, či účet existuje alebo nie – podľa nej sa nedá zistiť,
     * kto má v aplikácii účet.
     */
    public void poziadajOObnovu(String email) {
        if (!posta.jeNastavena() && !vypisatOdkaz) {
            throw new NeplatnaPoziadavkaException("Obnova hesla e-mailom nie je na serveri nastavená.");
        }
        cyklisti.findByEmailIgnoreCase(email.trim()).ifPresent(c -> {
            byte[] b = new byte[32];
            nahoda.nextBytes(b);
            String token = Base64.getUrlEncoder().withoutPadding().encodeToString(b);
            db.update("DELETE FROM obnova_hesla WHERE cyklista_id = ?", c.getId());
            db.update("INSERT INTO obnova_hesla (cyklista_id, token_hash, plati_do) VALUES (?, ?, ?)", c.getId(),
                Cyklista.odtlacok(token), Instant.now().plus(PLATNOST_ODKAZU).getEpochSecond());
            String odkaz = verejnaAdresa + "/#/obnova-hesla?token=" + token;
            if (posta.jeNastavena()) {
                boolean en = "en".equals(LocaleContextHolder.getLocale().getLanguage());
                posta.posli(c.getEmail(), en ? "Cadence – password reset" : "Cadence – obnova hesla", en
                    ? "Hello " + c.getMeno() + ",\n\nto set a new password, open this link (valid for 1 hour):\n" + odkaz
                        + "\n\nIf you did not ask for a password reset, ignore this e-mail – your password stays unchanged.\n"
                    : "Dobrý deň, " + c.getMeno() + ",\n\nnové heslo nastavíte na tejto adrese (platí 1 hodinu):\n" + odkaz
                        + "\n\nAk ste o obnovu hesla nežiadali, e-mail ignorujte – heslo ostáva bez zmeny.\n");
            } else {
                LOG.warn("Pošta nie je nastavená (vývoj) – odkaz na obnovu hesla cyklistu {}: {}", c.getId(), odkaz);
            }
        });
    }

    /** Nové heslo z odkazu; odkaz je jednorazový a všetky doterajšie prihlásenia prestanú platiť. */
    public Cyklista obnovHeslo(String token, String nove) {
        List<Long> id = db.query("SELECT cyklista_id FROM obnova_hesla WHERE token_hash = ? AND plati_do > ?",
            (rs, i) -> rs.getLong(1), Cyklista.odtlacok(token), Instant.now().getEpochSecond());
        if (id.isEmpty()) {
            throw new NeplatnaPoziadavkaException("Odkaz na obnovu hesla je neplatný alebo vypršal. Požiadajte o nový.");
        }
        Cyklista c = cyklista(id.get(0));
        c.zmenHeslo(hesla.encode(nove));
        zrusOznamenia(c.getId());
        db.update("DELETE FROM obnova_hesla WHERE cyklista_id = ?", c.getId());
        return c;
    }

    /** Všetky údaje cyklistu v strojovo čitateľnej podobe (GDPR čl. 15 a 20); bez hesla a prístupových tokenov. */
    @Transactional(readOnly = true)
    public Map<String, Object> export(Long id) {
        cyklista(id);
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("exportovane", Instant.now().toString());
        v.put("ucet", db.queryForList("SELECT id, meno, priezvisko, email, email_overeny, datum_narodenia, hmotnost_kg FROM cyklista WHERE id = ?", id));
        v.put("vykonnostnyProfil", podlaCyklistu("vykonnostny_profil", id));
        v.put("casovaDostupnost", podlaCyklistu("casova_dostupnost", id));
        v.put("ciele", podlaCyklistu("treningovy_ciel", id));
        v.put("prepojeniaPlatforiem", db.queryForList("SELECT platforma, aktivne, synchronizovane, externy_pouzivatel "
            + "FROM prepojenie_platformy WHERE cyklista_id = ?", id));
        v.put("sezony", podlaCyklistu("cyklisticka_sezona", id));
        v.put("preteky", db.queryForList("SELECT p.* FROM preteky p JOIN cyklisticka_sezona s ON s.id = p.sezona_id "
            + "WHERE s.cyklista_id = ? ORDER BY p.datum", id));
        v.put("vysledkyPretekov", db.queryForList("SELECT v.* FROM vysledok_pretekov v JOIN preteky p ON p.id = v.preteky_id "
            + "JOIN cyklisticka_sezona s ON s.id = p.sezona_id WHERE s.cyklista_id = ?", id));
        v.put("plany", db.queryForList("SELECT t.* FROM treningovy_plan t JOIN cyklisticka_sezona s ON s.id = t.sezona_id "
            + "WHERE s.cyklista_id = ?", id));
        v.put("treningoveObdobia", db.queryForList("SELECT o.* FROM treningove_obdobie o JOIN treningovy_plan t ON t.id = o.plan_id "
            + "JOIN cyklisticka_sezona s ON s.id = t.sezona_id WHERE s.cyklista_id = ? ORDER BY o.datum_od", id));
        v.put("treningoveJednotky", db.queryForList("SELECT j.* FROM treningova_jednotka j JOIN treningove_obdobie o ON o.id = j.obdobie_id "
            + "JOIN treningovy_plan t ON t.id = o.plan_id JOIN cyklisticka_sezona s ON s.id = t.sezona_id "
            + "WHERE s.cyklista_id = ? ORDER BY j.datum", id));
        v.put("sablonyTreningov", podlaCyklistu("sablona_treningu", id));
        v.put("chorobyADovolenky", podlaCyklistu("nedostupnost", id));
        v.put("historiaUpravPlanu", podlaCyklistu("uprava_planu", id));
        v.put("treningy", db.queryForList("SELECT * FROM treningova_aktivita WHERE cyklista_id = ? ORDER BY zaciatok", id));
        v.put("priebehyTreningov", db.queryForList("SELECT z.* FROM zaznam_jazdy z JOIN treningova_aktivita a ON a.id = z.aktivita_id "
            + "WHERE a.cyklista_id = ? ORDER BY a.zaciatok", id));
        v.put("zmazaneTreningy", podlaCyklistu("zmazana_aktivita", id));
        v.put("ranneDotazniky", podlaCyklistu("ranny_dotaznik", id));
        v.put("treneriAZverenci", db.queryForList("SELECT t.meno || ' ' || t.priezvisko AS trener, c.meno || ' ' || c.priezvisko AS cyklista, "
            + "v.moze_upravovat, v.od FROM trener_vztah v JOIN cyklista t ON t.id = v.trener_id JOIN cyklista c ON c.id = v.cyklista_id "
            + "WHERE v.trener_id = ? OR v.cyklista_id = ?", id, id));
        v.put("odberyOznameni", db.queryForList("SELECT id, endpoint, cas, pasmo, jazyk, posledna FROM push_odber WHERE cyklista_id = ?", id));
        v.put("dennyPokojovyTep", podlaCyklistu("denny_pokojovy_tep", id));
        v.put("statistiky", db.queryForList("SELECT * FROM statistika_vykonnosti WHERE cyklista_id = ? ORDER BY datum", id));
        return v;
    }

    /**
     * Zmazanie účtu so všetkými údajmi (GDPR čl. 17): odvolá prístup na platformách, zmaže nahraté súbory
     * a záznamy v databáze (cudzie kľúče majú ON DELETE CASCADE).
     */
    public void zmazUcet(Long id, String heslo) {
        Cyklista c = cyklista(id);
        overHeslo(c, heslo);
        prepojenia.findByCyklistaId(id).forEach(odpojenie::odpoj);
        ulozisko.zmazVsetko(id);
        cyklisti.delete(c);
        cyklisti.flush();
        LOG.info("Účet cyklistu {} bol zmazaný na jeho žiadosť.", id);
    }

    private List<Map<String, Object>> podlaCyklistu(String tabulka, Long id) {
        // názov tabuľky pochádza len z konštánt v tejto triede
        return db.queryForList("SELECT * FROM " + tabulka + " WHERE cyklista_id = ? ORDER BY id", id);
    }

    private Cyklista cyklista(Long id) {
        return cyklisti.findById(id).orElseThrow(() -> new NenajdeneException("Cyklista neexistuje."));
    }

    /**
     * Overenie súčasného hesla pred citlivou zmenou. Po 5 nesprávnych pokusoch za 15 minút sa ďalšie odmietnu, aby sa
     * heslo nedalo hádať ani s ukradnutým tokenom.
     */
    private void overHeslo(Cyklista c, String heslo) {
        String kluc = "heslo:" + c.getId();
        pokusy.over(kluc, 5, Duration.ofMinutes(15), "Príliš veľa nesprávnych hesiel.");
        if (heslo == null || !hesla.matches(heslo, c.getHesloHash())) {
            pokusy.zaznamenaj(kluc);
            throw new NeplatnaPoziadavkaException("Heslo nie je správne.");
        }
        pokusy.vymaz(kluc);
    }
}
