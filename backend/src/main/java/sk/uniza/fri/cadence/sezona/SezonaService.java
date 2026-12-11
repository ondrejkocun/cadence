package sk.uniza.fri.cadence.sezona;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sk.uniza.fri.cadence.spolocne.NenajdeneException;
import sk.uniza.fri.cadence.spolocne.NeplatnaPoziadavkaException;

/** Biznis logika balíčka Sezóna a preteky (FR-05 – FR-08, UC06 – UC07). */
@Service
@Transactional
public class SezonaService {

    private final CyklistickaSezonaRepository sezony;
    private final PretekyRepository preteky;
    private final VysledokPretekovRepository vysledky;
    private final ApplicationEventPublisher udalosti;

    public SezonaService(CyklistickaSezonaRepository sezony, PretekyRepository preteky, VysledokPretekovRepository vysledky,
                         ApplicationEventPublisher udalosti) {
        this.sezony = sezony;
        this.preteky = preteky;
        this.vysledky = vysledky;
        this.udalosti = udalosti;
    }

    public CyklistickaSezona zalozSezonu(Long cyklistaId, String nazov, LocalDate zaciatok, LocalDate koniec) {
        return sezony.save(new CyklistickaSezona(cyklistaId, nazov, zaciatok, koniec));
    }

    public CyklistickaSezona upravSezonu(Long cyklistaId, Long sezonaId, String nazov, LocalDate zaciatok, LocalDate koniec) {
        CyklistickaSezona s = sezona(cyklistaId, sezonaId);
        s.uprav(nazov, zaciatok, koniec);
        udalosti.publishEvent(new PretekyZmeneneEvent(cyklistaId, sezonaId, "zmenené termíny sezóny"));
        return s;
    }

    @Transactional(readOnly = true)
    public List<CyklistickaSezona> sezony(Long cyklistaId) {
        return sezony.findByCyklistaIdOrderByZaciatokDesc(cyklistaId);
    }

    @Transactional(readOnly = true)
    public CyklistickaSezona sezona(Long cyklistaId, Long sezonaId) {
        return sezony.findByIdAndCyklistaId(sezonaId, cyklistaId)
            .orElseThrow(() -> new NenajdeneException("Sezóna neexistuje."));
    }

    /** Sezóna, ktorá obsahuje daný deň; inak najbližšia nasledujúca, inak posledná. */
    @Transactional(readOnly = true)
    public Optional<CyklistickaSezona> aktualnaSezona(Long cyklistaId, LocalDate den) {
        List<CyklistickaSezona> vsetky = sezony.findByCyklistaIdOrderByZaciatokDesc(cyklistaId);
        return vsetky.stream().filter(s -> s.obsahuje(den)).findFirst()
            .or(() -> vsetky.stream().filter(s -> s.getZaciatok().isAfter(den)).min(Comparator.comparing(CyklistickaSezona::getZaciatok)))
            .or(() -> vsetky.stream().findFirst());
    }

    @Transactional(readOnly = true)
    public List<Preteky> preteky(Long cyklistaId, Long sezonaId) {
        sezona(cyklistaId, sezonaId);
        return preteky.findBySezonaIdOrderByDatum(sezonaId);
    }

    /** UC06 Pridať preteky so zahrnutým UC07 Určiť prioritu pretekov. */
    public Preteky pridajPreteky(Long cyklistaId, Long sezonaId, String nazov, LocalDate datum, Disciplina disciplina,
                                 int narocnost, PrioritaPretekov priorita, Double dlzkaKm) {
        CyklistickaSezona s = sezona(cyklistaId, sezonaId);
        over(s, datum, narocnost);
        Preteky p = preteky.save(new Preteky(sezonaId, nazov, datum, disciplina, narocnost, priorita, dlzkaKm));
        udalosti.publishEvent(new PretekyZmeneneEvent(cyklistaId, sezonaId, "pridané preteky " + popis(p)));
        return p;
    }

