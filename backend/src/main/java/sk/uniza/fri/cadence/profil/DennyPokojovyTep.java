package sk.uniza.fri.cadence.profil;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Pokojový tep jedného dňa (denný súhrn z Garmin Connect). */
@Entity
@Table(name = "denny_pokojovy_tep")
public class DennyPokojovyTep {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "cyklista_id")
    private Long cyklistaId;
    private LocalDate datum;
    private Integer tep;

    protected DennyPokojovyTep() {
    }

    public DennyPokojovyTep(Long cyklistaId, LocalDate datum, int tep) {
        this.cyklistaId = cyklistaId;
        this.datum = datum;
        this.tep = tep;
    }

    public void setTep(int tep) {
        this.tep = tep;
    }

    public Long getCyklistaId() { return cyklistaId; }
    public LocalDate getDatum() { return datum; }
    public Integer getTep() { return tep; }
}
