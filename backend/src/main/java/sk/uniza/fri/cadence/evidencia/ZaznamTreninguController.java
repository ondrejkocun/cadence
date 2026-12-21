package sk.uniza.fri.cadence.evidencia;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import sk.uniza.fri.cadence.plan.PlanService;
import sk.uniza.fri.cadence.plan.TreningovaJednotka;
import sk.uniza.fri.cadence.profil.Platforma;
import sk.uniza.fri.cadence.spolocne.ExternaPlatformaException;
import sk.uniza.fri.cadence.spolocne.JwtSluzba;
import sk.uniza.fri.cadence.spolocne.KonfliktException;
import sk.uniza.fri.cadence.spolocne.NenajdeneException;
import sk.uniza.fri.cadence.spolocne.NeplatnaPoziadavkaException;

/**
 * Riadiaci objekt «control» realizácie UC11 – UC14 (sekvenčný diagram SD2): výber spôsobu záznamu,
 * kontrola duplicít, vytvorenie aktivity, spárovanie s plánom a spustenie vyhodnotenia záťaže.
 */
@RestController
@RequestMapping("/api/aktivity")
@Transactional
public class ZaznamTreninguController {

    private final AktivitaRepository aktivity;
    private final List<ParserSuboru> parsery;
    private final VyhodnotenieAktivity vyhodnotenie;
    private final PlanService plan;
    private final UloziskoSuborov ulozisko;
    private final SynchronizaciaPlatformy synchronizacia;
    private final ImportAktivit importAktivit;
    private final ZaznamyJazd priebehy;
    private ZmazanaAktivitaRepository zmazane;

    @org.springframework.beans.factory.annotation.Autowired
    void setZmazane(ZmazanaAktivitaRepository zmazane) {
        this.zmazane = zmazane;
    }

    public ZaznamTreninguController(AktivitaRepository aktivity, List<ParserSuboru> parsery, VyhodnotenieAktivity vyhodnotenie,
                                    PlanService plan, UloziskoSuborov ulozisko, SynchronizaciaPlatformy synchronizacia,
                                    ImportAktivit importAktivit, ZaznamyJazd priebehy) {
        this.priebehy = priebehy;
        this.importAktivit = importAktivit;
        this.aktivity = aktivity;
        this.parsery = parsery;
        this.vyhodnotenie = vyhodnotenie;
        this.plan = plan;
        this.ulozisko = ulozisko;
        this.synchronizacia = synchronizacia;
    }

    /** UC12 – manuálny záznam: vráti údaje na kontrolu s odhadom TSS a navrhnutou jednotkou. */
    @PostMapping("/manualne/nahlad")
    public NahladDTO zaznamenajManualne(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ManualneUdajeDTO d) {
        Long cyklistaId = JwtSluzba.cyklistaId(jwt);
        UdajeAktivity u = UdajeAktivity.suhrn(d.zaciatok(), d.trvanieMin() * 60,
            d.vzdialenostKm() == null ? 0 : (int) Math.round(d.vzdialenostKm() * 1000),
            d.prevysenieM() == null ? 0 : d.prevysenieM(), d.normVykonW(), d.priemTep(), null);
        return nahlad(cyklistaId, u, ZdrojAktivity.MANUALNE, d.rpe(), null);
    }

    /** UC13 – import súboru FIT/GPX. */
    @PostMapping(value = "/subor/nahlad", consumes = "multipart/form-data")
    public NahladDTO importujSubor(@AuthenticationPrincipal Jwt jwt, @RequestParam("subor") MultipartFile subor) throws IOException {
        Long cyklistaId = JwtSluzba.cyklistaId(jwt);
        String meno = Optional.ofNullable(subor.getOriginalFilename()).orElse("");
        String pripona = meno.contains(".") ? meno.substring(meno.lastIndexOf('.') + 1).toLowerCase() : "";
        ParserSuboru parser = parsery.stream().filter(p -> p.podporuje(pripona)).findFirst()
            .orElseThrow(() -> new NeplatnaPoziadavkaException("Podporované sú len súbory FIT a GPX."));
        byte[] data = subor.getBytes();
        UdajeAktivity u = parser.parsuj(data);
        return nahlad(cyklistaId, u, ZdrojAktivity.SUBOR, null, ulozisko.ulozDocasne(data, pripona, cyklistaId));
    }

