package sk.uniza.fri.cadence.vyhodnotenie;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sk.uniza.fri.cadence.evidencia.AktivitaRepository;
import sk.uniza.fri.cadence.evidencia.DruhSportu;
import sk.uniza.fri.cadence.evidencia.TreningovaAktivita;
import sk.uniza.fri.cadence.evidencia.UdajeAktivity;
import sk.uniza.fri.cadence.evidencia.VyhodnotenieAktivity;
import sk.uniza.fri.cadence.evidencia.VysledokVyhodnotenia;
import sk.uniza.fri.cadence.plan.PlanService;
import sk.uniza.fri.cadence.plan.StavJednotky;
import sk.uniza.fri.cadence.plan.DruhUpravy;
import sk.uniza.fri.cadence.plan.TreningovaJednotka;
import sk.uniza.fri.cadence.plan.TypJednotky;
import sk.uniza.fri.cadence.profil.ProfilService;
import sk.uniza.fri.cadence.profil.VykonnostZmenenaEvent;
import sk.uniza.fri.cadence.profil.VykonnostnyProfil;

/**
 * Služba «service» vyhodnotenia tréningovej záťaže (UC15, UC16): výpočet TSS, kondície, únavy a formy,
 * zmena stavu jednotky a rozhodnutie o úprave nadchádzajúcich tréningov.
 */
@Service
@Transactional
public class VyhodnotenieZatazeService implements VyhodnotenieAktivity {

    static final int K_CTL = 42;
    static final int K_ATL = 7;
    static final double PRAH_ODCHYLKY = 0.2;
    static final double PRAH_UNAVY_TSB = -30;
    static final double MIN_FAKTOR = 0.85;
    static final double MAX_FAKTOR = 1.08;
    private static final Set<StavJednotky> VYRIESENE =
        EnumSet.of(StavJednotky.ABSOLVOVANA, StavJednotky.CIASTOCNE, StavJednotky.VYHODNOTENA, StavJednotky.VYNECHANA);

    private final StatistikaRepository statistiky;
    private final AktivitaRepository aktivity;
    private final PlanService plan;
    private final ProfilService profil;
    private final OdhadVykonnosti odhad;

    public VyhodnotenieZatazeService(StatistikaRepository statistiky, AktivitaRepository aktivity, PlanService plan,
                                     ProfilService profil, OdhadVykonnosti odhad) {
        this.odhad = odhad;
        this.statistiky = statistiky;
        this.aktivity = aktivity;
        this.plan = plan;
        this.profil = profil;
    }

    @Override
    public VysledokVyhodnotenia vyhodnot(TreningovaAktivita a) {
        VykonnostnyProfil p = profil.vykonnostnyProfil(a.getCyklistaId());
        double tss = tssAktivity(a.getTrvanieS(), a.getNormVykonW(), a.getPriemTep(), a.getRpe(), p, a.getSport());
        a.setTss(tss);

        Double planovany = null;
        Double odchylka = null;
        TreningovaJednotka j = a.getJednotka();
        if (j != null) {
            j.oznacAbsolvovanu(tss);
            planovany = j.getPlanovanyTSS();
            odchylka = planovany != null && planovany > 0 ? Math.round((tss - planovany) / planovany * 1000) / 10.0 : null;
            j.oznacVyhodnotenu();
        }
        StatistikaVykonnosti s = aktualizujStatistiku(a.getCyklistaId(), a.getZaciatok().toLocalDate());
        // staré tréningy (napr. import histórie) nadchádzajúci plán neovplyvnia
        int upravene = a.getZaciatok().toLocalDate().isBefore(LocalDate.now().minusDays(6)) ? 0 : prisposobPlan(a.getCyklistaId());
        return new VysledokVyhodnotenia(tss, planovany, odchylka, s.getForma(), upravene);
    }

    /** Prehodnotenie uloženej aktivity po zmene RPE: TSS, spárovaná jednotka, kondícia od dňa aktivity a plán. */
    @Override
    public VysledokVyhodnotenia prehodnot(TreningovaAktivita a) {
        VykonnostnyProfil p = profil.vykonnostnyProfil(a.getCyklistaId());
        double tss = tssAktivity(a.getTrvanieS(), a.getNormVykonW(), a.getPriemTep(), a.getRpe(), p, a.getSport());
        a.setTss(tss);
        TreningovaJednotka j = a.getJednotka();
        if (j != null) {
            j.aktualizujSkutocnyTSS(tss);
        }
        StatistikaVykonnosti s = aktualizujStatistiku(a.getCyklistaId(), a.getZaciatok().toLocalDate());
        int upravene = a.getZaciatok().toLocalDate().isBefore(LocalDate.now().minusDays(6)) ? 0 : prisposobPlan(a.getCyklistaId());
        Double planovany = j == null ? null : j.getPlanovanyTSS();
        Double odchylka = planovany != null && planovany > 0 ? Math.round((tss - planovany) / planovany * 1000) / 10.0 : null;
        return new VysledokVyhodnotenia(tss, planovany, odchylka, s.getForma(), upravene);
    }

