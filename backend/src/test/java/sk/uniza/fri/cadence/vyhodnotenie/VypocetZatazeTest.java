package sk.uniza.fri.cadence.vyhodnotenie;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import sk.uniza.fri.cadence.evidencia.DruhSportu;
import sk.uniza.fri.cadence.plan.TypJednotky;
import sk.uniza.fri.cadence.profil.VykonnostnyProfil;

/** Výpočet TSS, kondície (CTL), únavy (ATL) a formy (TSB) a pravidlo úpravy plánu. */
class VypocetZatazeTest {

    private final VyhodnotenieZatazeService sluzba = new VyhodnotenieZatazeService(null, null, null, null, null);

    @Test
    void hodinaNaUrovniFtpJe100Tss() {
        assertThat(sluzba.vypocitajTSS(3600, 250, 250)).isEqualTo(100.0);
    }

    @Test
    void tssRastieSoStvorcomIntenzity() {
        // IF = 0,8 → TSS = 1 h · 0,8² · 100 = 64
        assertThat(sluzba.vypocitajTSS(3600, 200, 250)).isEqualTo(64.0);
        assertThat(sluzba.vypocitajTSS(7200, 200, 250)).isEqualTo(128.0);
    }

    @Test
    void odhadZRpe() {
        assertThat(sluzba.odhadniTSS(3600, 4)).isEqualTo(42.3);
        assertThat(sluzba.odhadniTSS(3600, 10)).isGreaterThan(sluzba.odhadniTSS(3600, 9));
    }

    @Test
    void inySportPocitaZatazBezVykonu() {
        VykonnostnyProfil p = new VykonnostnyProfil(1L);
        p.aktualizuj(250, 188, 52);
        // beh s Stryd výkonom: cyklistické FTP sa nepoužije, TSS sa vypočíta z tepu rovnako ako pri jazde bez wattmetra
        assertThat(sluzba.tssAktivity(3600, 300, 150, null, p, DruhSportu.BEH))
            .isEqualTo(sluzba.tssAktivity(3600, null, 150, null, p, DruhSportu.CYKLISTIKA));
        // bez výkonu, tepu aj RPE: predpokladaná intenzita športu (posilňovňa IF 0,60 → 36 TSS/h, beh 0,75 → 56,3)
        assertThat(sluzba.tssAktivity(3600, null, null, null, p, DruhSportu.POSILNOVNA)).isEqualTo(36.0);
        assertThat(sluzba.tssAktivity(3600, null, null, null, p, DruhSportu.BEH)).isEqualTo(56.3);
        assertThat(sluzba.tssAktivity(3600, null, null, null, p, DruhSportu.CYKLISTIKA)).isEqualTo(42.3);
    }

    @Test
    void prahovyTepZProfiluAPrednostRpeMimoBicykla() {
        VykonnostnyProfil p = new VykonnostnyProfil(1L);
        p.aktualizuj(250, 190, 50);
        assertThat(p.odhadPrahovehoTepu()).isEqualTo(171); // bez prahu 90 % max. tepu
        double sOdhadom = sluzba.tssAktivity(3600, null, 160, null, p, DruhSportu.CYKLISTIKA);
        p.aktualizuj(250, 190, 50, 176);
        assertThat(p.odhadPrahovehoTepu()).isEqualTo(176);
        // vyšší prah → rovnaký tep je relatívne ľahší: (160−50)/(176−50) = 0,873 → 76,2 TSS
        assertThat(sluzba.tssAktivity(3600, null, 160, null, p, DruhSportu.CYKLISTIKA)).isEqualTo(76.2).isLessThan(sOdhadom);
        // posilňovňa: zadané RPE má prednosť pred tepom; pri jazde tep pred RPE
        assertThat(sluzba.tssAktivity(3600, null, 160, 5, p, DruhSportu.POSILNOVNA)).isEqualTo(sluzba.odhadniTSS(3600, 5));
        assertThat(sluzba.tssAktivity(3600, null, 160, 5, p, DruhSportu.CYKLISTIKA)).isEqualTo(76.2);
    }

