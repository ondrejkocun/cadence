package sk.uniza.fri.cadence.plan;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sk.uniza.fri.cadence.profil.ProfilService;
import sk.uniza.fri.cadence.profil.VykonnostnyProfil;
import sk.uniza.fri.cadence.sezona.CyklistickaSezona;
import sk.uniza.fri.cadence.sezona.Preteky;
import sk.uniza.fri.cadence.sezona.PretekyZmeneneEvent;
import sk.uniza.fri.cadence.sezona.PrioritaPretekov;
import sk.uniza.fri.cadence.sezona.SezonaService;
import sk.uniza.fri.cadence.spolocne.NenajdeneException;
import sk.uniza.fri.cadence.spolocne.KonfliktException;
import sk.uniza.fri.cadence.spolocne.NeplatnaPoziadavkaException;

/** Tvorba, potvrdenie a prepočet tréningového plánu (UC08 – UC10, FR-09 – FR-12). */
@Service
@Transactional
public class PlanService {

    private final TreningovyPlanRepository plany;
    private final TreningovaJednotkaRepository jednotky;
    private final SezonaService sezony;
    private final ProfilService profil;
    private UpravaPlanuRepository upravy;
    private org.springframework.context.ApplicationEventPublisher udalosti;

    @org.springframework.beans.factory.annotation.Autowired
    void setUdalosti(org.springframework.context.ApplicationEventPublisher udalosti) {
        this.udalosti = udalosti;
    }

    @org.springframework.beans.factory.annotation.Autowired
    void setUpravy(UpravaPlanuRepository upravy) {
        this.upravy = upravy;
    }

    public PlanService(TreningovyPlanRepository plany, TreningovaJednotkaRepository jednotky, SezonaService sezony, ProfilService profil) {
        this.plany = plany;
        this.jednotky = jednotky;
        this.sezony = sezony;
        this.profil = profil;
    }

    /** UC08 – overí vstupy (scenár A1), zozbiera preteky a vytvorí návrh plánu od zadaného dňa. */
    public TreningovyPlan navrhniPlan(Long cyklistaId, Long sezonaId, LocalDate dnes) {
        CyklistickaSezona sezona = sezony.sezona(cyklistaId, sezonaId);
        List<Preteky> preteky = sezony.preteky(cyklistaId, sezonaId);
        Map<DayOfWeek, Integer> dostupnost = profil.dostupnostPodlaDna(cyklistaId);
        VykonnostnyProfil vykonnost = profil.vykonnostnyProfil(cyklistaId);

        LocalDate od = dnes.isAfter(sezona.getZaciatok()) ? dnes : sezona.getZaciatok();
        List<String> chyby = new ArrayList<>();
        if (vykonnost.getFtpW() == null) {
            chyby.add("Doplňte FTP vo výkonnostnom profile.");
        }
        if (dostupnost.values().stream().noneMatch(m -> m >= 30)) {
            chyby.add("Zadajte časovú dostupnosť – aspoň jeden deň s 30 a viac minútami.");
        }
        if (preteky.stream().noneMatch(p -> p.getPriorita() != PrioritaPretekov.C && !p.getDatum().isBefore(od))) {
            chyby.add("Pridajte do sezóny aspoň jedny nadchádzajúce preteky s prioritou A alebo B.");
        }
        if (!od.isBefore(sezona.getKoniec())) {
            chyby.add("Sezóna už skončila.");
        }
        if (!chyby.isEmpty()) {
            throw new NeplatnaPoziadavkaException("Na vytvorenie plánu chýbajú údaje.", chyby);
        }

        Optional<TreningovyPlan> existujuci = plany.findBySezonaId(sezonaId);
        if (existujuci.isPresent()) {
            if (existujuci.get().getStav() == StavPlanu.POTVRDENY) {
                throw new KonfliktException("Plán sezóny je už potvrdený – použite prepočet plánu.");
            }
            plany.delete(existujuci.get());
            plany.flush();
        }
        TreningovyPlan plan = new TreningovyPlan(sezonaId);
        plan.vytvorPeriodizaciu(od, sezona.getKoniec(), preteky, dostupnost);
        return plany.save(plan);
    }

