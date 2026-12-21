package sk.uniza.fri.cadence.plan;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Štruktúra tréningu pre trenažér a cyklopočítač: rozcvičenie, ustálená jazda, intervaly a vyjazdenie s cieľovým
 * výkonom v podiele FTP. Intervaly sa čítajú z popisu jednotky („4 × 8 min“), ich intenzita z druhu tréningu
 * (sweet spot, prah, VO2max…). Ak plán jednotku po tréningoch pružne zľahčil alebo sťažil, výkon sa upraví v rovnakom
 * pomere. Súčet úsekov sa vždy rovná plánovanému trvaniu.
 */
public final class StrukturaTreningu {

    /** Druh úseku – pre Garmin intenzita kroku, pre Zwift typ prvku. */
    public enum Druh { ROZCVICENIE, JAZDA, ZATAZ, ODDYCH, VYJAZDENIE }

    /** Úsek so stálym (alebo pri rozcvičení a vyjazdení plynulo sa meniacim) výkonom; výkon je podiel FTP. */
    public record Usek(Druh druh, int trvanieS, double vykonOd, double vykonDo, Integer kadencia) implements Blok {
    }

    /** Opakované intervaly: záťaž a oddych sa striedajú {@code pocet}-krát. */
    public record Intervaly(int pocet, Usek zataz, Usek oddych) implements Blok {
    }

    public sealed interface Blok permits Usek, Intervaly {
        default int trvanieS() {
            return this instanceof Intervaly i ? i.pocet() * (i.zataz().trvanieS() + i.oddych().trvanieS()) : ((Usek) this).trvanieS();
        }
    }

    private static final Pattern INTERVALY = Pattern.compile("(\\d+)\\s*[×x]\\s*(\\d+)\\s*min");

    private StrukturaTreningu() {
    }

    public static List<Blok> zostav(TreningovaJednotka j) {
        if (j.getStruktura() != null) {
            return UsekSablony.bloky(UsekSablony.zTextu(j.getStruktura()), skala(j));
        }
        int spolu = Math.max(10, j.getPlanovaneTrvanieMin()) * 60;
        String popis = j.getPopis() == null ? "" : j.getPopis().toLowerCase(Locale.ROOT);
        double skala = skala(j);
        double zakladny = Math.min(0.75, switch (j.getTyp()) {
            case REGENERACIA -> 0.50;
            case DLHA_JAZDA -> 0.68;
            case AKTIVACIA -> 0.60;
            default -> 0.65;
        } * skala);

        // intervaly z popisu, inak podľa druhu tréningu
        int pocet = 0;
        int zatazS = 0;
        Matcher m = INTERVALY.matcher(popis);
        if (m.find()) {
            pocet = Integer.parseInt(m.group(1));
            zatazS = Integer.parseInt(m.group(2)) * 60;
        } else if (j.getTyp() == TypJednotky.SILA) {
            pocet = 4;
            zatazS = 8 * 60;
        } else if (j.getTyp() == TypJednotky.DLHA_JAZDA && popis.contains("tempov")) {
            pocet = 3;
            zatazS = 15 * 60;
        }
        double vykon = vykonIntervalu(j.getTyp(), popis) * skala;
        int oddychS = popis.contains("vo2") ? zatazS
            : popis.contains("aktiv") ? 2 * 60
            : j.getTyp() == TypJednotky.DLHA_JAZDA ? 10 * 60
            : Math.max(2 * 60, Math.min(5 * 60, zatazS / 2 / 60 * 60));
        Integer kadencia = j.getTyp() == TypJednotky.SILA ? 60 : null;

        int rozcvicenie = spolu >= 40 * 60 ? 10 * 60 : 5 * 60;
        int vyjazdenie = spolu >= 40 * 60 ? 10 * 60 : 5 * 60;
        while (pocet > 0 && rozcvicenie + vyjazdenie + pocet * (zatazS + oddychS) > spolu) {
            if (rozcvicenie > 5 * 60) {
                rozcvicenie = 5 * 60;
                vyjazdenie = 5 * 60;
            } else {
                pocet--;
            }
        }
        if (rozcvicenie + vyjazdenie > spolu) { // veľmi krátky tréning
            rozcvicenie = spolu / 4 / 60 * 60;
            vyjazdenie = rozcvicenie;
        }

        List<Blok> bloky = new ArrayList<>();
        bloky.add(new Usek(Druh.ROZCVICENIE, rozcvicenie, 0.45, zakladny + 0.05, null));
        int jazda = spolu - rozcvicenie - vyjazdenie - pocet * (zatazS + oddychS);
        if (pocet > 0) {
            int pred = jazda / 2 / 60 * 60;
            if (pred >= 60) {
                bloky.add(new Usek(Druh.JAZDA, pred, zakladny, zakladny, null));
            } else {
                pred = 0;
            }
            bloky.add(new Intervaly(pocet, new Usek(Druh.ZATAZ, zatazS, vykon, vykon, kadencia),
                new Usek(Druh.ODDYCH, oddychS, 0.50, 0.50, null)));
            jazda -= pred;
        }
        if (jazda >= 60) {
            bloky.add(new Usek(Druh.JAZDA, jazda, zakladny, zakladny, null));
        } else {
            vyjazdenie += jazda;
        }
        bloky.add(new Usek(Druh.VYJAZDENIE, vyjazdenie, zakladny, 0.45, null));
        return bloky;
    }

    /** Výkon v intervale ako podiel FTP podľa druhu tréningu. */
    static double vykonIntervalu(TypJednotky typ, String popis) {
        if (popis.contains("vo2")) {
            return 1.15;
        }
        if (popis.contains("aktiv")) {
            return 1.10;
        }
        if (popis.contains("prah")) {
            return 0.98;
        }
        if (popis.contains("pretekov")) {
            return 0.92;
        }
        if (popis.contains("sweet")) {
            return 0.90;
        }
        return switch (typ) {
            case TEMPO, DLHA_JAZDA -> 0.83;
            case SILA -> 0.80;
            case INTERVALY -> 0.95;
            default -> popis.contains("z3") ? 0.83 : 0.88;
        };
    }

    /** Pomer, v akom pružná úprava plánu zmenila intenzitu jednotky (obmedzený na 80–110 %). */
    static double skala(TreningovaJednotka j) {
        Double povodna = j.getPovodnaIntenzitaIF();
        if (povodna == null || povodna <= 0 || j.getIntenzitaIF() == null) {
            return 1.0;
        }
        return Math.max(0.8, Math.min(1.1, j.getIntenzitaIF() / povodna));
    }
}
