package sk.uniza.fri.cadence.evidencia;

import java.time.Instant;

/** Prístupový a obnovovací token externej platformy; externyPouzivatel je id používateľa, ak ho platforma vráti s tokenom. */
public record OAuthToken(String accessToken, String refreshToken, Instant platnyDo, String externyPouzivatel) {

    public OAuthToken(String accessToken, String refreshToken, Instant platnyDo) {
        this(accessToken, refreshToken, platnyDo, null);
    }
}
