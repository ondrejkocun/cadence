package sk.uniza.fri.cadence.plan;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import sk.uniza.fri.cadence.sezona.Disciplina;
import sk.uniza.fri.cadence.sezona.Preteky;
import sk.uniza.fri.cadence.sezona.PrioritaPretekov;

/**
 * Algoritmus periodizácie (UC09). Spätne od každých cieľových pretekov vytvorí fázy:
 * základné obdobie → budovanie (max. 8 týždňov) → vrchol (2 týždne pred A-pretekmi), po pretekoch 1 týždeň regenerácie.
 * Jednotky sa rozložia do dní podľa časovej dostupnosti cyklistu; každý 4. týždeň je odľahčený (cyklus 3 : 1).
 */
final class Periodizacia {

    static final int DLZKA_VRCHOLU_A = 14;
    static final int DLZKA_VRCHOLU_B = 7;
    static final int MAX_BUDOVANIE = 56;
    static final int DLZKA_REGENERACIE = 7;

    /** Predvolená dostupnosť, ak ju cyklista nezadal (len pre testy a ukážku – UC08 ju vyžaduje). */
    static final Map<DayOfWeek, Integer> PREDVOLENA = Map.of(
        DayOfWeek.TUESDAY, 75, DayOfWeek.THURSDAY, 75, DayOfWeek.SATURDAY, 180, DayOfWeek.SUNDAY, 120);

    private Periodizacia() {
    }

    static List<TreningoveObdobie> rozdel(TreningovyPlan plan, LocalDate od, LocalDate koniec, List<Preteky> vsetkyPreteky,
                                          Map<DayOfWeek, Integer> dostupnost) {
        Map<DayOfWeek, Integer> dni = dostupnost == null || dostupnost.isEmpty() ? PREDVOLENA : dostupnost;
        List<Preteky> preteky = vsetkyPreteky.stream()
            .filter(p -> !p.getDatum().isBefore(od) && !p.getDatum().isAfter(koniec))
            .sorted(Comparator.comparing(Preteky::getDatum)).toList();
        List<Preteky> ciele = preteky.stream().filter(p -> p.getPriorita() == PrioritaPretekov.A).toList();
        if (ciele.isEmpty()) {
            ciele = preteky.stream().filter(p -> p.getPriorita() == PrioritaPretekov.B).toList();
        }

        List<TreningoveObdobie> obdobia = new ArrayList<>();
        LocalDate kurzor = od;
        for (int i = 0; i < ciele.size(); i++) {
            Preteky ciel = ciele.get(i);
            if (ciel.getDatum().isBefore(kurzor)) {
                continue;
            }
            int dlzka = (int) ChronoUnit.DAYS.between(kurzor, ciel.getDatum()) + 1;
            int vrchol = Math.min(dlzka, ciel.getPriorita() == PrioritaPretekov.A ? DLZKA_VRCHOLU_A : DLZKA_VRCHOLU_B);
            int budovanie = Math.min(dlzka - vrchol, MAX_BUDOVANIE);
            int zakladne = dlzka - vrchol - budovanie;
            if (zakladne > 0 && zakladne < 14) {
                budovanie += zakladne;
                zakladne = 0;
            }
            kurzor = pridaj(obdobia, plan, TypObdobia.ZAKLADNE, kurzor, zakladne, ciel);
            kurzor = pridaj(obdobia, plan, TypObdobia.BUDOVANIE, kurzor, budovanie, ciel);
            kurzor = pridaj(obdobia, plan, TypObdobia.VRCHOL, kurzor, vrchol, ciel);

            LocalDate dalsi = i + 1 < ciele.size() ? ciele.get(i + 1).getDatum() : null;
            LocalDate koniecRegeneracie = kurzor.plusDays(DLZKA_REGENERACIE - 1);
            if (koniecRegeneracie.isAfter(koniec)) {
                koniecRegeneracie = koniec;
            }
            if (dalsi != null && !koniecRegeneracie.isBefore(dalsi.minusDays(3))) {
                koniecRegeneracie = dalsi.minusDays(4);
            }
            int regeneracia = (int) ChronoUnit.DAYS.between(kurzor, koniecRegeneracie) + 1;
            kurzor = pridaj(obdobia, plan, TypObdobia.REGENERACIA, kurzor, regeneracia, i + 1 < ciele.size() ? ciele.get(i + 1) : null);
        }
        int zvysok = (int) ChronoUnit.DAYS.between(kurzor, koniec) + 1;
        if (ciele.isEmpty() && zvysok > 0) {
            int zakladne = Math.max(1, (int) Math.round(zvysok * 0.4));
            kurzor = pridaj(obdobia, plan, TypObdobia.ZAKLADNE, kurzor, zakladne, null);
            zvysok = (int) ChronoUnit.DAYS.between(kurzor, koniec) + 1;
            pridaj(obdobia, plan, TypObdobia.BUDOVANIE, kurzor, zvysok, null);
        } else if (zvysok > 0) {
            pridaj(obdobia, plan, TypObdobia.ZAKLADNE, kurzor, zvysok, null);
        }

        Map<LocalDate, Preteky> pretekyPodlaDna = preteky.stream()
            .collect(Collectors.toMap(Preteky::getDatum, Function.identity(), (a, b) -> a.getPriorita().compareTo(b.getPriorita()) <= 0 ? a : b));
        obdobia.forEach(o -> vytvorJednotky(o, dni, pretekyPodlaDna));
        return obdobia;
    }

