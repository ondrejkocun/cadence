package sk.uniza.fri.cadence.vyhodnotenie;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sk.uniza.fri.cadence.evidencia.AktivitaRepository;
import sk.uniza.fri.cadence.evidencia.TreningovaAktivita;
import sk.uniza.fri.cadence.profil.DennyPokojovyTep;
import sk.uniza.fri.cadence.profil.DennyPokojovyTepRepository;
import sk.uniza.fri.cadence.profil.ProfilService;
import sk.uniza.fri.cadence.profil.VykonnostZmenenaEvent;
import sk.uniza.fri.cadence.profil.VykonnostnyProfil;
import sk.uniza.fri.cadence.spolocne.NeplatnaPoziadavkaException;

/**
 * Odhad výkonnostného profilu zo zaznamenaných a synchronizovaných tréningov:
 * <ul>
 *   <li>FTP = 95 % najlepšieho 20-minútového priemerného výkonu za posledných 90 dní (Coggan, 20-min test);
 *       potrebuje jazdy so sekundovým záznamom z wattmetra,</li>
 *   <li>prahový tep = 95 % najvyššieho 20-minútového priemerného tepu jazdy za posledných 90 dní (Friel);
 *       stačí hrudný pás alebo hodinky, wattmeter netreba,</li>
 *   <li>maximálny tep = najvyšší tep udržaný 5 s za posledných 12 mesiacov, zo všetkých športov,</li>
 *   <li>pokojový tep = medián denných súhrnov Garmin Connect za posledných 14 dní (z tréningov sa určiť nedá).</li>
 * </ul>
 * <p> Hodnoty označené ako automatické sa po
 * každom importe aktualizujú; ručne zmenená hodnota sa už neprepisuje, kým cyklista znova nezvolí odhad.
 */
@Service
@Transactional
public class OdhadVykonnosti {

    static final int DNI_FTP = 90;
    static final int DNI_TEP = 365;
    static final double PODIEL_FTP = 0.95;
    static final double PODIEL_PRAHU = 0.95;
    static final int DNI_POKOJ = 14;

    public record Odhad(Integer ftpW, Integer najlepsich20MinW, LocalDate ftpDatum, String ftpTrening,
                        Integer maxTep, LocalDate maxTepDatum, String maxTepTrening,
                        Integer prahovyTep, Integer najlepsich20MinTep, LocalDate prahDatum, String prahTrening,
                        Integer pokojovyTep, int pokojovyTepDni,
                        int aktivitSVykonom, int aktivitSTepom) {
    }

    /** Ktoré hodnoty prevziať z odhadu. */
    public record Volba(boolean ftp, boolean maxTep, boolean prahovyTep, boolean pokojovyTep) {
    }

    private final AktivitaRepository aktivity;
    private final ProfilService profil;
    private final ApplicationEventPublisher udalosti;
    private final DennyPokojovyTepRepository pokojoveTepy;

    public OdhadVykonnosti(AktivitaRepository aktivity, ProfilService profil, ApplicationEventPublisher udalosti,
                           DennyPokojovyTepRepository pokojoveTepy) {
        this.pokojoveTepy = pokojoveTepy;
        this.aktivity = aktivity;
        this.profil = profil;
        this.udalosti = udalosti;
    }

