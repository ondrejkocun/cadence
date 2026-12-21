package sk.uniza.fri.cadence.pripomienky;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.security.GeneralSecurityException;
import java.sql.Date;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sk.uniza.fri.cadence.plan.TextyPlanu;
import sk.uniza.fri.cadence.spolocne.JwtSluzba;
import sk.uniza.fri.cadence.spolocne.NenajdeneException;
import sk.uniza.fri.cadence.spolocne.NeplatnaPoziadavkaException;
import sk.uniza.fri.cadence.spolocne.ObmedzeniePokusov;

/** Prihlásenie prehliadača na odber pripomienok cez Web Push. */
@RestController
@RequestMapping("/api/push")
public class PushController {

    /** Viac zariadení jedného cyklistu nie je bežné; najstaršie odbery sa zrušia. */
    private static final int MAX_ODBEROV = 10;

    private final JdbcTemplate db;
    private final PushSluzba push;
    private final ObmedzeniePokusov pokusy;

    public PushController(JdbcTemplate db, PushSluzba push, ObmedzeniePokusov pokusy) {
        this.db = db;
        this.push = push;
        this.pokusy = pokusy;
    }

    @GetMapping("/kluc")
    public Map<String, String> kluc() {
        return Map.of("kluc", push.verejnyKluc());
    }

    /** Prihlási prehliadač alebo zmení čas pripomienky. Prehliadač patrí vždy naposledy prihlásenému cyklistovi. */
    @PutMapping("/odber")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void prihlas(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody OdberDTO d) {
        Long c = JwtSluzba.cyklistaId(jwt);
        if (!PushSluzba.povolenaAdresa(d.endpoint())) {
            throw new NeplatnaPoziadavkaException("Tento prehliadač nepodporuje oznámenia zo servera.");
        }
        LocalDateTime miestny;
        try {
            PushSifrovanie.verejny(PushSifrovanie.z64(d.p256dh()));
            if (PushSifrovanie.z64(d.auth()).length != 16) {
                throw new GeneralSecurityException("Neplatný kľúč.");
            }
            miestny = LocalDateTime.now(ZoneId.of(d.pasmo()));
        } catch (GeneralSecurityException | IllegalArgumentException | DateTimeException e) {
            throw new NeplatnaPoziadavkaException("Neplatné údaje odberu oznámení.");
        }
        // ak zvolený čas dnes už prešiel, prvá pripomienka príde zajtra
        Date posledna = miestny.toLocalTime().isBefore(LocalTime.parse(d.cas())) ? null : Date.valueOf(miestny.toLocalDate());
        db.update("INSERT INTO push_odber (cyklista_id, endpoint, p256dh, auth, cas, pasmo, jazyk, posledna) VALUES (?, ?, ?, ?, ?, ?, ?, ?) "
            + "ON CONFLICT (endpoint) DO UPDATE SET cyklista_id = EXCLUDED.cyklista_id, p256dh = EXCLUDED.p256dh, auth = EXCLUDED.auth, "
            + "pasmo = EXCLUDED.pasmo, jazyk = EXCLUDED.jazyk, posledna = CASE WHEN push_odber.cas = EXCLUDED.cas "
            + "AND push_odber.cyklista_id = EXCLUDED.cyklista_id THEN push_odber.posledna ELSE EXCLUDED.posledna END, cas = EXCLUDED.cas",
            c, d.endpoint(), d.p256dh(), d.auth(), d.cas(), d.pasmo(), TextyPlanu.poAnglicky() ? "en" : "sk", posledna);
        db.update("DELETE FROM push_odber WHERE cyklista_id = ? AND id NOT IN "
            + "(SELECT id FROM push_odber WHERE cyklista_id = ? ORDER BY id DESC LIMIT " + MAX_ODBEROV + ")", c, c);
    }

    @PostMapping("/zrusenie")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void zrus(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AdresaDTO d) {
        db.update("DELETE FROM push_odber WHERE cyklista_id = ? AND endpoint = ?", JwtSluzba.cyklistaId(jwt), d.endpoint());
    }

    /** Skúšobné oznámenie na toto zariadenie. */
    @PostMapping("/skuska")
    public Map<String, Boolean> skuska(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AdresaDTO d) {
        Long c = JwtSluzba.cyklistaId(jwt);
        pokusy.overAZaznamenaj("push-skuska:" + c, 10, Duration.ofHours(1), "Príliš veľa skúšobných oznámení.");
        List<PushSluzba.Odber> o = db.query("SELECT id, p256dh, auth FROM push_odber WHERE cyklista_id = ? AND endpoint = ?",
            (r, i) -> new PushSluzba.Odber(r.getLong(1), c, d.endpoint(), r.getString(2), r.getString(3)), c, d.endpoint());
        if (o.isEmpty()) {
            throw new NenajdeneException("Prehliadač nie je prihlásený na oznámenia.");
        }
        return Map.of("odoslane", push.posli(o.get(0), PripomienkyJob.sprava("Cadence", TextyPlanu.poAnglicky()
            ? "Notifications work – this is how the workout reminder will arrive." : "Oznámenia fungujú – takto príde pripomienka tréningu.",
            "cadence-skuska")).join());
    }

    public record OdberDTO(@NotBlank @Size(max = 1000) String endpoint, @NotBlank @Size(max = 100) String p256dh,
                           @NotBlank @Size(max = 40) String auth, @NotBlank @Pattern(regexp = "([01]\\d|2[0-3]):[0-5]\\d") String cas,
                           @NotBlank @Size(max = 60) String pasmo) {
    }

    public record AdresaDTO(@NotBlank @Size(max = 1000) String endpoint) {
    }
}
