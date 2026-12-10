package sk.uniza.fri.cadence.evidencia;

/** Výsledok porovnania plánu a skutočnosti po zázname tréningu «dataType». */
public record VysledokVyhodnotenia(double skutocnyTSS, Double planovanyTSS, Double odchylkaPct, double formaTSB,
                                   int upravenychJednotiek) {
}