    @Transactional(readOnly = true)
    public Odhad odhad(Long cyklistaId) {
        LocalDate dnes = LocalDate.now();
        List<TreningovaAktivita> rok = aktivity.najdiVObdobi(cyklistaId, dnes.minusDays(DNI_TEP), dnes);
        List<TreningovaAktivita> posledne = rok.stream()
            .filter(a -> !a.getZaciatok().toLocalDate().isBefore(dnes.minusDays(DNI_FTP))).toList();
        Optional<TreningovaAktivita> najvykon = najlepsia(posledne, TreningovaAktivita::getVykon20MinW, 1);
        Optional<TreningovaAktivita> najprah = najlepsia(posledne, TreningovaAktivita::getTep20Min, 90);
        Optional<TreningovaAktivita> najtep = najlepsia(rok, TreningovaAktivita::getMaxTep, 100);
        List<Integer> pokoj = pokojoveTepy.findByCyklistaIdAndDatumGreaterThanEqualOrderByDatum(cyklistaId, dnes.minusDays(DNI_POKOJ))
            .stream().map(DennyPokojovyTep::getTep).sorted().toList();
        return new Odhad(
            najvykon.map(a -> (int) Math.round(a.getVykon20MinW() * PODIEL_FTP)).orElse(null),
            najvykon.map(TreningovaAktivita::getVykon20MinW).orElse(null),
            najvykon.map(a -> a.getZaciatok().toLocalDate()).orElse(null),
            najvykon.map(OdhadVykonnosti::popis).orElse(null),
            najtep.map(TreningovaAktivita::getMaxTep).orElse(null),
            najtep.map(a -> a.getZaciatok().toLocalDate()).orElse(null),
            najtep.map(OdhadVykonnosti::popis).orElse(null),
            najprah.map(a -> (int) Math.round(a.getTep20Min() * PODIEL_PRAHU)).orElse(null),
            najprah.map(TreningovaAktivita::getTep20Min).orElse(null),
            najprah.map(a -> a.getZaciatok().toLocalDate()).orElse(null),
            najprah.map(OdhadVykonnosti::popis).orElse(null),
            median(pokoj), pokoj.size(),
            (int) posledne.stream().filter(a -> a.getVykon20MinW() != null).count(),
            (int) rok.stream().filter(a -> a.getMaxTep() != null).count());
    }

    /** Medián – jeden deň po zlom spánku či chorobe pokojový tep v profile nezmení. */
    static Integer median(List<Integer> zoradene) {
        if (zoradene.isEmpty()) {
            return null;
        }
        int n = zoradene.size();
        return n % 2 == 1 ? zoradene.get(n / 2) : (int) Math.round((zoradene.get(n / 2 - 1) + zoradene.get(n / 2)) / 2.0);
    }

    private static Optional<TreningovaAktivita> najlepsia(List<TreningovaAktivita> zoznam, Function<TreningovaAktivita, Integer> hodnota,
                                                          int minimum) {
        return zoznam.stream().filter(a -> hodnota.apply(a) != null && hodnota.apply(a) >= minimum)
            .max(Comparator.comparing(hodnota));
    }

    /**
     * Po importe tréningov: automatické (alebo ešte nevyplnené) hodnoty profilu nastaví podľa odhadu.
     * @return true, ak sa profil zmenil (záťaž tréningov sa potom prepočíta)
     */
    public boolean aktualizujAutomaticke(Long cyklistaId) {
        VykonnostnyProfil p = profil.vykonnostnyProfil(cyklistaId);
        Odhad o = odhad(cyklistaId);
        Integer noveFtp = automaticka(p.isFtpAutomaticky(), p.getFtpW(), o.ftpW());
        Integer novyMax = automaticka(p.isMaxTepAutomaticky(), p.getMaxTep(), o.maxTep());
        Integer novyPokoj = automaticka(p.isPokojovyTepAutomaticky(), p.getPokojovyTep(), o.pokojovyTep());
        Integer max = novyMax != null ? novyMax : p.getMaxTep();
        Integer pokoj = novyPokoj != null ? novyPokoj : p.getPokojovyTep();
        if (max != null && pokoj != null && pokoj >= max) { // nezmyselná dvojica – ponechať pôvodné hodnoty
            novyMax = null;
            novyPokoj = null;
            max = p.getMaxTep();
            pokoj = p.getPokojovyTep();
        }
        Integer novyPrah = automaticka(p.isPrahovyTepAutomaticky(), p.getPrahovyTep(), o.prahovyTep());
        if (novyPrah != null && !platnyPrah(novyPrah, max, pokoj)) {
            novyPrah = null;
        }
        boolean zmena = ina(noveFtp, p.getFtpW()) || ina(novyMax, p.getMaxTep()) || ina(novyPrah, p.getPrahovyTep())
            || ina(novyPokoj, p.getPokojovyTep());
        boolean noveOznacenie = (noveFtp != null && !p.isFtpAutomaticky()) || (novyMax != null && !p.isMaxTepAutomaticky())
            || (novyPrah != null && !p.isPrahovyTepAutomaticky()) || (novyPokoj != null && !p.isPokojovyTepAutomaticky());
        if (!zmena && !noveOznacenie) {
            return false;
        }
        p.prevezmiOdhad(noveFtp, novyMax, novyPrah, novyPokoj);
        if (zmena) {
            udalosti.publishEvent(new VykonnostZmenenaEvent(cyklistaId));
        }
        return zmena;
    }

