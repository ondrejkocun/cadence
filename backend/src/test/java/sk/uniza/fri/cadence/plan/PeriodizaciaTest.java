package sk.uniza.fri.cadence.plan;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import sk.uniza.fri.cadence.sezona.Disciplina;
import sk.uniza.fri.cadence.sezona.Preteky;
import sk.uniza.fri.cadence.sezona.PrioritaPretekov;

/** Algoritmus periodizácie (UC08) – fázy smerujú k pretekom s prioritou A a rešpektujú časovú dostupnosť. */
class PeriodizaciaTest {

    private static final LocalDate OD = LocalDate.of(2026, 11, 2);
    private static final LocalDate KONIEC = LocalDate.of(2027, 9, 30);
    private static final LocalDate A_PRETEKY = LocalDate.of(2027, 6, 12);
    private static final Map<DayOfWeek, Integer> DOSTUPNOST = Map.of(
        DayOfWeek.TUESDAY, 60, DayOfWeek.THURSDAY, 75, DayOfWeek.SATURDAY, 180, DayOfWeek.SUNDAY, 120);

    private static Preteky preteky(long id, LocalDate datum, PrioritaPretekov priorita) {
        Preteky p = new Preteky(1L, "Preteky " + id, datum, Disciplina.CESTA, 4, priorita, 120.0);
        ReflectionTestUtils.setField(p, "id", id);
        return p;
    }

    private static TreningovyPlan plan(List<Preteky> preteky) {
        TreningovyPlan plan = new TreningovyPlan(1L);
        plan.vytvorPeriodizaciu(OD, KONIEC, preteky, DOSTUPNOST);
        return plan;
    }

    @Test
    void fazySmerujuKHlavnymPretekom() {
        TreningovyPlan plan = plan(List.of(preteky(1, A_PRETEKY, PrioritaPretekov.A)));
        List<TypObdobia> typy = plan.getObdobia().stream().map(TreningoveObdobie::getTyp).toList();

        assertThat(typy).containsExactly(TypObdobia.ZAKLADNE, TypObdobia.BUDOVANIE, TypObdobia.VRCHOL, TypObdobia.REGENERACIA,
            TypObdobia.ZAKLADNE);
        TreningoveObdobie vrchol = plan.getObdobia().get(2);
        assertThat(vrchol.getDatumDo()).isEqualTo(A_PRETEKY);
        assertThat(vrchol.getDatumOd()).isEqualTo(A_PRETEKY.minusDays(13));
        assertThat(vrchol.getCielPretekyId()).isEqualTo(1L);
        assertThat(plan.getObdobia().get(1).getDatumOd()).isEqualTo(A_PRETEKY.minusDays(13 + 56));
    }

    @Test
    void obdobiaNaSebaNadvazujuBezMedzier() {
        TreningovyPlan plan = plan(List.of(preteky(1, A_PRETEKY, PrioritaPretekov.A),
            preteky(2, LocalDate.of(2027, 8, 21), PrioritaPretekov.A)));
        List<TreningoveObdobie> o = plan.getObdobia();
        assertThat(o.get(0).getDatumOd()).isEqualTo(OD);
        assertThat(o.get(o.size() - 1).getDatumDo()).isEqualTo(KONIEC);
        for (int i = 1; i < o.size(); i++) {
            assertThat(o.get(i).getDatumOd()).isEqualTo(o.get(i - 1).getDatumDo().plusDays(1));
        }
    }

    @Test
    void jednotkyRespektujuCasovuDostupnost() {
        TreningovyPlan plan = plan(List.of(preteky(1, A_PRETEKY, PrioritaPretekov.A)));
        List<TreningovaJednotka> jednotky = plan.getObdobia().stream().flatMap(o -> o.getJednotky().stream()).toList();

        assertThat(jednotky).isNotEmpty();
        assertThat(jednotky).filteredOn(j -> j.getTyp() != TypJednotky.PRETEKY).allSatisfy(j -> {
            assertThat(DOSTUPNOST).containsKey(j.getDatum().getDayOfWeek());
            assertThat(j.getPlanovaneTrvanieMin()).isLessThanOrEqualTo(DOSTUPNOST.get(j.getDatum().getDayOfWeek()));
            assertThat(j.getStav()).isEqualTo(StavJednotky.NAPLANOVANA);
        });
    }

    @Test
    void denPretekovJePretekovaJednotkaSAktivaciouDenPred() {
        LocalDate nedela = LocalDate.of(2027, 6, 13); // sobota pred pretekmi má v dostupnosti 180 min
        TreningovyPlan plan = plan(List.of(preteky(1, nedela, PrioritaPretekov.A)));
        List<TreningovaJednotka> jednotky = plan.getObdobia().stream().flatMap(o -> o.getJednotky().stream()).toList();

        assertThat(jednotky).filteredOn(j -> j.getDatum().equals(nedela)).extracting(TreningovaJednotka::getTyp)
            .containsExactly(TypJednotky.PRETEKY);
        assertThat(jednotky).filteredOn(j -> j.getDatum().equals(nedela.minusDays(1))).extracting(TreningovaJednotka::getTyp)
            .containsExactly(TypJednotky.AKTIVACIA);
        // piatok pred sobotnými pretekmi nemá dostupný čas – aktivácia sa nenaplánuje
        assertThat(plan(List.of(preteky(1, A_PRETEKY, PrioritaPretekov.A))).getObdobia().stream().flatMap(o -> o.getJednotky().stream())
            .filter(j -> j.getDatum().equals(A_PRETEKY.minusDays(1)))).isEmpty();
    }

