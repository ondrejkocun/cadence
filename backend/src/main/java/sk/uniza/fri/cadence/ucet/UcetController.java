package sk.uniza.fri.cadence.ucet;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sk.uniza.fri.cadence.profil.AuthController.TokenDTO;
import sk.uniza.fri.cadence.spolocne.JwtSluzba;
import sk.uniza.fri.cadence.spolocne.ObmedzeniePokusov;

/** Správa účtu (heslo, e-mail, odhlásenie), obnova zabudnutého hesla a GDPR (export, zmazanie). */
@RestController
public class UcetController {

    private static final String PRILIS_VELA_ZIADOSTI = "Príliš veľa žiadostí o obnovu hesla.";
    private final UcetService ucet;
    private final OverenieEmailu overenie;
    private final JwtSluzba jwt;
    private final ObmedzeniePokusov pokusy;

    public UcetController(UcetService ucet, OverenieEmailu overenie, JwtSluzba jwt, ObmedzeniePokusov pokusy) {
        this.ucet = ucet;
        this.overenie = overenie;
        this.jwt = jwt;
        this.pokusy = pokusy;
    }

    @PostMapping("/api/auth/zabudnute-heslo")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void zabudnuteHeslo(@Valid @RequestBody ZiadostDTO d, HttpServletRequest poziadavka) {
        pokusy.overAZaznamenaj("obnova:adresa:" + poziadavka.getRemoteAddr(), 10, Duration.ofHours(1), PRILIS_VELA_ZIADOSTI);
        pokusy.overAZaznamenaj("obnova:email:" + d.email().trim().toLowerCase(), 3, Duration.ofHours(1), PRILIS_VELA_ZIADOSTI);
        ucet.poziadajOObnovu(d.email());
    }

    @PostMapping("/api/auth/obnova-hesla")
    public TokenDTO obnovaHesla(@Valid @RequestBody ObnovaDTO d) {
        return TokenDTO.z(ucet.obnovHeslo(d.token(), d.heslo()), jwt);
    }

    /** Po zmene hesla prestanú platiť všetky prihlásenia – toto zariadenie dostane nový token. */
    @PutMapping("/api/ucet/heslo")
    public TokenDTO zmenHeslo(@AuthenticationPrincipal Jwt token, @Valid @RequestBody ZmenaHeslaDTO d) {
        return TokenDTO.z(ucet.zmenHeslo(JwtSluzba.cyklistaId(token), d.stareHeslo(), d.noveHeslo()), jwt);
    }

    @PutMapping("/api/ucet/email")
    public Map<String, String> zmenEmail(@AuthenticationPrincipal Jwt token, @Valid @RequestBody ZmenaEmailuDTO d) {
        return Map.of("email", ucet.zmenEmail(JwtSluzba.cyklistaId(token), d.heslo(), d.email()).getEmail());
    }

    @GetMapping("/api/ucet/email")
    public OverenieEmailu.Stav stavEmailu(@AuthenticationPrincipal Jwt token) {
        return overenie.stav(JwtSluzba.cyklistaId(token));
    }

    /** Nový odkaz na overenie e-mailu. */
    @PostMapping("/api/ucet/overenie-emailu")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void posliOverenie(@AuthenticationPrincipal Jwt token) {
        Long id = JwtSluzba.cyklistaId(token);
        pokusy.overAZaznamenaj("overenie:" + id, 3, Duration.ofHours(1), "Príliš veľa žiadostí o overenie e-mailu.");
        overenie.posliZnova(id);
    }

    /** Potvrdenie odkazom z e-mailu – bez prihlásenia, odkaz sa môže otvoriť na inom zariadení. */
    @PostMapping("/api/auth/overenie-emailu")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void overEmail(@Valid @RequestBody OverenieDTO d) {
        overenie.over(d.token());
    }

    @PostMapping("/api/ucet/odhlasenie")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void odhlas(@AuthenticationPrincipal Jwt token) {
        ucet.odhlas(token);
    }

    @PostMapping("/api/ucet/odhlasenie-vsade")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void odhlasVsade(@AuthenticationPrincipal Jwt token) {
        ucet.odhlasVsade(JwtSluzba.cyklistaId(token));
    }

    @GetMapping("/api/ucet/export")
    public ResponseEntity<Map<String, Object>> export(@AuthenticationPrincipal Jwt token) {
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"cadence-udaje-" + LocalDate.now() + ".json\"")
            .body(ucet.export(JwtSluzba.cyklistaId(token)));
    }

    @PostMapping("/api/ucet/zmazanie")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void zmaz(@AuthenticationPrincipal Jwt token, @Valid @RequestBody PotvrdenieDTO d) {
        ucet.zmazUcet(JwtSluzba.cyklistaId(token), d.heslo());
    }

    public record ZiadostDTO(@NotBlank @Email @Size(max = 120) String email) {
    }

    public record OverenieDTO(@NotBlank @Size(max = 100) String token) {
    }

    public record ObnovaDTO(@NotBlank @Size(max = 100) String token, @NotBlank @Size(min = 8, max = 100) String heslo) {
    }

    public record ZmenaHeslaDTO(@NotBlank String stareHeslo, @NotBlank @Size(min = 8, max = 100) String noveHeslo) {
    }

    public record ZmenaEmailuDTO(@NotBlank String heslo, @NotBlank @Email @Size(max = 120) String email) {
    }

    public record PotvrdenieDTO(@NotBlank String heslo) {
    }
}
