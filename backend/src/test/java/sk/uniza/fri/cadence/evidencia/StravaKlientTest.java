package sk.uniza.fri.cadence.evidencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.URI;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import sk.uniza.fri.cadence.spolocne.ExternaPlatformaException;
import sk.uniza.fri.cadence.spolocne.NeplatnaPoziadavkaException;

/** Klient Stravy proti falošnému serveru – formát odpovedí podľa dokumentácie Strava API v3. */
class StravaKlientTest {

    private static final String URL = "https://www.strava.com";
    private MockRestServiceServer server;
    private StravaKlient klient;
    private final OAuthToken token = new OAuthToken("pristup", "obnova", null);

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        klient = new StravaKlient(builder, URI.create(URL), "12345", "tajne", "http://localhost:8080/");
    }

    private static String aktivita(long id, String typ, boolean wattmeter, boolean tep) {
        return """
            {"id": %d, "name": "Jazda", "sport_type": "%s", "type": "%s", "start_date": "2026-12-05T08:00:00Z",
             "moving_time": 3600, "elapsed_time": 3900, "distance": 30500.4, "total_elevation_gain": 412.0,
             "device_watts": %s, "weighted_average_watts": 205, "has_heartrate": %s, "average_heartrate": 141.6}
            """.formatted(id, typ, typ, wattmeter, tep);
    }

    @Test
    void autorizacnaAdresaZiadaPristupKAktivitam() {
        String url = klient.autorizacnaUrl("STRAVA.abc", null);
        assertThat(url).startsWith(URL + "/oauth/authorize").contains("client_id=12345").contains("scope=read,activity:read_all")
            .contains("state=STRAVA.abc").contains("response_type=code");
        assertThatThrownBy(() -> klient.overOpravnenia("read")).isInstanceOf(NeplatnaPoziadavkaException.class);
        klient.overOpravnenia("read,activity:read_all");
    }

    @Test
    void vymenaKoduZaTokenUlozaIdSportovca() {
        server.expect(requestTo(URL + "/oauth/token")).andExpect(method(HttpMethod.POST))
            .andExpect(content().formDataContains(java.util.Map.of("grant_type", "authorization_code", "code", "KOD", "client_id", "12345")))
            .andRespond(withSuccess("""
                {"token_type":"Bearer","expires_at":1765000000,"expires_in":21600,"refresh_token":"R","access_token":"A",
                 "athlete":{"id":987654}}""", MediaType.APPLICATION_JSON));
        OAuthToken t = klient.autorizuj("KOD", null);
        assertThat(t.accessToken()).isEqualTo("A");
        assertThat(t.refreshToken()).isEqualTo("R");
        assertThat(klient.externyPouzivatel(t)).isEqualTo("987654");
        server.verify();
    }

    @Test
    void stiahneCyklistickeAktivityASekundoveZaznamy() {
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(URL + "/api/v3/athlete/activities")))
            .andExpect(queryParam("page", "1")).andExpect(header("Authorization", "Bearer pristup"))
            .andRespond(withSuccess("[" + aktivita(1, "Ride", true, true) + "," + aktivita(2, "Run", false, true) + ","
                + aktivita(3, "VirtualRide", false, false) + "]", MediaType.APPLICATION_JSON));
        String casy = IntStream.range(0, 3600).mapToObj(Integer::toString).collect(Collectors.joining(","));
        String watty = IntStream.range(0, 3600).mapToObj(i -> i % 2 == 0 ? "150" : "250").collect(Collectors.joining(","));
        String tep = IntStream.range(0, 3600).mapToObj(i -> "140").collect(Collectors.joining(","));
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(URL + "/api/v3/activities/1/streams")))
            .andExpect(queryParam("keys", "time,watts,heartrate,latlng"))
            .andRespond(withSuccess("""
                {"time":{"data":[%s]},"watts":{"data":[%s]},"heartrate":{"data":[%s]},
                 "latlng":{"data":[[49.2,18.7],[49.21,18.71]]}}""".formatted(casy, watty, tep),
                MediaType.APPLICATION_JSON));

        List<UdajeAktivity> u = klient.stiahniAktivity(token, LocalDateTime.of(2026, 12, 1, 0, 0));

        assertThat(u).hasSize(3);
        UdajeAktivity jazda = u.get(0);
        assertThat(jazda.trasa()).containsExactly(new UdajeAktivity.Poloha(49.2, 18.7), new UdajeAktivity.Poloha(49.21, 18.71));
        assertThat(jazda.sport()).isEqualTo(DruhSportu.CYKLISTIKA);
        assertThat(jazda.nazov()).isEqualTo("Jazda");
        assertThat(jazda.externeId()).isEqualTo("strava-1");
        assertThat(jazda.zaciatok()).isEqualTo(LocalDateTime.of(2026, 12, 5, 9, 0));
        assertThat(jazda.trvanieS()).isEqualTo(3600);
        assertThat(jazda.vzdialenostM()).isEqualTo(30500);
        assertThat(jazda.vykonW()).hasSize(3600);
        assertThat(jazda.normalizovanyVykon()).isEqualTo(200); // striedanie 150/250 W v 30 s okne = 200 W
        assertThat(jazda.priemernyTep()).isEqualTo(140);
        // beh sa importuje so súhrnným tepom, bez sťahovania sekundových záznamov
        assertThat(u.get(1).sport()).isEqualTo(DruhSportu.BEH);
        assertThat(u.get(1).priemernyTep()).isEqualTo(142);
        assertThat(u.get(1).normalizovanyVykon()).isNull();
        // trenažér bez wattmetra – odhadovaný výkon Stravy sa nepoužije
        assertThat(u.get(2).normalizovanyVykon()).isNull();
        server.verify();
    }

    @Test
    void druhSportu() {
        assertThat(StravaKlient.druh(java.util.Map.of("sport_type", "WeightTraining", "type", "WeightTraining"))).isEqualTo(DruhSportu.POSILNOVNA);
        assertThat(StravaKlient.druh(java.util.Map.of("sport_type", "TrailRun", "type", "Run"))).isEqualTo(DruhSportu.BEH);
        assertThat(StravaKlient.druh(java.util.Map.of("sport_type", "Hike", "type", "Hike"))).isEqualTo(DruhSportu.INE);
        assertThat(StravaKlient.druh(java.util.Map.of("sport_type", "GravelRide", "type", "Ride"))).isEqualTo(DruhSportu.CYKLISTIKA);
    }

    @Test
    void stranuje() {
        String plna = IntStream.range(0, StravaKlient.NA_STRANU).mapToObj(i -> aktivita(100 + i, "Ride", false, false))
            .collect(Collectors.joining(",", "[", "]"));
        server.expect(requestTo(org.hamcrest.Matchers.containsString("page=1"))).andRespond(withSuccess(plna, MediaType.APPLICATION_JSON));
        server.expect(requestTo(org.hamcrest.Matchers.containsString("page=2")))
            .andRespond(withSuccess("[" + aktivita(5, "GravelRide", false, false) + "]", MediaType.APPLICATION_JSON));
        assertThat(klient.stiahniAktivity(token, LocalDateTime.of(2026, 1, 1, 0, 0))).hasSize(StravaKlient.NA_STRANU + 1);
        server.verify();
    }

    @Test
    void zrozumitelneChyby() {
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(URL + "/api/v3/athlete/activities")))
            .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        assertThatThrownBy(() -> klient.stiahniAktivity(token, LocalDateTime.now())).isInstanceOf(NeplatnaPoziadavkaException.class)
            .hasMessageContaining("limit");
        server.reset();
        server.expect(requestTo(URL + "/oauth/token")).andRespond(withStatus(HttpStatus.BAD_REQUEST)
            .body("{\"message\":\"Bad Request\",\"errors\":[{\"resource\":\"RefreshToken\",\"code\":\"invalid\"}]}"));
        assertThatThrownBy(() -> klient.obnov("zly")).isInstanceOf(ExternaPlatformaException.class);
        server.reset();
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(URL + "/api/v3/athlete/activities")))
            .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        assertThatThrownBy(() -> klient.stiahniAktivity(token, LocalDateTime.now())).isInstanceOf(NeplatnaPoziadavkaException.class)
            .hasMessageContaining("prepojte účet znova");
    }
}
