package sk.uniza.fri.cadence.plan;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Presun vynechaného kľúčového tréningu na najbližší vhodný deň. */
class PresunVynechanehoTest {

    private static final LocalDate UTOROK = LocalDate.of(2027, 1, 12);
    private TreningoveObdobie obdobie;
    private TreningovaJednotka intervaly;
    private final List<TreningovaJednotka> jednotky = new ArrayList<>();

    @BeforeEach
    void setUp() {
        obdobie = new TreningoveObdobie(new TreningovyPlan(1L), TypObdobia.BUDOVANIE, UTOROK.minusDays(10), UTOROK.plusDays(30), null);
        intervaly = pridaj(0, TypJednotky.INTERVALY, "Intervaly 5 × 5 min", 75, 0.85);
        pridaj(1, TypJednotky.REGENERACIA, "Regenerácia", 45, 0.55);   // streda – vo štvrtok je tempo
        pridaj(2, TypJednotky.TEMPO, "Tempo 2 × 20 min", 75, 0.80);    // štvrtok
        pridaj(4, TypJednotky.VYTRVALOST, "Vytrvalosť Z2", 60, 0.65);  // sobota – piatok voľno, v nedeľu ľahko
        pridaj(5, TypJednotky.VYTRVALOST, "Vytrvalosť Z2", 120, 0.65); // nedeľa
        intervaly.oznacVynechanu();
    }

    private TreningovaJednotka pridaj(int den, TypJednotky typ, String popis, int min, double intenzita) {
        TreningovaJednotka j = obdobie.pridajJednotku(UTOROK.plusDays(den), typ, popis, min, intenzita);
        jednotky.add(j);
        return j;
    }

    @Test
    void nahradiNajblizsiuLahkuJednotkuSVolnymSusedstvom() {
        assertThat(PresunVynechaneho.ciel(intervaly, jednotky, UTOROK.plusDays(1)))
            .hasValueSatisfying(c -> assertThat(c.getDatum()).isEqualTo(UTOROK.plusDays(4)));
    }

    @Test
    void nieTesnePredPretekmi() {
        pridaj(6, TypJednotky.PRETEKY, "Preteky", 90, 0.95); // pondelok – sobota je 2 dni pred pretekmi
        assertThat(PresunVynechaneho.ciel(intervaly, jednotky, UTOROK.plusDays(1))).isEmpty();
    }

    @Test
    void presunutyTreningSaUzNepresuvaALahkyNepresuvaVobec() {
        TreningovaJednotka ciel = PresunVynechaneho.ciel(intervaly, jednotky, UTOROK.plusDays(1)).orElseThrow();
        ciel.nahrad(TypJednotky.INTERVALY, "Intervaly 5 × 5 min (" + PresunVynechaneho.ZNACKA + "12. 1.)", 60, 0.85);
        ciel.oznacVynechanu();
        assertThat(PresunVynechaneho.moznoPresunut(ciel)).isFalse();
        TreningovaJednotka regeneracia = jednotky.get(1);
        regeneracia.oznacVynechanu();
        assertThat(PresunVynechaneho.moznoPresunut(regeneracia)).isFalse();
    }

    @Test
    void trvanieSaZmestiDoDostupnostiDna() {
        TreningovaJednotka sobota = jednotky.get(3);
        assertThat(PresunVynechaneho.trvanie(intervaly, sobota, Map.of(DayOfWeek.SATURDAY, 120))).isEqualTo(75);
        assertThat(PresunVynechaneho.trvanie(intervaly, sobota, Map.of(DayOfWeek.SATURDAY, 50))).isEqualTo(60);
        sobota.nahrad(TypJednotky.INTERVALY, "Intervaly", 60, 0.85);
        assertThat(sobota.getPlanovanyTSS()).isEqualTo(72.2);
        assertThat(sobota.getStav()).isEqualTo(StavJednotky.NAPLANOVANA);
    }
}
