package sk.uniza.fri.cadence.evidencia;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import sk.uniza.fri.cadence.plan.TreningovaJednotka;

/**
 * Skutočne absolvovaný tréning zo všetkých zdrojov (generalizácia z analýzy je zlúčená do jednej triedy
 * s atribútom zdroj – kapitola 12). Aktivita pozná svoju jednotku, jednotka aktivitu nie (bez cyklu balíčkov).
 */
@Entity
@Table(name = "treningova_aktivita")
public class TreningovaAktivita {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "cyklista_id")
    private Long cyklistaId;
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "jednotka_id")
    private TreningovaJednotka jednotka;
    private LocalDateTime zaciatok;
    @Column(name = "trvanie_s")
    private Integer trvanieS;
    @Column(name = "vzdialenost_m")
    private Integer vzdialenostM;
    @Column(name = "prevysenie_m")
    private Integer prevysenieM;
    @Column(name = "norm_vykon_w")
    private Integer normVykonW;
    @Column(name = "priem_tep")
    private Integer priemTep;
    private Integer rpe;
    private Double tss;
    @Enumerated(EnumType.STRING)
    private ZdrojAktivity zdroj;
    @Column(name = "externe_id")
    private String externeId;
    @Column(name = "hash_zaznamu")
    private String hashZaznamu;
    private String subor;
    @Enumerated(EnumType.STRING)
    private DruhSportu sport = DruhSportu.CYKLISTIKA;
    private String nazov;
    @Column(name = "max_tep")
    private Integer maxTep;
    @Column(name = "vykon_20min_w")
    private Integer vykon20MinW;
    @Column(name = "tep_20min")
    private Integer tep20Min;

    protected TreningovaAktivita() {
    }

    public TreningovaAktivita(Long cyklistaId, UdajeAktivity u, ZdrojAktivity zdroj) {
        this.cyklistaId = cyklistaId;
        this.zaciatok = u.zaciatok().truncatedTo(ChronoUnit.SECONDS);
        this.trvanieS = u.trvanieS();
        this.vzdialenostM = u.vzdialenostM();
        this.prevysenieM = u.prevysenieM();
        this.normVykonW = u.normalizovanyVykon();
        this.priemTep = u.priemernyTep();
        this.externeId = u.externeId();
        this.sport = u.sport();
        this.nazov = u.nazov();
        this.maxTep = u.maximalnyTep();
        this.vykon20MinW = u.najlepsich20Minut();
        this.tep20Min = u.najlepsich20MinTepu();
        this.zdroj = zdroj;
        this.hashZaznamu = vypocitajHash();
    }

    /** Odtlačok SHA-256 z času začiatku, trvania a vzdialenosti – zabraňuje duplicitnému záznamu (NFR-04). */
    public String vypocitajHash() {
        String kluc = zaciatok.truncatedTo(ChronoUnit.MINUTES) + "|" + Math.round(trvanieS / 60.0) + "|"
            + Math.round((vzdialenostM == null ? 0 : vzdialenostM) / 100.0);
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(kluc.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Najväčší rozdiel začiatkov, pri ktorom môže ísť o ten istý tréning z dvoch zariadení či platforiem. */
    public static final int MAX_ROZDIEL_ZACIATKU_S = 600;

    /**
     * Ten istý tréning zaznamenaný viackrát – napr. Garmin aj Strava, alebo hodinky aj mobil. Odtlačok tu nestačí:
     * Strava ráta čas v pohybe, Garmin celkový čas a vzdialenosť sa mierne líši. Človek však nemôže absolvovať dva
     * tréningy naraz, preto rozhoduje čas: začiatky sa líšia najviac o 10 minút a záznamy sa prekrývajú aspoň
     * z polovice kratšieho z nich.
     */
    public boolean jeTenIstyTrening(TreningovaAktivita ina) {
        return prekryvajuSa(zaciatok, trvanieS, ina.zaciatok, ina.trvanieS);
    }

    static boolean prekryvajuSa(LocalDateTime zaciatok1, int trvanie1, LocalDateTime zaciatok2, int trvanie2) {
        long z1 = zaciatok1.toEpochSecond(ZoneOffset.UTC);
        long z2 = zaciatok2.toEpochSecond(ZoneOffset.UTC);
        if (Math.abs(z1 - z2) > MAX_ROZDIEL_ZACIATKU_S) {
            return false;
        }
        long prekryv = Math.min(z1 + trvanie1, z2 + trvanie2) - Math.max(z1, z2);
        return prekryv * 2 >= Math.min(trvanie1, trvanie2);
    }

    /**
     * Oprava chybne zaznamenaného tréningu. Odtlačok záznamu sa nemení – identifikuje pôvodný záznam,
     * takže ho synchronizácia ani opätovný import nezaložia druhýkrát.
     */
    public void uprav(LocalDateTime zaciatok, int trvanieS, Integer vzdialenostM, Integer prevysenieM, Integer normVykonW,
                      Integer priemTep, Integer rpe, DruhSportu sport, String nazov) {
        this.zaciatok = zaciatok.truncatedTo(ChronoUnit.SECONDS);
        this.trvanieS = trvanieS;
        this.vzdialenostM = vzdialenostM == null ? 0 : vzdialenostM;
        this.prevysenieM = prevysenieM == null ? 0 : prevysenieM;
        this.normVykonW = normVykonW;
        this.priemTep = priemTep;
        setRpe(rpe);
        this.sport = sport;
        this.nazov = nazov == null || nazov.isBlank() ? null : nazov.strip();
        if (!jeCyklistika()) { // výkon a 20-min maximá majú zmysel len pri bicykli
            this.vykon20MinW = null;
            this.tep20Min = null;
        }
    }

    public void priradJednotku(TreningovaJednotka jednotka) {
        this.jednotka = jednotka;
    }

    public void setRpe(Integer rpe) {
        if (rpe != null && (rpe < 1 || rpe > 10)) {
            throw new IllegalArgumentException("RPE musí byť 1 až 10.");
        }
        this.rpe = rpe;
    }

    public void setSubor(String subor) {
        this.subor = subor;
    }

    public Double getTss() {
        return tss;
    }

    public void setTss(Double tss) {
        this.tss = tss;
    }

    public Long getId() { return id; }
    public Long getCyklistaId() { return cyklistaId; }
    public TreningovaJednotka getJednotka() { return jednotka; }
    public LocalDateTime getZaciatok() { return zaciatok; }
    public Integer getTrvanieS() { return trvanieS; }
    public Integer getVzdialenostM() { return vzdialenostM; }
    public Integer getPrevysenieM() { return prevysenieM; }
    public Integer getNormVykonW() { return normVykonW; }
    public Integer getPriemTep() { return priemTep; }
    public Integer getRpe() { return rpe; }
    public ZdrojAktivity getZdroj() { return zdroj; }
    public String getExterneId() { return externeId; }
    public String getHashZaznamu() { return hashZaznamu; }
    public String getSubor() { return subor; }
    public DruhSportu getSport() { return sport; }
    public String getNazov() { return nazov; }
    public Integer getMaxTep() { return maxTep; }
    public Integer getVykon20MinW() { return vykon20MinW; }
    public Integer getTep20Min() { return tep20Min; }

    /** Doplnenie údajov na odhad výkonnosti, ak ich pôvodný záznam nemal (napr. opätovná synchronizácia). */
    public boolean doplnMaxima(UdajeAktivity u) {
        boolean zmena = false;
        if (maxTep == null && u.maximalnyTep() != null) {
            maxTep = u.maximalnyTep();
            zmena = true;
        }
        if (tep20Min == null && u.najlepsich20MinTepu() != null) {
            tep20Min = u.najlepsich20MinTepu();
            zmena = true;
        }
        if (vykon20MinW == null && u.najlepsich20Minut() != null) {
            vykon20MinW = u.najlepsich20Minut();
            zmena = true;
        }
        return zmena;
    }

    public boolean jeCyklistika() {
        return sport == null || sport == DruhSportu.CYKLISTIKA;
    }
}
