package sk.uniza.fri.cadence.evidencia;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class VykonovaKrivkaTest {

    @Test
    void najlepsiePriemeryPreKazdeTrvanie() {
        int[] vykon = new int[1200];
        Arrays.fill(vykon, 200);
        Arrays.fill(vykon, 500, 505, 900);  // 5 s šprint
        assertThat(VykonovaKrivka.najlepsie(vykon)).containsExactly(900, 433, 317, 258, 212, 206, 203, 0);
    }

    @Test
    void zriedeniePriemeruje() {
        assertThat(ZaznamJazdyController.zriedene(new int[] {100, 200, 300, 400, 500}, 2)).containsExactly(150, 350, 500);
    }

    @Test
    void casVZonachIgnorujeVypadokTepu() {
        List<String> nazvy = List.of("A", "B");
        assertThat(ZaznamJazdyController.casVZonach(new int[] {0, 100, 150}, nazvy, List.of(0, 140), true))
            .extracting(ZaznamJazdyController.ZonaDTO::sekundy).containsExactly(1, 1);
        assertThat(ZaznamJazdyController.casVZonach(new int[] {0, 100, 150}, nazvy, List.of(0, 140), false))
            .extracting(ZaznamJazdyController.ZonaDTO::sekundy).containsExactly(2, 1);
    }
}
