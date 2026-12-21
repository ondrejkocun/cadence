package sk.uniza.fri.cadence.plan;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Fáza periodizácie s cieľovými pretekmi; obsahuje tréningové jednotky (kompozícia). */
@Entity
@Table(name = "treningove_obdobie")
public class TreningoveObdobie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "plan_id")
    private TreningovyPlan plan;
    @Column(name = "ciel_preteky_id")
    private Long cielPretekyId;
    @Enumerated(EnumType.STRING)
    private TypObdobia typ;
    @Column(name = "datum_od")
    private LocalDate datumOd;
    @Column(name = "datum_do")
    private LocalDate datumDo;
    @Column(name = "objem_hod_tyzden")
    private Double objemHodTyzden;
    @OneToMany(mappedBy = "obdobie", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("datum")
    private List<TreningovaJednotka> jednotky = new ArrayList<>();

    protected TreningoveObdobie() {
    }

    TreningoveObdobie(TreningovyPlan plan, TypObdobia typ, LocalDate datumOd, LocalDate datumDo, Long cielPretekyId) {
        this.plan = plan;
        this.typ = typ;
        this.datumOd = datumOd;
        this.datumDo = datumDo;
        this.cielPretekyId = cielPretekyId;
    }

    public TreningovaJednotka pridajJednotku(LocalDate datum, TypJednotky typ, String popis, int trvanieMin, double intenzitaIF) {
        TreningovaJednotka j = new TreningovaJednotka(this, datum, typ, popis, trvanieMin, intenzitaIF);
        jednotky.add(j);
        return j;
    }

    void prepocitajObjem() {
        long dni = datumDo.toEpochDay() - datumOd.toEpochDay() + 1;
        int minuty = jednotky.stream().filter(j -> j.getStav() != StavJednotky.ZRUSENA)
            .mapToInt(TreningovaJednotka::getPlanovaneTrvanieMin).sum();
        objemHodTyzden = TreningovaJednotka.zaokruhli(minuty / 60.0 / Math.max(1.0, dni / 7.0), 1);
    }

    /** Nasledujúce obdobie rovnakého typu a s rovnakým cieľom, ktoré začína hneď na druhý deň. */
    boolean nadvazuje(TreningoveObdobie dalsie) {
        return typ == dalsie.typ && java.util.Objects.equals(cielPretekyId, dalsie.cielPretekyId)
            && datumDo.plusDays(1).equals(dalsie.datumOd);
    }

    /** Prevezme jednotky nasledujúceho obdobia a predĺži sa o jeho trvanie. */
    void pripoj(TreningoveObdobie dalsie) {
        dalsie.jednotky.forEach(j -> j.priradObdobie(this));
        jednotky.addAll(dalsie.jednotky);
        dalsie.jednotky.clear();
        datumDo = dalsie.datumDo;
    }

    boolean obsahuje(LocalDate d) {
        return !d.isBefore(datumOd) && !d.isAfter(datumDo);
    }

    void skrat(LocalDate novyKoniec) {
        this.datumDo = novyKoniec;
    }

    public Long getId() { return id; }
    public TreningovyPlan getPlan() { return plan; }
    public Long getCielPretekyId() { return cielPretekyId; }
    public TypObdobia getTyp() { return typ; }
    public LocalDate getDatumOd() { return datumOd; }
    public LocalDate getDatumDo() { return datumDo; }
    public Double getObjemHodTyzden() { return objemHodTyzden; }
    public List<TreningovaJednotka> getJednotky() { return jednotky; }
}
