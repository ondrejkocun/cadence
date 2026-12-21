package sk.uniza.fri.cadence.plan;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import sk.uniza.fri.cadence.sezona.Preteky;

/** Automaticky vytvorený plán sezóny; člení sa na tréningové obdobia (kompozícia). */
@Entity
@Table(name = "treningovy_plan")
public class TreningovyPlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "sezona_id")
    private Long sezonaId;
    @Enumerated(EnumType.STRING)
    private StavPlanu stav;
    @Column(name = "tyzdenny_tss")
    private Double tyzdennyTSS;
    private LocalDateTime vytvoreny;
    private LocalDateTime potvrdeny;
    @OneToMany(mappedBy = "plan", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("datumOd")
    private List<TreningoveObdobie> obdobia = new ArrayList<>();

    protected TreningovyPlan() {
    }

    public TreningovyPlan(Long sezonaId) {
        this.sezonaId = sezonaId;
        this.stav = StavPlanu.NAVRH;
        this.vytvoreny = LocalDateTime.now();
    }

    /** Rozdelí obdobie od – koniec na fázy smerujúce k A-pretekom a vytvorí jednotky (UC09). */
    public void vytvorPeriodizaciu(LocalDate od, LocalDate koniec, List<Preteky> preteky, Map<DayOfWeek, Integer> dostupnost) {
        vytvorPeriodizaciu(od, koniec, preteky, dostupnost, List.of());
    }

    /** Periodizácia, ktorá vynechá dni choroby, zranenia a dovolenky a po nich zaradí postupný návrat. */
    public void vytvorPeriodizaciu(LocalDate od, LocalDate koniec, List<Preteky> preteky, Map<DayOfWeek, Integer> dostupnost,
                                   List<Nedostupnost> vypadky) {
        obdobia.clear();
        List<TreningoveObdobie> nove = Periodizacia.rozdel(this, od, koniec, preteky, dostupnost);
        Nedostupnost.uplatni(nove, vypadky);
        obdobia.addAll(nove);
        prepocitajSuhrn();
    }

    /**
     * Prepočet od zadaného dňa po zmene pretekov alebo dostupnosti. Minulosť ostáva nezmenená, aktívne budúce jednotky
     * prechádzajú do stavu Zrušená a od daného dňa vznikne nová periodizácia.
     */
    public void prepocitaj(LocalDate od, LocalDate koniec, List<Preteky> preteky, Map<DayOfWeek, Integer> dostupnost) {
        prepocitaj(od, koniec, preteky, dostupnost, List.of());
    }

    public void prepocitaj(LocalDate od, LocalDate koniec, List<Preteky> preteky, Map<DayOfWeek, Integer> dostupnost,
                           List<Nedostupnost> vypadky) {
        for (Iterator<TreningoveObdobie> it = obdobia.iterator(); it.hasNext(); ) {
            TreningoveObdobie o = it.next();
            o.getJednotky().stream()
                .filter(j -> !j.getDatum().isBefore(od) && j.getStav().jeAktivna())
                .forEach(TreningovaJednotka::zrus);
            if (!o.getDatumOd().isBefore(od)) {
                it.remove();
            } else if (!o.getDatumDo().isBefore(od)) {
                o.skrat(od.minusDays(1));
            }
        }
        if (!od.isAfter(koniec)) {
            List<TreningoveObdobie> nove = new ArrayList<>(Periodizacia.rozdel(this, od, koniec, preteky, dostupnost));
            Nedostupnost.uplatni(nove, vypadky);
            TreningoveObdobie posledne = obdobia.isEmpty() ? null : obdobia.get(obdobia.size() - 1);
            if (posledne != null && !nove.isEmpty() && posledne.nadvazuje(nove.get(0))) {
                posledne.pripoj(nove.remove(0)); // rovnaké obdobie pokračuje – bez umelého rozdelenia v deň prepočtu
            }
            obdobia.addAll(nove);
        }
        prepocitajSuhrn();
    }

    public void potvrd() {
        if (stav == StavPlanu.POTVRDENY) {
            throw new IllegalStateException("Plán je už potvrdený.");
        }
        stav = StavPlanu.POTVRDENY;
        potvrdeny = LocalDateTime.now();
    }

    private void prepocitajSuhrn() {
        obdobia.forEach(TreningoveObdobie::prepocitajObjem);
        double tss = obdobia.stream().flatMap(o -> o.getJednotky().stream())
            .filter(j -> j.getStav() != StavJednotky.ZRUSENA).mapToDouble(TreningovaJednotka::getPlanovanyTSS).sum();
        long dni = obdobia.stream().mapToLong(o -> o.getDatumDo().toEpochDay() - o.getDatumOd().toEpochDay() + 1).sum();
        tyzdennyTSS = dni == 0 ? 0.0 : TreningovaJednotka.zaokruhli(tss / (dni / 7.0), 1);
    }

    public Long getId() { return id; }
    public Long getSezonaId() { return sezonaId; }
    public StavPlanu getStav() { return stav; }
    public Double getTyzdennyTSS() { return tyzdennyTSS; }
    public LocalDateTime getVytvoreny() { return vytvoreny; }
    public LocalDateTime getPotvrdeny() { return potvrdeny; }
    public List<TreningoveObdobie> getObdobia() { return obdobia; }
}
