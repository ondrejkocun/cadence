package sk.uniza.fri.cadence.profil;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Používateľ systému a vlastník všetkých údajov. */
@Entity
@Table(name = "cyklista")
public class Cyklista {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String meno;
    private String priezvisko;
    private String email;
    @Column(name = "heslo_hash")
    private String hesloHash;
    @Column(name = "datum_narodenia")
    private LocalDate datumNarodenia;
    @Column(name = "hmotnost_kg")
    private Double hmotnostKg;
    @Column(name = "ical_token_hash")
    private String icalTokenHash;
    @Column(name = "verzia_prihlasenia")
    private int verziaPrihlasenia;
    @Column(name = "email_overeny")
    private boolean emailOvereny;

    protected Cyklista() {
    }

    public Cyklista(String meno, String priezvisko, String email, String hesloHash) {
        this.meno = meno;
        this.priezvisko = priezvisko;
        this.email = email;
        this.hesloHash = hesloHash;
    }

    public void upravProfil(String meno, String priezvisko, LocalDate datumNarodenia, Double hmotnostKg) {
        this.meno = meno;
        this.priezvisko = priezvisko;
        this.datumNarodenia = datumNarodenia;
        this.hmotnostKg = hmotnostKg;
    }

    /** Nové heslo; všetky doterajšie prihlásenia (tokeny) prestanú platiť. */
    public void zmenHeslo(String hesloHash) {
        this.hesloHash = hesloHash;
        zrusPrihlasenia();
    }

    public void zmenEmail(String email) {
        this.email = email;
        this.emailOvereny = false;
    }

    public void overEmail() {
        this.emailOvereny = true;
    }

    /** Odhlásenie zo všetkých zariadení. */
    public void zrusPrihlasenia() {
        verziaPrihlasenia++;
    }

    /** Nový tajný token odberu kalendára; uloží sa len jeho odtlačok. */
    public String novyIcalToken() {
        byte[] nahodne = new byte[24];
        new java.security.SecureRandom().nextBytes(nahodne);
        String token = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(nahodne);
        icalTokenHash = odtlacok(token);
        return token;
    }

    public void zrusIcalToken() {
        icalTokenHash = null;
    }

    public boolean maIcalOdber() {
        return icalTokenHash != null;
    }

    public static String odtlacok(String token) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(token.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public Long getId() { return id; }
    public String getMeno() { return meno; }
    public String getPriezvisko() { return priezvisko; }
    public String getEmail() { return email; }
    public boolean isEmailOvereny() { return emailOvereny; }
    public String getHesloHash() { return hesloHash; }
    public LocalDate getDatumNarodenia() { return datumNarodenia; }
    public int getVerziaPrihlasenia() { return verziaPrihlasenia; }
    public Double getHmotnostKg() { return hmotnostKg; }
}
