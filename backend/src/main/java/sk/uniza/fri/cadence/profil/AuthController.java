package sk.uniza.fri.cadence.profil;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sk.uniza.fri.cadence.spolocne.JwtSluzba;
import sk.uniza.fri.cadence.spolocne.NeplatnaPoziadavkaException;
import sk.uniza.fri.cadence.spolocne.ObmedzeniePokusov;

/**
 * Registrácia a prihlásenie (UC01). Vracia prístupový token JWT. Neúspešné prihlásenia sa obmedzujú podľa e-mailu
 * aj adresy klienta, registrácie podľa adresy klienta.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final Duration OKNO_PRIHLASENIA = Duration.ofMinutes(15);
    private static final String PRILIS_VELA_PRIHLASENI = "Príliš veľa neúspešných pokusov o prihlásenie.";

    private final ProfilService profil;
    private final JwtSluzba jwt;
    private final ObmedzeniePokusov pokusy;
    private final org.springframework.context.ApplicationEventPublisher udalosti;
    private final int limitEmail;
    private final int limitAdresa;
    private final int limitRegistracii;

    public AuthController(ProfilService profil, JwtSluzba jwt, ObmedzeniePokusov pokusy,
                          org.springframework.context.ApplicationEventPublisher udalosti,
                          @Value("${cadence.limity.prihlasenie-email:5}") int limitEmail,
                          @Value("${cadence.limity.prihlasenie-adresa:30}") int limitAdresa,
                          @Value("${cadence.limity.registracie-za-hodinu:10}") int limitRegistracii) {
        this.profil = profil;
        this.jwt = jwt;
        this.pokusy = pokusy;
        this.udalosti = udalosti;
        this.limitEmail = limitEmail;
        this.limitAdresa = limitAdresa;
        this.limitRegistracii = limitRegistracii;
    }

    @PostMapping("/registracia")
    @ResponseStatus(HttpStatus.CREATED)
    public TokenDTO registruj(@Valid @RequestBody RegistraciaDTO d, HttpServletRequest poziadavka) {
        pokusy.overAZaznamenaj("registracia:" + poziadavka.getRemoteAddr(), limitRegistracii, Duration.ofHours(1),
            "Príliš veľa registrácií z tejto adresy.");
        Cyklista c = profil.registruj(d.meno(), d.priezvisko(), d.email(), d.heslo());
        udalosti.publishEvent(new EmailNaOvereneEvent(c.getId()));
        return token(c);
    }

    @PostMapping("/prihlasenie")
    public TokenDTO prihlas(@Valid @RequestBody PrihlasenieDTO d, HttpServletRequest poziadavka) {
        String podlaEmailu = "prihlasenie:email:" + d.email().trim().toLowerCase();
        String podlaAdresy = "prihlasenie:adresa:" + poziadavka.getRemoteAddr();
        pokusy.over(podlaEmailu, limitEmail, OKNO_PRIHLASENIA, PRILIS_VELA_PRIHLASENI);
        pokusy.over(podlaAdresy, limitAdresa, OKNO_PRIHLASENIA, PRILIS_VELA_PRIHLASENI);
        Cyklista c;
        try {
            c = profil.prihlas(d.email(), d.heslo());
        } catch (NeplatnaPoziadavkaException e) {
            pokusy.zaznamenaj(podlaEmailu);
            pokusy.zaznamenaj(podlaAdresy);
            throw e;
        }
        pokusy.vymaz(podlaEmailu);
        return token(c);
    }

    private TokenDTO token(Cyklista c) {
        return TokenDTO.z(c, jwt);
    }

    public record RegistraciaDTO(@NotBlank @Size(max = 50) String meno, @NotBlank @Size(max = 50) String priezvisko,
                                 @NotBlank @Email @Size(max = 120) String email, @NotBlank @Size(min = 8, max = 100) String heslo) {
    }

    public record PrihlasenieDTO(@NotBlank String email, @NotBlank String heslo) {
    }

    public record TokenDTO(String token, Long id, String meno, String priezvisko) {
        public static TokenDTO z(Cyklista c, JwtSluzba jwt) {
            return new TokenDTO(jwt.vydajToken(c.getId(), c.getMeno(), c.getVerziaPrihlasenia()), c.getId(), c.getMeno(), c.getPriezvisko());
        }
    }
}
