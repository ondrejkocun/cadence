package sk.uniza.fri.cadence.sezona;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import sk.uniza.fri.cadence.spolocne.NeplatnaPoziadavkaException;

/** Obdobie prípravy cyklistu; preteky sezóny sú samostatné podujatia (agregácia). */
@Entity
@Table(name = "cyklisticka_sezona")
public class CyklistickaSezona {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "cyklista_id")
    private Long cyklistaId;
    private String nazov;
    private LocalDate zaciatok;
    private LocalDate koniec;

    protected CyklistickaSezona() {
    }

    public CyklistickaSezona(Long cyklistaId, String nazov, LocalDate zaciatok, LocalDate koniec) {
        this.cyklistaId = cyklistaId;
        uprav(nazov, zaciatok, koniec);
    }

    public final void uprav(String nazov, LocalDate zaciatok, LocalDate koniec) {
        if (!zaciatok.isBefore(koniec)) {
            throw new NeplatnaPoziadavkaException("Začiatok sezóny musí byť pred jej koncom.");
        }
        this.nazov = nazov;
        this.zaciatok = zaciatok;
        this.koniec = koniec;
    }

    public boolean obsahuje(LocalDate datum) {
        return !datum.isBefore(zaciatok) && !datum.isAfter(koniec);
    }

    public Long getId() { return id; }
    public Long getCyklistaId() { return cyklistaId; }
    public String getNazov() { return nazov; }
    public LocalDate getZaciatok() { return zaciatok; }
    public LocalDate getKoniec() { return koniec; }
}
