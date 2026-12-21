package sk.uniza.fri.cadence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Integračné testy rozšírení nad potvrdeným plánom: predikcia formy a ďalšie. */
@SpringBootTest(properties = {"cadence.demo-data=false", "cadence.ulozisko=target/test-subory",
    "cadence.limity.registracie-za-hodinu=100", "cadence.integracia.strava.client-id=", "cadence.integracia.garmin.client-id="})
@AutoConfigureMockMvc
@Testcontainers
class RozsireniaIntegracnyTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:16");

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;
    @Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;

    private String token;
    private final LocalDate dnes = LocalDate.now();

    private ResultActions volaj(MockHttpServletRequestBuilder r, Object telo) throws Exception {
        if (token != null) {
            r.header("Authorization", "Bearer " + token);
        }
        if (telo != null) {
            r.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(telo));
        }
        return mvc.perform(r);
    }

    private JsonNode odpoved(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    }

    private long registruj(String email) throws Exception {
        token = null;
        JsonNode reg = odpoved(volaj(post("/api/auth/registracia"), Map.of("meno", "Eva", "priezvisko", "Skúšobná", "email", email,
            "heslo", "bezpecneHeslo")).andExpect(status().isCreated()));
        token = reg.get("token").asText();
        return reg.get("id").asLong();
    }

    /** Účet s potvrdeným plánom: tréning každý deň, preteky A o 60 dní. Vráti id plánu. */
    private long pripravPlan(String email) throws Exception {
        registruj(email);
        long sezona = odpoved(volaj(post("/api/sezony"), Map.of("nazov", "Sezóna", "zaciatok", dnes.minusDays(20).toString(),
            "koniec", dnes.plusMonths(6).toString()))).get("id").asLong();
        volaj(post("/api/sezony/" + sezona + "/preteky"), Map.of("nazov", "Hlavné", "datum", dnes.plusDays(60).toString(),
            "disciplina", "CESTA", "narocnost", 3, "priorita", "A", "dlzkaKm", 120)).andExpect(status().isCreated());
        volaj(put("/api/profil/vykonnost"), Map.of("ftpW", 250, "maxTep", 190, "pokojovyTep", 50)).andExpect(status().isOk());
        volaj(put("/api/profil/dostupnost"), java.util.stream.IntStream.rangeClosed(1, 7)
            .mapToObj(d -> Map.of("den", d, "minuty", d == 6 ? 180 : 90)).toList()).andExpect(status().isOk());
        long plan = odpoved(volaj(post("/api/plan/navrh"), Map.of("sezonaId", sezona)).andExpect(status().isOk())).get("id").asLong();
        volaj(post("/api/plan/" + plan + "/potvrd"), null).andExpect(status().isOk());
        return plan;
    }

    @Test
    void predikciaFormyNaPreteky() throws Exception {
        registruj("bez-planu@example.test");
        volaj(get("/api/statistiky/predikcia"), null).andExpect(status().isOk()).andExpect(jsonPath("$.priebeh.length()").value(0));

        pripravPlan("predikcia@example.test");
        JsonNode p = odpoved(volaj(get("/api/statistiky/predikcia"), null).andExpect(status().isOk()));
        assertThat(p.get("priebeh").size()).isEqualTo(61);
        assertThat(p.get("priebeh").get(0).get("datum").asText()).isEqualTo(dnes.toString());
        JsonNode hlavne = p.get("preteky").get(0);
        assertThat(hlavne.get("nazov").asText()).isEqualTo("Hlavné");
        // na štarte platí stav z konca predošlého dňa
        assertThat(hlavne.get("tsb").asDouble()).isEqualTo(p.get("priebeh").get(59).get("tsb").asDouble());
        assertThat(hlavne.get("ctl").asDouble()).isPositive();
    }
}
