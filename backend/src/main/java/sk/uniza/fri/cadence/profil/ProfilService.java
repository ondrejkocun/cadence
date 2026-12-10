package sk.uniza.fri.cadence.profil;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sk.uniza.fri.cadence.spolocne.KonfliktException;
import sk.uniza.fri.cadence.spolocne.NenajdeneException;
import sk.uniza.fri.cadence.spolocne.NeplatnaPoziadavkaException;

/** Biznis logika balíčka Profil a ciele (FR-01 – FR-04). */
@Service
@Transactional
public class ProfilService {

    private final CyklistaRepository cyklisti;
    private final VykonnostnyProfilRepository profily;
    private final TreningovyCielRepository ciele;
    private final CasovaDostupnostRepository dostupnost;
    private final PrepojeniePlatformyRepository prepojenia;
    private final PasswordEncoder hesla;
    private final ApplicationEventPublisher udalosti;
    private DennyPokojovyTepRepository pokojoveTepy;

    @org.springframework.beans.factory.annotation.Autowired
    void setPokojoveTepy(DennyPokojovyTepRepository pokojoveTepy) {
        this.pokojoveTepy = pokojoveTepy;
    }

    public ProfilService(CyklistaRepository cyklisti, VykonnostnyProfilRepository profily, TreningovyCielRepository ciele,
                         CasovaDostupnostRepository dostupnost, PrepojeniePlatformyRepository prepojenia, PasswordEncoder hesla,
                         ApplicationEventPublisher udalosti) {
        this.udalosti = udalosti;
        this.cyklisti = cyklisti;
        this.profily = profily;
        this.ciele = ciele;
        this.dostupnost = dostupnost;
        this.prepojenia = prepojenia;
        this.hesla = hesla;
    }

    public Cyklista registruj(String meno, String priezvisko, String email, String heslo) {
        if (cyklisti.existsByEmailIgnoreCase(email)) {
            throw new KonfliktException("Účet s týmto e-mailom už existuje.");
        }
        Cyklista c = cyklisti.save(new Cyklista(meno, priezvisko, email.trim().toLowerCase(), hesla.encode(heslo)));
        profily.save(new VykonnostnyProfil(c.getId()));
        return c;
    }

    @Transactional(readOnly = true)
    public Cyklista prihlas(String email, String heslo) {
        return cyklisti.findByEmailIgnoreCase(email.trim())
            .filter(c -> hesla.matches(heslo, c.getHesloHash()))
            .orElseThrow(() -> new NeplatnaPoziadavkaException("Nesprávny e-mail alebo heslo."));
    }

    @Transactional(readOnly = true)
    public Cyklista cyklista(Long id) {
        return cyklisti.findById(id).orElseThrow(() -> new NenajdeneException("Cyklista neexistuje."));
    }

    public VykonnostnyProfil vykonnostnyProfil(Long cyklistaId) {
        return profily.findByCyklistaId(cyklistaId).orElseGet(() -> profily.save(new VykonnostnyProfil(cyklistaId)));
    }

    public Cyklista upravUdaje(Long cyklistaId, String meno, String priezvisko, LocalDate datumNarodenia, Double hmotnostKg) {
        Cyklista c = cyklista(cyklistaId);
        c.upravProfil(meno, priezvisko, datumNarodenia, hmotnostKg);
        return c;
    }

    public VykonnostnyProfil aktualizujVykonnost(Long cyklistaId, Integer ftpW, Integer maxTep, Integer pokojovyTep) {
        return aktualizujVykonnost(cyklistaId, ftpW, maxTep, pokojovyTep, vykonnostnyProfil(cyklistaId).getPrahovyTep());
    }

    public VykonnostnyProfil aktualizujVykonnost(Long cyklistaId, Integer ftpW, Integer maxTep, Integer pokojovyTep, Integer prahovyTep) {
        if (maxTep != null && pokojovyTep != null && pokojovyTep >= maxTep) {
            throw new NeplatnaPoziadavkaException("Pokojový tep musí byť nižší ako maximálny.");
        }
        if (prahovyTep != null && ((maxTep != null && prahovyTep >= maxTep) || (pokojovyTep != null && prahovyTep <= pokojovyTep))) {
            throw new NeplatnaPoziadavkaException("Prahový tep musí byť medzi pokojovým a maximálnym tepom.");
        }
        VykonnostnyProfil p = vykonnostnyProfil(cyklistaId);
        boolean zmena = !java.util.Objects.equals(p.getFtpW(), ftpW) || !java.util.Objects.equals(p.getMaxTep(), maxTep)
            || !java.util.Objects.equals(p.getPokojovyTep(), pokojovyTep) || !java.util.Objects.equals(p.getPrahovyTep(), prahovyTep);
        p.aktualizuj(ftpW, maxTep, pokojovyTep, prahovyTep);
        if (zmena) {
            udalosti.publishEvent(new VykonnostZmenenaEvent(cyklistaId));
        }
        return p;
    }

    public String novyIcalToken(Long cyklistaId) {
        return cyklista(cyklistaId).novyIcalToken();
    }

    public void zrusIcalToken(Long cyklistaId) {
        cyklista(cyklistaId).zrusIcalToken();
    }

