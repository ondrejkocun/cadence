package sk.uniza.fri.cadence.plan;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.ArrayList;
import java.util.List;
import sk.uniza.fri.cadence.plan.StrukturaTreningu.Blok;
import sk.uniza.fri.cadence.plan.StrukturaTreningu.Intervaly;
import sk.uniza.fri.cadence.plan.StrukturaTreningu.Usek;

/**
 * Riadok šablóny: opakovania × (záťaž + oddych). Rozcvičenie a vyjazdenie menia výkon plynulo od 45 % FTP po zadanú hodnotu
 * a späť. Pri jednom opakovaní bez oddychu ide o ustálenú jazdu.
 */
public record UsekSablony(@NotNull Druh druh, @Min(1) @Max(50) int opakovania, @Min(10) @Max(36000) int trvanieS,
                          @Min(30) @Max(250) int vykonPct, @Min(0) @Max(3600) int oddychS, @Min(0) @Max(120) int oddychPct) {

    public enum Druh { ROZCVICENIE, JAZDA, INTERVALY, VYJAZDENIE }

    private static final ObjectMapper JSON = new ObjectMapper();

    int spoluS() {
        return druh == Druh.INTERVALY ? opakovania * (trvanieS + oddychS) : trvanieS;
    }

    static String doTextu(List<UsekSablony> useky) {
        try {
            return JSON.writeValueAsString(useky);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    static List<UsekSablony> zTextu(String text) {
        try {
            return JSON.readValue(text, new TypeReference<>() { });
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Poškodená štruktúra tréningu", e);
        }
    }

    static int trvanieMin(List<UsekSablony> useky) {
        return (int) Math.round(useky.stream().mapToInt(UsekSablony::spoluS).sum() / 60.0);
    }

    /** IF = normalizovaný výkon / FTP; NP je štvrtá odmocnina z priemeru štvrtých mocnín výkonu. */
    static double intenzita(List<UsekSablony> useky) {
        double sucet = 0;
        double cas = 0;
        for (UsekSablony u : useky) {
            if (u.druh == Druh.INTERVALY) {
                sucet += u.opakovania * (u.trvanieS * Math.pow(u.vykonPct / 100.0, 4) + u.oddychS * Math.pow(u.oddychPct / 100.0, 4));
            } else if (u.druh == Druh.JAZDA) {
                sucet += u.trvanieS * Math.pow(u.vykonPct / 100.0, 4);
            } else {
                for (int i = 0; i < 10; i++) { // plynulá zmena výkonu po desatinách úseku
                    sucet += u.trvanieS / 10.0 * Math.pow(0.45 + (u.vykonPct / 100.0 - 0.45) * (i + 0.5) / 10, 4);
                }
            }
            cas += u.spoluS();
        }
        return cas == 0 ? 0 : Math.round(Math.pow(sucet / cas, 0.25) * 100) / 100.0;
    }

    static List<Blok> bloky(List<UsekSablony> useky, double skala) {
        List<Blok> bloky = new ArrayList<>();
        for (UsekSablony u : useky) {
            double vykon = u.vykonPct / 100.0 * skala;
            switch (u.druh) {
                case ROZCVICENIE -> bloky.add(new Usek(StrukturaTreningu.Druh.ROZCVICENIE, u.trvanieS, 0.45, vykon, null));
                case VYJAZDENIE -> bloky.add(new Usek(StrukturaTreningu.Druh.VYJAZDENIE, u.trvanieS, vykon, 0.45, null));
                case JAZDA -> bloky.add(new Usek(StrukturaTreningu.Druh.JAZDA, u.trvanieS, vykon, vykon, null));
                case INTERVALY -> {
                    Usek zataz = new Usek(StrukturaTreningu.Druh.ZATAZ, u.trvanieS, vykon, vykon, null);
                    double oddych = Math.max(0.3, u.oddychPct / 100.0);
                    if (u.oddychS > 0) {
                        bloky.add(new Intervaly(u.opakovania, zataz, new Usek(StrukturaTreningu.Druh.ODDYCH, u.oddychS, oddych, oddych, null)));
                    } else { // intervaly bez oddychu sú súvislá jazda
                        bloky.add(new Usek(StrukturaTreningu.Druh.JAZDA, u.trvanieS * u.opakovania, vykon, vykon, null));
                    }
                }
            }
        }
        return bloky;
    }
}