    @Override
    public void prepocitajOd(Long cyklistaId, LocalDate den) {
        odhad.aktualizujAutomaticke(cyklistaId);
        aktualizujStatistiku(cyklistaId, den);
        if (!den.isBefore(LocalDate.now().minusDays(6))) {
            prisposobPlan(cyklistaId);
        }
    }

    /** Ručná úprava alebo zrušenie tréningu v kalendári mení plánovanú záťaž – plnenie plánu a úprava intenzity. */
    @EventListener
    public void priZmenePlanu(sk.uniza.fri.cadence.plan.PlanZmenenyEvent udalost) {
        LocalDate dnes = LocalDate.now();
        aktualizujStatistiku(udalost.cyklistaId(), udalost.od().isAfter(dnes) ? dnes : udalost.od());
        if (!udalost.od().isBefore(dnes.minusDays(6))) {
            prisposobPlan(udalost.cyklistaId());
        }
    }

    @Override
    public void aktualizujOdhadVykonnosti(Long cyklistaId) {
        odhad.aktualizujAutomaticke(cyklistaId);
    }

    @EventListener
    public void priZmeneVykonnosti(VykonnostZmenenaEvent udalost) {
        prepocitajZataz(udalost.cyklistaId());
    }

    /** TSS závisí od FTP a tepových hodnôt – po zmene profilu sa prepočíta záťaž tréningov za rok a s ňou kondícia a forma. */
    public void prepocitajZataz(Long cyklistaId) {
        LocalDate dnes = LocalDate.now();
        List<TreningovaAktivita> zoznam = aktivity.najdiVObdobi(cyklistaId, dnes.minusDays(365), dnes);
        if (zoznam.isEmpty()) {
            return;
        }
        VykonnostnyProfil p = profil.vykonnostnyProfil(cyklistaId);
        for (TreningovaAktivita a : zoznam) {
            double tss = tssAktivity(a.getTrvanieS(), a.getNormVykonW(), a.getPriemTep(), a.getRpe(), p, a.getSport());
            a.setTss(tss);
            if (a.getJednotka() != null) {
                a.getJednotka().aktualizujSkutocnyTSS(tss);
            }
        }
        aktualizujStatistiku(cyklistaId, zoznam.get(0).getZaciatok().toLocalDate());
    }

    @Override
    @Transactional(readOnly = true)
    public double odhadniTSS(Long cyklistaId, UdajeAktivity u, Integer rpe) {
        return tssAktivity(u.trvanieS(), u.normalizovanyVykon(), u.priemernyTep(), rpe, profil.vykonnostnyProfil(cyklistaId), u.sport());
    }

    double tssAktivity(int trvanieS, Integer npW, Integer priemTep, Integer rpe, VykonnostnyProfil p) {
        return tssAktivity(trvanieS, npW, priemTep, rpe, p, DruhSportu.CYKLISTIKA);
    }

    /**
     * TSS z výkonu (len cyklistika – FTP je cyklistické), inak z tepu (hrTSS), inak z RPE,
     * inak z predpokladanej intenzity športu (jazda IF 0,65, beh 0,75, posilňovňa 0,60, iné 0,55).
     * Pri behu, posilňovni a iných športoch má zadané RPE prednosť pred tepom – tep v posilňovni záťaž skresľuje
     * a prah je nastavený pre bicykel.
     */
    double tssAktivity(int trvanieS, Integer npW, Integer priemTep, Integer rpe, VykonnostnyProfil p, DruhSportu sport) {
        DruhSportu s = sport == null ? DruhSportu.CYKLISTIKA : sport;
        if (s == DruhSportu.CYKLISTIKA && npW != null && p.getFtpW() != null) {
            return vypocitajTSS(trvanieS, npW, p.getFtpW());
        }
        if (s != DruhSportu.CYKLISTIKA && rpe != null) {
            return odhadniTSS(trvanieS, rpe);
        }
        if (priemTep != null && p.getMaxTep() != null && p.getPokojovyTep() != null) {
            double prah = p.odhadPrahovehoTepu();
            double intenzita = Math.max(0.4, Math.min(1.15, (priemTep - p.getPokojovyTep()) / (prah - p.getPokojovyTep())));
            return zaokruhli(trvanieS / 3600.0 * intenzita * intenzita * 100);
        }
        if (rpe != null) {
            return odhadniTSS(trvanieS, rpe);
        }
        double i = s.predpokladanaIntenzita();
        return zaokruhli(trvanieS / 3600.0 * i * i * 100);
    }