    /** Uloženie skontrolovanej a potvrdenej aktivity a jej vyhodnotenie (UC11, UC15, UC16). */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ZaznamDTO ulozAktivitu(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PotvrdenieDTO d) {
        Long cyklistaId = JwtSluzba.cyklistaId(jwt);
        if (d.zdroj() == ZdrojAktivity.SYNCHRONIZACIA) {
            throw new NeplatnaPoziadavkaException("Synchronizované aktivity sa ukladajú automaticky.");
        }
        UdajeAktivity u = UdajeAktivity.suhrn(d.zaciatok(), d.trvanieS(), d.vzdialenostM() == null ? 0 : d.vzdialenostM(),
            d.prevysenieM() == null ? 0 : d.prevysenieM(), d.normVykonW(), d.priemTep(), null);
        TreningovaAktivita a = new TreningovaAktivita(cyklistaId, u, d.zdroj());
        a.setRpe(d.rpe());
        if (aktivity.jeDuplicita(cyklistaId, a)) {
            throw new KonfliktException("Táto aktivita už bola zaznamenaná.");
        }
        if (!d.bezParovania()) {
            najdiJednotku(cyklistaId, d.jednotkaId(), a.getZaciatok().toLocalDate()).ifPresent(a::priradJednotku);
        }
        a.setSubor(ulozisko.potvrd(d.suborToken(), cyklistaId));
        aktivity.saveAndFlush(a);
        priebehy.ulozZoSuboru(a);
        vyhodnotenie.aktualizujOdhadVykonnosti(cyklistaId);
        VysledokVyhodnotenia v = vyhodnotenie.vyhodnot(a);
        return new ZaznamDTO(AktivitaDTO.z(a), v);
    }

    /** UC14 – synchronizácia s externou platformou; nové aktivity sa uložia a vyhodnotia hneď. */
    @PostMapping("/synchronizacia/{platforma}")
    @Transactional(noRollbackFor = {NeplatnaPoziadavkaException.class, ExternaPlatformaException.class})
    public SynchronizaciaDTO synchronizuj(@AuthenticationPrincipal Jwt jwt, @PathVariable Platforma platforma) {
        SynchronizaciaPlatformy.Vysledok v = synchronizacia.synchronizuj(JwtSluzba.cyklistaId(jwt), platforma);
        return new SynchronizaciaDTO(platforma, v.importu().nove().stream()
            .map(i -> new ZaznamDTO(AktivitaDTO.z(i.aktivita()), i.vyhodnotenie())).toList(), v.importu().preskocene(), v.demo());
    }

    /** Doplnenie subjektívnej námahy RPE k uloženej aktivite (najmä synchronizovaná posilňovňa a beh) – TSS sa prepočíta. */
    @PutMapping("/{id}/rpe")
    public ZaznamDTO nastavRpe(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @Valid @RequestBody RpeDTO d) {
        TreningovaAktivita a = aktivity.findByIdAndCyklistaId(id, JwtSluzba.cyklistaId(jwt))
            .orElseThrow(() -> new NenajdeneException("Aktivita neexistuje."));
        a.setRpe(d.rpe());
        VysledokVyhodnotenia v = vyhodnotenie.prehodnot(a); // najprv prepočet, až potom DTO s novým TSS
        return new ZaznamDTO(AktivitaDTO.z(a), v);
    }

    public record RpeDTO(@Min(1) @Max(10) Integer rpe) {
    }

