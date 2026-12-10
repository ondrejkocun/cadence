package sk.uniza.fri.cadence.sezona;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Umiestnenie a čas cyklistu na absolvovaných pretekoch. */
@Entity
@Table(name = "vysledok_pretekov")
public class VysledokPretekov {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "preteky_id")
    private Long pretekyId;
    private Integer umiestnenie;
    @Column(name = "cas_s")
    private Integer casS;
    private String poznamka;

    protected VysledokPretekov() {
    }

    public VysledokPretekov(Long pretekyId) {
        this.pretekyId = pretekyId;
    }

    public void zapis(Integer umiestnenie, Integer casS, String poznamka) {
        this.umiestnenie = umiestnenie;
        this.casS = casS;
        this.poznamka = poznamka;
    }

    public boolean splnilCiel(int cieloveUmiestnenie) {
        return umiestnenie != null && umiestnenie <= cieloveUmiestnenie;
    }

    public Long getId() { return id; }
    public Long getPretekyId() { return pretekyId; }
    public Integer getUmiestnenie() { return umiestnenie; }
    public Integer getCasS() { return casS; }
    public String getPoznamka() { return poznamka; }
}
