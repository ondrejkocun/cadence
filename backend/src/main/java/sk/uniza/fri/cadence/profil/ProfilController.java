package sk.uniza.fri.cadence.profil;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sk.uniza.fri.cadence.spolocne.JwtSluzba;

/** Používateľský profil, výkonnosť, ciele a časová dostupnosť (UC02 – UC05). */
@RestController
@RequestMapping("/api/profil")
public class ProfilController {

    private final ProfilService profil;

    public ProfilController(ProfilService profil) {
        this.profil = profil;
    }

    @GetMapping
    public ProfilService.ProfilDTO nacitaj(@AuthenticationPrincipal Jwt jwt) {
        return profil.profil(JwtSluzba.cyklistaId(jwt));
    }

    @PutMapping
    public ProfilService.ProfilDTO upravUdaje(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody UdajeDTO d) {
        Long id = JwtSluzba.cyklistaId(jwt);
        profil.upravUdaje(id, d.meno(), d.priezvisko(), d.datumNarodenia(), d.hmotnostKg());
        return profil.profil(id);
    }

    @PutMapping("/vykonnost")
    public ProfilService.ProfilDTO vykonnost(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody VykonnostDTO d) {
        Long id = JwtSluzba.cyklistaId(jwt);
        profil.aktualizujVykonnost(id, d.ftpW(), d.maxTep(), d.pokojovyTep(), d.prahovyTep());
        return profil.profil(id);
    }

    @PutMapping("/dostupnost")
    public ProfilService.ProfilDTO dostupnost(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody List<DostupnostDTO> dni) {
        Long id = JwtSluzba.cyklistaId(jwt);
        Map<Integer, Integer> mapa = new HashMap<>();
        dni.forEach(d -> mapa.put(d.den(), d.minuty()));
        profil.nastavDostupnost(id, mapa);
        return profil.profil(id);
    }

    @PostMapping("/ciele")
    @ResponseStatus(HttpStatus.CREATED)
    public ProfilService.ProfilDTO pridajCiel(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CielDTO d) {
        Long id = JwtSluzba.cyklistaId(jwt);
        profil.pridajCiel(id, d.popis(), d.metrika(), d.cielovaHodnota(), d.termin());
        return profil.profil(id);
    }

    @DeleteMapping("/ciele/{cielId}")
    public ProfilService.ProfilDTO zmazCiel(@AuthenticationPrincipal Jwt jwt, @PathVariable Long cielId) {
        Long id = JwtSluzba.cyklistaId(jwt);
        profil.zmazCiel(id, cielId);
        return profil.profil(id);
    }

    public record UdajeDTO(@NotBlank @Size(max = 50) String meno, @NotBlank @Size(max = 50) String priezvisko,
                           LocalDate datumNarodenia, @DecimalMin("30") @DecimalMax("200") Double hmotnostKg) {
    }

    public record VykonnostDTO(@Min(50) @Max(600) Integer ftpW, @Min(100) @Max(230) Integer maxTep,
                               @Min(30) @Max(100) Integer pokojovyTep, @Min(80) @Max(220) Integer prahovyTep) {
    }

    public record DostupnostDTO(@NotNull @Min(1) @Max(7) Integer den, @NotNull @Min(0) @Max(600) Integer minuty) {
    }

    public record CielDTO(@NotBlank @Size(max = 200) String popis, @NotNull TreningovyCiel.Metrika metrika,
                          @NotNull Double cielovaHodnota, LocalDate termin) {
    }
}