    /** TSS = (t[s] · NP · IF) / (FTP · 3600) · 100, kde IF = NP / FTP. */
    public double vypocitajTSS(int trvanieS, double npW, int ftpW) {
        double intenzita = npW / ftpW;
        return zaokruhli(trvanieS * npW * intenzita / (ftpW * 3600.0) * 100);
    }

    /** Odhad TSS zo subjektívneho hodnotenia námahy RPE 1 – 10, ak chýba výkon aj tep. */
    public double odhadniTSS(int trvanieS, int rpe) {
        double[] intenzita = {0.50, 0.55, 0.60, 0.65, 0.70, 0.75, 0.82, 0.88, 0.95, 1.05};
        double i = intenzita[Math.max(1, Math.min(10, rpe)) - 1];
        return zaokruhli(trvanieS / 3600.0 * i * i * 100);
    }

    /**
     * UC16 – pružné prispôsobenie plánu skutočnosti. Porovná plánovanú záťaž posledných 7 dní so skutočnou záťažou
     * zo všetkých tréningov (aj synchronizovaných behov, posilňovne a jázd mimo plánu) a podľa toho a podľa formy
     * nastaví intenzitu tréningov na najbližších 7 dní. Výpočet vychádza zo stavu, nie z poslednej aktivity,
     * preto ho možno spúšťať opakovane – úpravy sa nesčítavajú a po vyrovnaní sa plán vráti k pôvodným hodnotám.
     *
     * @return počet tréningov, ktorým sa zmenila intenzita
     */
    public int prisposobPlan(Long cyklistaId) {
        LocalDate dnes = LocalDate.now();
        Zataz z = zataz(cyklistaId);
        double faktor = z.faktor();
        String dovod = dovodPrisposobenia(z.planovane(), z.skutocne(), z.forma(), faktor);
        int zmenene = 0;
        for (TreningovaJednotka j : plan.jednotky(cyklistaId, dnes.plusDays(1), dnes.plusDays(7))) {
            zmenene += zmenIntenzitu(cyklistaId, j, faktorJednotky(faktor, j.getTyp()), dovod);
        }
        return zmenene;
    }

    /**
     * Úprava dnešných tréningov podľa ranného dotazníka. Platí prísnejšia z úprav podľa stavu a podľa záťaže; pri zlom
     * stave sa zľahčí aj ľahký tréning, preteky a aktivácia ostávajú.
     *
     * @return počet tréningov, ktorým sa zmenila intenzita
     */
    public int prisposobDnesok(Long cyklistaId, RannyDotaznik.Pripravenost pripravenost) {
        LocalDate dnes = LocalDate.now();
        double podlaZataze = Math.min(1.0, zataz(cyklistaId).faktor());
        String dovod = switch (pripravenost) {
            case DOBRA -> "ranný dotazník – pripravený na tréning";
            case ZNIZENA -> "ranný dotazník – znížená pripravenosť";
            case NIZKA -> "ranný dotazník – nízka pripravenosť";
        };
        int zmenene = 0;
        for (TreningovaJednotka j : plan.jednotky(cyklistaId, dnes, dnes)) {
            zmenene += zmenIntenzitu(cyklistaId, j,
                Math.min(faktorJednotky(podlaZataze, j.getTyp()), faktorJednotky(pripravenost.faktor(), j.getTyp())), dovod);
        }
        return zmenene;
    }

    private int zmenIntenzitu(Long cyklistaId, TreningovaJednotka j, double faktor, String dovod) {
        double pred = j.getIntenzitaIF();
        if (!j.getStav().jeAktivna() || !j.prisposob(faktor)) {
            return 0;
        }
        plan.zaznamenajUpravu(cyklistaId, j, DruhUpravy.INTENZITA, String.format(SK, "%s (%d. %d.): intenzita %.2f → %.2f",
            j.getPopis(), j.getDatum().getDayOfMonth(), j.getDatum().getMonthValue(), pred, j.getIntenzitaIF()), dovod);
        return 1;
    }