    private static LocalDate pridaj(List<TreningoveObdobie> obdobia, TreningovyPlan plan, TypObdobia typ, LocalDate od,
                                    int dni, Preteky ciel) {
        if (dni <= 0) {
            return od;
        }
        LocalDate doDna = od.plusDays(dni - 1);
        obdobia.add(new TreningoveObdobie(plan, typ, od, doDna, ciel == null ? null : ciel.getId()));
        return doDna.plusDays(1);
    }

    /** Rozloží tréningy do dní obdobia. */
    static void vytvorJednotky(TreningoveObdobie o, Map<DayOfWeek, Integer> dostupnost, Map<LocalDate, Preteky> preteky) {
        Map<DayOfWeek, Integer> poradie = poradieDni(dostupnost);
        for (LocalDate d = o.getDatumOd(); !d.isAfter(o.getDatumDo()); d = d.plusDays(1)) {
            Preteky p = preteky.get(d);
            if (p != null) {
                int trvanie = trvaniePretekov(p);
                o.pridajJednotku(d, TypJednotky.PRETEKY, p.getNazov() + " (" + p.getPriorita() + ")", trvanie, intenzitaPretekov(p));
                continue;
            }
            int dostupne = dostupnost.getOrDefault(d.getDayOfWeek(), 0);
            if (dostupne < 30) {
                continue;
            }
            Preteky zajtra = preteky.get(d.plusDays(1));
            if (zajtra != null && zajtra.getPriorita() != PrioritaPretekov.C) {
                o.pridajJednotku(d, TypJednotky.AKTIVACIA, "Aktivácia pred pretekmi, 3 × 1 min", Math.min(dostupne, 45), 0.72);
                continue;
            }
            Preteky vcera = preteky.get(d.minusDays(1));
            if (vcera != null && vcera.getPriorita() != PrioritaPretekov.C) {
                o.pridajJednotku(d, TypJednotky.REGENERACIA, "Regeneračná jazda po pretekoch", Math.min(dostupne, 45), 0.55);
                continue;
            }
            int tyzden = (int) (ChronoUnit.DAYS.between(o.getDatumOd(), d) / 7);
            pridajPodlaSablony(o, d, poradie.get(d.getDayOfWeek()), dostupne, tyzden);
        }
    }

