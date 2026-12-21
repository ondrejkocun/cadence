package sk.uniza.fri.cadence.spolocne;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/** Vydáva prístupové tokeny JWT po prihlásení cyklistu. */
@Service
public class JwtSluzba {

    /** Údaje, ktoré do tokenu požiadavky doplní režim trénera (FilterTrenera). */
    static final String TRENER = "trener";
    static final String MENO_TRENERA = "menoTrenera";

    private final JwtEncoder encoder;
    private final long platnostHodin;

    public JwtSluzba(JwtEncoder encoder, @Value("${cadence.jwt-platnost-hodin}") long platnostHodin) {
        this.encoder = encoder;
        this.platnostHodin = platnostHodin;
    }

    /** Token nesie verziu prihlásenia cyklistu (zmena hesla ju zvýši) a jedinečný identifikátor na odhlásenie. */
    public String vydajToken(Long cyklistaId, String meno, int verziaPrihlasenia) {
        Instant teraz = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
            .issuer("cadence")
            .subject(String.valueOf(cyklistaId))
            .issuedAt(teraz)
            .expiresAt(teraz.plus(platnostHodin, ChronoUnit.HOURS))
            .id(java.util.UUID.randomUUID().toString())
            .claim("meno", meno)
            .claim("ver", verziaPrihlasenia)
            .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    /** Identifikátor prihláseného cyklistu z overeného tokenu; v režime trénera identifikátor zverenca. */
    public static Long cyklistaId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }

    /** Skutočne prihlásený používateľ – v režime trénera tréner, nie zverenec. */
    public static Long prihlasenyId(Jwt jwt) {
        String trener = jwt.getClaimAsString(TRENER);
        return trener == null ? cyklistaId(jwt) : Long.valueOf(trener);
    }

    /** Meno trénera, ktorý robí aktuálnu požiadavku; null, ak ju robí sám cyklista alebo systém. */
    public static String menoTrenera() {
        Object a = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        return a instanceof org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken t
            ? t.getToken().getClaimAsString(MENO_TRENERA) : null;
    }
}
