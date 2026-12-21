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
import java.time.LocalDateTime;

/** Záznam v histórii úprav plánu – čo sa zmenilo, kedy a prečo. */
@Entity
@Table(name = "uprava_planu")
public class UpravaPlanu {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "cyklista_id")
    private Long cyklistaId;
    private LocalDateTime vytvorena;
    @Column(name = "jednotka_id")
    private Long jednotkaId;
    @Column(name = "datum_jednotky")
    private LocalDate datumJednotky;
    @Enumerated(EnumType.STRING)
    private DruhUpravy druh;
    private String popis;
    private String dovod;
    /** Meno trénera, ak zmenu urobil on. */
    private String autor;

    protected UpravaPlanu() {
    }

    public UpravaPlanu(Long cyklistaId, TreningovaJednotka j, DruhUpravy druh, String popis, String dovod) {
        this.cyklistaId = cyklistaId;
        this.vytvorena = LocalDateTime.now();
        this.jednotkaId = j == null ? null : j.getId();
        this.datumJednotky = j == null ? null : j.getDatum();
        this.druh = druh;
        this.popis = skrat(popis);
        this.dovod = dovod == null ? null : skrat(dovod);
        this.autor = sk.uniza.fri.cadence.spolocne.JwtSluzba.menoTrenera();
    }

    private static String skrat(String text) {
        return text.length() > 400 ? text.substring(0, 399) + "…" : text;
    }

    public Long getId() { return id; }
    public Long getCyklistaId() { return cyklistaId; }
    public LocalDateTime getVytvorena() { return vytvorena; }
    public Long getJednotkaId() { return jednotkaId; }
    public LocalDate getDatumJednotky() { return datumJednotky; }
    public DruhUpravy getDruh() { return druh; }
    public String getPopis() { return popis; }
    public String getDovod() { return dovod; }
    public String getAutor() { return autor; }
}
