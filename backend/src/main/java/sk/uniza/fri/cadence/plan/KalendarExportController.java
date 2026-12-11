package sk.uniza.fri.cadence.plan;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import sk.uniza.fri.cadence.profil.Cyklista;
import sk.uniza.fri.cadence.profil.ProfilService;
import sk.uniza.fri.cadence.sezona.SezonaService;
import sk.uniza.fri.cadence.spolocne.Cas;
import sk.uniza.fri.cadence.spolocne.JwtSluzba;

/**
 * Odber tréningového plánu v kalendári (iCal). Adresa obsahuje tajný token – kalendárové aplikácie neposielajú
 * prihlasovací token, preto je odber verejný pre toho, kto adresu pozná. Cyklista ju môže kedykoľvek zmeniť alebo zrušiť.
 */
@RestController
@Transactional
public class KalendarExportController {

    /** Koľko dní dozadu a dopredu kalendár obsahuje. */
    static final int DNI_DOZADU = 30;
    static final int DNI_DOPREDU = 365;

    private final ProfilService profil;
    private final PlanService plan;
    private final SezonaService sezony;

    public KalendarExportController(ProfilService profil, PlanService plan, SezonaService sezony) {
        this.profil = profil;
        this.plan = plan;
        this.sezony = sezony;
    }

    @GetMapping("/api/plan/ical")
    public Map<String, Object> stav(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("aktivny", profil.cyklista(JwtSluzba.cyklistaId(jwt)).maIcalOdber());
    }

    /** Nová adresa odberu (stará prestane platiť). Token sa ukáže len teraz – v databáze je iba jeho odtlačok. */
    @PostMapping("/api/plan/ical")
    public Map<String, Object> novaAdresa(@AuthenticationPrincipal Jwt jwt) {
        String token = profil.novyIcalToken(JwtSluzba.cyklistaId(jwt));
        // jazyk odberu podľa jazyka rozhrania pri vytvorení adresy (kalendárová aplikácia neposiela Accept-Language)
        String url = ServletUriComponentsBuilder.fromCurrentContextPath().path("/api/ical/{token}.ics")
            .query(TextyPlanu.poAnglicky() ? "jazyk=en" : null).buildAndExpand(token).toUriString();
        return Map.of("aktivny", true, "url", url);
    }

    @DeleteMapping("/api/plan/ical")
    public Map<String, Object> zrus(@AuthenticationPrincipal Jwt jwt) {
        profil.zrusIcalToken(JwtSluzba.cyklistaId(jwt));
        return Map.of("aktivny", false);
    }

    @GetMapping("/api/ical/{token}.ics")
    @Transactional(readOnly = true)
    public ResponseEntity<String> kalendar(@PathVariable String token, @RequestParam(defaultValue = "sk") String jazyk) {
        return profil.cyklistaPodlaIcalTokenu(token).map(c -> {
            LocalDate dnes = LocalDate.now();
            String telo = IcalKalendar.vytvor("Cadence – " + c.getMeno(),
                plan.jednotky(c.getId(), dnes.minusDays(DNI_DOZADU), dnes.plusDays(DNI_DOPREDU)).stream()
                    .filter(j -> j.getTyp() != TypJednotky.PRETEKY).toList(),
                sezony.pretekyVObdobi(c.getId(), dnes.minusDays(DNI_DOZADU), dnes.plusDays(DNI_DOPREDU)),
                ZonedDateTime.now(Cas.ZONA), "en".equals(jazyk));
            return ResponseEntity.ok()
                .contentType(new MediaType("text", "calendar", java.nio.charset.StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"cadence-plan.ics\"")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(telo);
        }).orElseGet(() -> ResponseEntity.notFound().build());
    }

}
