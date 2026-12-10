package sk.uniza.fri.cadence.spolocne;

/** Požadovaný záznam neexistuje alebo nepatrí prihlásenému cyklistovi (HTTP 404). */
public class NenajdeneException extends RuntimeException {
    public NenajdeneException(String sprava) {
        super(sprava);
    }
}
