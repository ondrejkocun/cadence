package sk.uniza.fri.cadence.profil;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Merateľný cieľ cyklistu s cieľovou hodnotou a termínom. */
@Entity
@Table(name = "treningovy_ciel")
public class TreningovyCiel {

    public enum Metrika { FTP, CTL, OBJEM_KM, UMIESTNENIE, INE }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "cyklista_id")
    private Long cyklistaId;
    private String popis;
    @Enumerated(EnumType.STRING)
    private Metrika metrika;
    @Column(name = "cielova_hodnota")
    private Double cielovaHodnota;
    private LocalDate termin;

    protected TreningovyCiel() {
    }

    public TreningovyCiel(Long cyklistaId, String popis, Metrika metrika, Double cielovaHodnota, LocalDate termin) {
        this.cyklistaId = cyklistaId;
        this.popis = popis;
        this.metrika = metrika;
        this.cielovaHodnota = cielovaHodnota;
        this.termin = termin;
    }

    /** Cieľ je splnený, ak aktuálna hodnota dosiahla cieľovú (pri umiestnení platí opak – menej je lepšie). */
    public boolean jeSplneny(Double aktualnaHodnota) {
        if (aktualnaHodnota == null) {
            return false;
        }
        return metrika == Metrika.UMIESTNENIE ? aktualnaHodnota <= cielovaHodnota : aktualnaHodnota >= cielovaHodnota;
    }

    public Long getId() { return id; }
    public Long getCyklistaId() { return cyklistaId; }
    public String getPopis() { return popis; }
    public Metrika getMetrika() { return metrika; }
    public Double getCielovaHodnota() { return cielovaHodnota; }
    public LocalDate getTermin() { return termin; }
}
