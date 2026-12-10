package sk.uniza.fri.cadence.evidencia;

import java.time.LocalDate;

/** Pokojový tep dňa z denného súhrnu platformy (Garmin dailies). */
public record DennyTep(LocalDate datum, int tep) {

    public static boolean platny(Integer tep) {
        return tep != null && tep >= 25 && tep <= 120;
    }
}
