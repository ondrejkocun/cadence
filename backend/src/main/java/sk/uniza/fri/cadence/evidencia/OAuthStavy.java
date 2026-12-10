package sk.uniza.fri.cadence.evidencia;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import sk.uniza.fri.cadence.profil.Platforma;
import sk.uniza.fri.cadence.spolocne.NeplatnaPoziadavkaException;

/**
 * Rozpracované autorizácie OAuth 2.0: parameter state chráni pred podvrhnutím návratu (CSRF)
 * a code_verifier pre PKCE sa drží len na serveri. Platnosť 10 minút.
 */
@Component
public class OAuthStavy {

    private static final Duration PLATNOST = Duration.ofMinutes(10);
    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private final SecureRandom nahoda = new SecureRandom();
    private final Map<String, Stav> stavy = new ConcurrentHashMap<>();

    public record Stav(Long cyklistaId, Platforma platforma, String codeVerifier, Instant platnyDo) {
    }

    public record Novy(String stav, String codeChallenge) {
    }

    public Novy vytvor(Long cyklistaId, Platforma platforma) {
        Instant teraz = Instant.now();
        stavy.values().removeIf(s -> s.platnyDo().isBefore(teraz));
        String verifier = nahodny(32);
        String stav = platforma.name() + "." + nahodny(16);
        stavy.put(stav, new Stav(cyklistaId, platforma, verifier, teraz.plus(PLATNOST)));
        String challenge = B64.encodeToString(sha256(verifier));
        return new Novy(stav, challenge);
    }

    /** Jednorazovo vyzdvihne stav; musí patriť tomu istému cyklistovi a platforme. */
    public Stav pouzi(String stav, Long cyklistaId, Platforma platforma) {
        Stav s = stav == null ? null : stavy.remove(stav);
        if (s == null || s.platnyDo().isBefore(Instant.now()) || !s.cyklistaId().equals(cyklistaId) || s.platforma() != platforma) {
            throw new NeplatnaPoziadavkaException("Žiadosť o prepojenie je neplatná alebo vypršala – skúste prepojenie znova.");
        }
        return s;
    }

    /** code_challenge = BASE64URL(SHA-256(code_verifier)), metóda S256 (RFC 7636). */
    static byte[] sha256(String text) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private String nahodny(int bajtov) {
        byte[] b = new byte[bajtov];
        nahoda.nextBytes(b);
        return B64.encodeToString(b);
    }
}
