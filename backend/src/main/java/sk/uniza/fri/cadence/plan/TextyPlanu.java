package sk.uniza.fri.cadence.plan;

import java.util.Map;
import org.springframework.context.i18n.LocaleContextHolder;

/**
 * Texty plánu, ktoré server posiela von mimo webového klienta (odber kalendára .ics, export tréningu pre Zwift
 * a Garmin) – v slovenčine alebo angličtine. Webový klient si popisy prekladá sám (frontend/src/preklady/en.ts).
 */
public final class TextyPlanu {

    /** Popisy jednotiek, ktoré vytvára periodizácia; popis upravený cyklistom ostáva v pôvodnom znení. */
    private static final Map<String, String> POPISY_EN = Map.ofEntries(
        Map.entry("Aktivácia pred pretekmi, 3 × 1 min", "Pre-race activation, 3 × 1 min"),
        Map.entry("Regeneračná jazda po pretekoch", "Post-race recovery ride"),
        Map.entry("Dlhá vytrvalostná jazda v Z2", "Long endurance ride in Z2"),
        Map.entry("Tempo 2 × 20 min v Z3", "Tempo 2 × 20 min in Z3"),
        Map.entry("Silová vytrvalosť – nízka kadencia do kopca", "Strength endurance – low cadence uphill"),
        Map.entry("Vytrvalostná jazda v Z2", "Endurance ride in Z2"),
        Map.entry("Dlhá jazda s tempovými úsekmi", "Long ride with tempo sections"),
        Map.entry("Intervaly 4 × 8 min (sweet spot)", "Intervals 4 × 8 min (sweet spot)"),
        Map.entry("Intervaly 3 × 10 min (prah)", "Intervals 3 × 10 min (threshold)"),
        Map.entry("Regeneračná jazda v Z1", "Recovery ride in Z1"),
        Map.entry("Vytrvalosť so 3 × 5 min v pretekovom tempe", "Endurance with 3 × 5 min at race pace"),
        Map.entry("Intervaly 5 × 3 min (VO2max)", "Intervals 5 × 3 min (VO2max)"),
        Map.entry(Nedostupnost.POPIS_NAVRATU, "Return to training – easy ride in Z2"),
        Map.entry("Voľná vytrvalostná jazda", "Easy endurance ride"));

    private TextyPlanu() {
    }

    /** Angličtina podľa hlavičky Accept-Language aktuálnej požiadavky. */
    public static boolean poAnglicky() {
        return "en".equals(LocaleContextHolder.getLocale().getLanguage());
    }

    public static String popis(String popis, boolean en) {
        return en ? POPISY_EN.getOrDefault(popis, popis) : popis;
    }

    public static String typ(TypJednotky t, boolean en) {
        return switch (t) {
            case VYTRVALOST -> en ? "Endurance" : "Vytrvalosť";
            case DLHA_JAZDA -> en ? "Long ride" : "Dlhá jazda";
            case TEMPO -> "Tempo";
            case INTERVALY -> en ? "Intervals" : "Intervaly";
            case SILA -> en ? "Strength" : "Sila";
            case REGENERACIA -> en ? "Recovery" : "Regenerácia";
            case AKTIVACIA -> en ? "Activation" : "Aktivácia";
            case PRETEKY -> en ? "Race" : "Preteky";
        };
    }

    public static String stav(StavJednotky s, boolean en) {
        return switch (s) {
            case NAPLANOVANA -> en ? "planned" : "naplánovaná";
            case UPRAVENA -> en ? "adjusted to training load" : "upravená podľa záťaže";
            case ABSOLVOVANA, VYHODNOTENA -> en ? "completed" : "absolvovaná";
            case CIASTOCNE -> en ? "partially completed" : "čiastočne absolvovaná";
            case VYNECHANA -> en ? "missed" : "vynechaná";
            case ZRUSENA -> en ? "cancelled" : "zrušená";
        };
    }
}
