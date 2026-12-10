package sk.uniza.fri.cadence.plan;

/** Jednotka spolu s identifikátorom jej vlastníka – pre nočnú kontrolu vynechaných tréningov. */
public record JednotkaCyklistu(TreningovaJednotka jednotka, Long cyklistaId) {
}