    /** Odhad sa použije, ak je hodnota automatická alebo ešte nevyplnená a odhad existuje. */
    private static Integer automaticka(boolean automaticky, Integer sucasna, Integer odhad) {
        return (automaticky || sucasna == null) && odhad != null ? odhad : null;
    }

    private static boolean ina(Integer nova, Integer sucasna) {
        return nova != null && !nova.equals(sucasna);
    }

    /** Prah musí ležať medzi pokojovým a maximálnym tepom. */
    private static boolean platnyPrah(Integer prah, Integer maxTep, Integer pokojovyTep) {
        return prah != null && (maxTep == null || prah < maxTep) && (pokojovyTep == null || prah > pokojovyTep);
    }

    /** Cyklista zvolil odhad – hodnoty sa nastavia a odteraz sa budú aktualizovať automaticky. */
    public void pouziOdhad(Long cyklistaId, Volba v) {
        Odhad o = odhad(cyklistaId);
        if (v.ftp() && o.ftpW() == null) {
            throw new NeplatnaPoziadavkaException("FTP sa nedá odhadnúť – za posledných " + DNI_FTP
                + " dní nie je jazda so záznamom z wattmetra dlhšia ako 20 minút.");
        }
        if (v.maxTep() && o.maxTep() == null) {
            throw new NeplatnaPoziadavkaException("Maximálny tep sa nedá odhadnúť – tréningy nemajú záznam tepu.");
        }
        if (v.prahovyTep() && o.prahovyTep() == null) {
            throw new NeplatnaPoziadavkaException("Prahový tep sa nedá odhadnúť – za posledných " + DNI_FTP
                + " dní nie je jazda so záznamom tepu dlhšia ako 20 minút.");
        }
        if (v.pokojovyTep() && o.pokojovyTep() == null) {
            throw new NeplatnaPoziadavkaException("Pokojový tep sa nedá odhadnúť – chýbajú denné súhrny z Garmin Connect.");
        }
        VykonnostnyProfil p = profil.vykonnostnyProfil(cyklistaId);
        Integer max = v.maxTep() ? o.maxTep() : p.getMaxTep();
        Integer pokoj = v.pokojovyTep() ? o.pokojovyTep() : p.getPokojovyTep();
        if (max != null && pokoj != null && pokoj >= max) {
            throw new NeplatnaPoziadavkaException("Pokojový tep musí byť nižší ako maximálny.");
        }
        if (v.prahovyTep() && !platnyPrah(o.prahovyTep(), max, pokoj)) {
            throw new NeplatnaPoziadavkaException("Odhadnutý prahový tep nie je medzi pokojovým a maximálnym tepom v profile.");
        }
        p.prevezmiOdhad(v.ftp() ? o.ftpW() : null, v.maxTep() ? o.maxTep() : null, v.prahovyTep() ? o.prahovyTep() : null,
            v.pokojovyTep() ? o.pokojovyTep() : null);
        udalosti.publishEvent(new VykonnostZmenenaEvent(cyklistaId));
    }

    private static String popis(TreningovaAktivita a) {
        return a.getNazov() != null ? a.getNazov() : a.getSport() == null ? "Tréning" : switch (a.getSport()) {
            case CYKLISTIKA -> "Jazda";
            case BEH -> "Beh";
            case POSILNOVNA -> "Posilňovňa";
            case INE -> "Tréning";
        };
    }
}
