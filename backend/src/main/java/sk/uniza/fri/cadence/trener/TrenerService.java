package sk.uniza.fri.cadence.trener;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sk.uniza.fri.cadence.plan.TreningovaJednotka;
import sk.uniza.fri.cadence.plan.TreningovaJednotkaRepository;
import sk.uniza.fri.cadence.profil.Cyklista;
import sk.uniza.fri.cadence.spolocne.KonfliktException;
import sk.uniza.fri.cadence.spolocne.NenajdeneException;
import sk.uniza.fri.cadence.spolocne.NeplatnaPoziadavkaException;
import sk.uniza.fri.cadence.spolocne.OpravneniaTrenera;
import sk.uniza.fri.cadence.vyhodnotenie.StatistikaRepository;
import sk.uniza.fri.cadence.vyhodnotenie.StatistikaVykonnosti;

/** Vzťah tréner – cyklista: pozvánka kódom, prijatie, práva a prehľad zverencov. */
@Service
@Transactional
public class TrenerService implements OpravneniaTrenera {

    static final Duration PLATNOST_KODU = Duration.ofDays(7);
    static final int MAX_ZVERENCOV = 50;
    /** Bez znakov, ktoré sa dajú zameniť (0/O, 1/I/L). */
    private static final String ZNAKY = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";

    private final JdbcTemplate db;
    private final StatistikaRepository statistiky;
    private final TreningovaJednotkaRepository jednotky;
    private final SecureRandom nahoda = new SecureRandom();

    public TrenerService(JdbcTemplate db, StatistikaRepository statistiky, TreningovaJednotkaRepository jednotky) {
        this.db = db;
        this.statistiky = statistiky;
        this.jednotky = jednotky;
    }

    public record Pozvanka(String kod, LocalDate platiDo) {
    }

    public record Trener(Long id, String meno, boolean mozeUpravovat, LocalDate od) {
    }

