package sk.uniza.fri.cadence.plan;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sk.uniza.fri.cadence.spolocne.JwtSluzba;

/** Choroba, zranenie a dovolenka – dni bez tréningu a prepočet plánu. */
@RestController
@RequestMapping("/api/nedostupnost")
public class NedostupnostController {

    private final PlanService plan;

    public NedostupnostController(PlanService plan) {
        this.plan = plan;
    }

    @GetMapping
    public List<NedostupnostDTO> zoznam(@AuthenticationPrincipal Jwt jwt,
                                        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate od,
                                        @RequestParam("do") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate doDna) {
        return plan.vypadky(JwtSluzba.cyklistaId(jwt), od, doDna).stream().map(NedostupnostDTO::z).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public NedostupnostDTO pridaj(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody UdajeDTO d) {
        return NedostupnostDTO.z(plan.ulozVypadok(JwtSluzba.cyklistaId(jwt), null, d.datumOd(), d.datumDo(), d.druh(), d.poznamka()));
    }

    @PutMapping("/{id}")
    public NedostupnostDTO uprav(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @Valid @RequestBody UdajeDTO d) {
        return NedostupnostDTO.z(plan.ulozVypadok(JwtSluzba.cyklistaId(jwt), id, d.datumOd(), d.datumDo(), d.druh(), d.poznamka()));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void zmaz(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        plan.zmazVypadok(JwtSluzba.cyklistaId(jwt), id);
    }

    public record UdajeDTO(@NotNull LocalDate datumOd, @NotNull LocalDate datumDo, @NotNull DruhNedostupnosti druh,
                           @Size(max = 200) String poznamka) {
    }

    /** dniNavratu = koľko dní po výpadku je v pláne len ľahký tréning. */
    public record NedostupnostDTO(Long id, LocalDate datumOd, LocalDate datumDo, DruhNedostupnosti druh, String poznamka, int dniNavratu) {
        static NedostupnostDTO z(Nedostupnost n) {
            return new NedostupnostDTO(n.getId(), n.getDatumOd(), n.getDatumDo(), n.getDruh(), n.getPoznamka(),
                n.getDruh().dniNavratu(n.dlzka()));
        }
    }
}