    /** Plánovaná a skutočná záťaž posledných 7 dní, aktuálna forma a z nich faktor intenzity. */
    private record Zataz(double planovane, double skutocne, double forma, double faktor) {
    }

    private Zataz zataz(Long cyklistaId) {
        LocalDate dnes = LocalDate.now();
        double planovane = 0;
        for (TreningovaJednotka j : plan.jednotky(cyklistaId, dnes.minusDays(6), dnes)) {
            boolean dnesnaNeodjazdena = j.getDatum().equals(dnes) && j.getStav().jeAktivna();
            if (j.getStav() != StavJednotky.ZRUSENA && !dnesnaNeodjazdena && j.getPlanovanyTSS() != null) {
                planovane += j.getPovodnaIntenzitaIF() == null ? j.getPlanovanyTSS()
                    : TreningovaJednotka.tss(j.getPlanovaneTrvanieMin(), j.getPovodnaIntenzitaIF());
            }
        }
        double skutocne = aktivity.najdiVObdobi(cyklistaId, dnes.minusDays(6), dnes).stream()
            .mapToDouble(x -> x.getTss() == null ? 0 : x.getTss()).sum();
        double forma = statistiky.findTopByCyklistaIdOrderByDatumDesc(cyklistaId).map(StatistikaVykonnosti::getForma).orElse(0.0);
        return new Zataz(planovane, skutocne, forma, faktorPrisposobenia(planovane, skutocne, forma));
    }

    private static final java.util.Locale SK = java.util.Locale.forLanguageTag("sk");

    /** Zrozumiteľný dôvod úpravy do histórie. */
    static String dovodPrisposobenia(double planovane7, double skutocne7, double formaTSB, double faktor) {
        if (formaTSB < PRAH_UNAVY_TSB) {
            return String.format(SK, "veľká únava – forma %.0f (pod %.0f)", formaTSB, PRAH_UNAVY_TSB);
        }
        String bilancia = planovane7 > 0
            ? String.format(SK, "záťaž za 7 dní %.0f TSS oproti plánu %.0f (%+.0f %%)", skutocne7, planovane7, (skutocne7 / planovane7 - 1) * 100)
            : String.format(SK, "záťaž za 7 dní %.0f TSS, bez plánovaných tréningov", skutocne7);
        if (faktor < 1) {
            return bilancia + " – tréningy sú ľahšie";
        }
        if (faktor > 1) {
            return bilancia + String.format(SK, ", forma %+.0f – tréningy sú mierne náročnejšie", formaTSB);
        }
        return bilancia + " – v súlade s plánom, návrat k pôvodnej intenzite";
    }

    /**
     * Faktor intenzity nadchádzajúcich tréningov:
     * <ul>
     *   <li>forma TSB pod −30 (veľká únava) → 0,85,</li>
     *   <li>skutočná záťaž za 7 dní o viac ako 20 % nad plánom → zníženie úmerne prebytku, najviac na 0,85,</li>
     *   <li>o viac ako 20 % pod plánom a cyklista je oddýchnutý (TSB nad −10) → mierne zvýšenie, najviac 1,08,</li>
     *   <li>inak 1 – pôvodný plán.</li>
     * </ul>
     */
    static double faktorPrisposobenia(double planovane7, double skutocne7, double formaTSB) {
        if (formaTSB < PRAH_UNAVY_TSB) {
            return MIN_FAKTOR;
        }
        if (planovane7 <= 0) {
            return 1.0;
        }
        double pomer = skutocne7 / planovane7;
        if (pomer > 1 + PRAH_ODCHYLKY) {
            return Math.round(Math.max(MIN_FAKTOR, 1 - (pomer - 1) * 0.5) * 100) / 100.0;
        }
        if (pomer < 1 - PRAH_ODCHYLKY && formaTSB > -10) {
            return Math.round(Math.min(MAX_FAKTOR, 1 + (1 - pomer) * 0.25) * 100) / 100.0;
        }
        return 1.0;
    }

    /**
     * Náročné tréningy sa menia naplno, ľahké polovičným krokom; regenerácia sa nikdy nezintenzívňuje
     * a preteky s aktiváciou pred nimi sa nemenia vôbec.
     */
    static double faktorJednotky(double faktor, TypJednotky typ) {
        if (typ == TypJednotky.PRETEKY || typ == TypJednotky.AKTIVACIA) {
            return 1.0;
        }
        if (typ.jeNarocna()) {
            return faktor;
        }
        if (faktor > 1 && typ == TypJednotky.REGENERACIA) {
            return 1.0;
        }
        return Math.round((1 + (faktor - 1) / 2) * 100) / 100.0;
    }

