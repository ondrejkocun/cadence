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
 *   <li>maximálny tep = najvyšší tep udržaný 5 s za posledných 12 mesiacov, zo všetkých športov.</li>
 * </ul>
 * Pokojový tep sa z tréningov určiť nedá (okrem denných súhrnov Garminu). Hodnoty označené ako automatické sa po
 * každom importe aktualizujú; ručne zmenená hodnota sa už neprepisuje, kým cyklista znova nezvolí odhad.
 */
@Service
@Transactional
public class OdhadVykonnosti {

    static final int DNI_FTP = 90;
    static final int DNI_TEP = 365;
    static final double PODIEL_FTP = 0.95;
    static final double PODIEL_PRAHU = 0.95;

    public record Odhad(Integer ftpW, Integer najlepsich20MinW, LocalDate ftpDatum, String ftpTrening,
                        Integer maxTep, LocalDate maxTepDatum, String maxTepTrening,
                        Integer prahovyTep, Integer najlepsich20MinTep, LocalDate prahDatum, String prahTrening,
                        int aktivitSVykonom, int aktivitSTepom) {
    }

    /** Ktoré hodnoty prevziať z odhadu. */
    public record Volba(boolean ftp, boolean maxTep, boolean prahovyTep) {
    }

    private final AktivitaRepository aktivity;
    private final ProfilService profil;
    private final ApplicationEventPublisher udalosti;

    public OdhadVykonnosti(AktivitaRepository aktivity, ProfilService profil, ApplicationEventPublisher udalosti) {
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
            (int) posledne.stream().filter(a -> a.getVykon20MinW() != null).count(),
            (int) rok.stream().filter(a -> a.getMaxTep() != null).count());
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
        boolean ftpAuto = (p.isFtpAutomaticky() || p.getFtpW() == null) && o.ftpW() != null;
        boolean tepAuto = (p.isMaxTepAutomaticky() || p.getMaxTep() == null) && o.maxTep() != null
            && (p.getPokojovyTep() == null || o.maxTep() > p.getPokojovyTep());
        Integer maxTep = tepAuto ? o.maxTep() : p.getMaxTep();
        boolean prahAuto = (p.isPrahovyTepAutomaticky() || p.getPrahovyTep() == null) && platnyPrah(o.prahovyTep(), maxTep, p);
        Integer noveFtp = ftpAuto ? o.ftpW() : null;
        Integer novyTep = tepAuto ? o.maxTep() : null;
        Integer novyPrah = prahAuto ? o.prahovyTep() : null;
        boolean zmena = (noveFtp != null && !noveFtp.equals(p.getFtpW())) || (novyTep != null && !novyTep.equals(p.getMaxTep()))
            || (novyPrah != null && !novyPrah.equals(p.getPrahovyTep()));
        if (!zmena && ftpAuto == p.isFtpAutomaticky() && tepAuto == p.isMaxTepAutomaticky() && prahAuto == p.isPrahovyTepAutomaticky()) {
            return false;
        }
        p.nastavOdhad(noveFtp, ftpAuto || p.isFtpAutomaticky(), novyTep, tepAuto || p.isMaxTepAutomaticky(),
            novyPrah, prahAuto || p.isPrahovyTepAutomaticky());
        if (zmena) {
            udalosti.publishEvent(new VykonnostZmenenaEvent(cyklistaId));
        }
        return zmena;
    }

    /** Prah musí ležať medzi pokojovým a maximálnym tepom. */
    private static boolean platnyPrah(Integer prah, Integer maxTep, VykonnostnyProfil p) {
        return prah != null && (maxTep == null || prah < maxTep) && (p.getPokojovyTep() == null || prah > p.getPokojovyTep());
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
        VykonnostnyProfil p = profil.vykonnostnyProfil(cyklistaId);
        if (v.maxTep() && p.getPokojovyTep() != null && o.maxTep() <= p.getPokojovyTep()) {
            throw new NeplatnaPoziadavkaException("Odhadnutý maximálny tep je nižší ako pokojový tep v profile.");
        }
        if (v.prahovyTep() && !platnyPrah(o.prahovyTep(), v.maxTep() ? o.maxTep() : p.getMaxTep(), p)) {
            throw new NeplatnaPoziadavkaException("Odhadnutý prahový tep nie je medzi pokojovým a maximálnym tepom v profile.");
        }
        p.nastavOdhad(v.ftp() ? o.ftpW() : null, v.ftp() || p.isFtpAutomaticky(),
            v.maxTep() ? o.maxTep() : null, v.maxTep() || p.isMaxTepAutomaticky(),
            v.prahovyTep() ? o.prahovyTep() : null, v.prahovyTep() || p.isPrahovyTepAutomaticky());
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
