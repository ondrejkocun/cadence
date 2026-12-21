package sk.uniza.fri.cadence.vyhodnotenie;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sk.uniza.fri.cadence.plan.PlanService;
import sk.uniza.fri.cadence.plan.TreningovaJednotka;
import sk.uniza.fri.cadence.sezona.Preteky;
import sk.uniza.fri.cadence.sezona.SezonaService;
import sk.uniza.fri.cadence.spolocne.JwtSluzba;

/** Predikcia formy na nadchádzajúce preteky podľa potvrdeného plánu. */
@RestController
@RequestMapping("/api/statistiky/predikcia")
@Transactional
public class PredikciaController {

    /** Najviac toľko dní dopredu; ďalej je plán príliš neistý. */
    static final int MAX_DNI = 300;

    private final VyhodnotenieZatazeService vyhodnotenie;
    private final StatistikaRepository statistiky;
    private final PlanService plan;
    private final SezonaService sezony;

    public PredikciaController(VyhodnotenieZatazeService vyhodnotenie, StatistikaRepository statistiky, PlanService plan,
                               SezonaService sezony) {
        this.vyhodnotenie = vyhodnotenie;
        this.statistiky = statistiky;
        this.plan = plan;
        this.sezony = sezony;
    }

    @GetMapping
    public PredikciaDTO predikcia(@AuthenticationPrincipal Jwt jwt) {
        Long c = JwtSluzba.cyklistaId(jwt);
        LocalDate dnes = LocalDate.now();
        StatistikaVykonnosti dnesna = vyhodnotenie.doplnStatistiky(c);
        Optional<StatistikaVykonnosti> vcera = statistiky.findByCyklistaIdAndDatum(c, dnes.minusDays(1));
        double ctlVcera = vcera.map(StatistikaVykonnosti::getCtl).orElse(0.0);
        double atlVcera = vcera.map(StatistikaVykonnosti::getAtl).orElse(0.0);

        List<Preteky> preteky = sezony.pretekyVObdobi(c, dnes.plusDays(1), dnes.plusDays(MAX_DNI));
        List<TreningovaJednotka> jednotky = plan.jednotky(c, dnes, dnes.plusDays(MAX_DNI)).stream().filter(j -> j.getStav().jeAktivna()).toList();
        if (jednotky.isEmpty() || preteky.isEmpty()) {
            return new PredikciaDTO(null, List.of(), List.of());
        }
        Map<LocalDate, Double> planTSS = jednotky.stream().filter(j -> j.getDatum().isAfter(dnes))
            .collect(Collectors.groupingBy(TreningovaJednotka::getDatum, Collectors.summingDouble(TreningovaJednotka::getPlanovanyTSS)));
        double dnesnyTSS = (dnesna.getTssDna() == null ? 0 : dnesna.getTssDna())
            + jednotky.stream().filter(j -> j.getDatum().equals(dnes)).mapToDouble(TreningovaJednotka::getPlanovanyTSS).sum();
        LocalDate koniec = preteky.stream().map(Preteky::getDatum).max(LocalDate::compareTo).orElse(dnes);

        List<PredikciaFormy.Bod> podlaPlanu = PredikciaFormy.vypocitaj(ctlVcera, atlVcera, dnes, dnesnyTSS, planTSS, 1.0, koniec);
        Double plneniePct = dnesna.getPlneniePlanuPct();
        // druhý scenár má zmysel, len ak cyklista plán plní výrazne menej
        List<PredikciaFormy.Bod> podlaPlnenia = plneniePct == null || plneniePct >= 95 ? null
            : PredikciaFormy.vypocitaj(ctlVcera, atlVcera, dnes, dnesnyTSS, planTSS, plneniePct / 100, koniec);

        List<FormaNaPretekyDTO> naPreteky = preteky.stream().map(p -> {
            PredikciaFormy.Bod b = PredikciaFormy.naStarte(podlaPlanu, p.getDatum());
            PredikciaFormy.Bod s = podlaPlnenia == null ? null : PredikciaFormy.naStarte(podlaPlnenia, p.getDatum());
            return new FormaNaPretekyDTO(p.getId(), p.getNazov(), p.getDatum(), p.getPriorita().name(),
                ChronoUnit.DAYS.between(dnes, p.getDatum()), b.ctl(), b.atl(), b.tsb(),
                PredikciaFormy.hodnotenie(b.tsb(), p.getPriorita()), s == null ? null : s.ctl(), s == null ? null : s.tsb());
        }).toList();
        return new PredikciaDTO(podlaPlnenia == null ? null : plneniePct, podlaPlanu, naPreteky);
    }

    /** Hodnoty „pri plnení“ počítajú s tým, že cyklista odjazdí rovnaký podiel plánu ako za posledných 28 dní. */
    public record FormaNaPretekyDTO(Long pretekyId, String nazov, LocalDate datum, String priorita, long dni, double ctl, double atl,
                                    double tsb, PredikciaFormy.Hodnotenie hodnotenie, Double ctlPriPlneni, Double tsbPriPlneni) {
    }

    public record PredikciaDTO(Double plneniePct, List<PredikciaFormy.Bod> priebeh, List<FormaNaPretekyDTO> preteky) {
    }
}