    @Test
    void bezAPretekovSaPlanujeNaBPreteky() {
        TreningovyPlan plan = plan(List.of(preteky(1, A_PRETEKY, PrioritaPretekov.B)));
        TreningoveObdobie vrchol = plan.getObdobia().stream().filter(o -> o.getTyp() == TypObdobia.VRCHOL).findFirst().orElseThrow();
        assertThat(vrchol.getDatumDo()).isEqualTo(A_PRETEKY);
        assertThat(vrchol.getDatumOd()).isEqualTo(A_PRETEKY.minusDays(6));
    }

    @Test
    void prepocetZachovaMinulostAZrusiBuduceJednotky() {
        TreningovyPlan plan = plan(List.of(preteky(1, A_PRETEKY, PrioritaPretekov.A)));
        LocalDate od = LocalDate.of(2027, 1, 13);
        TreningovaJednotka minula = plan.getObdobia().get(0).getJednotky().get(0);
        minula.oznacAbsolvovanu(minula.getPlanovanyTSS());
        int pocetObdobi = plan.getObdobia().size();

        plan.prepocitaj(od, KONIEC, List.of(preteky(1, A_PRETEKY, PrioritaPretekov.A)), DOSTUPNOST);

        assertThat(minula.getStav()).isEqualTo(StavJednotky.ABSOLVOVANA);
        assertThat(plan.getObdobia()).hasSize(pocetObdobi);
        assertThat(plan.getObdobia().get(0).getDatumOd()).isEqualTo(OD);
        assertThat(plan.getObdobia().get(0).getJednotky()).filteredOn(j -> !j.getDatum().isBefore(od))
            .filteredOn(j -> j.getStav() == StavJednotky.ZRUSENA).isNotEmpty();
        assertThat(plan.getObdobia().get(0).getJednotky()).filteredOn(j -> !j.getDatum().isBefore(od))
            .filteredOn(j -> j.getStav() == StavJednotky.NAPLANOVANA).isNotEmpty();
    }

    @Test
    void poVypadkuNasledujePostupnyNavrat() {
        LocalDate od = LocalDate.of(2027, 2, 1);
        LocalDate doDna = LocalDate.of(2027, 2, 7);
        TreningovyPlan plan = new TreningovyPlan(1L);
        plan.vytvorPeriodizaciu(OD, KONIEC, List.of(preteky(1, A_PRETEKY, PrioritaPretekov.A)), DOSTUPNOST,
            List.of(new Nedostupnost(1L, od, doDna, DruhNedostupnosti.CHOROBA, null)));
        List<TreningovaJednotka> jednotky = plan.getObdobia().stream().flatMap(o -> o.getJednotky().stream()).toList();

        assertThat(jednotky).noneMatch(j -> !j.getDatum().isBefore(od) && !j.getDatum().isAfter(doDna));
        List<TreningovaJednotka> navrat = jednotky.stream()
            .filter(j -> j.getDatum().isAfter(doDna) && !j.getDatum().isAfter(doDna.plusDays(7))).toList();
        assertThat(navrat).isNotEmpty().noneMatch(j -> j.getTyp().jeNarocna());
        assertThat(navrat).allMatch(j -> j.getIntenzitaIF() <= 0.60);
        assertThat(jednotky).anyMatch(j -> j.getDatum().isAfter(doDna.plusDays(7)) && j.getTyp().jeNarocna());
    }

    @Test
    void dlzkaNavratuPodlaDruhu() {
        assertThat(DruhNedostupnosti.CHOROBA.dniNavratu(1)).isEqualTo(3);
        assertThat(DruhNedostupnosti.CHOROBA.dniNavratu(30)).isEqualTo(10);
        assertThat(DruhNedostupnosti.ZRANENIE.dniNavratu(20)).isEqualTo(10);
        assertThat(DruhNedostupnosti.DOVOLENKA.dniNavratu(3)).isZero();
        assertThat(DruhNedostupnosti.DOVOLENKA.dniNavratu(14)).isEqualTo(3);
    }

    @Test
    void odlahcenyTyzdenMaNizsiuZataz() {
        TreningovyPlan plan = plan(List.of(preteky(1, A_PRETEKY, PrioritaPretekov.A)));
        List<PlanService.TyzdenDTO> tyzdne = PlanService.tyzdne(plan);
        // prvé štyri celé týždne základného obdobia: tretí je najťažší, štvrtý odľahčený
        assertThat(tyzdne.get(3).planovanyTSS()).isLessThan(tyzdne.get(2).planovanyTSS() * 0.75);
    }
}
