package sk.uniza.fri.cadence.vyhodnotenie;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sk.uniza.fri.cadence.spolocne.JwtSluzba;

/** Ranný dotazník – pri zlom stave zľahčí dnešný tréning. */
@RestController
@RequestMapping("/api/dotaznik")
@Transactional
public class RannyDotaznikController {

    private final RannyDotaznikRepository dotazniky;
    private final VyhodnotenieZatazeService vyhodnotenie;

    public RannyDotaznikController(RannyDotaznikRepository dotazniky, VyhodnotenieZatazeService vyhodnotenie) {
        this.dotazniky = dotazniky;
        this.vyhodnotenie = vyhodnotenie;
    }

    @GetMapping
    public List<DotaznikDTO> posledne(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "14") int dni) {
        return dotazniky.findByCyklistaIdAndDatumGreaterThanEqualOrderByDatum(JwtSluzba.cyklistaId(jwt),
            LocalDate.now().minusDays(Math.max(1, Math.min(365, dni)) - 1L)).stream().map(d -> DotaznikDTO.z(d, 0)).toList();
    }

    /** Uloží alebo zmení dnešné odpovede; úprava tréningu sa počíta vždy od pôvodnej intenzity, takže zmena odpovede ju nahradí. */
    @PutMapping("/dnes")
    public DotaznikDTO odpovedz(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody OdpovedeDTO o) {
        Long c = JwtSluzba.cyklistaId(jwt);
        RannyDotaznik d = dotazniky.findByCyklistaIdAndDatum(c, LocalDate.now()).orElseGet(() -> new RannyDotaznik(c, LocalDate.now()));
        d.odpovedz(o.spanok(), o.energia(), o.svaly(), o.nalada());
        dotazniky.save(d);
        return DotaznikDTO.z(d, vyhodnotenie.prisposobDnesok(c, d.getPripravenost()));
    }

    public record OdpovedeDTO(@NotNull @Min(1) @Max(5) Integer spanok, @NotNull @Min(1) @Max(5) Integer energia,
                              @NotNull @Min(1) @Max(5) Integer svaly, @NotNull @Min(1) @Max(5) Integer nalada) {
    }

    /** upravene = počet dnešných tréningov, ktorým odpoveď zmenila intenzitu. */
    public record DotaznikDTO(LocalDate datum, int spanok, int energia, int svaly, int nalada, int skore,
                              RannyDotaznik.Pripravenost pripravenost, int upravene) {
        static DotaznikDTO z(RannyDotaznik d, int upravene) {
            return new DotaznikDTO(d.getDatum(), d.getSpanok(), d.getEnergia(), d.getSvaly(), d.getNalada(), d.getSkore(),
                d.getPripravenost(), upravene);
        }
    }
}
