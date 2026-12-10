package sk.uniza.fri.cadence.evidencia;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
import sk.uniza.fri.cadence.profil.PrepojeniePlatformy;
import sk.uniza.fri.cadence.profil.PrepojeniePlatformyRepository;
import sk.uniza.fri.cadence.spolocne.ExternaPlatformaException;
import sk.uniza.fri.cadence.spolocne.JwtSluzba;
import sk.uniza.fri.cadence.spolocne.KonfliktException;
import sk.uniza.fri.cadence.spolocne.NenajdeneException;
import sk.uniza.fri.cadence.spolocne.NeplatnaPoziadavkaException;
import sk.uniza.fri.cadence.spolocne.TokenSifrovanie;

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
    private final Map<Platforma, ExternaPlatformaKlient> klienti;
    private final VyhodnotenieAktivity vyhodnotenie;
    private final PlanService plan;
    private final PrepojeniePlatformyRepository prepojenia;
    private final TokenSifrovanie sifrovanie;
    private final UloziskoSuborov ulozisko;
    private final ImportAktivit importAktivit;

    public ZaznamTreninguController(AktivitaRepository aktivity, List<ParserSuboru> parsery,
                                    Map<Platforma, ExternaPlatformaKlient> klienti, VyhodnotenieAktivity vyhodnotenie,
                                    PlanService plan, PrepojeniePlatformyRepository prepojenia, TokenSifrovanie sifrovanie,
                                    UloziskoSuborov ulozisko, ImportAktivit importAktivit) {
        this.aktivity = aktivity;
        this.parsery = parsery;
        this.klienti = klienti;
        this.vyhodnotenie = vyhodnotenie;
        this.plan = plan;
        this.prepojenia = prepojenia;
        this.sifrovanie = sifrovanie;
        this.ulozisko = ulozisko;
        this.importAktivit = importAktivit;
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
        return nahlad(cyklistaId, u, ZdrojAktivity.SUBOR, null, ulozisko.ulozDocasne(data, pripona));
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
        vyhodnotenie.aktualizujOdhadVykonnosti(cyklistaId);
        VysledokVyhodnotenia v = vyhodnotenie.vyhodnot(a);
        return new ZaznamDTO(AktivitaDTO.z(a), v);
    }

    /**
     * UC14 – synchronizácia s externou platformou; nové aktivity sa uložia a vyhodnotia hneď.
     * Obnovený token sa uloží aj vtedy, keď sťahovanie zlyhá (Strava pri obnove vydáva nový obnovovací token).
     */
    @PostMapping("/synchronizacia/{platforma}")
    @Transactional(noRollbackFor = {NeplatnaPoziadavkaException.class, ExternaPlatformaException.class})
    public SynchronizaciaDTO synchronizuj(@AuthenticationPrincipal Jwt jwt, @PathVariable Platforma platforma) {
        Long cyklistaId = JwtSluzba.cyklistaId(jwt);
        ExternaPlatformaKlient klient = klienti.get(platforma);
        PrepojeniePlatformy p = prepojenia.findByCyklistaIdAndPlatforma(cyklistaId, platforma)
            .filter(PrepojeniePlatformy::isAktivne)
            .orElseThrow(() -> new NeplatnaPoziadavkaException("Najprv prepojte účet " + platforma + " v profile."));
        if (klient == null) {
            throw new NeplatnaPoziadavkaException("Platforma " + platforma + " nie je na serveri nakonfigurovaná.");
        }
        if (klient.rezim() == ExternaPlatformaKlient.Rezim.PUSH) {
            return new SynchronizaciaDTO(platforma, List.of(), 0, false);
        }
        OAuthToken token = klient.obnov(sifrovanie.desifruj(p.getRefreshTokenEnc()));
        p.obnovTokeny(sifrovanie.zasifruj(token.accessToken()), sifrovanie.zasifruj(token.refreshToken()));
        prepojenia.saveAndFlush(p);
        LocalDateTime od = p.getSynchronizovane() != null ? p.getSynchronizovane().minusDays(2) : LocalDateTime.now().minusDays(90);

        ImportAktivit.Vysledok v = importAktivit.importuj(cyklistaId, klient.stiahniAktivity(token, od));
        p.synchronizovane(LocalDateTime.now());
        return new SynchronizaciaDTO(platforma, v.nove().stream().map(i -> new ZaznamDTO(AktivitaDTO.z(i.aktivita()), i.vyhodnotenie())).toList(),
            v.preskocene(), klient.jeDemo());
    }

    /** Doplnenie subjektívnej námahy RPE k uloženej aktivite (najmä synchronizovaná posilňovňa a beh) – TSS sa prepočíta. */
    @PutMapping("/{id}/rpe")
    public ZaznamDTO nastavRpe(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @Valid @RequestBody RpeDTO d) {
        TreningovaAktivita a = aktivity.findByIdAndCyklistaId(id, JwtSluzba.cyklistaId(jwt))
            .orElseThrow(() -> new NenajdeneException("Aktivita neexistuje."));
        a.setRpe(d.rpe());
        return new ZaznamDTO(AktivitaDTO.z(a), vyhodnotenie.prehodnot(a));
    }

    public record RpeDTO(@Min(1) @Max(10) Integer rpe) {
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
