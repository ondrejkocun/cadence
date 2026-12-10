package sk.uniza.fri.cadence.evidencia;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/**
 * Stopa po zmazanej synchronizovanej aktivite. Platforma ju pri ďalšej synchronizácii pošle znova,
 * podľa tejto stopy sa preskočí – zmazanie tak platí natrvalo.
 */
@Entity
@Table(name = "zmazana_aktivita")
public class ZmazanaAktivita {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "cyklista_id")
    private Long cyklistaId;
    @Column(name = "externe_id")
    private String externeId;
    @Column(name = "hash_zaznamu")
    private String hashZaznamu;
    private LocalDateTime zaciatok;
    @Column(name = "trvanie_s")
    private Integer trvanieS;
    private LocalDateTime zmazana;

    protected ZmazanaAktivita() {
    }

    public ZmazanaAktivita(TreningovaAktivita a) {
        this.cyklistaId = a.getCyklistaId();
        this.externeId = a.getExterneId();
        this.hashZaznamu = a.getHashZaznamu();
        this.zaciatok = a.getZaciatok();
        this.trvanieS = a.getTrvanieS();
        this.zmazana = LocalDateTime.now();
    }

    /** Ten istý tréning (napr. ten istý tréning z druhej platformy) – rovnaké pravidlo ako pri duplicitách. */
    public boolean zodpoveda(TreningovaAktivita a) {
        return (externeId != null && externeId.equals(a.getExterneId())) || hashZaznamu.equals(a.getHashZaznamu())
            || TreningovaAktivita.prekryvajuSa(zaciatok, trvanieS, a.getZaciatok(), a.getTrvanieS());
    }

    public LocalDateTime getZaciatok() { return zaciatok; }
}
