package sk.uniza.fri.cadence.profil;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Aktuálne FTP a tepové hodnoty cyklistu; z nich sa počítajú tréningové zóny. */
@Entity
@Table(name = "vykonnostny_profil")
public class VykonnostnyProfil {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "cyklista_id")
    private Long cyklistaId;
    @Column(name = "ftp_w")
    private Integer ftpW;
    @Column(name = "max_tep")
    private Integer maxTep;
    @Column(name = "pokojovy_tep")
    private Integer pokojovyTep;
    private LocalDateTime aktualizovany;
    @Column(name = "ftp_automaticky")
    private boolean ftpAutomaticky;
    @Column(name = "max_tep_automaticky")
    private boolean maxTepAutomaticky;
    @Column(name = "prahovy_tep")
    private Integer prahovyTep;
    @Column(name = "prahovy_tep_automaticky")
    private boolean prahovyTepAutomaticky;
    @Column(name = "pokojovy_tep_automaticky")
    private boolean pokojovyTepAutomaticky;

    protected VykonnostnyProfil() {
    }

    public VykonnostnyProfil(Long cyklistaId) {
        this.cyklistaId = cyklistaId;
        this.aktualizovany = LocalDateTime.now();
    }

    /** Ručná úprava – hodnota, ktorú cyklista zmenil, sa prestane automaticky aktualizovať z tréningov. */
    public void aktualizuj(Integer ftpW, Integer maxTep, Integer pokojovyTep) {
        aktualizuj(ftpW, maxTep, pokojovyTep, prahovyTep);
    }

    public void aktualizuj(Integer ftpW, Integer maxTep, Integer pokojovyTep, Integer prahovyTep) {
        if (!java.util.Objects.equals(this.prahovyTep, prahovyTep)) {
            prahovyTepAutomaticky = false;
        }
        this.prahovyTep = prahovyTep;
        if (!java.util.Objects.equals(this.ftpW, ftpW)) {
            ftpAutomaticky = false;
        }
        if (!java.util.Objects.equals(this.maxTep, maxTep)) {
            maxTepAutomaticky = false;
        }
        if (!java.util.Objects.equals(this.pokojovyTep, pokojovyTep)) {
            pokojovyTepAutomaticky = false;
        }
        this.ftpW = ftpW;
        this.maxTep = maxTep;
        this.pokojovyTep = pokojovyTep;
        this.aktualizovany = LocalDateTime.now();
    }

    /**
     * Prevzatie hodnôt odhadnutých z tréningov: každá zadaná (nie null) hodnota sa nastaví a označí ako automatická,
     * t. j. ďalej sa bude aktualizovať po importe; null ponechá pôvodnú hodnotu aj jej označenie.
     */
    public void prevezmiOdhad(Integer ftpOdhad, Integer maxTepOdhad, Integer prahOdhad, Integer pokojOdhad) {
        if (ftpOdhad != null) {
            ftpW = ftpOdhad;
            ftpAutomaticky = true;
        }
        if (maxTepOdhad != null) {
            maxTep = maxTepOdhad;
            maxTepAutomaticky = true;
        }
        if (prahOdhad != null) {
            prahovyTep = prahOdhad;
            prahovyTepAutomaticky = true;
        }
        if (pokojOdhad != null) {
            pokojovyTep = pokojOdhad;
            pokojovyTepAutomaticky = true;
        }
        aktualizovany = LocalDateTime.now();
    }

    /** Výkonové zóny podľa Coggana (percentá FTP). */
    public List<Zona> vypocitajZony() {
        List<Zona> zony = new ArrayList<>();
        if (ftpW == null) {
            return zony;
        }
        String[] nazvy = {"Z1 Regenerácia", "Z2 Vytrvalosť", "Z3 Tempo", "Z4 Prah", "Z5 VO2max", "Z6 Anaeróbna"};
        double[] hranice = {0, 0.56, 0.76, 0.91, 1.06, 1.21, 2.0};
        for (int i = 0; i < nazvy.length; i++) {
            zony.add(new Zona(nazvy[i], (int) Math.round(hranice[i] * ftpW),
                i == nazvy.length - 1 ? null : (int) Math.round(hranice[i + 1] * ftpW) - 1));
        }
        return zony;
    }

    /** Tep na laktátovom prahu: zadaný alebo odhadnutý z tréningov, inak približne 90 % maximálneho tepu. */
    public Integer odhadPrahovehoTepu() {
        if (prahovyTep != null && (maxTep == null || prahovyTep < maxTep)) {
            return prahovyTep;
        }
        return maxTep == null ? null : (int) Math.round(maxTep * 0.9);
    }

    public record Zona(String nazov, Integer odW, Integer doW) {
    }

    public Long getId() { return id; }
    public Long getCyklistaId() { return cyklistaId; }
    public Integer getFtpW() { return ftpW; }
    public Integer getMaxTep() { return maxTep; }
    public Integer getPokojovyTep() { return pokojovyTep; }
    public LocalDateTime getAktualizovany() { return aktualizovany; }
    public boolean isFtpAutomaticky() { return ftpAutomaticky; }
    public boolean isMaxTepAutomaticky() { return maxTepAutomaticky; }
    public Integer getPrahovyTep() { return prahovyTep; }
    public boolean isPrahovyTepAutomaticky() { return prahovyTepAutomaticky; }
    public boolean isPokojovyTepAutomaticky() { return pokojovyTepAutomaticky; }
}
