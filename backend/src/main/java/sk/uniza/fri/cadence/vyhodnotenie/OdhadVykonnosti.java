package sk.uniza.fri.cadence.vyhodnotenie;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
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
 *   <li>maximálny tep = najvyšší nameraný tep (5 s priemer) za posledných 12 mesiacov, zo všetkých športov.</li>
 * </ul>
 * Pokojový tep sa z tréningov určiť nedá – zadáva ho cyklista. Hodnoty označené ako automatické sa po každom
 * importe aktualizujú; ručne zmenená hodnota sa už neprepisuje, kým cyklista znova nezvolí odhad.
 */
@Service
@Transactional
public class OdhadVykonnosti {

    static final int DNI_FTP = 90;
    static final int DNI_TEP = 365;
    static final double PODIEL_FTP = 0.95;

    public record Odhad(Integer ftpW, Integer najlepsich20MinW, LocalDate ftpDatum, String ftpTrening,
                        Integer maxTep, LocalDate maxTepDatum, String maxTepTrening, int aktivitSVykonom, int aktivitSTepom) {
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
        List<TreningovaAktivita> sVykonom = rok.stream().filter(a -> a.getVykon20MinW() != null)
            .filter(a -> !a.getZaciatok().toLocalDate().isBefore(dnes.minusDays(DNI_FTP))).toList();
        List<TreningovaAktivita> sTepom = rok.stream().filter(a -> a.getMaxTep() != null && a.getMaxTep() >= 100).toList();
        Optional<TreningovaAktivita> najvykon = sVykonom.stream().max(Comparator.comparing(TreningovaAktivita::getVykon20MinW));
        Optional<TreningovaAktivita> najtep = sTepom.stream().max(Comparator.comparing(TreningovaAktivita::getMaxTep));
        return new Odhad(
            najvykon.map(a -> (int) Math.round(a.getVykon20MinW() * PODIEL_FTP)).orElse(null),
            najvykon.map(TreningovaAktivita::getVykon20MinW).orElse(null),
            najvykon.map(a -> a.getZaciatok().toLocalDate()).orElse(null),
            najvykon.map(OdhadVykonnosti::popis).orElse(null),
            najtep.map(TreningovaAktivita::getMaxTep).orElse(null),
            najtep.map(a -> a.getZaciatok().toLocalDate()).orElse(null),
            najtep.map(OdhadVykonnosti::popis).orElse(null),
            sVykonom.size(), sTepom.size());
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
        Integer noveFtp = ftpAuto ? o.ftpW() : null;
        Integer novyTep = tepAuto ? o.maxTep() : null;
        boolean zmena = (noveFtp != null && !noveFtp.equals(p.getFtpW())) || (novyTep != null && !novyTep.equals(p.getMaxTep()));
        if (!zmena && ftpAuto == p.isFtpAutomaticky() && tepAuto == p.isMaxTepAutomaticky()) {
            return false;
        }
        p.nastavOdhad(noveFtp, ftpAuto || p.isFtpAutomaticky(), novyTep, tepAuto || p.isMaxTepAutomaticky());
        if (zmena) {
            udalosti.publishEvent(new VykonnostZmenenaEvent(cyklistaId));
        }
        return zmena;
    }

    /** Cyklista zvolil odhad – hodnoty sa nastavia a odteraz sa budú aktualizovať automaticky. */
    public void pouziOdhad(Long cyklistaId, boolean ftp, boolean maxTep) {
        Odhad o = odhad(cyklistaId);
        if (ftp && o.ftpW() == null) {
            throw new NeplatnaPoziadavkaException("FTP sa nedá odhadnúť – za posledných " + DNI_FTP
                + " dní nie je jazda so záznamom z wattmetra dlhšia ako 20 minút.");
        }
        if (maxTep && o.maxTep() == null) {
            throw new NeplatnaPoziadavkaException("Maximálny tep sa nedá odhadnúť – tréningy nemajú záznam tepu.");
        }
        VykonnostnyProfil p = profil.vykonnostnyProfil(cyklistaId);
        if (maxTep && p.getPokojovyTep() != null && o.maxTep() <= p.getPokojovyTep()) {
            throw new NeplatnaPoziadavkaException("Odhadnutý maximálny tep je nižší ako pokojový tep v profile.");
        }
        p.nastavOdhad(ftp ? o.ftpW() : null, ftp || p.isFtpAutomaticky(), maxTep ? o.maxTep() : null, maxTep || p.isMaxTepAutomaticky());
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
