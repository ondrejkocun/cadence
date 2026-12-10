package sk.uniza.fri.cadence.sezona;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Podujatie s disciplínou, náročnosťou 1 – 5 a prioritou A/B/C. */
@Entity
@Table(name = "preteky")
public class Preteky {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "sezona_id")
    private Long sezonaId;
    private String nazov;
    private LocalDate datum;
    @Enumerated(EnumType.STRING)
    private Disciplina disciplina;
    private Integer narocnost;
    @Enumerated(EnumType.STRING)
    private PrioritaPretekov priorita;
    @Column(name = "dlzka_km")
    private Double dlzkaKm;

    protected Preteky() {
    }

    public Preteky(Long sezonaId, String nazov, LocalDate datum, Disciplina disciplina, int narocnost,
                   PrioritaPretekov priorita, Double dlzkaKm) {
        this.sezonaId = sezonaId;
        uprav(nazov, datum, disciplina, narocnost, priorita, dlzkaKm);
    }

    public final void uprav(String nazov, LocalDate datum, Disciplina disciplina, int narocnost,
                            PrioritaPretekov priorita, Double dlzkaKm) {
        this.nazov = nazov;
        this.datum = datum;
        this.disciplina = disciplina;
        this.narocnost = narocnost;
        this.priorita = priorita;
        this.dlzkaKm = dlzkaKm;
    }

    public void zmenTermin(LocalDate novyDatum) {
        this.datum = novyDatum;
    }

    public boolean jeHlavne() {
        return priorita == PrioritaPretekov.A;
    }

    public Long getId() { return id; }
    public Long getSezonaId() { return sezonaId; }
    public String getNazov() { return nazov; }
    public LocalDate getDatum() { return datum; }
    public Disciplina getDisciplina() { return disciplina; }
    public Integer getNarocnost() { return narocnost; }
    public PrioritaPretekov getPriorita() { return priorita; }
    public Double getDlzkaKm() { return dlzkaKm; }
}
