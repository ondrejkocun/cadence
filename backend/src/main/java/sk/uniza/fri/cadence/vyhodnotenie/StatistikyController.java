package sk.uniza.fri.cadence.vyhodnotenie;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sk.uniza.fri.cadence.evidencia.AktivitaRepository;
import sk.uniza.fri.cadence.evidencia.TreningovaAktivita;
import sk.uniza.fri.cadence.plan.PlanService;
import sk.uniza.fri.cadence.plan.StavJednotky;
import sk.uniza.fri.cadence.plan.TreningovaJednotka;
import sk.uniza.fri.cadence.profil.ProfilService;
import sk.uniza.fri.cadence.profil.TreningovyCiel;
import sk.uniza.fri.cadence.profil.VykonnostnyProfil;
import sk.uniza.fri.cadence.sezona.CyklistickaSezona;
import sk.uniza.fri.cadence.sezona.Preteky;
import sk.uniza.fri.cadence.sezona.SezonaService;
import sk.uniza.fri.cadence.sezona.VysledokPretekov;
import sk.uniza.fri.cadence.spolocne.JwtSluzba;

/** Štatistiky a progres – graf kondície, únavy a formy, objem, plnenie plánu a výsledky (UC15, UC17, UC18). */
@RestController
@RequestMapping("/api/statistiky")
@Transactional
public class StatistikyController {

    private final VyhodnotenieZatazeService vyhodnotenie;
    private final StatistikaRepository statistiky;
    private final AktivitaRepository aktivity;
    private final PlanService plan;
    private final SezonaService sezony;
    private final ProfilService profil;

    public StatistikyController(VyhodnotenieZatazeService vyhodnotenie, StatistikaRepository statistiky, AktivitaRepository aktivity,
                                PlanService plan, SezonaService sezony, ProfilService profil) {
        this.vyhodnotenie = vyhodnotenie;
        this.statistiky = statistiky;
        this.aktivity = aktivity;
        this.plan = plan;
        this.sezony = sezony;
        this.profil = profil;
    }

