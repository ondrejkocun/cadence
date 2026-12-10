package sk.uniza.fri.cadence.profil;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/** Povolené prepojenie so Stravou alebo Garmin Connect; tokeny sú uložené šifrovane (NFR-03). */
@Entity
@Table(name = "prepojenie_platformy")
public class PrepojeniePlatformy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "cyklista_id")
    private Long cyklistaId;
    @Enumerated(EnumType.STRING)
    private Platforma platforma;
    @Column(name = "access_token_enc")
    private String accessTokenEnc;
    @Column(name = "refresh_token_enc")
    private String refreshTokenEnc;
    private boolean aktivne;
    private LocalDateTime synchronizovane;
    @Column(name = "externy_pouzivatel")
    private String externyPouzivatel;

    protected PrepojeniePlatformy() {
    }

    public PrepojeniePlatformy(Long cyklistaId, Platforma platforma, String accessTokenEnc, String refreshTokenEnc) {
        this.cyklistaId = cyklistaId;
        this.platforma = platforma;
        obnovTokeny(accessTokenEnc, refreshTokenEnc);
    }

    public void obnovTokeny(String accessTokenEnc, String refreshTokenEnc) {
        this.accessTokenEnc = accessTokenEnc;
        this.refreshTokenEnc = refreshTokenEnc;
        this.aktivne = true;
    }

    public void synchronizovane(LocalDateTime kedy) {
        this.synchronizovane = kedy;
    }

    public void nastavExternehoPouzivatela(String id) {
        this.externyPouzivatel = id;
    }

    public void zrus() {
        this.aktivne = false;
    }

    public Long getId() { return id; }
    public Long getCyklistaId() { return cyklistaId; }
    public Platforma getPlatforma() { return platforma; }
    public String getAccessTokenEnc() { return accessTokenEnc; }
    public String getRefreshTokenEnc() { return refreshTokenEnc; }
    public boolean isAktivne() { return aktivne; }
    public LocalDateTime getSynchronizovane() { return synchronizovane; }
    public String getExternyPouzivatel() { return externyPouzivatel; }
}
