package sk.uniza.fri.cadence.vyhodnotenie;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Ako sa cyklista ráno cíti; odpovede 1 (najhoršie) – 5 (najlepšie). */
@Entity
@Table(name = "ranny_dotaznik")
public class RannyDotaznik {

    /** Pripravenosť na tréning a podiel pôvodnej intenzity, na ktorý sa dnešný tréning upraví. */
    public enum Pripravenost {
        DOBRA(1.0), ZNIZENA(0.9), NIZKA(0.8);

        private final double faktor;

        Pripravenost(double faktor) {
            this.faktor = faktor;
        }

        public double faktor() {
            return faktor;
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "cyklista_id")
    private Long cyklistaId;
    private LocalDate datum;
    private Integer spanok;
    private Integer energia;
    private Integer svaly;
    private Integer nalada;

    protected RannyDotaznik() {
    }

    public RannyDotaznik(Long cyklistaId, LocalDate datum) {
        this.cyklistaId = cyklistaId;
        this.datum = datum;
    }

    public void odpovedz(int spanok, int energia, int svaly, int nalada) {
        this.spanok = spanok;
        this.energia = energia;
        this.svaly = svaly;
        this.nalada = nalada;
    }

    /** Priemer odpovedí v percentách: 0 = samé jednotky, 100 = samé päťky. */
    public int getSkore() {
        return Math.round((spanok + energia + svaly + nalada - 4) / 16f * 100);
    }

    /** Nízka pri skóre pod 30, znížená pod 50 alebo ak je energia či stav svalov na najhoršom stupni. */
    public Pripravenost getPripravenost() {
        int skore = getSkore();
        if (skore < 30) {
            return Pripravenost.NIZKA;
        }
        return skore < 50 || energia == 1 || svaly == 1 ? Pripravenost.ZNIZENA : Pripravenost.DOBRA;
    }

    public Long getId() { return id; }
    public Long getCyklistaId() { return cyklistaId; }
    public LocalDate getDatum() { return datum; }
    public Integer getSpanok() { return spanok; }
    public Integer getEnergia() { return energia; }
    public Integer getSvaly() { return svaly; }
    public Integer getNalada() { return nalada; }
}
