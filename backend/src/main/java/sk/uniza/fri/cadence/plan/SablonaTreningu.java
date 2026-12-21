package sk.uniza.fri.cadence.plan;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.List;

/** Tréning, ktorý si cyklista poskladal sám a môže ho opakovane vkladať do kalendára. */
@Entity
@Table(name = "sablona_treningu")
public class SablonaTreningu {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "cyklista_id")
    private Long cyklistaId;
    private String nazov;
    @Enumerated(EnumType.STRING)
    private TypJednotky typ;
    private String useky;

    protected SablonaTreningu() {
    }

    public SablonaTreningu(Long cyklistaId) {
        this.cyklistaId = cyklistaId;
    }

    public void uprav(String nazov, TypJednotky typ, List<UsekSablony> useky) {
        this.nazov = nazov;
        this.typ = typ;
        this.useky = UsekSablony.doTextu(useky);
    }

    public Long getId() { return id; }
    public String getNazov() { return nazov; }
    public TypJednotky getTyp() { return typ; }
    public List<UsekSablony> getUseky() { return UsekSablony.zTextu(useky); }
}
