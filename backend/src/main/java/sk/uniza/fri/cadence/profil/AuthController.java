package sk.uniza.fri.cadence.profil;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sk.uniza.fri.cadence.spolocne.JwtSluzba;

/** Registrácia a prihlásenie (UC01). Vracia prístupový token JWT. */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final ProfilService profil;
    private final JwtSluzba jwt;

    public AuthController(ProfilService profil, JwtSluzba jwt) {
        this.profil = profil;
        this.jwt = jwt;
    }

    @PostMapping("/registracia")
    @ResponseStatus(HttpStatus.CREATED)
    public TokenDTO registruj(@Valid @RequestBody RegistraciaDTO d) {
        Cyklista c = profil.registruj(d.meno(), d.priezvisko(), d.email(), d.heslo());
        return new TokenDTO(jwt.vydajToken(c.getId(), c.getMeno()), c.getId(), c.getMeno(), c.getPriezvisko());
    }

    @PostMapping("/prihlasenie")
    public TokenDTO prihlas(@Valid @RequestBody PrihlasenieDTO d) {
        Cyklista c = profil.prihlas(d.email(), d.heslo());
        return new TokenDTO(jwt.vydajToken(c.getId(), c.getMeno()), c.getId(), c.getMeno(), c.getPriezvisko());
    }

    public record RegistraciaDTO(@NotBlank @Size(max = 50) String meno, @NotBlank @Size(max = 50) String priezvisko,
                                 @NotBlank @Email @Size(max = 120) String email, @NotBlank @Size(min = 8, max = 100) String heslo) {
    }

    public record PrihlasenieDTO(@NotBlank String email, @NotBlank String heslo) {
    }

    public record TokenDTO(String token, Long id, String meno, String priezvisko) {
    }
}