    public TreningovyPlan potvrd(Long cyklistaId, Long planId) {
        TreningovyPlan plan = vlastnyPlan(cyklistaId, planId);
        plan.potvrd();
        return plan;
    }

    /** Prepočet plánu od zajtrajška – po zmene pretekov, dostupnosti alebo na žiadosť cyklistu. */
    public TreningovyPlan prepocitaj(Long cyklistaId, Long planId, LocalDate od) {
        TreningovyPlan plan = vlastnyPlan(cyklistaId, planId);
        CyklistickaSezona sezona = sezony.sezona(cyklistaId, plan.getSezonaId());
        LocalDate zaciatok = od.isBefore(sezona.getZaciatok()) ? sezona.getZaciatok() : od;
        plan.prepocitaj(zaciatok, sezona.getKoniec(), sezony.preteky(cyklistaId, sezona.getId()), profil.dostupnostPodlaDna(cyklistaId));
        return plan;
    }

    @EventListener
    public void priZmenePretekov(PretekyZmeneneEvent udalost) {
        plany.findBySezonaId(udalost.sezonaId()).ifPresent(plan -> {
            LocalDate zajtra = LocalDate.now().plusDays(1);
            if (plan.getStav() == StavPlanu.POTVRDENY) {
                long predtym = aktivneOd(plan, zajtra);
                prepocitaj(udalost.cyklistaId(), plan.getId(), zajtra);
                long teraz = aktivneOd(plan, zajtra);
                zaznamenajUpravu(udalost.cyklistaId(), null, DruhUpravy.PREPOCET, "Plán od " + den(zajtra)
                    + " prepočítaný – obdobia, preteky, aktivácia a regenerácia (tréningov: " + predtym + " → " + teraz + ")",
                    udalost.dovod());
                // záťaž na nové tréningy: plnenie plánu a pružné prispôsobenie intenzity podľa aktuálnej formy
                udalosti.publishEvent(new PlanZmenenyEvent(udalost.cyklistaId(), LocalDate.now()));
            } else {
                CyklistickaSezona s = sezony.sezona(udalost.cyklistaId(), plan.getSezonaId());
                LocalDate od = plan.getObdobia().isEmpty() ? s.getZaciatok() : plan.getObdobia().get(0).getDatumOd();
                plan.vytvorPeriodizaciu(od, s.getKoniec(), sezony.preteky(udalost.cyklistaId(), s.getId()),
                    profil.dostupnostPodlaDna(udalost.cyklistaId()));
            }
        });
    }

    private static long aktivneOd(TreningovyPlan plan, LocalDate od) {
        return plan.getObdobia().stream().flatMap(o -> o.getJednotky().stream())
            .filter(j -> !j.getDatum().isBefore(od) && j.getStav().jeAktivna()).count();
    }

    @Transactional(readOnly = true)
    public Optional<TreningovyPlan> planSezony(Long cyklistaId, Long sezonaId) {
        sezony.sezona(cyklistaId, sezonaId);
        return plany.findBySezonaId(sezonaId);
    }

    @Transactional(readOnly = true)
    public List<TreningovaJednotka> jednotky(Long cyklistaId, LocalDate od, LocalDate doDna) {
        return jednotky.najdiVObdobi(cyklistaId, od, doDna);
    }

    @Transactional(readOnly = true)
    public List<TreningovaJednotka> naParovanie(Long cyklistaId, LocalDate den) {
        return jednotky.najdiNaParovanie(cyklistaId, den);
    }

    public TreningovaJednotka presun(Long cyklistaId, Long jednotkaId, LocalDate novyDatum) {
        TreningovaJednotka j = vlastnaJednotka(cyklistaId, jednotkaId);
        if (novyDatum.isBefore(LocalDate.now())) {
            throw new NeplatnaPoziadavkaException("Tréning nemožno presunúť do minulosti.");
        }
        LocalDate povodny = j.getDatum();
        j.presun(novyDatum);
        if (!povodny.equals(novyDatum)) {
            zaznamenajUpravu(cyklistaId, j, DruhUpravy.PRESUN, j.getPopis() + ": presunuté z " + den(povodny) + " na " + den(novyDatum), null);
        }
        return j;
    }