    /** Doplní denné štatistiky po dnešok (kondícia a únava klesajú aj v dňoch bez tréningu). */
    public StatistikaVykonnosti doplnStatistiky(Long cyklistaId) {
        Optional<StatistikaVykonnosti> posledna = statistiky.findTopByCyklistaIdOrderByDatumDesc(cyklistaId);
        LocalDate dnes = LocalDate.now();
        if (posledna.isPresent() && !posledna.get().getDatum().isBefore(dnes)) {
            return posledna.get();
        }
        LocalDate od = posledna.map(s -> s.getDatum().plusDays(1))
            .orElseGet(() -> aktivity.findFirstByCyklistaIdOrderByZaciatokAsc(cyklistaId)
                .map(a -> a.getZaciatok().toLocalDate()).orElse(dnes));
        return aktualizujStatistiku(cyklistaId, od);
    }

    /** Prepočet denných štatistík od zadaného dňa po dnešok. */
    public StatistikaVykonnosti aktualizujStatistiku(Long cyklistaId, LocalDate od) {
        LocalDate dnes = LocalDate.now();
        LocalDate koniec = od.isAfter(dnes) ? od : dnes;
        Optional<StatistikaVykonnosti> predosla = statistiky.findTopByCyklistaIdAndDatumLessThanOrderByDatumDesc(cyklistaId, od);
        LocalDate start = od;
        if (predosla.isPresent() && predosla.get().getDatum().isBefore(od.minusDays(1))) {
            start = predosla.get().getDatum().plusDays(1);
        }
        double ctl = predosla.map(StatistikaVykonnosti::getCtl).orElse(0.0);
        double atl = predosla.map(StatistikaVykonnosti::getAtl).orElse(0.0);

        Map<LocalDate, Double> tssPodlaDna = aktivity.najdiVObdobi(cyklistaId, start.minusDays(6), koniec).stream()
            .collect(Collectors.groupingBy(a -> a.getZaciatok().toLocalDate(),
                Collectors.summingDouble(a -> a.getTss() == null ? 0 : a.getTss())));
        List<TreningovaJednotka> jednotky = plan.jednotky(cyklistaId, start.minusDays(27), koniec);
        Map<LocalDate, StatistikaVykonnosti> existujuce = new HashMap<>();
        statistiky.findByCyklistaIdAndDatumBetweenOrderByDatum(cyklistaId, start, koniec).forEach(s -> existujuce.put(s.getDatum(), s));

        StatistikaVykonnosti s = null;
        for (LocalDate d = start; !d.isAfter(koniec); d = d.plusDays(1)) {
            double tss = tssPodlaDna.getOrDefault(d, 0.0);
            s = existujuce.getOrDefault(d, new StatistikaVykonnosti(cyklistaId, d));
            s.aktualizuj(ctl, atl, tss, K_CTL, K_ATL);
            double tyzden = 0;
            for (int i = 0; i < 7; i++) {
                tyzden += tssPodlaDna.getOrDefault(d.minusDays(i), 0.0);
            }
            s.nastavSuhrn(tyzden, plneniePlanu(jednotky, d));
            statistiky.save(s);
            ctl = s.getCtl();
            atl = s.getAtl();
        }
        return s;
    }

    /** Plnenie plánu za posledných 28 dní: skutočný TSS (najviac do výšky plánu) / plánovaný TSS vyriešených jednotiek. */
    static Double plneniePlanu(List<TreningovaJednotka> jednotky, LocalDate den) {
        double plan = 0;
        double skutocnost = 0;
        for (TreningovaJednotka j : jednotky) {
            if (j.getDatum().isAfter(den) || j.getDatum().isBefore(den.minusDays(27)) || !VYRIESENE.contains(j.getStav())) {
                continue;
            }
            double planovany = j.getPlanovanyTSS() == null ? 0 : j.getPlanovanyTSS();
            plan += planovany;
            skutocnost += Math.min(planovany, j.getSkutocnyTSS() == null ? 0 : j.getSkutocnyTSS());
        }
        return plan == 0 ? null : skutocnost / plan * 100;
    }

    private static double zaokruhli(double h) {
        return Math.round(h * 10) / 10.0;
    }
}
