package sk.uniza.fri.cadence.vyhodnotenie;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import sk.uniza.fri.cadence.sezona.PrioritaPretekov;

/** Predikcia formy podľa plánu. */
class PredikciaFormyTest {

    private static final LocalDate DNES = LocalDate.of(2027, 3, 1);

    @Test
    void pokracujeRovnakymVypoctomAkoStatistiky() {
        StatistikaVykonnosti s = new StatistikaVykonnosti(1L, DNES);
        s.aktualizuj(60, 70, 100, 42, 7);
        PredikciaFormy.Bod b = PredikciaFormy.vypocitaj(60, 70, DNES, 100, Map.of(), 1, DNES).get(0);
        assertThat(b.ctl()).isCloseTo(s.getCtl(), within(0.06));
        assertThat(b.atl()).isCloseTo(s.getAtl(), within(0.06));
    }

    @Test
    void odlahceniePredPretekmiZvysiFormu() {
        Map<LocalDate, Double> plan = new HashMap<>();
        for (int i = 1; i <= 28; i++) {
            plan.put(DNES.plusDays(i), i <= 18 ? 90.0 : 30.0);
        }
        List<PredikciaFormy.Bod> body = PredikciaFormy.vypocitaj(70, 70, DNES, 90, plan, 1, DNES.plusDays(29));
        PredikciaFormy.Bod start = PredikciaFormy.naStarte(body, DNES.plusDays(29));
        assertThat(start.datum()).isEqualTo(DNES.plusDays(28));
        assertThat(start.tsb()).isGreaterThan(body.get(18).tsb());
        assertThat(PredikciaFormy.hodnotenie(start.tsb(), PrioritaPretekov.A)).isEqualTo(PredikciaFormy.Hodnotenie.IDEALNA);
    }

    @Test
    void nizsiePlnenieZnamenaNizsiuKondiciu() {
        Map<LocalDate, Double> plan = new HashMap<>();
        for (int i = 1; i <= 40; i++) {
            plan.put(DNES.plusDays(i), 80.0);
        }
        double plna = PredikciaFormy.vypocitaj(50, 50, DNES, 0, plan, 1, DNES.plusDays(40)).get(40).ctl();
        double polovicna = PredikciaFormy.vypocitaj(50, 50, DNES, 0, plan, 0.5, DNES.plusDays(40)).get(40).ctl();
        assertThat(polovicna).isLessThan(plna - 10);
    }

    @Test
    void hodnoteniePodlaPriority() {
        assertThat(PredikciaFormy.hodnotenie(0, PrioritaPretekov.A)).isEqualTo(PredikciaFormy.Hodnotenie.UNAVENY);
        assertThat(PredikciaFormy.hodnotenie(0, PrioritaPretekov.B)).isEqualTo(PredikciaFormy.Hodnotenie.IDEALNA);
        assertThat(PredikciaFormy.hodnotenie(30, PrioritaPretekov.A)).isEqualTo(PredikciaFormy.Hodnotenie.PRILIS_ODPOCINUTY);
        assertThat(PredikciaFormy.hodnotenie(-20, PrioritaPretekov.C)).isEqualTo(PredikciaFormy.Hodnotenie.BEZ_VYLADENIA);
    }
}
