package sk.uniza.fri.cadence.spolocne;

/** Externá platforma (Strava, Garmin) je nedostupná alebo vrátila neočakávanú chybu – HTTP 502. */
public class ExternaPlatformaException extends RuntimeException {

    public ExternaPlatformaException(String sprava, Throwable pricina) {
        super(sprava, pricina);
    }
}
