package sk.uniza.fri.cadence.ucet;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Kontrola tokenu pri každej požiadavke: účet existuje, verzia prihlásenia sa zhoduje (zmena hesla alebo
 * odhlásenie zo všetkých zariadení ju zvýši) a token nebol jednotlivo odhlásený.
 */
@Component
public class PlatnostPrihlasenia implements OAuth2TokenValidator<Jwt> {

    private static final OAuth2Error ZRUSENE = new OAuth2Error("invalid_token", "Prihlásenie bolo zrušené.", null);
    private final Relacie relacie;

    public PlatnostPrihlasenia(Relacie relacie) {
        this.relacie = relacie;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        Long id;
        try {
            id = Long.valueOf(jwt.getSubject());
        } catch (NumberFormatException e) {
            return OAuth2TokenValidatorResult.failure(ZRUSENE);
        }
        Object ver = jwt.getClaim("ver");
        int verziaTokenu = ver instanceof Number n ? n.intValue() : 0; // tokeny spred zavedenia verzie majú 0
        boolean platne = relacie.verzia(id).map(v -> v == verziaTokenu).orElse(false)
            && (jwt.getId() == null || !relacie.jeOdhlaseny(jwt.getId()));
        return platne ? OAuth2TokenValidatorResult.success() : OAuth2TokenValidatorResult.failure(ZRUSENE);
    }
}
