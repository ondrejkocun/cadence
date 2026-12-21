package sk.uniza.fri.cadence.plan;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * Plánovaný tréning. Operácie zodpovedajú udalostiam stavového diagramu (kapitola 11);
 * nepovolený prechod vyhodí {@link IllegalStateException}.
 */
@Entity
@Table(name = "treningova_jednotka")
public class TreningovaJednotka {

    /** Hranica medzi absolvovanou a čiastočne absolvovanou jednotkou (80 % plánovaného TSS). */
    public static final double PRAH_ABSOLVOVANIA = 0.8;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "obdobie_id")
    private TreningoveObdobie obdobie;
    private LocalDate datum;
    @Enumerated(EnumType.STRING)
    private TypJednotky typ;
    private String popis;
    @Column(name = "planovane_trvanie_min")
    private Integer planovaneTrvanieMin;
    @Column(name = "intenzita_if")
    private Double intenzitaIF;
    @Column(name = "planovany_tss")
    private Double planovanyTSS;
    @Column(name = "povodna_intenzita_if")
    private Double povodnaIntenzitaIF;
    @Column(name = "skutocny_tss")
    private Double skutocnyTSS;
    @Enumerated(EnumType.STRING)
    private StavJednotky stav;
    /** Tréning vložil cyklista zo šablóny – prepočet plánu ho zachová. */
    private boolean vlastna;
    /** Úseky tréningu zo šablóny (JSON); null = odvodia sa z popisu. */
    private String struktura;

    protected TreningovaJednotka() {
    }

    TreningovaJednotka(TreningoveObdobie obdobie, LocalDate datum, TypJednotky typ, String popis, int trvanieMin, double intenzitaIF) {
        this.obdobie = obdobie;
        this.datum = datum;
        this.typ = typ;
        this.popis = popis;
        this.planovaneTrvanieMin = trvanieMin;
        this.intenzitaIF = zaokruhli(intenzitaIF, 2);
        this.planovanyTSS = tss(trvanieMin, this.intenzitaIF);
        this.stav = StavJednotky.NAPLANOVANA;
    }

    /** TSS = trvanie [h] · IF² · 100. */
    public static double tss(int trvanieMin, double intenzitaIF) {
        return zaokruhli(trvanieMin / 60.0 * intenzitaIF * intenzitaIF * 100, 1);
    }

    /** Tréning prebehol – stav podľa dosiahnutej záťaže (Absolvovaná / Čiastočne absolvovaná). */
    public void oznacAbsolvovanu(double tss) {
        over(Set.of(StavJednotky.NAPLANOVANA, StavJednotky.UPRAVENA, StavJednotky.VYNECHANA), "oznacAbsolvovanu");
        this.skutocnyTSS = zaokruhli(tss, 1);
        this.stav = jeSplnena() ? StavJednotky.ABSOLVOVANA : StavJednotky.CIASTOCNE;
    }

    /** Záťaž je porovnaná s plánom a premietnutá do štatistík. */
    public void oznacVyhodnotenu() {
        over(Set.of(StavJednotky.ABSOLVOVANA, StavJednotky.CIASTOCNE), "oznacVyhodnotenu");
        this.stav = StavJednotky.VYHODNOTENA;
    }

    /** UC16 – zmena intenzity po vyhodnotení záťaže; pôvodná hodnota sa zachová pre obnovPovodny(). */
    public void upravIntenzitu(double faktor) {
        over(Set.of(StavJednotky.NAPLANOVANA, StavJednotky.UPRAVENA), "upravIntenzitu");
        if (povodnaIntenzitaIF == null) {
            povodnaIntenzitaIF = intenzitaIF;
        }
        intenzitaIF = zaokruhli(Math.max(0.45, Math.min(1.10, intenzitaIF * faktor)), 2);
        planovanyTSS = tss(planovaneTrvanieMin, intenzitaIF);
        stav = StavJednotky.UPRAVENA;
    }

    /**
     * UC16 – pružné prispôsobenie: intenzita = pôvodná intenzita · faktor (faktor 1 vráti pôvodnú). Počíta sa vždy
     * od pôvodnej hodnoty, takže opakované vyhodnotenie úpravy nesčítava. Vráti true, ak sa intenzita zmenila.
     */
    public boolean prisposob(double faktor) {
        over(Set.of(StavJednotky.NAPLANOVANA, StavJednotky.UPRAVENA), "prisposob");
        double zaklad = povodnaIntenzitaIF != null ? povodnaIntenzitaIF : intenzitaIF;
        double nova = zaokruhli(Math.max(0.45, Math.min(1.10, zaklad * faktor)), 2);
        if (nova == zaklad) {
            if (stav == StavJednotky.UPRAVENA) {
                obnovPovodny();
                return true;
            }
            return false;
        }
        if (stav == StavJednotky.UPRAVENA && nova == intenzitaIF) {
            return false;
        }
        povodnaIntenzitaIF = zaklad;
        intenzitaIF = nova;
        planovanyTSS = tss(planovaneTrvanieMin, intenzitaIF);
        stav = StavJednotky.UPRAVENA;
        return true;
    }

    /** Prepočet skutočnej záťaže absolvovanej jednotky (napr. po zmene výkonnostného profilu). */
    public void aktualizujSkutocnyTSS(double tss) {
        if (skutocnyTSS != null) {
            skutocnyTSS = zaokruhli(tss, 1);
        }
    }

    public void obnovPovodny() {
        over(Set.of(StavJednotky.UPRAVENA), "obnovPovodny");
        intenzitaIF = povodnaIntenzitaIF;
        povodnaIntenzitaIF = null;
        planovanyTSS = tss(planovaneTrvanieMin, intenzitaIF);
        stav = StavJednotky.NAPLANOVANA;
    }

    /** Časová udalosť when(datum &lt; dnes) bez priradenej aktivity. */
    public void oznacVynechanu() {
        over(Set.of(StavJednotky.NAPLANOVANA, StavJednotky.UPRAVENA), "oznacVynechanu");
        stav = StavJednotky.VYNECHANA;
    }

    /** Jednotka vypadla z plánu pri jeho prepočte. */
    public void zrus() {
        over(Set.of(StavJednotky.NAPLANOVANA, StavJednotky.UPRAVENA), "zrus");
        stav = StavJednotky.ZRUSENA;
    }

    /** Cyklista tréning zrušil v kalendári (aj vynechaný, ktorý už nechce vidieť). */
    public void zrusRucne() {
        over(Set.of(StavJednotky.NAPLANOVANA, StavJednotky.UPRAVENA, StavJednotky.VYNECHANA), "zrusRucne");
        stav = StavJednotky.ZRUSENA;
    }

    /**
     * Priradená aktivita bola zmazaná alebo presunutá na iný deň – jednotka sa vráti do stavu bez aktivity:
     * v minulosti je vynechaná, inak opäť naplánovaná (prípadne upravená).
     */
    public void odoberAktivitu(LocalDate dnes) {
        over(Set.of(StavJednotky.ABSOLVOVANA, StavJednotky.CIASTOCNE, StavJednotky.VYHODNOTENA), "odoberAktivitu");
        skutocnyTSS = null;
        if (datum.isBefore(dnes)) {
            stav = StavJednotky.VYNECHANA;
        } else {
            stav = povodnaIntenzitaIF != null ? StavJednotky.UPRAVENA : StavJednotky.NAPLANOVANA;
        }
    }

    /** Ľahká jednotka ustúpi vynechanému náročnému tréningu (presun vynechaného) – prevezme jeho obsah. */
    public void nahrad(TypJednotky novyTyp, String novyPopis, int trvanieMin, double intenzita) {
        over(Set.of(StavJednotky.NAPLANOVANA, StavJednotky.UPRAVENA), "nahrad");
        this.typ = novyTyp;
        this.popis = novyPopis;
        this.planovaneTrvanieMin = trvanieMin;
        this.intenzitaIF = zaokruhli(intenzita, 2);
        this.povodnaIntenzitaIF = null;
        this.planovanyTSS = tss(trvanieMin, this.intenzitaIF);
        this.stav = StavJednotky.NAPLANOVANA;
        this.vlastna = false;
        this.struktura = null;
    }

    /** Prevezme tréning zo šablóny aj s úsekmi. */
    void nastavZoSablony(TypJednotky typ, String nazov, String struktura) {
        List<UsekSablony> useky = UsekSablony.zTextu(struktura);
        nahrad(typ, nazov, UsekSablony.trvanieMin(useky), UsekSablony.intenzita(useky));
        this.vlastna = true;
        this.struktura = struktura;
    }

    /** Kópia vlastného tréningu do nového obdobia po prepočte plánu (vrátane pružnej úpravy intenzity). */
    void kopirujDo(TreningoveObdobie nove) {
        TreningovaJednotka k = nove.pridajJednotku(datum, typ, popis, planovaneTrvanieMin, intenzitaIF);
        k.povodnaIntenzitaIF = povodnaIntenzitaIF;
        k.stav = stav;
        k.vlastna = true;
        k.struktura = struktura;
    }

    public void presun(LocalDate novyDatum) {
        over(Set.of(StavJednotky.NAPLANOVANA, StavJednotky.UPRAVENA), "presun");
        this.datum = novyDatum;
    }

    /** Skutočná záťaž dosiahla aspoň 80 % plánovanej. */
    public boolean jeSplnena() {
        return skutocnyTSS != null && planovanyTSS != null && skutocnyTSS >= PRAH_ABSOLVOVANIA * planovanyTSS;
    }

    private void over(Set<StavJednotky> povolene, String operacia) {
        if (!povolene.contains(stav)) {
            throw new IllegalStateException("Operácia " + operacia + " nie je povolená v stave " + stav + ".");
        }
    }

    static double zaokruhli(double hodnota, int miesta) {
        double k = Math.pow(10, miesta);
        return Math.round(hodnota * k) / k;
    }

    public Long getId() { return id; }
    public TreningoveObdobie getObdobie() { return obdobie; }

    void priradObdobie(TreningoveObdobie o) {
        this.obdobie = o;
    }
    public LocalDate getDatum() { return datum; }
    public TypJednotky getTyp() { return typ; }
    public String getPopis() { return popis; }
    public Integer getPlanovaneTrvanieMin() { return planovaneTrvanieMin; }
    public Double getIntenzitaIF() { return intenzitaIF; }
    public Double getPlanovanyTSS() { return planovanyTSS; }
    public Double getPovodnaIntenzitaIF() { return povodnaIntenzitaIF; }
    public Double getSkutocnyTSS() { return skutocnyTSS; }
    public StavJednotky getStav() { return stav; }
    public boolean isVlastna() { return vlastna; }
    public String getStruktura() { return struktura; }
}
