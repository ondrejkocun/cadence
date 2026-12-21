package sk.uniza.fri.cadence.ucet;

import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** Evidencia zrušených prihlásení: verzia prihlásenia cyklistu a jednotlivo odhlásené tokeny. */
@Service
public class Relacie {

    private final JdbcTemplate db;

    public Relacie(JdbcTemplate db) {
        this.db = db;
    }

    /** Aktuálna verzia prihlásenia; prázdne, ak účet neexistuje. */
    public Optional<Integer> verzia(Long cyklistaId) {
        return db.query("SELECT verzia_prihlasenia FROM cyklista WHERE id = ?", (rs, i) -> rs.getInt(1), cyklistaId)
            .stream().findFirst();
    }

    public boolean jeOdhlaseny(String jti) {
        Integer n = db.queryForObject("SELECT COUNT(*) FROM zneplatnene_prihlasenie WHERE jti = ?", Integer.class, jti);
        return n != null && n > 0;
    }

    /** Odhlásenie jedného tokenu; záznam stačí držať do konca platnosti tokenu. */
    public void odhlas(String jti, Instant platiDo) {
        db.update("INSERT INTO zneplatnene_prihlasenie (jti, plati_do) VALUES (?, ?) ON CONFLICT (jti) DO NOTHING",
            jti, platiDo.getEpochSecond());
    }

    @Scheduled(cron = "0 15 4 * * *")
    void uprac() {
        long teraz = Instant.now().getEpochSecond();
        db.update("DELETE FROM zneplatnene_prihlasenie WHERE plati_do < ?", teraz);
        db.update("DELETE FROM obnova_hesla WHERE plati_do < ?", teraz);
        db.update("DELETE FROM overenie_emailu WHERE plati_do < ?", teraz);
        db.update("DELETE FROM trener_pozvanka WHERE plati_do < ?", teraz);
    }
}
