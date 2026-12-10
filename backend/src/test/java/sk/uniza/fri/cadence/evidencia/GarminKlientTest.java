package sk.uniza.fri.cadence.evidencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import sk.uniza.fri.cadence.profil.Platforma;

/** Klient Garmin Activity API: PKCE, výmena kódu, id používateľa a spracovanie notifikácie push. */
public class GarminKlientTest {

    private static final GarminKlient.Nastavenia NASTAVENIA = new GarminKlient.Nastavenia("gid", "gtajne", "http://localhost:8080/",
        URI.create("https://apis.garmin.com"), "https://connect.garmin.com/oauth2Confirm",
        "https://diauth.garmin.com/di-oauth2-service/oauth/token", true);

    public static Map<String, Object> push() throws Exception {
        List<Map<String, Object>> vzorky = new ArrayList<>();
        for (int i = 0; i < 1800; i++) {
            vzorky.add(Map.of("startTimeInSeconds", 1_765_000_000 + i, "powerInWatts", 220, "heartRate", 150));
        }
        Map<String, Object> suhrn = Map.of("activityType", "ROAD_BIKING", "startTimeInSeconds", 1_765_000_000, "durationInSeconds", 1800,
            "distanceInMeters", 15_000.5, "totalElevationGainInMeters", 210.0, "averageHeartRateInBeatsPerMinute", 150);
        return new ObjectMapper().readValue(new ObjectMapper().writeValueAsString(Map.of(
            "activityDetails", List.of(Map.of("userId", "g-user-1", "summaryId", "777-detail", "activityId", 777,
                "summary", suhrn, "samples", vzorky)),
            "activities", List.of(
                Map.of("userId", "g-user-1", "summaryId", "777", "activityType", "ROAD_BIKING", "startTimeInSeconds", 1_765_000_000,
                    "durationInSeconds", 1800, "distanceInMeters", 15_000.5),
                Map.of("userId", "g-user-1", "summaryId", "888", "activityType", "RUNNING", "startTimeInSeconds", 1_765_100_000,
                    "durationInSeconds", 1200, "distanceInMeters", 4000)))), Map.class);
    }

    @Test
    void autorizaciaSPkce() {
        GarminKlient k = new GarminKlient(IntegraciaConfig.httpKlient(), NASTAVENIA);
        assertThat(k.rezim()).isEqualTo(ExternaPlatformaKlient.Rezim.PUSH);
        assertThat(k.autorizacnaUrl("GARMIN.x", "VYZVA")).startsWith("https://connect.garmin.com/oauth2Confirm")
            .contains("code_challenge=VYZVA").contains("code_challenge_method=S256").contains("state=GARMIN.x");
    }

    @Test
    void pkceVyzvaZodpovedaRfc7636() {
        // príklad z RFC 7636, príloha B
        String vyzva = Base64.getUrlEncoder().withoutPadding().encodeToString(OAuthStavy.sha256("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"));
        assertThat(vyzva).isEqualTo("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM");
    }

    @Test
    void vymenaKoduAIdPouzivatela() {
        RestClient.Builder b = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(b).build();
        GarminKlient k = new GarminKlient(b, NASTAVENIA);
        server.expect(requestTo(NASTAVENIA.tokenUrl()))
            .andExpect(content().formDataContains(Map.of("grant_type", "authorization_code", "code", "KOD", "code_verifier", "OVEROVAC")))
            .andRespond(withSuccess("{\"access_token\":\"A\",\"refresh_token\":\"R\",\"expires_in\":86400}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://apis.garmin.com/wellness-api/rest/user/id")).andExpect(header("Authorization", "Bearer A"))
            .andRespond(withSuccess("{\"userId\":\"g-user-1\"}", MediaType.APPLICATION_JSON));

        OAuthToken t = k.autorizuj("KOD", "OVEROVAC");
        assertThat(k.externyPouzivatel(t)).isEqualTo("g-user-1");
        assertThat(k.stiahniAktivity(t, LocalDateTime.now().minusDays(1))).isEmpty(); // push – nič sa nesťahuje
        assertThat(k.platforma()).isEqualTo(Platforma.GARMIN);
        server.verify();
    }

    @Test
    void notifikaciaPushPreferujePodrobnostiAImportujeAjBeh() throws Exception {
        List<GarminKlient.PrijataAktivita> p = GarminKlient.zPush(push());
        assertThat(p).hasSize(2);
        assertThat(p.get(1).udaje().sport()).isEqualTo(DruhSportu.BEH);
        assertThat(p.get(1).udaje().externeId()).isEqualTo("garmin-888");
        assertThat(p.get(0).udaje().sport()).isEqualTo(DruhSportu.CYKLISTIKA);
        UdajeAktivity u = p.get(0).udaje();
        assertThat(p.get(0).userId()).isEqualTo("g-user-1");
        assertThat(u.externeId()).isEqualTo("garmin-777");
        assertThat(u.trvanieS()).isEqualTo(1800);
        assertThat(u.vzdialenostM()).isEqualTo(15_001);
        assertThat(u.prevysenieM()).isEqualTo(210);
        assertThat(u.normalizovanyVykon()).isEqualTo(220);
        assertThat(u.priemernyTep()).isEqualTo(150);
    }

    @Test
    void pokojovyTepZDennychSuhrnov() {
        Map<String, Object> telo = Map.of("dailies", List.of(
            Map.of("userId", "g1", "summaryId", "d1", "calendarDate", "2026-12-08", "restingHeartRateInBeatsPerMinute", 48),
            Map.of("userId", "g1", "summaryId", "d2", "calendarDate", "2026-12-09"), // bez pokojového tepu
            Map.of("userId", "g2", "summaryId", "d3", "calendarDate", "2026-12-09", "restingHeartRateInBeatsPerMinute", 300)));
        List<GarminKlient.PrijatyTep> tepy = GarminKlient.zPushPokojovyTep(telo);
        assertThat(tepy).hasSize(1);
        assertThat(tepy.get(0).userId()).isEqualTo("g1");
        assertThat(tepy.get(0).tep()).isEqualTo(new DennyTep(java.time.LocalDate.of(2026, 12, 8), 48));
    }
}
