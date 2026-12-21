package sk.uniza.fri.cadence.demo;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sk.uniza.fri.cadence.evidencia.AktivitaRepository;
import sk.uniza.fri.cadence.evidencia.TreningovaAktivita;
import sk.uniza.fri.cadence.evidencia.UdajeAktivity;
import sk.uniza.fri.cadence.evidencia.ZdrojAktivity;
import sk.uniza.fri.cadence.plan.TreningovaJednotka;
import sk.uniza.fri.cadence.plan.TreningovyPlan;
import sk.uniza.fri.cadence.plan.TreningovyPlanRepository;
import sk.uniza.fri.cadence.plan.TypJednotky;
import sk.uniza.fri.cadence.profil.CyklistaRepository;
import sk.uniza.fri.cadence.profil.Cyklista;
import sk.uniza.fri.cadence.profil.Platforma;
import sk.uniza.fri.cadence.profil.PrepojeniePlatformy;
import sk.uniza.fri.cadence.profil.PrepojeniePlatformyRepository;
import sk.uniza.fri.cadence.profil.ProfilService;
import sk.uniza.fri.cadence.profil.TreningovyCiel;
import sk.uniza.fri.cadence.sezona.CyklistickaSezona;
import sk.uniza.fri.cadence.sezona.Disciplina;
import sk.uniza.fri.cadence.sezona.Preteky;
import sk.uniza.fri.cadence.sezona.PrioritaPretekov;
import sk.uniza.fri.cadence.sezona.SezonaService;
import sk.uniza.fri.cadence.spolocne.TokenSifrovanie;
import sk.uniza.fri.cadence.vyhodnotenie.StatistikaRepository;
import sk.uniza.fri.cadence.vyhodnotenie.StatistikaVykonnosti;
import sk.uniza.fri.cadence.vyhodnotenie.VyhodnotenieZatazeService;

/**
 * Ukážkový účet na prezentáciu: sezóna s pretekmi, potvrdený plán a niekoľko týždňov zaznamenaných tréningov.
 * Dátumy sú relatívne k dnešku, takže ukážka funguje kedykoľvek. Prihlasovacie údaje sú v README.
 */
@Component
@ConditionalOnProperty(name = "cadence.demo-data", havingValue = "true")
public class UkazkoveData implements CommandLineRunner {

    static final String EMAIL = "demo@cadence.sk";
    static final String HESLO = "cadence-demo";
    private static final Logger LOG = LoggerFactory.getLogger(UkazkoveData.class);

    private final CyklistaRepository cyklisti;
    private final ProfilService profil;
    private final SezonaService sezony;
    private final TreningovyPlanRepository plany;
    private final AktivitaRepository aktivity;
    private final VyhodnotenieZatazeService vyhodnotenie;
    private final StatistikaRepository statistiky;
    private final PrepojeniePlatformyRepository prepojenia;
    private final TokenSifrovanie sifrovanie;

