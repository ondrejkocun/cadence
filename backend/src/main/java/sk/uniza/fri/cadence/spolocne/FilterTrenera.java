package sk.uniza.fri.cadence.spolocne;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Režim trénera: hlavička X-Cyklista určí zverenca, s ktorého údajmi sa pracuje. Po overení vzťahu sa v tokene pre túto
 * požiadavku vymení cyklista, takže radiče fungujú bez zmeny. Povolené sú len vymenované cesty – profil, účet,
 * prepojenia platforiem ani tajná adresa kalendára medzi nimi nie sú.
 */
public class FilterTrenera extends OncePerRequestFilter {

    public static final String HLAVICKA = "X-Cyklista";

    private static final List<Pattern> CITANIE = vzory("/api/prehlad", "/api/plan", "/api/plan/upravy", "/api/plan/jednotky",
        "/api/plan/jednotky/\\d+/(struktura|export)", "/api/sezony", "/api/sezony/\\d+/preteky", "/api/aktivity", "/api/aktivity/\\d+/zaznam",
        "/api/statistiky", "/api/statistiky/(sezony|predikcia|krivka)", "/api/nedostupnost", "/api/dotaznik", "/api/sablony");
    private static final List<Pattern> UPRAVY = vzory("/api/plan/navrh", "/api/plan/\\d+/(potvrd|prepocitaj)", "/api/plan/jednotky",
        "/api/plan/jednotky/\\d+", "/api/plan/jednotky/\\d+/(presun|obnov)", "/api/nedostupnost", "/api/nedostupnost/\\d+");
    /** Šablóny patria trénerovi, preto na ne nepotrebuje právo upravovať plán zverenca. */
    private static final List<Pattern> VLASTNE = vzory("/api/sablony", "/api/sablony/\\d+");

    private final OpravneniaTrenera opravnenia;

    public FilterTrenera(OpravneniaTrenera opravnenia) {
        this.opravnenia = opravnenia;
    }

    private static List<Pattern> vzory(String... cesty) {
        return java.util.Arrays.stream(cesty).map(Pattern::compile).toList();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest r, HttpServletResponse o, FilterChain dalej) throws ServletException, IOException {
        String cyklista = r.getHeader(HLAVICKA);
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (cyklista == null || !(a instanceof JwtAuthenticationToken t)) {
            dalej.doFilter(r, o);
            return;
        }
        Optional<OpravneniaTrenera.Opravnenie> op = cyklista.matches("\\d{1,18}")
            ? opravnenia.opravnenie(JwtSluzba.cyklistaId(t.getToken()), Long.valueOf(cyklista)) : Optional.empty();
        if (op.isEmpty()) {
            odmietni(o, "K údajom tohto cyklistu nemáte prístup.");
            return;
        }
        boolean cita = "GET".equals(r.getMethod());
        if (!vyhovuje(cita ? CITANIE : UPRAVY, r) && !vyhovuje(VLASTNE, r)) {
            odmietni(o, "Túto zmenu môže urobiť len cyklista vo svojom účte.");
            return;
        }
        if (!cita && !op.get().mozeUpravovat() && !vyhovuje(VLASTNE, r)) {
            odmietni(o, "Cyklista vám povolil plán len čítať.");
            return;
        }
        Jwt povodny = t.getToken();
        Jwt zverenec = Jwt.withTokenValue(povodny.getTokenValue()).headers(h -> h.putAll(povodny.getHeaders()))
            .claims(c -> c.putAll(povodny.getClaims())).subject(cyklista)
            .claim(JwtSluzba.TRENER, povodny.getSubject()).claim(JwtSluzba.MENO_TRENERA, op.get().menoTrenera()).build();
        SecurityContext povodnyKontext = SecurityContextHolder.getContext();
        SecurityContext kontext = SecurityContextHolder.createEmptyContext();
        kontext.setAuthentication(new JwtAuthenticationToken(zverenec, t.getAuthorities()));
        SecurityContextHolder.setContext(kontext);
        try {
            dalej.doFilter(r, o);
        } finally {
            SecurityContextHolder.setContext(povodnyKontext);
        }
    }

    private static boolean vyhovuje(List<Pattern> vzory, HttpServletRequest r) {
        return vzory.stream().anyMatch(v -> v.matcher(r.getRequestURI()).matches());
    }

    private static void odmietni(HttpServletResponse o, String sprava) throws IOException {
        o.setStatus(HttpServletResponse.SC_FORBIDDEN);
        o.setContentType("application/json");
        o.setCharacterEncoding(StandardCharsets.UTF_8.name());
        o.getWriter().write("{\"chyba\":\"" + sprava + "\"}");
    }
}
