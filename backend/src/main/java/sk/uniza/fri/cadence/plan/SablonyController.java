package sk.uniza.fri.cadence.plan;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sk.uniza.fri.cadence.spolocne.JwtSluzba;
import sk.uniza.fri.cadence.spolocne.NenajdeneException;
import sk.uniza.fri.cadence.spolocne.NeplatnaPoziadavkaException;

/** V režime trénera sa používajú šablóny trénera a vkladajú sa do plánu zverenca. Vlastné šablóny tréningov, ich vloženie do kalendára a štruktúra ľubovoľného tréningu plánu. */
@RestController
@Transactional
public class SablonyController {

    static final int MAX_SABLON = 100;

    private final SablonaTreninguRepository sablony;
    private final PlanService plan;

    public SablonyController(SablonaTreninguRepository sablony, PlanService plan) {
        this.sablony = sablony;
        this.plan = plan;
    }

    @GetMapping("/api/sablony")
    public List<SablonaDTO> zoznam(@AuthenticationPrincipal Jwt jwt) {
        return sablony.findByCyklistaIdOrderByNazov(JwtSluzba.prihlasenyId(jwt)).stream().map(SablonaDTO::z).toList();
    }

    @PostMapping("/api/sablony")
    @ResponseStatus(HttpStatus.CREATED)
    public SablonaDTO pridaj(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody UdajeDTO d) {
        Long c = JwtSluzba.prihlasenyId(jwt);
        if (sablony.countByCyklistaId(c) >= MAX_SABLON) {
            throw new NeplatnaPoziadavkaException("Môžete mať najviac 100 šablón.");
        }
        return uloz(new SablonaTreningu(c), d);
    }

    @PutMapping("/api/sablony/{id}")
    public SablonaDTO uprav(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @Valid @RequestBody UdajeDTO d) {
        return uloz(vlastna(jwt, id), d);
    }

    @DeleteMapping("/api/sablony/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void zmaz(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        sablony.delete(vlastna(jwt, id));
    }

    /** Vloží tréning zo šablóny do potvrdeného plánu. */
    @PostMapping("/api/plan/jednotky")
    @ResponseStatus(HttpStatus.CREATED)
    public TvorbaPlanuController.JednotkaDTO vloz(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody VlozenieDTO d) {
        return TvorbaPlanuController.JednotkaDTO.z(
            plan.vlozZoSablony(JwtSluzba.cyklistaId(jwt), vlastna(jwt, d.sablonaId()), d.datum(), d.nahradit()));
    }

    /** Úseky tréningu s výkonom v podiele FTP – rovnaké, aké sa exportujú do Zwiftu a Garminu. */
    @GetMapping("/api/plan/jednotky/{id}/struktura")
    public List<BlokDTO> struktura(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        TreningovaJednotka j = plan.vlastnaJednotka(JwtSluzba.cyklistaId(jwt), id);
        return j.getTyp() == TypJednotky.PRETEKY ? List.of() : StrukturaTreningu.zostav(j).stream().map(BlokDTO::z).toList();
    }

    private SablonaDTO uloz(SablonaTreningu s, UdajeDTO d) {
        if (d.typ() == TypJednotky.PRETEKY || d.typ() == TypJednotky.AKTIVACIA) {
            throw new NeplatnaPoziadavkaException("Tento typ tréningu sa v šablóne nedá použiť.");
        }
        int minuty = UsekSablony.trvanieMin(d.useky());
        if (minuty < 15 || minuty > 600) {
            throw new NeplatnaPoziadavkaException("Tréning musí trvať 15 až 600 minút.");
        }
        s.uprav(d.nazov().strip(), d.typ(), d.useky());
        return SablonaDTO.z(sablony.save(s));
    }

    private SablonaTreningu vlastna(Jwt jwt, Long id) {
        return sablony.findByIdAndCyklistaId(id, JwtSluzba.prihlasenyId(jwt))
            .orElseThrow(() -> new NenajdeneException("Šablóna neexistuje."));
    }

    public record UdajeDTO(@NotBlank @Size(max = 80) String nazov, @NotNull TypJednotky typ,
                           @NotEmpty @Size(max = 40) List<@Valid UsekSablony> useky) {
    }

    /** nahradit = nový tréning nahradí ten, ktorý je v daný deň naplánovaný; inak budú v ten deň oba. */
    public record VlozenieDTO(@NotNull Long sablonaId, @NotNull LocalDate datum, boolean nahradit) {
    }

    public record SablonaDTO(Long id, String nazov, TypJednotky typ, List<UsekSablony> useky, int trvanieMin, double intenzitaIF, double tss) {
        static SablonaDTO z(SablonaTreningu s) {
            List<UsekSablony> u = s.getUseky();
            int min = UsekSablony.trvanieMin(u);
            double i = UsekSablony.intenzita(u);
            return new SablonaDTO(s.getId(), s.getNazov(), s.getTyp(), u, min, i, TreningovaJednotka.tss(min, i));
        }
    }

    public record BlokDTO(String druh, int opakovania, int trvanieS, double vykonOd, double vykonDo, int oddychS, double oddychVykon) {
        static BlokDTO z(StrukturaTreningu.Blok b) {
            if (b instanceof StrukturaTreningu.Intervaly i) {
                return new BlokDTO("INTERVALY", i.pocet(), i.zataz().trvanieS(), i.zataz().vykonOd(), i.zataz().vykonDo(),
                    i.oddych().trvanieS(), i.oddych().vykonOd());
            }
            StrukturaTreningu.Usek u = (StrukturaTreningu.Usek) b;
            return new BlokDTO(u.druh().name(), 1, u.trvanieS(), u.vykonOd(), u.vykonDo(), 0, 0);
        }
    }
}