    public UkazkoveData(CyklistaRepository cyklisti, ProfilService profil, SezonaService sezony, TreningovyPlanRepository plany,
                        AktivitaRepository aktivity, VyhodnotenieZatazeService vyhodnotenie, StatistikaRepository statistiky,
                        PrepojeniePlatformyRepository prepojenia, TokenSifrovanie sifrovanie) {
        this.cyklisti = cyklisti;
        this.profil = profil;
        this.sezony = sezony;
        this.plany = plany;
        this.aktivity = aktivity;
        this.vyhodnotenie = vyhodnotenie;
        this.statistiky = statistiky;
        this.prepojenia = prepojenia;
        this.sifrovanie = sifrovanie;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (cyklisti.existsByEmailIgnoreCase(EMAIL)) {
            return;
        }
        LocalDate dnes = LocalDate.now();
        Cyklista c = profil.registruj("Ukážkový", "Cyklista", EMAIL, HESLO);
        c.overEmail(); // ukážková adresa neexistuje
        Long id = c.getId();
        profil.upravUdaje(id, "Ukážkový", "Cyklista", LocalDate.of(1995, 4, 12), 74.0);
        profil.aktualizujVykonnost(id, 250, 188, 52);
        profil.nastavDostupnost(id, Map.of(2, 75, 3, 60, 4, 75, 6, 180, 7, 120));
        profil.pridajCiel(id, "Zvýšiť FTP na 270 W", TreningovyCiel.Metrika.FTP, 270.0, dnes.plusMonths(6));
        profil.pridajCiel(id, "Kondícia CTL 70 pred hlavnými pretekmi", TreningovyCiel.Metrika.CTL, 70.0, dnes.plusMonths(5));
        profil.pridajCiel(id, "Najazdiť 8 000 km za sezónu", TreningovyCiel.Metrika.OBJEM_KM, 8000.0, dnes.plusMonths(9));

        LocalDate zaciatok = dnes.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(8);
        CyklistickaSezona s = sezony.zalozSezonu(id, "Sezóna " + dnes.plusMonths(6).getYear(), zaciatok, zaciatok.plusWeeks(48).minusDays(1));
        LocalDate sobota = dnes.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY));
        Preteky cx = sezony.pridajPreteky(id, s.getId(), "Zimný cyklokros Žilina", sobota.minusWeeks(3).plusDays(1), Disciplina.CX, 3,
            PrioritaPretekov.C, 18.0);
        sezony.pridajPreteky(id, s.getId(), "Časovka do vrchu Straník", sobota.plusWeeks(12), Disciplina.CASOVKA, 4, PrioritaPretekov.B, 9.5);
        sezony.pridajPreteky(id, s.getId(), "Kysucký XCO pohár", sobota.plusWeeks(15).plusDays(1), Disciplina.XCO, 3, PrioritaPretekov.C, 24.0);
        sezony.pridajPreteky(id, s.getId(), "Gravel 200 Kysuce", sobota.plusWeeks(22), Disciplina.GRAVEL, 5, PrioritaPretekov.A, 200.0);
        sezony.pridajPreteky(id, s.getId(), "Maratón Malá Fatra", sobota.plusWeeks(34), Disciplina.XCM, 4, PrioritaPretekov.A, 75.0);

        statistiky.save(StatistikaVykonnosti.pociatocna(id, zaciatok.minusDays(1), 30.0, 26.0));

        TreningovyPlan plan = new TreningovyPlan(s.getId());
        plan.vytvorPeriodizaciu(zaciatok, s.getKoniec(), sezony.preteky(id, s.getId()), profil.dostupnostPodlaDna(id));
        plan.potvrd();
        plany.save(plan);

        Random r = new Random(42);
        ZdrojAktivity[] zdroje = {ZdrojAktivity.SYNCHRONIZACIA, ZdrojAktivity.SUBOR, ZdrojAktivity.SYNCHRONIZACIA, ZdrojAktivity.MANUALNE};
        List<TreningovaJednotka> minule = plan.getObdobia().stream().flatMap(o -> o.getJednotky().stream())
            .filter(j -> j.getDatum().isBefore(dnes.minusDays(2)))
            .sorted(Comparator.comparing(TreningovaJednotka::getDatum)).toList();
        int i = 0;
        for (TreningovaJednotka j : minule) {
            boolean preteky = j.getTyp() == TypJednotky.PRETEKY;
            if (!preteky && r.nextDouble() < 0.12) {
                continue; // vynechaný tréning
            }
            ZdrojAktivity zdroj = zdroje[i++ % zdroje.length];
            double plnenie = 0.88 + r.nextDouble() * 0.2;
            int trvanieS = (int) Math.round(j.getPlanovaneTrvanieMin() * 60 * (0.92 + r.nextDouble() * 0.12));
            int np = (int) Math.round(250 * j.getIntenzitaIF() * Math.sqrt(plnenie));
            boolean vikend = j.getDatum().getDayOfWeek().getValue() >= 6;
            LocalDateTime start = j.getDatum().atTime(vikend ? LocalTime.of(9, 15) : LocalTime.of(17, 40));
            double rychlost = preteky ? 21 : 24 + j.getIntenzitaIF() * 8;
            int vzdialenost = (int) Math.round(trvanieS / 3600.0 * rychlost * 1000);
            int tep = (int) Math.round(52 + (188 * 0.9 - 52) * j.getIntenzitaIF() * (0.95 + r.nextDouble() * 0.08));
            UdajeAktivity u = UdajeAktivity.suhrn(start, trvanieS, vzdialenost, (int) (vzdialenost / 1000.0 * (8 + r.nextInt(10))),
                zdroj == ZdrojAktivity.MANUALNE ? null : np, tep,
                zdroj == ZdrojAktivity.SYNCHRONIZACIA ? "strava-demo-" + j.getDatum() : null);
            TreningovaAktivita a = new TreningovaAktivita(id, u, zdroj);
            if (zdroj == ZdrojAktivity.MANUALNE) {
                a.setRpe((int) Math.round(Math.min(10, Math.max(2, j.getIntenzitaIF() * 10 - 1))));
            }
            a.priradJednotku(j);
            aktivity.save(a);
            vyhodnotenie.vyhodnot(a);
        }
        sezony.zapisVysledok(id, cx.getId(), 14, 3720, "Prvé preteky po prestávke");
        prepojenia.save(new PrepojeniePlatformy(id, Platforma.STRAVA, sifrovanie.zasifruj("demo-access"), sifrovanie.zasifruj("demo-refresh")));
        prepojenia.findByCyklistaIdAndPlatforma(id, Platforma.STRAVA).ifPresent(p -> p.synchronizovane(dnes.minusDays(3).atTime(20, 0)));
        LOG.info("Vytvorený ukážkový účet {} s {} tréningami.", EMAIL, i);
    }
}
