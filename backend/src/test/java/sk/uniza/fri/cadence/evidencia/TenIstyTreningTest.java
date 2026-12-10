package sk.uniza.fri.cadence.evidencia;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

/** Rozpoznanie toho istého tréningu z dvoch platforiem (Garmin aj Strava) podľa prekryvu času. */
class TenIstyTreningTest {

    private static final LocalDateTime START = LocalDateTime.of(2026, 11, 19, 15, 20, 47);

    private static TreningovaAktivita aktivita(LocalDateTime zaciatok, int trvanieS, int vzdialenostM) {
        return new TreningovaAktivita(1L, UdajeAktivity.suhrn(zaciatok, trvanieS, vzdialenostM, 0, null, 140, null),
            ZdrojAktivity.SYNCHRONIZACIA);
    }

    @Test
    void stravaCasVPohybeAGarminCelkovyCasJeTenIstyTrening() {
        TreningovaAktivita garmin = aktivita(START, 3 * 3600 + 12 * 60, 51_640);
        TreningovaAktivita strava = aktivita(START, 2 * 3600 + 51 * 60, 51_600); // bez prestávok
        assertThat(garmin.getHashZaznamu()).isNotEqualTo(strava.getHashZaznamu()); // odtlačok by ju nezachytil
        assertThat(strava.jeTenIstyTrening(garmin)).isTrue();
        assertThat(garmin.jeTenIstyTrening(strava)).isTrue();
    }

    @Test
    void mierneOdlisnyZaciatokJeStaleTenIstyTrening() {
        assertThat(aktivita(START, 3600, 30_000).jeTenIstyTrening(aktivita(START.plusSeconds(90), 3500, 29_800))).isTrue();
    }

    @Test
    void nadvazujuceTreningyNieSuDuplicita() {
        // rozklus 20 min a hneď potom posilňovňa – začiatky do 10 min, ale časy sa neprekrývajú
        TreningovaAktivita rozklus = aktivita(START, 8 * 60, 0);
        TreningovaAktivita posilnovna = aktivita(START.plusMinutes(9), 3600, 0);
        assertThat(rozklus.jeTenIstyTrening(posilnovna)).isFalse();
        // ráno a poobede
        assertThat(aktivita(START, 3600, 30_000).jeTenIstyTrening(aktivita(START.plusHours(5), 3600, 30_000))).isFalse();
        // začiatok o 15 min neskôr
        assertThat(aktivita(START, 7200, 60_000).jeTenIstyTrening(aktivita(START.plusMinutes(15), 7200, 60_000))).isFalse();
    }

    @Test
    void maximaZoZaznamu() {
        int[] vykon = new int[1500];
        int[] tep = new int[1500];
        for (int i = 0; i < vykon.length; i++) {
            vykon[i] = i < 1200 ? 250 : 150; // prvých 20 min 250 W
            tep[i] = i == 700 ? 230 : 140 + i / 100; // jeden výkyv snímača na 230
        }
        UdajeAktivity u = new UdajeAktivity(START, 1500, 12_000, 0, vykon, tep, null, null, null);
        assertThat(u.najlepsich20Minut()).isEqualTo(250);
        assertThat(u.maximalnyTep()).isEqualTo(154); // ojedinelý výkyv snímača (230) sa ignoruje
        // bez záznamu sa použije max. tep zo súhrnu platformy; krátka jazda nemá 20-min hodnotu
        UdajeAktivity suhrn = UdajeAktivity.suhrn(START, 900, 5000, 0, null, 150, "strava-1").sMaxTepom(181);
        assertThat(suhrn.maximalnyTep()).isEqualTo(181);
        assertThat(suhrn.najlepsich20Minut()).isNull();
        // pri behu sa výkon nepoužije, tep áno
        UdajeAktivity beh = new UdajeAktivity(START, 1500, 5000, 0, vykon, tep, null, null, null).sport(DruhSportu.BEH, "Beh");
        assertThat(beh.najlepsich20Minut()).isNull();
        assertThat(beh.maximalnyTep()).isEqualTo(154);
    }
}
