package sk.uniza.fri.cadence.trener;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.util.List;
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
import sk.uniza.fri.cadence.spolocne.ObmedzeniePokusov;

/** Správa trénerov cyklistu a zverencov trénera. */
@RestController
@RequestMapping("/api/trener")
public class TrenerController {

    private final TrenerService trener;
    private final ObmedzeniePokusov pokusy;

    public TrenerController(TrenerService trener, ObmedzeniePokusov pokusy) {
        this.trener = trener;
        this.pokusy = pokusy;
    }

    @GetMapping
    public PrehladDTO prehlad(@AuthenticationPrincipal Jwt jwt) {
        Long id = JwtSluzba.cyklistaId(jwt);
        return new PrehladDTO(trener.treneri(id), trener.zverenci(id));
    }

    @PostMapping("/pozvanka")
    @ResponseStatus(HttpStatus.CREATED)
    public TrenerService.Pozvanka pozvi(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PravoDTO d) {
        return trener.pozvi(JwtSluzba.cyklistaId(jwt), d.mozeUpravovat());
    }

    @PostMapping("/prijatie")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void prijmi(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody KodDTO d) {
        Long id = JwtSluzba.cyklistaId(jwt);
        pokusy.overAZaznamenaj("trener-kod:" + id, 10, Duration.ofHours(1), "Príliš veľa pokusov o zadanie kódu.");
        trener.prijmi(id, d.kod());
    }

    @PutMapping("/treneri/{trenerId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void nastavPravo(@AuthenticationPrincipal Jwt jwt, @PathVariable Long trenerId, @Valid @RequestBody PravoDTO d) {
        trener.nastavPravo(JwtSluzba.cyklistaId(jwt), trenerId, d.mozeUpravovat());
    }

    @DeleteMapping("/treneri/{trenerId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void odoberTrenera(@AuthenticationPrincipal Jwt jwt, @PathVariable Long trenerId) {
        trener.ukonci(trenerId, JwtSluzba.cyklistaId(jwt));
    }

    @DeleteMapping("/zverenci/{cyklistaId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void odoberZverenca(@AuthenticationPrincipal Jwt jwt, @PathVariable Long cyklistaId) {
        trener.ukonci(JwtSluzba.cyklistaId(jwt), cyklistaId);
    }

    public record PrehladDTO(List<TrenerService.Trener> treneri, List<TrenerService.Zverenec> zverenci) {
    }

    public record PravoDTO(@NotNull Boolean mozeUpravovat) {
    }

    public record KodDTO(@NotBlank @Size(max = 30) String kod) {
    }
}
