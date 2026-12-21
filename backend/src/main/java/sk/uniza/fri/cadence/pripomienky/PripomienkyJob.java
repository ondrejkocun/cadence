package sk.uniza.fri.cadence.pripomienky;

import java.sql.Date;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import sk.uniza.fri.cadence.plan.TextyPlanu;
import sk.uniza.fri.cadence.plan.TreningovaJednotka;
import sk.uniza.fri.cadence.plan.TreningovaJednotkaRepository;
import sk.uniza.fri.cadence.plan.TypJednotky;

/** Každú minútu pošle pripomienku dnešného tréningu prehliadačom, ktorým práve nastal zvolený miestny čas. */
@Component
public class PripomienkyJob {

    /** Po dlhšom výpadku servera sa už zmeškaná pripomienka neposiela. */
    private static final Duration NAJVIAC_NESKORO = Duration.ofHours(2);

    private final JdbcTemplate db;
    private final TreningovaJednotkaRepository jednotky;
    private final PushSluzba push;

    public PripomienkyJob(JdbcTemplate db, TreningovaJednotkaRepository jednotky, PushSluzba push) {
        this.db = db;
        this.jednotky = jednotky;
        this.push = push;
    }

    private record Cakajuci(PushSluzba.Odber odber, String cas, String pasmo, String jazyk, LocalDate posledna) {
    }

    @Scheduled(cron = "10 * * * * *")
    void spusti() {
        skontroluj(Instant.now());
    }

    int skontroluj(Instant teraz) {
        List<Cakajuci> odbery = db.query("SELECT * FROM push_odber", (r, i) -> new Cakajuci(new PushSluzba.Odber(r.getLong("id"),
            r.getLong("cyklista_id"), r.getString("endpoint"), r.getString("p256dh"), r.getString("auth")), r.getString("cas"),
            r.getString("pasmo"), r.getString("jazyk"), Optional.ofNullable(r.getDate("posledna")).map(Date::toLocalDate).orElse(null)));
        int poslane = 0;
        for (Cakajuci c : odbery) {
            LocalDateTime miestny = LocalDateTime.ofInstant(teraz, ZoneId.of(c.pasmo()));
            LocalDate dnes = miestny.toLocalDate();
            if (!nastalCas(miestny, LocalTime.parse(c.cas())) || dnes.equals(c.posledna())) {
                continue;
            }
            // deň sa zapíše pred odoslaním – pripomienka nepríde dvakrát ani pri chybe siete
            db.update("UPDATE push_odber SET posledna = ? WHERE id = ?", Date.valueOf(dnes), c.odber().id());
            Optional<Map<String, String>> o = oznamenie(jednotky.najdiVObdobi(c.odber().cyklistaId(), dnes, dnes), dnes, "en".equals(c.jazyk()));
            if (o.isPresent()) {
                push.posli(c.odber(), o.get());
                poslane++;
            }
        }
        return poslane;
    }

    static boolean nastalCas(LocalDateTime miestny, LocalTime cas) {
        Duration po = Duration.between(cas, miestny.toLocalTime());
        return !po.isNegative() && po.compareTo(NAJVIAC_NESKORO) <= 0;
    }

    static Optional<Map<String, String>> oznamenie(List<TreningovaJednotka> dnesne, LocalDate dnes, boolean en) {
        List<TreningovaJednotka> aktivne = dnesne.stream().filter(j -> j.getStav().jeAktivna()).toList();
        if (aktivne.isEmpty()) {
            return Optional.empty();
        }
        boolean preteky = aktivne.stream().anyMatch(j -> j.getTyp() == TypJednotky.PRETEKY);
        String text = aktivne.stream().map(j -> TextyPlanu.typ(j.getTyp(), en) + " · " + trvanie(j.getPlanovaneTrvanieMin()) + " – "
            + TextyPlanu.popis(j.getPopis(), en)).collect(Collectors.joining("\n"));
        String nadpis = preteky ? (en ? "Race day" : "Dnes sú preteky") : (en ? "Today's workout" : "Dnešný tréning");
        return Optional.of(sprava(nadpis, text, "cadence-" + dnes));
    }

    static Map<String, String> sprava(String nadpis, String text, String znacka) {
        return Map.of("nadpis", nadpis, "text", text.length() > 900 ? text.substring(0, 900) + "…" : text, "znacka", znacka, "url", "/#/kalendar");
    }

    private static String trvanie(int min) {
        return min < 60 ? min + " min" : min / 60 + " h" + (min % 60 == 0 ? "" : " " + min % 60 + " min");
    }
}
