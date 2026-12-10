package sk.uniza.fri.cadence.spolocne;

/** Konflikt so stavom údajov – napr. duplicitný záznam aktivity (HTTP 409). */
public class KonfliktException extends RuntimeException {
    public KonfliktException(String sprava) {
        super(sprava);
    }
}
