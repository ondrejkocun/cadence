package sk.uniza.fri.cadence.plan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Prechody stavového diagramu tréningovej jednotky. */
class TreningovaJednotkaTest {

    private TreningovaJednotka j;

    @BeforeEach
    void setUp() {
        TreningoveObdobie o = new TreningoveObdobie(new TreningovyPlan(1L), TypObdobia.ZAKLADNE, LocalDate.of(2027, 1, 1),
            LocalDate.of(2027, 1, 31), null);
        j = o.pridajJednotku(LocalDate.of(2027, 1, 12), TypJednotky.INTERVALY, "Intervaly 4 × 8 min", 60, 0.80);
    }

    @Test
    void planovanyTssZTrvaniaAIntenzity() {
        assertThat(j.getPlanovanyTSS()).isEqualTo(64.0);
        assertThat(j.getStav()).isEqualTo(StavJednotky.NAPLANOVANA);
    }

    @Test
    void absolvovanaPriAspon80PercentachPlanu() {
        j.oznacAbsolvovanu(52);
        assertThat(j.getStav()).isEqualTo(StavJednotky.ABSOLVOVANA);
        j.oznacVyhodnotenu();
        assertThat(j.getStav()).isEqualTo(StavJednotky.VYHODNOTENA);
        assertThat(j.jeSplnena()).isTrue();
    }

    @Test
    void ciastocnePodPrahom() {
        j.oznacAbsolvovanu(50);
        assertThat(j.getStav()).isEqualTo(StavJednotky.CIASTOCNE);
        assertThat(j.jeSplnena()).isFalse();
    }

    @Test
    void upravaIntenzityAObnovenie() {
        j.upravIntenzitu(0.9);
        assertThat(j.getStav()).isEqualTo(StavJednotky.UPRAVENA);
        assertThat(j.getIntenzitaIF()).isEqualTo(0.72);
        assertThat(j.getPovodnaIntenzitaIF()).isEqualTo(0.80);
        j.upravIntenzitu(0.9);
        assertThat(j.getPovodnaIntenzitaIF()).isEqualTo(0.80);
        j.obnovPovodny();
        assertThat(j.getStav()).isEqualTo(StavJednotky.NAPLANOVANA);
        assertThat(j.getIntenzitaIF()).isEqualTo(0.80);
        assertThat(j.getPlanovanyTSS()).isEqualTo(64.0);
    }

    @Test
    void prisposobenieSaNescitavaAFaktor1VratiPovodny() {
        assertThat(j.prisposob(0.9)).isTrue();
        assertThat(j.getIntenzitaIF()).isEqualTo(0.72);
        assertThat(j.prisposob(0.9)).isFalse(); // opakované vyhodnotenie nič nemení
        assertThat(j.getIntenzitaIF()).isEqualTo(0.72);
        assertThat(j.prisposob(1.05)).isTrue(); // od pôvodnej 0,80, nie od 0,72
        assertThat(j.getIntenzitaIF()).isEqualTo(0.84);
        assertThat(j.getPovodnaIntenzitaIF()).isEqualTo(0.80);
        assertThat(j.prisposob(1.0)).isTrue();
        assertThat(j.getStav()).isEqualTo(StavJednotky.NAPLANOVANA);
        assertThat(j.getIntenzitaIF()).isEqualTo(0.80);
        assertThat(j.getPlanovanyTSS()).isEqualTo(64.0);
        assertThat(j.prisposob(1.0)).isFalse();
    }

    @Test
    void vynechanuMoznoDodatocneZaznamenat() {
        j.oznacVynechanu();
        assertThat(j.getStav()).isEqualTo(StavJednotky.VYNECHANA);
        j.oznacAbsolvovanu(70);
        assertThat(j.getStav()).isEqualTo(StavJednotky.ABSOLVOVANA);
    }

    @Test
    void nepovolenePrechodyVyhodiaVynimku() {
        j.zrus();
        assertThatThrownBy(() -> j.oznacAbsolvovanu(60)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> j.presun(LocalDate.of(2027, 1, 14))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> j.oznacVyhodnotenu()).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void zmazanieAktivityVratiJednotkuDoStavuBezZaznamu() {
        j.oznacAbsolvovanu(60);
        j.oznacVyhodnotenu();
        j.odoberAktivitu(LocalDate.of(2027, 1, 10)); // tréning je ešte pred nami – znova naplánovaný
        assertThat(j.getStav()).isEqualTo(StavJednotky.NAPLANOVANA);
        assertThat(j.getSkutocnyTSS()).isNull();
        j.oznacAbsolvovanu(60);
        j.odoberAktivitu(LocalDate.of(2027, 1, 13)); // deň už prešiel – vynechaný
        assertThat(j.getStav()).isEqualTo(StavJednotky.VYNECHANA);
        assertThatThrownBy(() -> j.odoberAktivitu(LocalDate.of(2027, 1, 13))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rucneZrusenieAjVynechanehoTreningu() {
        j.oznacVynechanu();
        j.zrusRucne();
        assertThat(j.getStav()).isEqualTo(StavJednotky.ZRUSENA);
        assertThatThrownBy(() -> j.zrusRucne()).isInstanceOf(IllegalStateException.class);
    }
}
