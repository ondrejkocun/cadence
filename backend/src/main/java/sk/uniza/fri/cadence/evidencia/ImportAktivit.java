package sk.uniza.fri.cadence.evidencia;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sk.uniza.fri.cadence.plan.PlanService;
import sk.uniza.fri.cadence.plan.TreningovaJednotka;

/**
 * Import aktivít z externej platformy (UC14) – spoločný pre synchronizáciu na žiadosť cyklistu aj pre webhook:
 * kontrola duplicít, spárovanie s plánovanou jednotkou, uloženie a vyhodnotenie záťaže.
 */
@Service
@Transactional
public class ImportAktivit {

    public record Importovana(TreningovaAktivita aktivita, VysledokVyhodnotenia vyhodnotenie) {
    }

    public record Vysledok(List<Importovana> nove, int preskocene) {
    }

    private final AktivitaRepository aktivity;
    private final PlanService plan;
    private final VyhodnotenieAktivity vyhodnotenie;

    private ZmazanaAktivitaRepository zmazane;
    private final ZaznamyJazd priebehy;

    @org.springframework.beans.factory.annotation.Autowired
    void setZmazane(ZmazanaAktivitaRepository zmazane) {
        this.zmazane = zmazane;
    }

    public ImportAktivit(AktivitaRepository aktivity, PlanService plan, VyhodnotenieAktivity vyhodnotenie, ZaznamyJazd priebehy) {
        this.priebehy = priebehy;
        this.aktivity = aktivity;
        this.plan = plan;
        this.vyhodnotenie = vyhodnotenie;
    }

    public Vysledok importuj(Long cyklistaId, List<UdajeAktivity> udaje) {
        List<TreningovaAktivita> ulozene = new ArrayList<>();
        int preskocene = 0;
        boolean doplnene = false;
        for (UdajeAktivity u : udaje.stream().sorted(Comparator.comparing(UdajeAktivity::zaciatok)).toList()) {
            TreningovaAktivita a = new TreningovaAktivita(cyklistaId, u, ZdrojAktivity.SYNCHRONIZACIA);
            // to isté id z platformy, rovnaký odtlačok, alebo ten istý tréning už prišiel z inej platformy (Garmin aj Strava)
            Optional<TreningovaAktivita> existujuca = (u.externeId() == null ? Optional.<TreningovaAktivita>empty()
                : aktivity.findFirstByCyklistaIdAndExterneId(cyklistaId, u.externeId()))
                .or(() -> aktivity.najdiTenIstyTrening(cyklistaId, a));
            if (existujuca.isPresent() || aktivity.existujeHash(cyklistaId, a.getHashZaznamu())) {
                // duplicitný záznam môže mať údaje, ktoré pôvodnému chýbajú (max. tep, výkon) – použijú sa na odhad profilu
                existujuca.ifPresent(x -> priebehy.uloz(x, u));
                doplnene |= existujuca.map(x -> x.doplnMaxima(u)).orElse(false);
                preskocene++;
                continue;
            }
            if (zmazane != null && zmazane.bolaZmazana(cyklistaId, a)) { // cyklista ju zmazal – nevracať ju späť
                preskocene++;
                continue;
            }
            if (a.jeCyklistika()) { // plán obsahuje len cyklistické jednotky
                volnaJednotka(cyklistaId, a.getZaciatok().toLocalDate()).ifPresent(a::priradJednotku);
            }
            aktivity.saveAndFlush(a); // priebeh má cudzí kľúč na aktivitu
            priebehy.uloz(a, u);
            ulozene.add(a);
        }
        if (!ulozene.isEmpty() || doplnene) {
            aktivity.flush();
            vyhodnotenie.aktualizujOdhadVykonnosti(cyklistaId); // nové tréningy môžu zmeniť odhad FTP a max. tepu
        }
        List<Importovana> nove = ulozene.stream().map(a -> new Importovana(a, vyhodnotenie.vyhodnot(a))).toList();
        return new Vysledok(nove, preskocene);
    }

    /** Prvá plánovaná jednotka dňa, ku ktorej ešte nie je priradená aktivita. */
    public Optional<TreningovaJednotka> volnaJednotka(Long cyklistaId, LocalDate den) {
        return plan.naParovanie(cyklistaId, den).stream().filter(j -> !aktivity.existsByJednotkaId(j.getId())).findFirst();
    }
}