    public record Zverenec(Long id, String meno, boolean mozeUpravovat, Double ctl, Double tsb, Double plneniePct,
                           LocalDate poslednyTrening, String dnes) {
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Opravnenie> opravnenie(Long trenerId, Long cyklistaId) {
        return db.query("SELECT c.meno, c.priezvisko, v.moze_upravovat FROM trener_vztah v JOIN cyklista c ON c.id = v.trener_id "
            + "WHERE v.trener_id = ? AND v.cyklista_id = ?",
            (r, i) -> new Opravnenie(r.getString(1) + " " + r.getString(2), r.getBoolean(3)), trenerId, cyklistaId).stream().findFirst();
    }

    /** Nový jednorazový kód; predošlý nepoužitý kód prestane platiť. */
    public Pozvanka pozvi(Long cyklistaId, boolean mozeUpravovat) {
        StringBuilder kod = new StringBuilder();
        for (int i = 0; i < 10; i++) {
            kod.append(ZNAKY.charAt(nahoda.nextInt(ZNAKY.length())));
        }
        db.update("DELETE FROM trener_pozvanka WHERE cyklista_id = ?", cyklistaId);
        db.update("INSERT INTO trener_pozvanka (cyklista_id, kod_hash, moze_upravovat, plati_do) VALUES (?, ?, ?, ?)", cyklistaId,
            Cyklista.odtlacok(kod.toString()), mozeUpravovat, Instant.now().plus(PLATNOST_KODU).getEpochSecond());
        return new Pozvanka(kod.insert(5, '-').toString(), LocalDate.now().plusDays(PLATNOST_KODU.toDays()));
    }

    /** Tréner zadá kód od cyklistu. */
    public void prijmi(Long trenerId, String kod) {
        String cisty = kod.toUpperCase().replaceAll("[^0-9A-Z]", "");
        record Riadok(Long cyklistaId, boolean mozeUpravovat) {
        }
        Riadok p = db.query("SELECT cyklista_id, moze_upravovat FROM trener_pozvanka WHERE kod_hash = ? AND plati_do > ?",
            (r, i) -> new Riadok(r.getLong(1), r.getBoolean(2)), Cyklista.odtlacok(cisty), Instant.now().getEpochSecond()).stream().findFirst()
            .orElseThrow(() -> new NeplatnaPoziadavkaException("Kód je neplatný alebo vypršal. Požiadajte cyklistu o nový."));
        if (p.cyklistaId().equals(trenerId)) {
            throw new NeplatnaPoziadavkaException("Vlastný kód nemôžete použiť – pošlite ho svojmu trénerovi.");
        }
        Integer pocet = db.queryForObject("SELECT COUNT(*) FROM trener_vztah WHERE trener_id = ?", Integer.class, trenerId);
        if (pocet != null && pocet >= MAX_ZVERENCOV) {
            throw new KonfliktException("Môžete mať najviac 50 zverencov.");
        }
        db.update("INSERT INTO trener_vztah (trener_id, cyklista_id, moze_upravovat, od) VALUES (?, ?, ?, ?) "
            + "ON CONFLICT (trener_id, cyklista_id) DO UPDATE SET moze_upravovat = EXCLUDED.moze_upravovat",
            trenerId, p.cyklistaId(), p.mozeUpravovat(), LocalDateTime.now());
        db.update("DELETE FROM trener_pozvanka WHERE cyklista_id = ?", p.cyklistaId());
    }

    @Transactional(readOnly = true)
    public List<Trener> treneri(Long cyklistaId) {
        return db.query("SELECT c.id, c.meno, c.priezvisko, v.moze_upravovat, v.od FROM trener_vztah v JOIN cyklista c ON c.id = v.trener_id "
            + "WHERE v.cyklista_id = ? ORDER BY v.od", (r, i) -> new Trener(r.getLong(1), r.getString(2) + " " + r.getString(3), r.getBoolean(4),
            r.getTimestamp(5).toLocalDateTime().toLocalDate()), cyklistaId);
    }

    @Transactional(readOnly = true)
    public List<Zverenec> zverenci(Long trenerId) {
        LocalDate dnes = LocalDate.now();
        return db.query("SELECT c.id, c.meno, c.priezvisko, v.moze_upravovat, "
            + "(SELECT MAX(a.zaciatok) FROM treningova_aktivita a WHERE a.cyklista_id = c.id) FROM trener_vztah v "
            + "JOIN cyklista c ON c.id = v.cyklista_id WHERE v.trener_id = ? ORDER BY c.priezvisko, c.meno", (r, i) -> {
                Long id = r.getLong(1);
                Optional<StatistikaVykonnosti> s = statistiky.findTopByCyklistaIdOrderByDatumDesc(id);
                java.sql.Timestamp posledny = r.getTimestamp(5);
                return new Zverenec(id, r.getString(2) + " " + r.getString(3), r.getBoolean(4), s.map(StatistikaVykonnosti::getCtl).orElse(null),
                    s.map(StatistikaVykonnosti::getForma).orElse(null), s.map(StatistikaVykonnosti::getPlneniePlanuPct).orElse(null),
                    posledny == null ? null : posledny.toLocalDateTime().toLocalDate(),
                    jednotky.najdiVObdobi(id, dnes, dnes).stream().map(TreningovaJednotka::getPopis).findFirst().orElse(null));
            }, trenerId);
    }

    public void nastavPravo(Long cyklistaId, Long trenerId, boolean mozeUpravovat) {
        overZmenu(db.update("UPDATE trener_vztah SET moze_upravovat = ? WHERE cyklista_id = ? AND trener_id = ?", mozeUpravovat, cyklistaId, trenerId));
    }

    /** Vzťah môže kedykoľvek ukončiť cyklista aj tréner. */
    public void ukonci(Long trenerId, Long cyklistaId) {
        overZmenu(db.update("DELETE FROM trener_vztah WHERE trener_id = ? AND cyklista_id = ?", trenerId, cyklistaId));
    }

    private static void overZmenu(int riadkov) {
        if (riadkov == 0) {
            throw new NenajdeneException("Tréner alebo zverenec neexistuje.");
        }
    }
}