    /**
     * Oprava chybne zaznamenaného tréningu. Pri zmene dňa alebo športu sa aktivita odpojí od pôvodnej jednotky
     * (tá sa vráti do stavu bez aktivity) a spáruje sa s voľnou jednotkou nového dňa; záťaž, forma a plán sa prepočítajú.
     */
    @PutMapping("/{id}")
    public ZaznamDTO uprav(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @Valid @RequestBody UpravaAktivityDTO d) {
        Long cyklistaId = JwtSluzba.cyklistaId(jwt);
        TreningovaAktivita a = aktivity.findByIdAndCyklistaId(id, cyklistaId).orElseThrow(() -> new NenajdeneException("Aktivita neexistuje."));
        if (d.zaciatok().isAfter(LocalDateTime.now().plusHours(1))) {
            throw new NeplatnaPoziadavkaException("Tréning nemôže byť v budúcnosti.");
        }
        LocalDate povodnyDen = a.getZaciatok().toLocalDate();
        a.uprav(d.zaciatok(), d.trvanieS(), d.vzdialenostM(), d.prevysenieM(), d.normVykonW(), d.priemTep(), d.rpe(), d.sport(), d.nazov());
        LocalDate novyDen = a.getZaciatok().toLocalDate();
        boolean preparovat = !novyDen.equals(povodnyDen) || !a.jeCyklistika();
        boolean novaJednotka = false;
        if (preparovat && a.getJednotka() != null) {
            a.getJednotka().odoberAktivitu(LocalDate.now());
            a.priradJednotku(null);
            aktivity.flush();
        }
        if (preparovat && a.jeCyklistika()) {
            Optional<TreningovaJednotka> j = importAktivit.volnaJednotka(cyklistaId, novyDen);
            j.ifPresent(a::priradJednotku);
            novaJednotka = j.isPresent();
        }
        aktivity.flush();
        VysledokVyhodnotenia v = novaJednotka ? vyhodnotenie.vyhodnot(a) : vyhodnotenie.prehodnot(a);
        if (!novyDen.equals(povodnyDen)) {
            vyhodnotenie.prepocitajOd(cyklistaId, povodnyDen.isBefore(novyDen) ? povodnyDen : novyDen);
        } else {
            vyhodnotenie.aktualizujOdhadVykonnosti(cyklistaId);
        }
        return new ZaznamDTO(AktivitaDTO.z(a), v);
    }

    /**
     * Zmazanie tréningu (napr. omylom zaznamenaného). Spárovaná jednotka sa vráti do stavu bez aktivity, kondícia, forma
     * a plnenie plánu sa prepočítajú od dňa tréningu a nadchádzajúce tréningy sa prispôsobia. Synchronizovaná aktivita
     * sa pri ďalšej synchronizácii znova neimportuje.
     */
    @org.springframework.web.bind.annotation.DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void zmaz(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        Long cyklistaId = JwtSluzba.cyklistaId(jwt);
        TreningovaAktivita a = aktivity.findByIdAndCyklistaId(id, cyklistaId).orElseThrow(() -> new NenajdeneException("Aktivita neexistuje."));
        LocalDate den = a.getZaciatok().toLocalDate();
        if (a.getJednotka() != null) {
            a.getJednotka().odoberAktivitu(LocalDate.now());
        }
        if (a.getZdroj() == ZdrojAktivity.SYNCHRONIZACIA) {
            zmazane.save(new ZmazanaAktivita(a));
        }
        aktivity.delete(a);
        aktivity.flush();
        vyhodnotenie.prepocitajOd(cyklistaId, den);
    }

    public record UpravaAktivityDTO(@NotNull LocalDateTime zaciatok, @NotNull @Min(60) @Max(86400) Integer trvanieS,
                                    @Min(0) @Max(1000000) Integer vzdialenostM, @Min(0) @Max(20000) Integer prevysenieM,
                                    @Min(20) @Max(2000) Integer normVykonW, @Min(40) @Max(230) Integer priemTep,
                                    @Min(1) @Max(10) Integer rpe, @NotNull DruhSportu sport,
                                    @jakarta.validation.constraints.Size(max = 120) String nazov) {
    }

    @GetMapping
    public List<AktivitaDTO> historia(@AuthenticationPrincipal Jwt jwt,
                                      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate od,
                                      @RequestParam("do") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate doDna) {
        return aktivity.najdiVObdobi(JwtSluzba.cyklistaId(jwt), od, doDna).stream().map(AktivitaDTO::z).toList();
    }

