package sk.uniza.fri.cadence.ucet;

import jakarta.annotation.PreDestroy;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import sk.uniza.fri.cadence.profil.Cyklista;
import sk.uniza.fri.cadence.profil.CyklistaRepository;
import sk.uniza.fri.cadence.profil.EmailNaOvereneEvent;
import sk.uniza.fri.cadence.spolocne.NenajdeneException;
import sk.uniza.fri.cadence.spolocne.NeplatnaPoziadavkaException;

/**
 * Overenie e-mailu odkazom po registrácii a po zmene e-mailu. Používanie aplikácie neblokuje – neoverený cyklista
 * vidí len výzvu. Bez nastaveného servera SMTP sa nič neposiela a výzva sa nezobrazí.
 */
@Service
@Transactional
public class OverenieEmailu {

    private static final Logger LOG = LoggerFactory.getLogger(OverenieEmailu.class);
    static final Duration PLATNOST_ODKAZU = Duration.ofDays(7);

    private final CyklistaRepository cyklisti;
    private final JdbcTemplate db;
    private final PostovaSluzba posta;
    private final String verejnaAdresa;
    private final SecureRandom nahoda = new SecureRandom();
    /** Pomalý alebo nedostupný server SMTP nesmie zdržať registráciu. */
    private final ExecutorService odosielanie = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "overenie-emailu");
        t.setDaemon(true);
        return t;
    });

    public OverenieEmailu(CyklistaRepository cyklisti, JdbcTemplate db, PostovaSluzba posta,
                          @Value("${cadence.verejna-adresa}") String verejnaAdresa) {
        this.cyklisti = cyklisti;
        this.db = db;
        this.posta = posta;
        this.verejnaAdresa = verejnaAdresa.replaceAll("/+$", "");
    }

    public record Stav(String email, boolean overeny, boolean moznoOverit) {
    }

    @Transactional(readOnly = true)
    public Stav stav(Long id) {
        Cyklista c = cyklista(id);
        return new Stav(c.getEmail(), c.isEmailOvereny(), posta.jeNastavena());
    }

    @EventListener
    public void priNovomEmaile(EmailNaOvereneEvent e) {
        if (posta.jeNastavena()) {
            posliOdkaz(cyklista(e.cyklistaId()));
        }
    }

    public void posliZnova(Long id) {
        Cyklista c = cyklista(id);
        if (c.isEmailOvereny()) {
            throw new NeplatnaPoziadavkaException("E-mail už je overený.");
        }
        if (!posta.jeNastavena()) {
            throw new NeplatnaPoziadavkaException("Odosielanie e-mailov nie je na serveri nastavené.");
        }
        posliOdkaz(c);
    }

    public void over(String token) {
        List<Long> id = db.query("SELECT o.cyklista_id FROM overenie_emailu o JOIN cyklista c ON c.id = o.cyklista_id AND c.email = o.email "
            + "WHERE o.token_hash = ? AND o.plati_do > ?", (rs, i) -> rs.getLong(1), Cyklista.odtlacok(token), Instant.now().getEpochSecond());
        if (id.isEmpty()) {
            throw new NeplatnaPoziadavkaException("Odkaz na overenie e-mailu je neplatný alebo vypršal. Po prihlásení si môžete poslať nový.");
        }
        // odkaz sa nemaže: programy na kontrolu pošty ho často otvoria skôr než človek a ten by videl chybu
        cyklista(id.get(0)).overEmail();
    }

    private void posliOdkaz(Cyklista c) {
        byte[] b = new byte[32];
        nahoda.nextBytes(b);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(b);
        cyklisti.flush(); // nový cyklista a nová adresa musia byť v databáze pred priamym zápisom
        db.update("DELETE FROM overenie_emailu WHERE cyklista_id = ?", c.getId());
        db.update("INSERT INTO overenie_emailu (cyklista_id, email, token_hash, plati_do) VALUES (?, ?, ?, ?)", c.getId(), c.getEmail(),
            Cyklista.odtlacok(token), Instant.now().plus(PLATNOST_ODKAZU).getEpochSecond());

        String odkaz = verejnaAdresa + "/#/overenie-emailu?token=" + token;
        boolean en = "en".equals(LocaleContextHolder.getLocale().getLanguage());
        String komu = c.getEmail();
        String predmet = en ? "Cadence – confirm your e-mail" : "Cadence – overenie e-mailu";
        String text = en
            ? "Hello " + c.getMeno() + ",\n\nconfirm your e-mail by opening this link (valid for 7 days):\n" + odkaz
                + "\n\nIf you did not create a Cadence account, ignore this e-mail.\n"
            : "Dobrý deň, " + c.getMeno() + ",\n\ne-mail potvrdíte na tejto adrese (platí 7 dní):\n" + odkaz
                + "\n\nAk ste si účet v aplikácii Cadence nevytvorili, e-mail ignorujte.\n";
        Long id = c.getId();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                odosielanie.execute(() -> {
                    try {
                        posta.posli(komu, predmet, text);
                    } catch (RuntimeException e) { // cyklista si môže odkaz poslať znova z aplikácie
                        LOG.warn("E-mail na overenie adresy cyklistu {} sa nepodarilo odoslať: {}", id, e.getMessage());
                    }
                });
            }
        });
    }

    private Cyklista cyklista(Long id) {
        return cyklisti.findById(id).orElseThrow(() -> new NenajdeneException("Cyklista neexistuje."));
    }

    @PreDestroy
    void ukonci() {
        odosielanie.shutdown();
    }
}
