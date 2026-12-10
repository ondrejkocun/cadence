package sk.uniza.fri.cadence.vyhodnotenie;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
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
import sk.uniza.fri.cadence.evidencia.AktivitaRepository;
import sk.uniza.fri.cadence.evidencia.TreningovaAktivita;
import sk.uniza.fri.cadence.plan.PlanService;
import sk.uniza.fri.cadence.plan.TreningovaJednotka;
import sk.uniza.fri.cadence.plan.TvorbaPlanuController.JednotkaDTO;
import sk.uniza.fri.cadence.profil.Cyklista;
import sk.uniza.fri.cadence.profil.ProfilService;
import sk.uniza.fri.cadence.sezona.CyklistickaSezona;
import sk.uniza.fri.cadence.sezona.Preteky;
import sk.uniza.fri.cadence.sezona.SezonaService;
import sk.uniza.fri.cadence.spolocne.JwtSluzba;

/** Úvodná obrazovka Prehľad – forma, dnešný tréning, najbližšie preteky a plnenie plánu (UC10, UC17). */
@RestController
@RequestMapping("/api/prehlad")
@Transactional
public class PrehladController {

    private final VyhodnotenieZatazeService vyhodnotenie;
    private final StatistikaRepository statistiky;
    private final AktivitaRepository aktivity;
    private final PlanService plan;
    private final SezonaService sezony;
    private final ProfilService profil;

    public PrehladController(VyhodnotenieZatazeService vyhodnotenie, StatistikaRepository statistiky, AktivitaRepository aktivity,
                             PlanService plan, SezonaService sezony, ProfilService profil) {
        this.vyhodnotenie = vyhodnotenie;
        this.statistiky = statistiky;
        this.aktivity = aktivity;
        this.plan = plan;
        this.sezony = sezony;
        this.profil = profil;
    }

    @GetMapping
    public PrehladDTO prehlad(@AuthenticationPrincipal Jwt jwt) {
        Long c = JwtSluzba.cyklistaId(jwt);
        LocalDate dnes = LocalDate.now();
        Cyklista cyklista = profil.cyklista(c);
        StatistikaVykonnosti s = vyhodnotenie.doplnStatistiky(c);
        Optional<StatistikaVykonnosti> pred7 = statistiky.findByCyklistaIdAndDatum(c, dnes.minusDays(7));

        Optional<CyklistickaSezona> sezona = sezony.aktualnaSezona(c, dnes);
        ObdobieDTO obdobie = sezona.flatMap(z -> plan.planSezony(c, z.getId()))
            .flatMap(p -> p.getObdobia().stream().filter(o -> !dnes.isBefore(o.getDatumOd()) && !dnes.isAfter(o.getDatumDo())).findFirst())
            .map(o -> new ObdobieDTO(o.getTyp().name(), (int) (ChronoUnit.DAYS.between(o.getDatumOd(), dnes) / 7) + 1,
                o.getDatumOd(), o.getDatumDo()))
            .orElse(null);

        List<TreningovaJednotka> dnesne = plan.jednotky(c, dnes, dnes);
        List<PretekyDTO> najblizsie = sezony.pretekyVObdobi(c, dnes, dnes.plusYears(1)).stream().limit(3)
            .map(p -> new PretekyDTO(p.getId(), p.getNazov(), p.getDatum(), p.getPriorita().name(), p.getDisciplina().name(),
                ChronoUnit.DAYS.between(dnes, p.getDatum())))
            .toList();
        Optional<Preteky> hlavne = sezony.pretekyVObdobi(c, dnes, dnes.plusYears(1)).stream().filter(Preteky::jeHlavne).findFirst();
        Long dniDoA = hlavne.map(p -> ChronoUnit.DAYS.between(dnes, p.getDatum())).orElse(null);

        LocalDate pondelok = dnes.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        Map<LocalDate, Double> plan7 = plan.jednotky(c, pondelok, pondelok.plusDays(6)).stream()
            .collect(Collectors.groupingBy(TreningovaJednotka::getDatum, Collectors.summingDouble(TreningovaJednotka::getPlanovanyTSS)));
        Map<LocalDate, Double> skut7 = aktivity.najdiVObdobi(c, pondelok, pondelok.plusDays(6)).stream()
            .collect(Collectors.groupingBy(a -> a.getZaciatok().toLocalDate(),
                Collectors.summingDouble(a -> a.getTss() == null ? 0 : a.getTss())));
        List<DenTyzdnaDTO> tyzden = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            LocalDate d = pondelok.plusDays(i);
            tyzden.add(new DenTyzdnaDTO(d, plan7.getOrDefault(d, 0.0), d.isAfter(dnes) ? null : skut7.getOrDefault(d, 0.0)));
        }
        List<TreningovaAktivita> posledne = aktivity.najdiVObdobi(c, dnes.minusDays(30), dnes);

        return new PrehladDTO(cyklista.getMeno(), dnes,
            sezona.map(z -> new SezonaDTO(z.getId(), z.getNazov())).orElse(null), obdobie,
            new FormaDTO(s.getCtl(), s.getAtl(), s.getForma(),
                pred7.map(p -> Math.round((s.getCtl() - p.getCtl()) * 10) / 10.0).orElse(null),
                pred7.map(p -> Math.round((s.getAtl() - p.getAtl()) * 10) / 10.0).orElse(null)),
            s.getPlneniePlanuPct(), dnesne.stream().map(JednotkaDTO::z).toList(), najblizsie, dniDoA,
            hlavne.map(Preteky::getNazov).orElse(null), tyzden,
            posledne.isEmpty() ? null : posledne.get(posledne.size() - 1).getZaciatok().toLocalDate());
    }

    public record SezonaDTO(Long id, String nazov) {
    }

    public record ObdobieDTO(String typ, int tyzden, LocalDate od, LocalDate doDna) {
    }

    public record FormaDTO(Double ctl, Double atl, Double tsb, Double ctlZmena7, Double atlZmena7) {
    }

    public record PretekyDTO(Long id, String nazov, LocalDate datum, String priorita, String disciplina, long dni) {
    }

    public record DenTyzdnaDTO(LocalDate datum, double planovanyTSS, Double skutocnyTSS) {
    }

    public record PrehladDTO(String meno, LocalDate dnes, SezonaDTO sezona, ObdobieDTO obdobie, FormaDTO forma, Double plneniePlanuPct,
                             List<JednotkaDTO> dnesneTreningy, List<PretekyDTO> najblizsiePreteky, Long dniDoAPretekov, String hlavnePreteky,
                             List<DenTyzdnaDTO> tyzden, LocalDate poslednyTrening) {
    }
}