    /** Ručná oprava tréningu v kalendári – typ, popis, trvanie a intenzita (len tréning, ktorý ešte len príde). */
    public TreningovaJednotka uprav(Long cyklistaId, Long jednotkaId, TypJednotky typ, String popis, int trvanieMin, double intenzitaIF) {
        TreningovaJednotka j = vlastnaJednotka(cyklistaId, jednotkaId);
        if (!j.getStav().jeAktivna()) {
            throw new NeplatnaPoziadavkaException("Upraviť možno len naplánovaný tréning. Absolvovaný tréning upravte v jeho zázname.");
        }
        if (typ == TypJednotky.PRETEKY) {
            throw new NeplatnaPoziadavkaException("Preteky sa upravujú v detaile pretekov.");
        }
        String pred = String.format(java.util.Locale.forLanguageTag("sk"), "%s %d min, IF %.2f", j.getPopis(), j.getPlanovaneTrvanieMin(), j.getIntenzitaIF());
        j.nahrad(typ, popis.strip(), trvanieMin, intenzitaIF);
        zaznamenajUpravu(cyklistaId, j, DruhUpravy.UPRAVA, den(j.getDatum()) + ": " + pred + " → "
            + String.format(java.util.Locale.forLanguageTag("sk"), "%s %d min, IF %.2f", j.getPopis(), j.getPlanovaneTrvanieMin(), j.getIntenzitaIF()),
            "ručná úprava v kalendári");
        udalosti.publishEvent(new PlanZmenenyEvent(cyklistaId, j.getDatum()));
        return j;
    }

    /** Zrušenie tréningu z kalendára; plnenie plánu a nadchádzajúce tréningy sa prepočítajú. */
    public void zrus(Long cyklistaId, Long jednotkaId) {
        TreningovaJednotka j = vlastnaJednotka(cyklistaId, jednotkaId);
        if (j.getTyp() == TypJednotky.PRETEKY) {
            throw new NeplatnaPoziadavkaException("Preteky sa mažú v detaile pretekov.");
        }
        if (!j.getStav().jeAktivna() && j.getStav() != StavJednotky.VYNECHANA) {
            throw new NeplatnaPoziadavkaException("Tréning už má zaznamenanú aktivitu – zmažte najprv ju.");
        }
        j.zrusRucne();
        zaznamenajUpravu(cyklistaId, j, DruhUpravy.ZRUSENIE, j.getPopis() + " (" + den(j.getDatum()) + ") odstránený z kalendára",
            "zrušené cyklistom");
        udalosti.publishEvent(new PlanZmenenyEvent(cyklistaId, j.getDatum()));
    }

    /** Zápis do histórie úprav plánu. */
    public void zaznamenajUpravu(Long cyklistaId, TreningovaJednotka j, DruhUpravy druh, String popis, String dovod) {
        upravy.save(new UpravaPlanu(cyklistaId, j, druh, popis, dovod));
    }

    @Transactional(readOnly = true)
    public List<UpravaPlanu> upravy(Long cyklistaId, int dni) {
        return upravy.findByCyklistaIdAndVytvorenaGreaterThanEqualOrderByVytvorenaDescIdDesc(cyklistaId,
            LocalDate.now().minusDays(dni).atStartOfDay());
    }

