package sk.uniza.fri.cadence.pripomienky;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import sk.uniza.fri.cadence.spolocne.TokenSifrovanie;

/** Odosielanie oznámení cez push službu prehliadača. Neplatné odbery (404, 410) sa zmažú. */
@Component
public class PushSluzba {

    private static final Logger LOG = LoggerFactory.getLogger(PushSluzba.class);
    /** Push služby prehliadačov; iné adresy sa odmietnu, aby server nevolal adresu zvolenú používateľom (SSRF). */
    private static final List<String> SLUZBY = List.of("fcm.googleapis.com", "push.services.mozilla.com", "push.apple.com", "notify.windows.com");

    /** Prihlásený prehliadač. */
    public record Odber(Long id, Long cyklistaId, String endpoint, String p256dh, String auth) {
    }

    record Poziadavka(URI adresa, Map<String, String> hlavicky, byte[] telo) {
    }

    record Kluc(String verejny, ECPrivateKey sukromny) {
    }

    private final JdbcTemplate db;
    private final TokenSifrovanie sifrovanie;
    private final ObjectMapper json;
    private final String predmet;
    /** Pomalá push služba nesmie zdržať plánovač úloh. */
    private final ExecutorService vlakna = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "push");
        t.setDaemon(true);
        return t;
    });
    private volatile Kluc kluc;

    public PushSluzba(JdbcTemplate db, TokenSifrovanie sifrovanie, ObjectMapper json, @Value("${cadence.verejna-adresa}") String verejnaAdresa) {
        this.db = db;
        this.sifrovanie = sifrovanie;
        this.json = json;
        this.predmet = verejnaAdresa;
    }

    static boolean povolenaAdresa(String endpoint) {
        try {
            URI u = URI.create(endpoint);
            return "https".equals(u.getScheme()) && u.getHost() != null && u.getUserInfo() == null && (u.getPort() == -1 || u.getPort() == 443)
                && SLUZBY.stream().anyMatch(s -> u.getHost().equalsIgnoreCase(s) || u.getHost().toLowerCase().endsWith("." + s));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public String verejnyKluc() {
        return kluc().verejny();
    }

    /** Pošle oznámenie; výsledok je true, ak ho push služba prijala. */
    public CompletableFuture<Boolean> posli(Odber o, Map<String, String> oznamenie) {
        Poziadavka r;
        try {
            URI u = URI.create(o.endpoint());
            Kluc k = kluc();
            String jwt = PushSifrovanie.vapid("https://" + u.getHost(), predmet, Instant.now().plus(Duration.ofHours(12)).getEpochSecond(), k.sukromny());
            r = new Poziadavka(u, Map.of("Authorization", "vapid t=" + jwt + ", k=" + k.verejny(), "Content-Encoding", "aes128gcm",
                "Content-Type", "application/octet-stream", "TTL", "14400", "Urgency", "normal"), // po 4 hodinách už pripomienka nemá zmysel
                PushSifrovanie.zasifruj(json.writeValueAsBytes(oznamenie), o.p256dh(), o.auth()));
        } catch (GeneralSecurityException | JsonProcessingException | IllegalArgumentException e) {
            LOG.warn("Oznámenie pre odber {} sa nepodarilo pripraviť: {}", o.id(), e.getMessage());
            return CompletableFuture.completedFuture(false);
        }
        return odosli(r).handle((stav, chyba) -> {
            if (chyba != null) {
                LOG.warn("Push služba je nedostupná (odber {}): {}", o.id(), chyba.getMessage());
                return false;
            }
            if (stav == 404 || stav == 410) { // odber zanikol v prehliadači
                db.update("DELETE FROM push_odber WHERE id = ?", o.id());
            } else if (stav >= 300) {
                LOG.warn("Push služba odmietla oznámenie (odber {}): HTTP {}", o.id(), stav);
            }
            return stav < 300;
        });
    }

    /** Oddelené kvôli testom. */
    CompletableFuture<Integer> odosli(Poziadavka r) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) r.adresa().toURL().openConnection();
                c.setConnectTimeout(5000);
                c.setReadTimeout(10_000);
                c.setInstanceFollowRedirects(false);
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                r.hlavicky().forEach(c::setRequestProperty);
                try {
                    c.getOutputStream().write(r.telo());
                    return c.getResponseCode();
                } finally {
                    c.disconnect();
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }, vlakna);
    }

    @PreDestroy
    void ukonci() {
        vlakna.shutdown();
    }

    private synchronized Kluc kluc() {
        if (kluc == null) {
            kluc = nacitaj();
        }
        return kluc;
    }

    /** Kľúč z databázy; ak chýba alebo sa po zmene TOKEN_KEY nedá dešifrovať, vytvorí sa nový a staré odbery prestanú platiť. */
    private Kluc nacitaj() {
        for (Map<String, Object> r : db.queryForList("SELECT verejny, sukromny FROM push_kluc")) {
            try {
                return new Kluc((String) r.get("verejny"), PushSifrovanie.sukromny(PushSifrovanie.z64(sifrovanie.desifruj((String) r.get("sukromny")))));
            } catch (IllegalStateException | GeneralSecurityException e) {
                LOG.warn("Kľúč na oznámenia sa nedá prečítať (zmenený TOKEN_KEY?) – vytvára sa nový, prehliadače sa prihlásia znova.");
                db.update("DELETE FROM push_kluc");
                db.update("DELETE FROM push_odber");
            }
        }
        KeyPair p = PushSifrovanie.novyPar();
        String verejny = PushSifrovanie.do64(PushSifrovanie.bod((ECPublicKey) p.getPublic()));
        String sukromny = PushSifrovanie.do64(PushSifrovanie.dlzka32(((ECPrivateKey) p.getPrivate()).getS()));
        db.update("INSERT INTO push_kluc (id, verejny, sukromny) VALUES (1, ?, ?)", verejny, sifrovanie.zasifruj(sukromny));
        return new Kluc(verejny, (ECPrivateKey) p.getPrivate());
    }
}
