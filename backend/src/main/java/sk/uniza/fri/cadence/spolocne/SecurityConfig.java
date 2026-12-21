package sk.uniza.fri.cadence.spolocne;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.nimbusds.jose.proc.SecurityContext;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

/**
 * REST API je bezstavové a chránené tokenom JWT (NFR-03). Cyklista má prístup iba k vlastným údajom –
 * identifikátor cyklistu sa berie výhradne z tokenu, nikdy z požiadavky.
 */
@Configuration
public class SecurityConfig {

    @Bean
    SecretKey jwtKluc(@Value("${cadence.jwt-secret}") String tajomstvo) {
        return new SecretKeySpec(sha256(tajomstvo), "HmacSHA256");
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey jwtKluc, java.util.List<org.springframework.security.oauth2.core.OAuth2TokenValidator<org.springframework.security.oauth2.jwt.Jwt>> doplnkoveKontroly) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtKluc).macAlgorithm(MacAlgorithm.HS256).build();
        // okrem podpisu a platnosti aj zrušené prihlásenia (odhlásenie, zmena hesla, zmazaný účet)
        java.util.List<org.springframework.security.oauth2.core.OAuth2TokenValidator<org.springframework.security.oauth2.jwt.Jwt>> kontroly =
            new java.util.ArrayList<>(doplnkoveKontroly);
        kontroly.add(0, org.springframework.security.oauth2.jwt.JwtValidators.createDefault());
        decoder.setJwtValidator(new org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator<>(kontroly));
        return decoder;
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey jwtKluc) {
        return new NimbusJwtEncoder(new ImmutableSecret<SecurityContext>(jwtKluc));
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * Mapový podklad trasy (OpenStreetMap) sa načíta až na žiadosť cyklistu.
     * Content-Security-Policy: skripty, štýly a spojenia len z vlastnej adresy (ochrana tokenu v prehliadači pred XSS).
     * Inline štýly sú povolené kvôli atribútom style v Reacte (grafy); inline skripty nie.
     */
    static final String CSP = "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: https://tile.openstreetmap.org; "
        + "font-src 'self' data:; connect-src 'self'; object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors 'none'";

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, OpravneniaTrenera opravneniaTrenera) throws Exception {
        http.csrf(c -> c.disable())
            .headers(h -> h
                .contentSecurityPolicy(c -> c.policyDirectives(CSP))
                .frameOptions(o -> o.deny())
                .referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN)))
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a
                .requestMatchers("/api/auth/**", "/api/verzia").permitAll()
                // webhook Garmin Connect – chránený tajným segmentom cesty, nie tokenom JWT
                .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/garmin/push/**").permitAll()
                // odber kalendára: kalendárové aplikácie neposielajú token, adresa obsahuje tajný kľúč
                .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/ical/**").permitAll()
                .requestMatchers("/api/**").authenticated()
                .anyRequest().permitAll())
            .oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults()))
            .addFilterAfter(new FilterTrenera(opravneniaTrenera),
                org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    static byte[] sha256(String text) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