    /**
     * Vynechaný náročný tréning sa presunie na najbližší vhodný deň namiesto ľahkej jednotky (pravidlá v PresunVynechaneho).
     * @return jednotka, ktorá tréning prevzala
     */
    public Optional<TreningovaJednotka> presunVynechanu(Long cyklistaId, TreningovaJednotka vynechana, LocalDate dnes) {
        List<TreningovaJednotka> okolie = jednotky.najdiVObdobi(cyklistaId, vynechana.getDatum().minusDays(1),
            vynechana.getDatum().plusDays(PresunVynechaneho.DNI_DOPREDU + 3));
        Optional<TreningovaJednotka> ciel = PresunVynechaneho.ciel(vynechana, okolie, dnes);
        ciel.ifPresent(c -> {
            String nahradena = c.getPopis();
            int trvanie = PresunVynechaneho.trvanie(vynechana, c, profil.dostupnostPodlaDna(cyklistaId));
            double intenzita = vynechana.getPovodnaIntenzitaIF() != null ? vynechana.getPovodnaIntenzitaIF() : vynechana.getIntenzitaIF();
            c.nahrad(vynechana.getTyp(), vynechana.getPopis() + " (" + PresunVynechaneho.ZNACKA + den(vynechana.getDatum()) + ")",
                trvanie, intenzita);
            zaznamenajUpravu(cyklistaId, c, DruhUpravy.PRESUN_VYNECHANEHO,
                vynechana.getPopis() + ": presunuté z " + den(vynechana.getDatum()) + " na " + den(c.getDatum()) + " namiesto „" + nahradena + "“",
                "kľúčový tréning bol vynechaný – nahradil najbližší ľahký tréning s voľným dňom pred aj po ňom");
        });
        return ciel;
    }

    private static String den(LocalDate d) {
        return d.getDayOfMonth() + ". " + d.getMonthValue() + ".";
    }

    public TreningovaJednotka obnov(Long cyklistaId, Long jednotkaId) {
        TreningovaJednotka j = vlastnaJednotka(cyklistaId, jednotkaId);
        String pred = String.format(java.util.Locale.forLanguageTag("sk"), "%.2f", j.getIntenzitaIF());
        j.obnovPovodny();
        zaznamenajUpravu(cyklistaId, j, DruhUpravy.OBNOVA, j.getPopis() + ": obnovená pôvodná intenzita " + pred + " → "
            + String.format(java.util.Locale.forLanguageTag("sk"), "%.2f", j.getIntenzitaIF()), null);
        return j;
    }

    @Transactional(readOnly = true)
    public TreningovaJednotka vlastnaJednotka(Long cyklistaId, Long jednotkaId) {
        return jednotky.najdiVlastnu(jednotkaId, cyklistaId).orElseThrow(() -> new NenajdeneException("Tréning neexistuje."));
    }

    /** Týždenný súhrn plánu – plánovaný TSS a hodiny po týždňoch (pondelok). */
    public static List<TyzdenDTO> tyzdne(TreningovyPlan plan) {
        Map<LocalDate, double[]> mapa = new TreeMap<>();
        plan.getObdobia().forEach(o -> o.getJednotky().stream().filter(j -> j.getStav() != StavJednotky.ZRUSENA).forEach(j -> {
            double[] s = mapa.computeIfAbsent(j.getDatum().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)), k -> new double[3]);
            s[0] += j.getPlanovanyTSS();
            s[1] += j.getPlanovaneTrvanieMin() / 60.0;
            s[2] += j.getSkutocnyTSS() == null ? 0 : j.getSkutocnyTSS();
        }));
        List<TyzdenDTO> vysledok = new ArrayList<>();
        mapa.forEach((pondelok, s) -> {
            TypObdobia typ = plan.getObdobia().stream()
                .filter(o -> !pondelok.plusDays(3).isBefore(o.getDatumOd()) && !pondelok.plusDays(3).isAfter(o.getDatumDo()))
                .map(TreningoveObdobie::getTyp).findFirst().orElse(null);
            vysledok.add(new TyzdenDTO(pondelok, Math.round(s[0] * 10) / 10.0, Math.round(s[1] * 10) / 10.0,
                Math.round(s[2] * 10) / 10.0, typ));
        });
        return vysledok;
    }

    private TreningovyPlan vlastnyPlan(Long cyklistaId, Long planId) {
        TreningovyPlan plan = plany.findById(planId).orElseThrow(() -> new NenajdeneException("Plán neexistuje."));
        sezony.sezona(cyklistaId, plan.getSezonaId());
        return plan;
    }

    public record TyzdenDTO(LocalDate pondelok, double planovanyTSS, double hodiny, double skutocnyTSS, TypObdobia obdobie) {
    }
}
