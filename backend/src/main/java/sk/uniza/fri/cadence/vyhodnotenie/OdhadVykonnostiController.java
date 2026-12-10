package sk.uniza.fri.cadence.vyhodnotenie;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sk.uniza.fri.cadence.profil.ProfilService;
import sk.uniza.fri.cadence.spolocne.JwtSluzba;

/** Odhad výkonnostného profilu z tréningov a jeho použitie (cyklista ho môže kedykoľvek ručne prepísať). */
@RestController
@RequestMapping("/api/profil/odhad")
public class OdhadVykonnostiController {

    private final OdhadVykonnosti odhad;
    private final ProfilService profil;

    public OdhadVykonnostiController(OdhadVykonnosti odhad, ProfilService profil) {
        this.odhad = odhad;
        this.profil = profil;
    }

    @GetMapping
    public OdhadVykonnosti.Odhad odhad(@AuthenticationPrincipal Jwt jwt) {
        return odhad.odhad(JwtSluzba.cyklistaId(jwt));
    }

    /** Telo {ftp, maxTep, prahovyTep, pokojovyTep: true/false} – ktoré hodnoty prevziať z odhadu a ďalej aktualizovať automaticky. */
    @PostMapping
    public ProfilService.ProfilDTO pouzi(@AuthenticationPrincipal Jwt jwt, @RequestBody PouzitieDTO d) {
        Long id = JwtSluzba.cyklistaId(jwt);
        odhad.pouziOdhad(id, new OdhadVykonnosti.Volba(Boolean.TRUE.equals(d.ftp()), Boolean.TRUE.equals(d.maxTep()),
            Boolean.TRUE.equals(d.prahovyTep()), Boolean.TRUE.equals(d.pokojovyTep())));
        return profil.profil(id);
    }

    public record PouzitieDTO(Boolean ftp, Boolean maxTep, Boolean prahovyTep, Boolean pokojovyTep) {
    }
}
