package sk.uniza.fri.cadence.sezona;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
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

/** Sezóny, preteky a ich výsledky (UC05 – UC07, UC18). */
@RestController
@RequestMapping("/api/sezony")
public class SezonaController {

    private final SezonaService sluzba;

    public SezonaController(SezonaService sluzba) {
        this.sluzba = sluzba;
    }

    @GetMapping
    public List<SezonaDTO> sezony(@AuthenticationPrincipal Jwt jwt) {
        return sluzba.sezony(JwtSluzba.cyklistaId(jwt)).stream().map(SezonaDTO::z).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SezonaDTO zaloz(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody NovaSezonaDTO d) {
        return SezonaDTO.z(sluzba.zalozSezonu(JwtSluzba.cyklistaId(jwt), d.nazov(), d.zaciatok(), d.koniec()));
    }

    @PutMapping("/{sezonaId}")
    public SezonaDTO uprav(@AuthenticationPrincipal Jwt jwt, @PathVariable Long sezonaId, @Valid @RequestBody NovaSezonaDTO d) {
        return SezonaDTO.z(sluzba.upravSezonu(JwtSluzba.cyklistaId(jwt), sezonaId, d.nazov(), d.zaciatok(), d.koniec()));
    }

    @GetMapping("/{sezonaId}/preteky")
    public List<PretekyDTO> preteky(@AuthenticationPrincipal Jwt jwt, @PathVariable Long sezonaId) {
        List<Preteky> zoznam = sluzba.preteky(JwtSluzba.cyklistaId(jwt), sezonaId);
        Map<Long, VysledokPretekov> vysledky = sluzba.vysledky(zoznam);
        return zoznam.stream().map(p -> PretekyDTO.z(p, vysledky.get(p.getId()))).toList();
    }

    @PostMapping("/{sezonaId}/preteky")
    @ResponseStatus(HttpStatus.CREATED)
    public PretekyDTO pridajPreteky(@AuthenticationPrincipal Jwt jwt, @PathVariable Long sezonaId, @Valid @RequestBody NovePretekyDTO d) {
        return PretekyDTO.z(sluzba.pridajPreteky(JwtSluzba.cyklistaId(jwt), sezonaId, d.nazov(), d.datum(), d.disciplina(),
            d.narocnost(), d.priorita(), d.dlzkaKm()), null);
    }

    @PutMapping("/preteky/{pretekyId}")
    public PretekyDTO upravPreteky(@AuthenticationPrincipal Jwt jwt, @PathVariable Long pretekyId, @Valid @RequestBody NovePretekyDTO d) {
        return PretekyDTO.z(sluzba.upravPreteky(JwtSluzba.cyklistaId(jwt), pretekyId, d.nazov(), d.datum(), d.disciplina(),
            d.narocnost(), d.priorita(), d.dlzkaKm()), null);
    }

    @PutMapping("/preteky/{pretekyId}/presun")
    public PretekyDTO presunPreteky(@AuthenticationPrincipal Jwt jwt, @PathVariable Long pretekyId, @Valid @RequestBody PresunDTO d) {
        return PretekyDTO.z(sluzba.presunPreteky(JwtSluzba.cyklistaId(jwt), pretekyId, d.datum()), null);
    }

    public record PresunDTO(@NotNull LocalDate datum) {
    }

    @DeleteMapping("/preteky/{pretekyId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void zmazPreteky(@AuthenticationPrincipal Jwt jwt, @PathVariable Long pretekyId) {
        sluzba.zmazPreteky(JwtSluzba.cyklistaId(jwt), pretekyId);
    }

    @PutMapping("/preteky/{pretekyId}/vysledok")
    public VysledokDTO vysledok(@AuthenticationPrincipal Jwt jwt, @PathVariable Long pretekyId, @Valid @RequestBody VysledokDTO d) {
        VysledokPretekov v = sluzba.zapisVysledok(JwtSluzba.cyklistaId(jwt), pretekyId, d.umiestnenie(), d.casS(), d.poznamka());
        return new VysledokDTO(v.getUmiestnenie(), v.getCasS(), v.getPoznamka());
    }

    public record NovaSezonaDTO(@NotBlank @Size(max = 80) String nazov, @NotNull LocalDate zaciatok, @NotNull LocalDate koniec) {
    }

    public record SezonaDTO(Long id, String nazov, LocalDate zaciatok, LocalDate koniec) {
        static SezonaDTO z(CyklistickaSezona s) {
            return new SezonaDTO(s.getId(), s.getNazov(), s.getZaciatok(), s.getKoniec());
        }
    }

    public record NovePretekyDTO(@NotBlank @Size(max = 100) String nazov, @NotNull LocalDate datum, @NotNull Disciplina disciplina,
                                 @NotNull @Min(1) @Max(5) Integer narocnost, @NotNull PrioritaPretekov priorita,
                                 @DecimalMin("0.0") Double dlzkaKm) {
    }

    public record VysledokDTO(@Min(1) Integer umiestnenie, @Min(1) Integer casS, @Size(max = 200) String poznamka) {
    }

    public record PretekyDTO(Long id, Long sezonaId, String nazov, LocalDate datum, Disciplina disciplina, Integer narocnost,
                             PrioritaPretekov priorita, Double dlzkaKm, VysledokDTO vysledok) {
        static PretekyDTO z(Preteky p, VysledokPretekov v) {
            return new PretekyDTO(p.getId(), p.getSezonaId(), p.getNazov(), p.getDatum(), p.getDisciplina(), p.getNarocnost(),
                p.getPriorita(), p.getDlzkaKm(), v == null ? null : new VysledokDTO(v.getUmiestnenie(), v.getCasS(), v.getPoznamka()));
        }
    }
}
