package sk.uniza.fri.cadence.plan;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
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
import org.springframework.web.bind.annotation.RestController;
import sk.uniza.fri.cadence.spolocne.JwtSluzba;

/** Riadiaci objekt «control» realizácie UC08 (sekvenčný diagram SD1) a správy plánu v kalendári (UC10). */
@RestController
@RequestMapping("/api/plan")
@Transactional
public class TvorbaPlanuController {

    private final PlanService plan;

    public TvorbaPlanuController(PlanService plan) {
        this.plan = plan;
    }

    @GetMapping
    public ResponseEntity<PlanDTO> planSezony(@AuthenticationPrincipal Jwt jwt, @RequestParam Long sezonaId) {
        return plan.planSezony(JwtSluzba.cyklistaId(jwt), sezonaId)
            .map(p -> ResponseEntity.ok(PlanDTO.z(p)))
            .orElse(ResponseEntity.noContent().build());
    }

    @PostMapping("/navrh")
    public PlanDTO vytvorPlan(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody NavrhDTO d) {
        return PlanDTO.z(plan.navrhniPlan(JwtSluzba.cyklistaId(jwt), d.sezonaId(), LocalDate.now()));
    }

    @PostMapping("/{planId}/potvrd")
    public PlanDTO potvrd(@AuthenticationPrincipal Jwt jwt, @PathVariable Long planId) {
        return PlanDTO.z(plan.potvrd(JwtSluzba.cyklistaId(jwt), planId));
    }

    @PostMapping("/{planId}/prepocitaj")
    public PlanDTO prepocitaj(@AuthenticationPrincipal Jwt jwt, @PathVariable Long planId) {
        return PlanDTO.z(plan.prepocitaj(JwtSluzba.cyklistaId(jwt), planId, LocalDate.now().plusDays(1)));
    }

    @GetMapping("/jednotky")
    public List<JednotkaDTO> jednotky(@AuthenticationPrincipal Jwt jwt,
                                      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate od,
                                      @RequestParam("do") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate doDna) {
        return plan.jednotky(JwtSluzba.cyklistaId(jwt), od, doDna).stream().map(JednotkaDTO::z).toList();
    }

    @PutMapping("/jednotky/{jednotkaId}/presun")
    public JednotkaDTO presun(@AuthenticationPrincipal Jwt jwt, @PathVariable Long jednotkaId, @Valid @RequestBody PresunDTO d) {
        return JednotkaDTO.z(plan.presun(JwtSluzba.cyklistaId(jwt), jednotkaId, d.datum()));
    }

    @PutMapping("/jednotky/{jednotkaId}")
    public JednotkaDTO uprav(@AuthenticationPrincipal Jwt jwt, @PathVariable Long jednotkaId, @Valid @RequestBody UpravaJednotkyDTO d) {
        return JednotkaDTO.z(plan.uprav(JwtSluzba.cyklistaId(jwt), jednotkaId, d.typ(), d.popis(), d.trvanieMin(), d.intenzitaIF()));
    }

    @org.springframework.web.bind.annotation.DeleteMapping("/jednotky/{jednotkaId}")
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void zrus(@AuthenticationPrincipal Jwt jwt, @PathVariable Long jednotkaId) {
        plan.zrus(JwtSluzba.cyklistaId(jwt), jednotkaId);
    }

    public record UpravaJednotkyDTO(@NotNull TypJednotky typ,
                                    @NotNull @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max = 200) String popis,
                                    @NotNull @jakarta.validation.constraints.Min(15) @jakarta.validation.constraints.Max(600) Integer trvanieMin,
                                    @NotNull @jakarta.validation.constraints.DecimalMin("0.40") @jakarta.validation.constraints.DecimalMax("1.20") Double intenzitaIF) {
    }

    @PostMapping("/jednotky/{jednotkaId}/obnov")
    public JednotkaDTO obnov(@AuthenticationPrincipal Jwt jwt, @PathVariable Long jednotkaId) {
        return JednotkaDTO.z(plan.obnov(JwtSluzba.cyklistaId(jwt), jednotkaId));
    }

    /** História úprav plánu za posledné dni (predvolene 30). */
    @GetMapping("/upravy")
    public List<UpravaDTO> upravy(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "30") int dni) {
        return plan.upravy(JwtSluzba.cyklistaId(jwt), Math.max(1, Math.min(365, dni))).stream()
            .map(u -> new UpravaDTO(u.getId(), u.getVytvorena(), u.getJednotkaId(), u.getDatumJednotky(), u.getDruh(), u.getPopis(), u.getDovod(),
                u.getAutor()))
            .toList();
    }

    public record UpravaDTO(Long id, LocalDateTime vytvorena, Long jednotkaId, LocalDate datumJednotky, DruhUpravy druh, String popis,
                            String dovod, String autor) {
    }

    public record NavrhDTO(@NotNull Long sezonaId) {
    }

    public record PresunDTO(@NotNull LocalDate datum) {
    }

    public record JednotkaDTO(Long id, LocalDate datum, TypJednotky typ, String popis, Integer planovaneTrvanieMin, Double intenzitaIF,
                              Double planovanyTSS, Double povodnaIntenzitaIF, Double skutocnyTSS, StavJednotky stav, TypObdobia obdobie,
                              boolean splnena, boolean vlastna) {
        public static JednotkaDTO z(TreningovaJednotka j) {
            return new JednotkaDTO(j.getId(), j.getDatum(), j.getTyp(), j.getPopis(), j.getPlanovaneTrvanieMin(), j.getIntenzitaIF(),
                j.getPlanovanyTSS(), j.getPovodnaIntenzitaIF(), j.getSkutocnyTSS(), j.getStav(), j.getObdobie().getTyp(), j.jeSplnena(),
                j.isVlastna());
        }
    }

    public record ObdobieDTO(Long id, TypObdobia typ, LocalDate datumOd, LocalDate datumDo, Long cielPretekyId, Double objemHodTyzden) {
    }

    public record PlanDTO(Long id, Long sezonaId, StavPlanu stav, Double tyzdennyTSS, LocalDateTime vytvoreny, LocalDateTime potvrdeny,
                          List<ObdobieDTO> obdobia, List<PlanService.TyzdenDTO> tyzdne, List<JednotkaDTO> jednotky) {
        static PlanDTO z(TreningovyPlan p) {
            return new PlanDTO(p.getId(), p.getSezonaId(), p.getStav(), p.getTyzdennyTSS(), p.getVytvoreny(), p.getPotvrdeny(),
                p.getObdobia().stream().map(o -> new ObdobieDTO(o.getId(), o.getTyp(), o.getDatumOd(), o.getDatumDo(),
                    o.getCielPretekyId(), o.getObjemHodTyzden())).toList(),
                PlanService.tyzdne(p),
                p.getObdobia().stream().flatMap(o -> o.getJednotky().stream())
                    .filter(j -> j.getStav() != StavJednotky.ZRUSENA).map(JednotkaDTO::z).toList());
        }
    }
}
