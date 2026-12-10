package sk.uniza.fri.cadence.plan;

import java.time.LocalDate;

/** Cyklista ručne upravil alebo zrušil tréning – plnenie plánu a štatistiky treba prepočítať od daného dňa. */
public record PlanZmenenyEvent(Long cyklistaId, LocalDate od) {
}
