package sk.uniza.fri.cadence.plan;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Obdobie bez tréningu (choroba, zranenie, dovolenka) vrátane oboch krajných dní. */
@Entity
@Table(name = "nedostupnost")
public class Nedostupnost {

    /** Popis ľahkej jazdy, ktorá v dňoch návratu nahradí pôvodný tréning. */
    static final String POPIS_NAVRATU = "Návrat do tréningu – ľahká jazda v Z2";
    static final double INTENZITA_NAVRATU = 0.60;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "cyklista_id")
    private Long cyklistaId;
    @Column(name = "datum_od")
    private LocalDate datumOd;
    @Column(name = "datum_do")
    private LocalDate datumDo;
    @Enumerated(EnumType.STRING)
    private DruhNedostupnosti druh;
    private String poznamka;

    protected Nedostupnost() {
    }

    public Nedostupnost(Long cyklistaId, LocalDate datumOd, LocalDate datumDo, DruhNedostupnosti druh, String poznamka) {
        this.cyklistaId = cyklistaId;
        uprav(datumOd, datumDo, druh, poznamka);
    }

    public void uprav(LocalDate datumOd, LocalDate datumDo, DruhNedostupnosti druh, String poznamka) {
        this.datumOd = datumOd;
        this.datumDo = datumDo;
        this.druh = druh;
        this.poznamka = poznamka;
    }

    boolean obsahuje(LocalDate d) {
        return !d.isBefore(datumOd) && !d.isAfter(datumDo);
    }

    int dlzka() {
        return (int) (datumDo.toEpochDay() - datumOd.toEpochDay()) + 1;
    }

    /** Podiel pôvodného trvania v deň návratu (rastie od 60 % po 90 %); prázdne mimo dní návratu. */
    Optional<Double> podielNavratu(LocalDate d) {
        int dni = druh.dniNavratu(dlzka());
        long poradie = d.toEpochDay() - datumDo.toEpochDay(); // 1 = prvý deň po výpadku
        return poradie < 1 || poradie > dni ? Optional.empty() : Optional.of(0.6 + 0.3 * (poradie - 1) / Math.max(1, dni - 1));
    }

    /**
     * Upraví čerstvo vytvorené obdobia plánu: v dňoch výpadku nie sú tréningy a v dňoch návratu sú len ľahké.
     * Preteky ostávajú – o štarte rozhoduje cyklista.
     */
    static void uplatni(List<TreningoveObdobie> obdobia, List<Nedostupnost> vypadky) {
        if (vypadky.isEmpty()) {
            return;
        }
        for (TreningoveObdobie o : obdobia) {
            o.getJednotky().removeIf(j -> j.getTyp() != TypJednotky.PRETEKY && vypadky.stream().anyMatch(v -> v.obsahuje(j.getDatum())));
            for (TreningovaJednotka j : o.getJednotky()) {
                if (j.getTyp() == TypJednotky.PRETEKY || j.getTyp() == TypJednotky.AKTIVACIA || j.getTyp() == TypJednotky.REGENERACIA) {
                    continue;
                }
                vypadky.stream().map(v -> v.podielNavratu(j.getDatum())).flatMap(Optional::stream).min(Double::compare)
                    .ifPresent(podiel -> {
                        // dlhá jazda sa skracuje z bežného tréningu, nie z niekoľkých hodín
                        int zaklad = Math.min(90, j.getPlanovaneTrvanieMin());
                        j.nahrad(TypJednotky.VYTRVALOST, POPIS_NAVRATU, Math.max(30, (int) Math.round(zaklad * podiel / 5) * 5), INTENZITA_NAVRATU);
                    });
            }
        }
    }

    public Long getId() { return id; }
    public Long getCyklistaId() { return cyklistaId; }
    public LocalDate getDatumOd() { return datumOd; }
    public LocalDate getDatumDo() { return datumDo; }
    public DruhNedostupnosti getDruh() { return druh; }
    public String getPoznamka() { return poznamka; }
}
