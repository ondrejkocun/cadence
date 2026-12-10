package sk.uniza.fri.cadence.spolocne;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** Časové pásmo používateľov – dátumy tréningov sa ukladajú v miestnom čase. */
public final class Cas {
    public static final ZoneId ZONA = ZoneId.of("Europe/Bratislava");

    private Cas() {
    }

    public static LocalDateTime miestny(Instant okamih) {
        return LocalDateTime.ofInstant(okamih, ZONA);
    }
}