    public Preteky upravPreteky(Long cyklistaId, Long pretekyId, String nazov, LocalDate datum, Disciplina disciplina,
                                int narocnost, PrioritaPretekov priorita, Double dlzkaKm) {
        Preteky p = vlastnePreteky(cyklistaId, pretekyId);
        over(sezona(cyklistaId, p.getSezonaId()), datum, narocnost);
        p.uprav(nazov, datum, disciplina, narocnost, priorita, dlzkaKm);
        udalosti.publishEvent(new PretekyZmeneneEvent(cyklistaId, p.getSezonaId(), "upravené preteky " + popis(p)));
        return p;
    }

    /** Presun pretekov na iný deň (ťahaním v kalendári); plán sa prepočíta – ladenie formy, aktivácia a regenerácia. */
    public Preteky presunPreteky(Long cyklistaId, Long pretekyId, LocalDate novyDatum) {
        Preteky p = vlastnePreteky(cyklistaId, pretekyId);
        if (p.getDatum().isBefore(LocalDate.now())) {
            throw new NeplatnaPoziadavkaException("Preteky, ktoré už prebehli, nemožno presunúť.");
        }
        if (novyDatum.isBefore(LocalDate.now())) {
            throw new NeplatnaPoziadavkaException("Preteky nemožno presunúť do minulosti.");
        }
        over(sezona(cyklistaId, p.getSezonaId()), novyDatum, p.getNarocnost());
        if (novyDatum.equals(p.getDatum())) {
            return p;
        }
        String povodny = p.getDatum().format(java.time.format.DateTimeFormatter.ofPattern("d. M. yyyy"));
        p.uprav(p.getNazov(), novyDatum, p.getDisciplina(), p.getNarocnost(), p.getPriorita(), p.getDlzkaKm());
        udalosti.publishEvent(new PretekyZmeneneEvent(cyklistaId, p.getSezonaId(),
            "presunuté preteky " + popis(p) + ", pôvodne " + povodny));
        return p;
    }

    public void zmazPreteky(Long cyklistaId, Long pretekyId) {
        Preteky p = vlastnePreteky(cyklistaId, pretekyId);
        preteky.delete(p);
        udalosti.publishEvent(new PretekyZmeneneEvent(cyklistaId, p.getSezonaId(), "odstránené preteky " + popis(p)));
    }

    private static String popis(Preteky p) {
        return p.getNazov() + " (" + p.getPriorita() + ", " + p.getDatum().format(java.time.format.DateTimeFormatter.ofPattern("d. M. yyyy")) + ")";
    }

    public VysledokPretekov zapisVysledok(Long cyklistaId, Long pretekyId, Integer umiestnenie, Integer casS, String poznamka) {
        Preteky p = vlastnePreteky(cyklistaId, pretekyId);
        if (p.getDatum().isAfter(LocalDate.now())) {
            throw new NeplatnaPoziadavkaException("Výsledok možno zapísať až po pretekoch.");
        }
        VysledokPretekov v = vysledky.findByPretekyId(pretekyId).orElseGet(() -> new VysledokPretekov(pretekyId));
        v.zapis(umiestnenie, casS, poznamka);
        return vysledky.save(v);
    }

    @Transactional(readOnly = true)
    public List<Preteky> pretekyVObdobi(Long cyklistaId, LocalDate od, LocalDate doDna) {
        return preteky.najdiVObdobi(cyklistaId, od, doDna);
    }

    @Transactional(readOnly = true)
    public Map<Long, VysledokPretekov> vysledky(List<Preteky> zoznam) {
        return vysledky.findByPretekyIdIn(zoznam.stream().map(Preteky::getId).toList()).stream()
            .collect(Collectors.toMap(VysledokPretekov::getPretekyId, Function.identity()));
    }

    private Preteky vlastnePreteky(Long cyklistaId, Long pretekyId) {
        Preteky p = preteky.findById(pretekyId).orElseThrow(() -> new NenajdeneException("Preteky neexistujú."));
        sezona(cyklistaId, p.getSezonaId());
        return p;
    }

    private static void over(CyklistickaSezona s, LocalDate datum, int narocnost) {
        if (!s.obsahuje(datum)) {
            throw new NeplatnaPoziadavkaException("Termín pretekov musí byť v rámci sezóny ("
                + s.getZaciatok() + " – " + s.getKoniec() + ").");
        }
        if (narocnost < 1 || narocnost > 5) {
            throw new NeplatnaPoziadavkaException("Náročnosť musí byť 1 až 5.");
        }
    }
}
