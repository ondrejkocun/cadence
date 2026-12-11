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

    /** Identifikátor prihláseného cyklistu z overeného tokenu. */
    public static Long cyklistaId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
