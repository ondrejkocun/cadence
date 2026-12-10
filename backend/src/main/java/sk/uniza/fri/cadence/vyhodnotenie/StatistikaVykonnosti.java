package sk.uniza.fri.cadence.vyhodnotenie;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Denný stav kondície (CTL), únavy (ATL), objemu a plnenia plánu; forma TSB sa neukladá. */
@Entity
@Table(name = "statistika_vykonnosti")
public class StatistikaVykonnosti {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "cyklista_id")
    private Long cyklistaId;
    private LocalDate datum;
    private Double ctl;
    private Double atl;
    @Column(name = "tss_dna")
    private Double tssDna;
    @Column(name = "tyzdenny_tss")
    private Double tyzdennyTSS;
    @Column(name = "plnenie_planu_pct")
    private Double plneniePlanuPct;

    protected StatistikaVykonnosti() {
    }

    public StatistikaVykonnosti(Long cyklistaId, LocalDate datum) {
        this.cyklistaId = cyklistaId;
        this.datum = datum;
    }

    /** Počiatočný stav (napr. kondícia prenesená z minulej sezóny). */
    public static StatistikaVykonnosti pociatocna(Long cyklistaId, LocalDate datum, double ctl, double atl) {
        StatistikaVykonnosti s = new StatistikaVykonnosti(cyklistaId, datum);
        s.ctl = ctl;
        s.atl = atl;
        s.tssDna = 0.0;
        s.tyzdennyTSS = 0.0;
        return s;
    }

    /** CTL a ATL sú exponenciálne kĺzavé priemery denného TSS s konštantami k dní. */
    public void aktualizuj(double ctlVcera, double atlVcera, double tssDna, int kCtl, int kAtl) {
        this.tssDna = zaokruhli(tssDna, 1);
        this.ctl = zaokruhli(ctlVcera + (tssDna - ctlVcera) / kCtl, 2);
        this.atl = zaokruhli(atlVcera + (tssDna - atlVcera) / kAtl, 2);
    }

    public void nastavSuhrn(double tyzdennyTSS, Double plneniePlanuPct) {
        this.tyzdennyTSS = zaokruhli(tyzdennyTSS, 1);
        this.plneniePlanuPct = plneniePlanuPct == null ? null : zaokruhli(plneniePlanuPct, 2);
    }

    /** Forma TSB = CTL − ATL (odvodený atribút). */
    public double getForma() {
        return zaokruhli(ctl - atl, 1);
    }

    private static double zaokruhli(double h, int miesta) {
        double k = Math.pow(10, miesta);
        return Math.round(h * k) / k;
    }

    public Long getId() { return id; }
    public Long getCyklistaId() { return cyklistaId; }
    public LocalDate getDatum() { return datum; }
    public Double getCtl() { return ctl; }
    public Double getAtl() { return atl; }
    public Double getTssDna() { return tssDna; }
    public Double getTyzdennyTSS() { return tyzdennyTSS; }
    public Double getPlneniePlanuPct() { return plneniePlanuPct; }
}
