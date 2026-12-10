package sk.uniza.fri.cadence.spolocne;

import java.util.List;

/** Porušené biznis pravidlo – napr. chýbajúce vstupy pre tvorbu plánu (HTTP 422). */
public class NeplatnaPoziadavkaException extends RuntimeException {
    private final List<String> detaily;

    public NeplatnaPoziadavkaException(String sprava) {
        this(sprava, List.of());
    }

    public NeplatnaPoziadavkaException(String sprava, List<String> detaily) {
        super(sprava);
        this.detaily = List.copyOf(detaily);
    }

    public List<String> getDetaily() {
        return detaily;
    }
}
