package sk.uniza.fri.cadence.evidencia;

import java.time.LocalDateTime;
import java.util.List;
import sk.uniza.fri.cadence.profil.Platforma;

/** Hraničný objekt «boundary» voči externej platforme – návrhový vzor Strategy. */
public interface ExternaPlatformaKlient {

    /** Ako sa aktivity dostanú do Cadence. */
    enum Rezim {
        /** ukážkový klient bez skutočného API */
        UKAZKA,
        /** cyklista spustí synchronizáciu a server si aktivity stiahne (Strava, Garmin Enterprise) */
        STAHOVANIE,
        /** platforma sama posiela nové aktivity na webhook (Garmin Starter) */
        PUSH
    }

    Platforma platforma();

    default Rezim rezim() {
        return Rezim.STAHOVANIE;
    }

    default boolean jeDemo() {
        return rezim() == Rezim.UKAZKA;
    }

    /** Adresa, na ktorej cyklista povolí prístup (OAuth 2.0 authorization code, pri Garmine s PKCE). */
    String autorizacnaUrl(String stav, String codeChallenge);

    /** Overí oprávnenia, ktoré cyklista na stránke platformy skutočne udelil (parameter scope v návrate). */
    default void overOpravnenia(String udeleneScope) {
    }

    OAuthToken autorizuj(String kod, String codeVerifier);

    OAuthToken obnov(String refreshToken);

    /** Identifikátor používateľa na platforme – pri webhooku podľa neho priradíme aktivitu cyklistovi. */
    default String externyPouzivatel(OAuthToken token) {
        return null;
    }

    /** Odvolanie prístupu na strane platformy pri zrušení prepojenia. */
    default void odhlas(OAuthToken token) {
    }

    List<UdajeAktivity> stiahniAktivity(OAuthToken token, LocalDateTime od);

    /** Denné hodnoty pokojového tepu od daného času (len platformy s dennými súhrnmi – Garmin). */
    default List<DennyTep> stiahniPokojovyTep(OAuthToken token, LocalDateTime od) {
        return List.of();
    }
}
