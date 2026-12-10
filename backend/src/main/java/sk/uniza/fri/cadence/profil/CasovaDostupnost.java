package sk.uniza.fri.cadence.profil;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Čas, ktorý má cyklista v daný deň týždňa na tréning (1 = pondelok … 7 = nedeľa). */
@Entity
@Table(name = "casova_dostupnost")
public class CasovaDostupnost {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "cyklista_id")
    private Long cyklistaId;
    @Column(name = "den_v_tyzdni")
    private Integer denVTyzdni;
    private Integer minuty;

    protected CasovaDostupnost() {
    }

    public CasovaDostupnost(Long cyklistaId, int denVTyzdni, int minuty) {
        this.cyklistaId = cyklistaId;
        this.denVTyzdni = denVTyzdni;
        this.minuty = minuty;
    }

    public Long getId() { return id; }
    public Long getCyklistaId() { return cyklistaId; }
    public Integer getDenVTyzdni() { return denVTyzdni; }
    public Integer getMinuty() { return minuty; }
}