    private NahladDTO nahlad(Long cyklistaId, UdajeAktivity u, ZdrojAktivity zdroj, Integer rpe, String suborToken) {
        TreningovaAktivita a = new TreningovaAktivita(cyklistaId, u, zdroj);
        Optional<TreningovaJednotka> j = najdiJednotku(cyklistaId, null, a.getZaciatok().toLocalDate());
        return new NahladDTO(zdroj, a.getZaciatok(), a.getTrvanieS(), a.getVzdialenostM(), a.getPrevysenieM(), a.getNormVykonW(),
            a.getPriemTep(), rpe, Math.round(vyhodnotenie.odhadniTSS(cyklistaId, u, rpe) * 10) / 10.0,
            aktivity.jeDuplicita(cyklistaId, a),
            j.map(x -> new JednotkaNahladDTO(x.getId(), x.getDatum(), x.getPopis(), x.getPlanovaneTrvanieMin(), x.getPlanovanyTSS()))
                .orElse(null),
            suborToken);
    }

    private Optional<TreningovaJednotka> najdiJednotku(Long cyklistaId, Long jednotkaId, LocalDate den) {
        if (jednotkaId != null) {
            TreningovaJednotka j = plan.vlastnaJednotka(cyklistaId, jednotkaId);
            if (aktivity.existsByJednotkaId(j.getId())) {
                throw new KonfliktException("K tejto jednotke už je priradená aktivita.");
            }
            return Optional.of(j);
        }
        return importAktivit.volnaJednotka(cyklistaId, den);
    }

    public record ManualneUdajeDTO(@NotNull LocalDateTime zaciatok, @NotNull @Min(1) @Max(1440) Integer trvanieMin,
                                   Double vzdialenostKm, Integer prevysenieM, @Min(1) @Max(10) Integer rpe,
                                   @Min(20) @Max(2000) Integer normVykonW, @Min(40) @Max(230) Integer priemTep) {
    }

    public record PotvrdenieDTO(@NotNull ZdrojAktivity zdroj, @NotNull LocalDateTime zaciatok, @NotNull @Min(1) Integer trvanieS,
                                Integer vzdialenostM, Integer prevysenieM, Integer normVykonW, Integer priemTep,
                                @Min(1) @Max(10) Integer rpe, Long jednotkaId, boolean bezParovania, String suborToken) {
    }

    public record JednotkaNahladDTO(Long id, LocalDate datum, String popis, Integer planovaneTrvanieMin, Double planovanyTSS) {
    }

    public record NahladDTO(ZdrojAktivity zdroj, LocalDateTime zaciatok, Integer trvanieS, Integer vzdialenostM, Integer prevysenieM,
                            Integer normVykonW, Integer priemTep, Integer rpe, double odhadTSS, boolean duplicita,
                            JednotkaNahladDTO jednotka, String suborToken) {
    }

    public record AktivitaDTO(Long id, LocalDateTime zaciatok, Integer trvanieS, Integer vzdialenostM, Integer prevysenieM,
                              Integer normVykonW, Integer priemTep, Integer rpe, Double tss, ZdrojAktivity zdroj, String externeId,
                              Long jednotkaId, String jednotkaPopis, DruhSportu sport, String nazov) {
        static AktivitaDTO z(TreningovaAktivita a) {
            TreningovaJednotka j = a.getJednotka();
            return new AktivitaDTO(a.getId(), a.getZaciatok(), a.getTrvanieS(), a.getVzdialenostM(), a.getPrevysenieM(),
                a.getNormVykonW(), a.getPriemTep(), a.getRpe(), a.getTss(), a.getZdroj(), a.getExterneId(),
                j == null ? null : j.getId(), j == null ? null : j.getPopis(), a.getSport(), a.getNazov());
        }
    }

    public record ZaznamDTO(AktivitaDTO aktivita, VysledokVyhodnotenia vyhodnotenie) {
    }

    public record SynchronizaciaDTO(Platforma platforma, List<ZaznamDTO> nove, int preskocene, boolean demo) {
    }
}