    @Transactional(readOnly = true)
    public java.util.Optional<Cyklista> cyklistaPodlaIcalTokenu(String token) {
        return token == null || token.length() > 100 ? java.util.Optional.empty() : cyklisti.findByIcalTokenHash(Cyklista.odtlacok(token));
    }

    /** Denný pokojový tep z platformy (Garmin); opakovaný súhrn toho istého dňa hodnotu prepíše. */
    public void zaznamenajPokojovyTep(Long cyklistaId, LocalDate datum, int tep) {
        pokojoveTepy.findByCyklistaIdAndDatum(cyklistaId, datum)
            .ifPresentOrElse(d -> d.setTep(tep), () -> pokojoveTepy.save(new DennyPokojovyTep(cyklistaId, datum, tep)));
    }

    public List<CasovaDostupnost> nastavDostupnost(Long cyklistaId, Map<Integer, Integer> minutyPodlaDna) {
        dostupnost.zmazVsetky(cyklistaId);
        dostupnost.flush();
        minutyPodlaDna.forEach((den, minuty) -> {
            if (den < 1 || den > 7) {
                throw new NeplatnaPoziadavkaException("Deň týždňa musí byť 1 až 7.");
            }
            if (minuty != null && minuty > 0) {
                dostupnost.save(new CasovaDostupnost(cyklistaId, den, Math.min(minuty, 600)));
            }
        });
        return dostupnost.findByCyklistaIdOrderByDenVTyzdni(cyklistaId);
    }

    /** Týždenný fond času na tréning podľa dní – vstup pre periodizáciu. */
    @Transactional(readOnly = true)
    public Map<DayOfWeek, Integer> dostupnostPodlaDna(Long cyklistaId) {
        Map<DayOfWeek, Integer> mapa = new EnumMap<>(DayOfWeek.class);
        for (CasovaDostupnost d : dostupnost.findByCyklistaIdOrderByDenVTyzdni(cyklistaId)) {
            mapa.put(DayOfWeek.of(d.getDenVTyzdni()), d.getMinuty());
        }
        return mapa;
    }

    public TreningovyCiel pridajCiel(Long cyklistaId, String popis, TreningovyCiel.Metrika metrika, Double hodnota, LocalDate termin) {
        return ciele.save(new TreningovyCiel(cyklistaId, popis, metrika, hodnota, termin));
    }

    public void zmazCiel(Long cyklistaId, Long cielId) {
        ciele.delete(ciele.findByIdAndCyklistaId(cielId, cyklistaId)
            .orElseThrow(() -> new NenajdeneException("Cieľ neexistuje.")));
    }

    @Transactional(readOnly = true)
    public ProfilDTO profil(Long cyklistaId) {
        Cyklista c = cyklista(cyklistaId);
        VykonnostnyProfil p = profily.findByCyklistaId(cyklistaId).orElse(new VykonnostnyProfil(cyklistaId));
        return new ProfilDTO(c.getId(), c.getMeno(), c.getPriezvisko(), c.getEmail(), c.getDatumNarodenia(), c.getHmotnostKg(),
            new ProfilDTO.Vykonnost(p.getFtpW(), p.getMaxTep(), p.getPokojovyTep(), p.getAktualizovany(), p.vypocitajZony(),
                p.isFtpAutomaticky(), p.isMaxTepAutomaticky(), p.getPrahovyTep(), p.isPrahovyTepAutomaticky(), p.odhadPrahovehoTepu(), p.isPokojovyTepAutomaticky()),
            dostupnost.findByCyklistaIdOrderByDenVTyzdni(cyklistaId).stream()
                .map(d -> new ProfilDTO.Dostupnost(d.getDenVTyzdni(), d.getMinuty())).toList(),
            ciele.findByCyklistaIdOrderByTerminAsc(cyklistaId).stream()
                .map(g -> new ProfilDTO.Ciel(g.getId(), g.getPopis(), g.getMetrika(), g.getCielovaHodnota(), g.getTermin())).toList(),
            prepojenia.findByCyklistaId(cyklistaId).stream()
                .map(x -> new ProfilDTO.Prepojenie(x.getPlatforma(), x.isAktivne(), x.getSynchronizovane())).toList());
    }

    public record ProfilDTO(Long id, String meno, String priezvisko, String email, LocalDate datumNarodenia, Double hmotnostKg,
                            Vykonnost vykonnost, List<Dostupnost> dostupnost, List<Ciel> ciele, List<Prepojenie> prepojenia) {
        public record Vykonnost(Integer ftpW, Integer maxTep, Integer pokojovyTep, LocalDateTime aktualizovany,
                                List<VykonnostnyProfil.Zona> zony, boolean ftpAutomaticky, boolean maxTepAutomaticky,
                                Integer prahovyTep, boolean prahovyTepAutomaticky, Integer pouzityPrahovyTep,
                                boolean pokojovyTepAutomaticky) {
        }

        public record Dostupnost(Integer den, Integer minuty) {
        }

        public record Ciel(Long id, String popis, TreningovyCiel.Metrika metrika, Double cielovaHodnota, LocalDate termin) {
        }

        public record Prepojenie(Platforma platforma, boolean aktivne, LocalDateTime synchronizovane) {
        }
    }
}