    @GetMapping
    public StatistikyDTO statistiky(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "120") int dni) {
        Long c = JwtSluzba.cyklistaId(jwt);
        StatistikaVykonnosti dnesna = vyhodnotenie.doplnStatistiky(c);
        LocalDate dnes = LocalDate.now();
        LocalDate od = dnes.minusDays(Math.max(14, Math.min(dni, 730)) - 1L);

        List<DenDTO> priebeh = statistiky.findByCyklistaIdAndDatumBetweenOrderByDatum(c, od, dnes).stream()
            .map(s -> new DenDTO(s.getDatum(), s.getCtl(), s.getAtl(), s.getForma(), s.getTssDna())).toList();

        LocalDate prvyPondelok = dnes.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(11);
        Map<LocalDate, double[]> tyzdne = new TreeMap<>();
        for (int i = 0; i < 12; i++) {
            tyzdne.put(prvyPondelok.plusWeeks(i), new double[6]);
        }
        for (TreningovaAktivita a : aktivity.najdiVObdobi(c, prvyPondelok, dnes)) {
            double[] t = tyzdne.get(a.getZaciatok().toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)));
            t[0] += a.getTrvanieS() / 3600.0;
            t[1] += a.jeCyklistika() && a.getVzdialenostM() != null ? a.getVzdialenostM() / 1000.0 : 0; // najazdené km
            t[2] += a.getTss() == null ? 0 : a.getTss();
            t[3] += 1;
        }
        for (TreningovaJednotka j : plan.jednotky(c, prvyPondelok, dnes)) {
            if (j.getStav() == StavJednotky.ZRUSENA || (j.getStav().jeAktivna() && !j.getDatum().isBefore(dnes))) {
                continue;
            }
            double[] t = tyzdne.get(j.getDatum().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)));
            t[4] += j.getPlanovanyTSS();
            t[5] += Math.min(j.getPlanovanyTSS(), j.getSkutocnyTSS() == null ? 0 : j.getSkutocnyTSS());
        }
        List<TyzdenDTO> objem = new ArrayList<>();
        tyzdne.forEach((pondelok, t) -> objem.add(new TyzdenDTO(pondelok, r(t[0]), r(t[1]), r(t[2]), (int) t[3], r(t[4]),
            t[4] == 0 ? null : r(t[5] / t[4] * 100))));

        List<Preteky> preteky = sezony.pretekyVObdobi(c, dnes.minusYears(2), dnes);
        Map<Long, VysledokPretekov> vysledky = sezony.vysledky(preteky);
        List<VysledokDTO> vysledkyDTO = preteky.stream().sorted((a, b) -> b.getDatum().compareTo(a.getDatum()))
            .map(p -> {
                VysledokPretekov v = vysledky.get(p.getId());
                return new VysledokDTO(p.getId(), p.getNazov(), p.getDatum(), p.getDisciplina().name(), p.getPriorita().name(),
                    v == null ? null : v.getUmiestnenie(), v == null ? null : v.getCasS());
            }).toList();

        return new StatistikyDTO(
            new AktualneDTO(dnesna.getCtl(), dnesna.getAtl(), dnesna.getForma(), dnesna.getTyzdennyTSS(), dnesna.getPlneniePlanuPct()),
            priebeh, objem, vysledkyDTO, ciele(c, dnesna));
    }

    /**
     * Porovnanie sezón: súčty každej sezóny a kumulatívny priebeh podľa týždňa sezóny (1. týždeň = prvých 7 dní od
     * začiatku), aby sa dali porovnať sezóny s rôznym dátumom začiatku. Prebiehajúca sezóna sa počíta len po dnešok.
     */
    @GetMapping("/sezony")
    public List<SezonaDTO> sezony(@AuthenticationPrincipal Jwt jwt) {
        Long c = JwtSluzba.cyklistaId(jwt);
        LocalDate dnes = LocalDate.now();
        List<SezonaDTO> vysledok = new ArrayList<>();
        for (CyklistickaSezona s : sezony.sezony(c).stream().filter(s -> !s.getZaciatok().isAfter(dnes)).limit(6).toList()) {
            LocalDate doDna = s.getKoniec().isBefore(dnes) ? s.getKoniec() : dnes;
            int tyzdnov = (int) (ChronoUnit.DAYS.between(s.getZaciatok(), doDna) / 7) + 1;
            double[][] t = new double[tyzdnov][3];
            int pocet = 0;
            for (TreningovaAktivita a : aktivity.najdiVObdobi(c, s.getZaciatok(), doDna)) {
                int i = (int) (ChronoUnit.DAYS.between(s.getZaciatok(), a.getZaciatok().toLocalDate()) / 7);
                t[i][0] += a.getTrvanieS() / 3600.0;
                t[i][1] += a.jeCyklistika() && a.getVzdialenostM() != null ? a.getVzdialenostM() / 1000.0 : 0;
                t[i][2] += a.getTss() == null ? 0 : a.getTss();
                pocet++;
            }
            List<KumulativDTO> priebeh = new ArrayList<>();
            double h = 0, km = 0, tss = 0;
            for (int i = 0; i < tyzdnov; i++) {
                h += t[i][0];
                km += t[i][1];
                tss += t[i][2];
                priebeh.add(new KumulativDTO(i + 1, r(h), r(km), Math.round(tss)));
            }
            List<Preteky> preteky = sezony.preteky(c, s.getId());
            long odjazdene = preteky.stream().filter(p -> !p.getDatum().isAfter(dnes)).count();
            boolean prebieha = !s.getKoniec().isBefore(dnes);
            vysledok.add(new SezonaDTO(s.getId(), s.getNazov(), s.getZaciatok(), s.getKoniec(), prebieha, tyzdnov, r(h), r(km),
                Math.round(tss), pocet, (int) odjazdene, preteky.size(), priebeh));
        }
        return vysledok;
    }

    private List<CielDTO> ciele(Long c, StatistikaVykonnosti dnesna) {
        VykonnostnyProfil p = profil.vykonnostnyProfil(c);
        LocalDate dnes = LocalDate.now();
        Double kmSezony = sezony.aktualnaSezona(c, dnes).map(CyklistickaSezona::getZaciatok)
            .map(z -> aktivity.najdiVObdobi(c, z, dnes).stream().filter(TreningovaAktivita::jeCyklistika)
                .mapToDouble(a -> (a.getVzdialenostM() == null ? 0 : a.getVzdialenostM()) / 1000.0).sum())
            .orElse(null);
        return profil.profil(c).ciele().stream().map(g -> {
            Double aktualna = switch (g.metrika()) {
                case FTP -> p.getFtpW() == null ? null : p.getFtpW().doubleValue();
                case CTL -> dnesna.getCtl();
                case OBJEM_KM -> kmSezony == null ? null : r(kmSezony);
                default -> null;
            };
            boolean splneny = new TreningovyCiel(c, g.popis(), g.metrika(), g.cielovaHodnota(), g.termin()).jeSplneny(aktualna);
            return new CielDTO(g.id(), g.popis(), g.metrika().name(), g.cielovaHodnota(), aktualna, g.termin(), splneny);
        }).toList();
    }

    private static double r(double h) {
        return Math.round(h * 10) / 10.0;
    }

    public record SezonaDTO(Long id, String nazov, LocalDate zaciatok, LocalDate koniec, boolean prebieha, int tyzdnov,
                            double hodiny, double km, long tss, int treningov, int odjazdenychPretekov, int pretekov,
                            List<KumulativDTO> priebeh) {
    }

    /** Súčty od začiatku sezóny po koniec daného týždňa sezóny. */
    public record KumulativDTO(int tyzden, double hodiny, double km, long tss) {
    }

    public record DenDTO(LocalDate datum, Double ctl, Double atl, Double tsb, Double tss) {
    }

    public record AktualneDTO(Double ctl, Double atl, Double tsb, Double tyzdennyTSS, Double plneniePlanuPct) {
    }

    public record TyzdenDTO(LocalDate pondelok, double hodiny, double km, double tss, int pocet, double planovanyTSS,
                            Double plneniePct) {
    }

    public record VysledokDTO(Long pretekyId, String nazov, LocalDate datum, String disciplina, String priorita, Integer umiestnenie,
                              Integer casS) {
    }

    public record CielDTO(Long id, String popis, String metrika, Double cielovaHodnota, Double aktualnaHodnota, LocalDate termin,
                          boolean splneny) {
    }

    public record StatistikyDTO(AktualneDTO aktualne, List<DenDTO> priebeh, List<TyzdenDTO> tyzdne, List<VysledokDTO> vysledky,
                                List<CielDTO> ciele) {
    }
}
