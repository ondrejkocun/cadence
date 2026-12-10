package sk.uniza.fri.cadence.evidencia;

import java.net.URI;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import sk.uniza.fri.cadence.profil.Platforma;

/** Výber klientov externých platforiem: skutočné API, ak je nastavené client-id, inak ukážkový klient. */
@Configuration
public class IntegraciaConfig {

    /** HTTP klient pre API platforiem: HttpURLConnection s časovými limitmi (bez vlastného vlákna a selektora). */
    static RestClient.Builder httpKlient() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(Duration.ofSeconds(10));
        f.setReadTimeout(Duration.ofSeconds(30));
        return RestClient.builder().requestFactory(f);
    }

    @Bean
    Map<Platforma, ExternaPlatformaKlient> klientiPlatforiem(
        @Value("${cadence.integracia.demo}") boolean demo,
        @Value("${cadence.integracia.redirect-uri}") String redirect,
        @Value("${cadence.integracia.strava.client-id}") String stravaId,
        @Value("${cadence.integracia.strava.client-secret}") String stravaSecret,
        @Value("${cadence.integracia.strava.base-url}") String stravaUrl,
        @Value("${cadence.integracia.garmin.client-id}") String garminId,
        @Value("${cadence.integracia.garmin.client-secret}") String garminSecret,
        @Value("${cadence.integracia.garmin.api-url}") String garminApi,
        @Value("${cadence.integracia.garmin.auth-url}") String garminAuth,
        @Value("${cadence.integracia.garmin.token-url}") String garminToken,
        @Value("${cadence.integracia.garmin.rezim}") String garminRezim) {
        RestClient.Builder builder = httpKlient();
        Map<Platforma, ExternaPlatformaKlient> klienti = new EnumMap<>(Platforma.class);
        if (!stravaId.isBlank()) {
            klienti.put(Platforma.STRAVA, new StravaKlient(builder.clone(), URI.create(stravaUrl), stravaId, stravaSecret, redirect));
        } else if (demo) {
            klienti.put(Platforma.STRAVA, new DemoKlient(Platforma.STRAVA));
        }
        if (!garminId.isBlank()) {
            klienti.put(Platforma.GARMIN, new GarminKlient(builder.clone(), new GarminKlient.Nastavenia(garminId, garminSecret, redirect,
                URI.create(garminApi), garminAuth, garminToken, !"pull".equalsIgnoreCase(garminRezim))));
        } else if (demo) {
            klienti.put(Platforma.GARMIN, new DemoKlient(Platforma.GARMIN));
        }
        return klienti;
    }
}