    @Test
    void ctlAAtlSuExponencialnePriemery() {
        StatistikaVykonnosti s = new StatistikaVykonnosti(1L, LocalDate.of(2027, 1, 1));
        s.aktualizuj(0, 0, 100, VyhodnotenieZatazeService.K_CTL, VyhodnotenieZatazeService.K_ATL);
        assertThat(s.getCtl()).isEqualTo(2.38);
        assertThat(s.getAtl()).isEqualTo(14.29);
        assertThat(s.getForma()).isEqualTo(-11.9);
    }

    @Test
    void priKonstantnejZatazikondiciaKonvergujeKDennemuTss() {
        double ctl = 0;
        double atl = 0;
        for (int i = 0; i < 365; i++) {
            StatistikaVykonnosti s = new StatistikaVykonnosti(1L, LocalDate.of(2027, 1, 1).plusDays(i));
            s.aktualizuj(ctl, atl, 60, 42, 7);
            ctl = s.getCtl();
            atl = s.getAtl();
        }
        assertThat(ctl).isCloseTo(60, within(0.5));
        assertThat(atl).isCloseTo(60, within(0.1));
    }

    @Test
    void pruznePrisposobeniePodlaBilancie7DniAFormy() {
        // v rámci ±20 % plánu sa nič nemení
        assertThat(VyhodnotenieZatazeService.faktorPrisposobenia(400, 450, -5)).isEqualTo(1.0);
        assertThat(VyhodnotenieZatazeService.faktorPrisposobenia(400, 340, -5)).isEqualTo(1.0);
        // o 30 % viac (napr. posilňovňa a beh navyše) → ľahšie o 15 %; o 100 % viac → najviac na 0,85
        assertThat(VyhodnotenieZatazeService.faktorPrisposobenia(400, 520, -15)).isEqualTo(0.85);
        assertThat(VyhodnotenieZatazeService.faktorPrisposobenia(400, 500, -15)).isEqualTo(0.88);
        assertThat(VyhodnotenieZatazeService.faktorPrisposobenia(400, 800, -20)).isEqualTo(0.85);
        // menej a oddýchnutý → mierne náročnejšie (najviac +8 %); menej, ale unavený → bez zvýšenia
        assertThat(VyhodnotenieZatazeService.faktorPrisposobenia(400, 280, 5)).isEqualTo(1.08);
        assertThat(VyhodnotenieZatazeService.faktorPrisposobenia(400, 300, 5)).isEqualTo(1.06);
        assertThat(VyhodnotenieZatazeService.faktorPrisposobenia(400, 280, -15)).isEqualTo(1.0);
        // veľká únava má prednosť pred bilanciou
        assertThat(VyhodnotenieZatazeService.faktorPrisposobenia(400, 300, -35)).isEqualTo(0.85);
        // bez plánu len podľa únavy
        assertThat(VyhodnotenieZatazeService.faktorPrisposobenia(0, 300, -5)).isEqualTo(1.0);
    }

    @Test
    void faktorPodlaTypuJednotky() {
        assertThat(VyhodnotenieZatazeService.faktorJednotky(0.85, TypJednotky.INTERVALY)).isEqualTo(0.85);
        assertThat(VyhodnotenieZatazeService.faktorJednotky(0.85, TypJednotky.VYTRVALOST)).isEqualTo(0.93);
        assertThat(VyhodnotenieZatazeService.faktorJednotky(1.08, TypJednotky.REGENERACIA)).isEqualTo(1.0);
        assertThat(VyhodnotenieZatazeService.faktorJednotky(0.85, TypJednotky.PRETEKY)).isEqualTo(1.0);
        assertThat(VyhodnotenieZatazeService.faktorJednotky(0.85, TypJednotky.AKTIVACIA)).isEqualTo(1.0);
    }
}
