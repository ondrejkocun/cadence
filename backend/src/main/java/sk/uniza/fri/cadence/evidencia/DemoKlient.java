package sk.uniza.fri.cadence.evidencia;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import sk.uniza.fri.cadence.profil.Platforma;

/**
 * Ukážkový klient pre prezentáciu bez registrovanej aplikácie na Strave či Garmine.
 * „Stiahne“ jednu jazdu za každý z posledných dvoch dní; opakovaná synchronizácia nič nové nepridá.
 */
public class DemoKlient implements ExternaPlatformaKlient {

    private final Platforma platforma;

    public DemoKlient(Platforma platforma) {
        this.platforma = platforma;
    }

    @Override
    public Platforma platforma() {
        return platforma;
    }

    @Override
    public Rezim rezim() {
        return Rezim.UKAZKA;
    }

    @Override
    public String autorizacnaUrl(String stav, String codeChallenge) {
        return null;
    }

    @Override
    public OAuthToken autorizuj(String kod, String codeVerifier) {
        return new OAuthToken("demo-access", "demo-refresh", Instant.now().plusSeconds(21_600));
    }

    @Override
    public OAuthToken obnov(String refreshToken) {
        return autorizuj(null, null);
    }

    @Override
    public List<UdajeAktivity> stiahniAktivity(OAuthToken token, LocalDateTime od) {
        List<UdajeAktivity> vysledok = new ArrayList<>();
        for (int i = 2; i >= 1; i--) {
            LocalDate den = LocalDate.now().minusDays(i);
            LocalDateTime start = den.atTime(LocalTime.of(17, 30));
            if (start.isBefore(od)) {
                continue;
            }
            int trvanie = i == 1 ? 5400 : 3900;
            vysledok.add(UdajeAktivity.suhrn(start, trvanie, i == 1 ? 46_200 : 31_800, i == 1 ? 620 : 380,
                i == 1 ? 212 : 178, i == 1 ? 146 : 134, platforma.name().toLowerCase() + "-demo-" + den));
        }
        return vysledok;
    }

}
