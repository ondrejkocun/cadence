package sk.uniza.fri.cadence.plan;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Pravidlo presunu vynechaného náročného tréningu (intervaly, tempo, sila, dlhá jazda): nahradí najbližšiu ľahkú
 * jednotku (vytrvalosť, regenerácia) v nasledujúcich {@value #DNI_DOPREDU} dňoch, ak
 * <ul>
 *   <li>je v ten deň jediným tréningom,</li>
 *   <li>deň pred ani po nej nie je iný náročný tréning (medzi tvrdými tréningmi ostane deň odpočinku),</li>
 *   <li>v ten deň ani 2 dni po ňom nie sú preteky ani aktivácia pred nimi.</li>
 * </ul>
 * Trvanie sa zmestí do časovej dostupnosti dňa. Presúva sa najviac raz – presunutý tréning sa už znova nepresúva.
 */
public final class PresunVynechaneho {

    static final int DNI_DOPREDU = 4;
    static final String ZNACKA = "presunuté z ";

    private PresunVynechaneho() {
    }

    public static boolean moznoPresunut(TreningovaJednotka j) {
        return j.getStav() == StavJednotky.VYNECHANA && j.getTyp().jeNarocna() && !j.getPopis().contains(ZNACKA);
    }

    /** Jednotka, ktorú vynechaný tréning nahradí; jednotky = plán okolo [dnes − 1, dnes + DNI_DOPREDU + 2]. */
    public static Optional<TreningovaJednotka> ciel(TreningovaJednotka vynechana, List<TreningovaJednotka> jednotky, LocalDate dnes) {
        if (!moznoPresunut(vynechana)) {
            return Optional.empty();
        }
        LocalDate od = dnes.isAfter(vynechana.getDatum()) ? dnes : vynechana.getDatum().plusDays(1);
        LocalDate po = vynechana.getDatum().plusDays(DNI_DOPREDU);
        return jednotky.stream()
            .filter(c -> c != vynechana && c.getStav().jeAktivna() && !c.isVlastna())
            .filter(c -> c.getTyp() == TypJednotky.VYTRVALOST || c.getTyp() == TypJednotky.REGENERACIA)
            .filter(c -> !c.getDatum().isBefore(od) && !c.getDatum().isAfter(po))
            .filter(c -> jednotky.stream().noneMatch(x -> x != c && x.getStav() != StavJednotky.ZRUSENA && x.getDatum().equals(c.getDatum())))
            .filter(c -> jednotky.stream().noneMatch(x -> x != vynechana && x.getStav() != StavJednotky.ZRUSENA
                && x.getTyp().jeNarocna() && Math.abs(x.getDatum().toEpochDay() - c.getDatum().toEpochDay()) == 1))
            .filter(c -> jednotky.stream().noneMatch(x -> x.getStav() != StavJednotky.ZRUSENA
                && (x.getTyp() == TypJednotky.PRETEKY || x.getTyp() == TypJednotky.AKTIVACIA)
                && !x.getDatum().isBefore(c.getDatum()) && !x.getDatum().isAfter(c.getDatum().plusDays(2))))
            .min(Comparator.comparing(TreningovaJednotka::getDatum));
    }

    /** Trvanie presunutého tréningu: pôvodné, najviac toľko, koľko má cyklista v ten deň času (aspoň ako ľahká jednotka). */
    public static int trvanie(TreningovaJednotka vynechana, TreningovaJednotka ciel, Map<DayOfWeek, Integer> dostupnost) {
        int moznost = Math.max(ciel.getPlanovaneTrvanieMin(), dostupnost.getOrDefault(ciel.getDatum().getDayOfWeek(), 0));
        return Math.min(vynechana.getPlanovaneTrvanieMin(), moznost);
    }
}
