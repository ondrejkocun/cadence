package sk.uniza.fri.cadence.plan;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sk.uniza.fri.cadence.spolocne.JwtSluzba;
import sk.uniza.fri.cadence.spolocne.NeplatnaPoziadavkaException;

/** Stiahnutie naplánovaného tréningu pre Zwift (.zwo) alebo do Garmin zariadenia (.fit). */
@RestController
@Transactional(readOnly = true)
public class ExportTreninguController {

    private final PlanService plan;

    public ExportTreninguController(PlanService plan) {
        this.plan = plan;
    }

    @GetMapping("/api/plan/jednotky/{id}/export")
    public ResponseEntity<byte[]> export(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                         @RequestParam(defaultValue = "zwo") String format) {
        TreningovaJednotka j = plan.vlastnaJednotka(JwtSluzba.cyklistaId(jwt), id);
        if (j.getTyp() == TypJednotky.PRETEKY) {
            throw new NeplatnaPoziadavkaException("Preteky sa ako štruktúrovaný tréning neexportujú.");
        }
        boolean en = TextyPlanu.poAnglicky();
        List<StrukturaTreningu.Blok> bloky = StrukturaTreningu.zostav(j);
        String popis = TextyPlanu.popis(j.getPopis(), en);
        String nazovSuboru = "cadence-" + j.getDatum() + "-" + slug(TextyPlanu.typ(j.getTyp(), false));
        return switch (format.toLowerCase(Locale.ROOT)) {
            case "zwo" -> subor(ExportTreningu.zwo(popis, popis + " · " + j.getDatum() + " · Cadence", bloky, en).getBytes(StandardCharsets.UTF_8),
                nazovSuboru + ".zwo", MediaType.APPLICATION_XML);
            case "fit" -> subor(ExportTreningu.fit(popis, bloky, en, Instant.now()), nazovSuboru + ".fit", MediaType.APPLICATION_OCTET_STREAM);
            default -> throw new NeplatnaPoziadavkaException("Neznámy formát exportu (zwo alebo fit).");
        };
    }

    private static ResponseEntity<byte[]> subor(byte[] obsah, String nazov, MediaType typ) {
        return ResponseEntity.ok().contentType(typ)
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(nazov).build().toString())
            .body(obsah);
    }

    /** Názov súboru bez diakritiky a medzier. */
    static String slug(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
    }
}
