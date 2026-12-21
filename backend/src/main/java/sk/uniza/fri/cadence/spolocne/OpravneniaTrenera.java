package sk.uniza.fri.cadence.spolocne;

import java.util.Optional;

/** Zistí, či smie prihlásený používateľ pracovať s údajmi iného cyklistu ako jeho tréner. */
public interface OpravneniaTrenera {

    record Opravnenie(String menoTrenera, boolean mozeUpravovat) {
    }

    Optional<Opravnenie> opravnenie(Long trenerId, Long cyklistaId);
}