    private static void pridajPodlaSablony(TreningoveObdobie o, LocalDate d, int rank, int dostupne, int tyzden) {
        boolean odlahceny = (o.getTyp() == TypObdobia.ZAKLADNE || o.getTyp() == TypObdobia.BUDOVANIE) && tyzden % 4 == 3;
        double faktor = odlahceny ? 0.6 : 0.9 + 0.05 * (tyzden % 4);
        switch (o.getTyp()) {
            case ZAKLADNE -> {
                if (rank == 0) {
                    pridaj(o, d, TypJednotky.DLHA_JAZDA, "Dlhá vytrvalostná jazda v Z2", dostupne, 240, faktor, 0.68);
                } else if (rank == 1 && !odlahceny) {
                    pridaj(o, d, TypJednotky.TEMPO, "Tempo 2 × 20 min v Z3", dostupne, 90, faktor, 0.78);
                } else if (rank == 2 && !odlahceny) {
                    pridaj(o, d, TypJednotky.SILA, "Silová vytrvalosť – nízka kadencia do kopca", dostupne, 75, faktor, 0.74);
                } else {
                    pridaj(o, d, TypJednotky.VYTRVALOST, "Vytrvalostná jazda v Z2", dostupne, 90, faktor, 0.65);
                }
            }
            case BUDOVANIE -> {
                if (rank == 0) {
                    pridaj(o, d, TypJednotky.DLHA_JAZDA, "Dlhá jazda s tempovými úsekmi", dostupne, 240, faktor, 0.72);
                } else if (rank == 1 && !odlahceny) {
                    pridaj(o, d, TypJednotky.INTERVALY, "Intervaly 4 × 8 min (sweet spot)", dostupne, 90, faktor, 0.86);
                } else if (rank == 2 && !odlahceny) {
                    pridaj(o, d, TypJednotky.INTERVALY, "Intervaly 3 × 10 min (prah)", dostupne, 75, faktor, 0.88);
                } else if (rank >= 4) {
                    pridaj(o, d, TypJednotky.REGENERACIA, "Regeneračná jazda v Z1", dostupne, 45, 1.0, 0.55);
                } else {
                    pridaj(o, d, TypJednotky.VYTRVALOST, "Vytrvalostná jazda v Z2", dostupne, 75, faktor, 0.66);
                }
            }
            case VRCHOL -> {
                if (rank == 0) {
                    pridaj(o, d, TypJednotky.VYTRVALOST, "Vytrvalosť so 3 × 5 min v pretekovom tempe", dostupne, 120, 1.0, 0.70);
                } else if (rank == 1) {
                    pridaj(o, d, TypJednotky.INTERVALY, "Intervaly 5 × 3 min (VO2max)", dostupne, 60, 1.0, 0.85);
                } else {
                    pridaj(o, d, TypJednotky.REGENERACIA, "Regeneračná jazda v Z1", dostupne, 45, 1.0, 0.55);
                }
            }
            case REGENERACIA -> {
                if (rank == 0) {
                    pridaj(o, d, TypJednotky.VYTRVALOST, "Voľná vytrvalostná jazda", dostupne, 90, 1.0, 0.62);
                } else if (rank <= 2) {
                    pridaj(o, d, TypJednotky.REGENERACIA, "Regeneračná jazda v Z1", dostupne, 45, 1.0, 0.55);
                }
            }
        }
    }

    private static void pridaj(TreningoveObdobie o, LocalDate d, TypJednotky typ, String popis, int dostupne, int typicke,
                               double faktor, double intenzita) {
        int trvanie = (int) Math.round(Math.min(dostupne, typicke) * faktor / 5.0) * 5;
        o.pridajJednotku(d, typ, popis, Math.max(30, Math.min(trvanie, dostupne)), intenzita);
    }

    /** Poradie dní v týždni podľa dostupného času – najdlhší deň dostane dlhú jazdu, ďalšie kľúčové tréningy. */
    static Map<DayOfWeek, Integer> poradieDni(Map<DayOfWeek, Integer> dostupnost) {
        List<DayOfWeek> dni = dostupnost.entrySet().stream()
            .filter(e -> e.getValue() != null && e.getValue() >= 30)
            .sorted(Map.Entry.<DayOfWeek, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
            .map(Map.Entry::getKey).toList();
        Map<DayOfWeek, Integer> poradie = new EnumMap<>(DayOfWeek.class);
        for (int i = 0; i < dni.size(); i++) {
            poradie.put(dni.get(i), i);
        }
        return poradie;
    }

    static int trvaniePretekov(Preteky p) {
        if (p.getDlzkaKm() != null && p.getDlzkaKm() > 0) {
            double rychlost = switch (p.getDisciplina()) {
                case CASOVKA -> 38;
                case CESTA, KRITERIUM -> 34;
                case GRAVEL -> 24;
                case XCO, XCM, CX -> 17;
            };
            return Math.max(20, (int) Math.round(p.getDlzkaKm() / rychlost * 60 / 5.0) * 5);
        }
        return switch (p.getDisciplina()) {
            case CASOVKA -> 40;
            case KRITERIUM, CX -> 60;
            case XCO -> 90;
            case CESTA -> 180;
            case XCM -> 240;
            case GRAVEL -> 300;
        };
    }

    static double intenzitaPretekov(Preteky p) {
        double zaklad = switch (p.getDisciplina()) {
            case CASOVKA -> 1.00;
            case XCO, KRITERIUM, CX -> 0.95;
            case CESTA -> 0.85;
            case XCM -> 0.82;
            case GRAVEL -> 0.78;
        };
        return p.getDisciplina() == Disciplina.CASOVKA ? zaklad : Math.min(1.0, zaklad + (p.getNarocnost() - 3) * 0.01);
    }
}
