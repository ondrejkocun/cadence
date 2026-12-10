package sk.uniza.fri.cadence.evidencia;

import java.util.function.Supplier;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import sk.uniza.fri.cadence.spolocne.ExternaPlatformaException;
import sk.uniza.fri.cadence.spolocne.NeplatnaPoziadavkaException;

/** Jednotné spracovanie chýb pri volaní API externej platformy – zrozumiteľné hlásenia pre cyklistu. */
final class VolaniePlatformy {

    private VolaniePlatformy() {
    }

    static <T> T volaj(String platforma, Supplier<T> volanie) {
        try {
            return volanie.get();
        } catch (RestClientResponseException e) {
            HttpStatus stav = HttpStatus.resolve(e.getStatusCode().value());
            if (stav == HttpStatus.UNAUTHORIZED || stav == HttpStatus.FORBIDDEN
                || (stav == HttpStatus.BAD_REQUEST && e.getResponseBodyAsString().contains("invalid_grant"))) {
                throw new NeplatnaPoziadavkaException(platforma + " odmietla prístup – prístup bol odvolaný alebo vypršal. "
                    + "Zrušte prepojenie v profile a prepojte účet znova.");
            }
            if (stav == HttpStatus.TOO_MANY_REQUESTS) {
                throw new NeplatnaPoziadavkaException("Prekročený limit požiadaviek na " + platforma
                    + " (limit sa obnovuje každých 15 minút). Skúste synchronizáciu neskôr.");
            }
            throw new ExternaPlatformaException(platforma + " vrátila chybu " + e.getStatusCode().value() + ".", e);
        } catch (RestClientException e) {
            throw new ExternaPlatformaException(platforma + " je momentálne nedostupná.", e);
        }
    }

    static void volaj(String platforma, Runnable volanie) {
        volaj(platforma, () -> {
            volanie.run();
            return null;
        });
    }

    static int cislo(Object o) {
        return o instanceof Number n ? (int) Math.round(n.doubleValue()) : 0;
    }
}
