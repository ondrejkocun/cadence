package sk.uniza.fri.cadence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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

    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    sk.uniza.fri.cadence.ucet.PostovaSluzba posta;

    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    sk.uniza.fri.cadence.pripomienky.PushSluzba push;
    @Autowired
    sk.uniza.fri.cadence.pripomienky.PripomienkyJob pripomienky;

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
    void prepocetNaZiadostJeVHistoriiAJedinyTreningNaDen() throws Exception {
        long plan = pripravPlan("prepocet@example.test");
        LocalDate od = dnes.plusDays(1);
        int pred = jednotky(od, dnes.plusDays(30)).size();
        volaj(post("/api/plan/" + plan + "/prepocitaj"), null).andExpect(status().isOk());
        volaj(post("/api/plan/" + plan + "/prepocitaj"), null).andExpect(status().isOk());
        volaj(get("/api/plan/upravy"), null).andExpect(jsonPath("$[0].druh").value("PREPOCET"))
            .andExpect(jsonPath("$[0].dovod").value("prepočet na žiadosť"));
        // staré verzie ostanú len ako zrušené – v kalendári je každý deň najviac raz
        JsonNode po = jednotky(od, dnes.plusDays(30));
        assertThat(po.size()).isEqualTo(pred);
        java.util.Set<String> dni = new java.util.HashSet<>();
        po.forEach(j -> assertThat(dni.add(j.get("datum").asText())).as(j.get("datum").asText()).isTrue());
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

    private JsonNode jednotky(LocalDate od, LocalDate doDna) throws Exception {
        return odpoved(volaj(get("/api/plan/jednotky?od=" + od + "&do=" + doDna), null).andExpect(status().isOk()));
    }

    @Test
    void vlastnaSablonaVKalendariPreziPrepocetPlanu() throws Exception {
        registruj("sablony-cudzi@example.test");
        List<Map<String, Object>> useky = List.of(
            Map.of("druh", "ROZCVICENIE", "opakovania", 1, "trvanieS", 600, "vykonPct", 70, "oddychS", 0, "oddychPct", 0),
            Map.of("druh", "INTERVALY", "opakovania", 6, "trvanieS", 180, "vykonPct", 115, "oddychS", 120, "oddychPct", 50),
            Map.of("druh", "VYJAZDENIE", "opakovania", 1, "trvanieS", 600, "vykonPct", 60, "oddychS", 0, "oddychPct", 0));
        Map<String, Object> sablona = Map.of("nazov", "Moje VO2max", "typ", "INTERVALY", "useky", useky);
        long cudzia = odpoved(volaj(post("/api/sablony"), sablona).andExpect(status().isCreated())).get("id").asLong();

        pripravPlan("sablony@example.test");
        JsonNode s = odpoved(volaj(post("/api/sablony"), sablona).andExpect(status().isCreated()));
        assertThat(s.get("trvanieMin").asInt()).isEqualTo(50);
        assertThat(s.get("intenzitaIF").asDouble()).isBetween(0.85, 1.0);
        volaj(post("/api/sablony"), Map.of("nazov", "Krátky", "typ", "TEMPO", "useky", useky.subList(0, 1))).andExpect(status().isUnprocessableEntity());

        LocalDate den = dnes.plusDays(3);
        volaj(post("/api/plan/jednotky"), Map.of("sablonaId", cudzia, "datum", den.toString(), "nahradit", true)).andExpect(status().isNotFound());
        JsonNode j = odpoved(volaj(post("/api/plan/jednotky"), Map.of("sablonaId", s.get("id").asLong(), "datum", den.toString(), "nahradit", true))
            .andExpect(status().isCreated()));
        assertThat(jednotky(den, den).size()).isEqualTo(1);
        volaj(get("/api/plan/jednotky/" + j.get("id").asLong() + "/struktura"), null).andExpect(jsonPath("$[1].opakovania").value(6));
        volaj(get("/api/plan/jednotky/" + j.get("id").asLong() + "/export?format=zwo"), null).andExpect(status().isOk())
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string(org.hamcrest.Matchers.containsString("Repeat=\"6\"")));
        // deň pretekov je obsadený
        volaj(post("/api/plan/jednotky"), Map.of("sablonaId", s.get("id").asLong(), "datum", dnes.plusDays(60).toString(), "nahradit", true))
            .andExpect(status().isConflict());

        // nové preteky plán prepočítajú, vlastný tréning ostane
        long sezona = odpoved(volaj(get("/api/sezony"), null)).get(0).get("id").asLong();
        volaj(post("/api/sezony/" + sezona + "/preteky"), Map.of("nazov", "Ďalšie", "datum", dnes.plusDays(90).toString(),
            "disciplina", "CESTA", "narocnost", 3, "priorita", "A", "dlzkaKm", 100)).andExpect(status().isCreated());
        JsonNode poPrepocte = jednotky(den, den);
        assertThat(poPrepocte.size()).isEqualTo(1);
        assertThat(poPrepocte.get(0).get("popis").asText()).isEqualTo("Moje VO2max");
        assertThat(poPrepocte.get(0).get("vlastna").asBoolean()).isTrue();
        volaj(get("/api/plan/jednotky/" + poPrepocte.get(0).get("id").asLong() + "/struktura"), null).andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void overenieEmailuPoRegistraciiAZmene() throws Exception {
        // bez SMTP registrácia funguje, nič sa neposiela a overiť sa nedá
        registruj("bez-smtp@example.test");
        volaj(get("/api/ucet/email"), null).andExpect(jsonPath("$.overeny").value(false)).andExpect(jsonPath("$.moznoOverit").value(false));
        volaj(post("/api/ucet/overenie-emailu"), null).andExpect(status().isUnprocessableEntity());

        org.mockito.ArgumentCaptor<String> text = org.mockito.ArgumentCaptor.forClass(String.class);
        org.mockito.Mockito.doReturn(true).when(posta).jeNastavena();
        org.mockito.Mockito.doNothing().when(posta).posli(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(), text.capture());
        registruj("overenie@example.test");
        org.mockito.Mockito.verify(posta, org.mockito.Mockito.timeout(5000)).posli(org.mockito.ArgumentMatchers.eq("overenie@example.test"),
            org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString());
        String odkaz = text.getValue().replaceAll("(?s).*token=([\\w-]+).*", "$1");
        volaj(get("/api/ucet/email"), null).andExpect(jsonPath("$.overeny").value(false)).andExpect(jsonPath("$.moznoOverit").value(true));
        String prihlaseny = token;
        token = null; // odkaz sa otvára aj bez prihlásenia
        volaj(post("/api/auth/overenie-emailu"), Map.of("token", "zly")).andExpect(status().isUnprocessableEntity());
        volaj(post("/api/auth/overenie-emailu"), Map.of("token", odkaz)).andExpect(status().isNoContent());
        token = prihlaseny;
        volaj(get("/api/ucet/email"), null).andExpect(jsonPath("$.overeny").value(true));

        // nová adresa je neoverená a starý odkaz na ňu neplatí; výpadok SMTP zmenu nezablokuje
        org.mockito.Mockito.doThrow(new org.springframework.mail.MailSendException("SMTP nedostupné")).when(posta)
            .posli(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString());
        volaj(put("/api/ucet/email"), Map.of("heslo", "bezpecneHeslo", "email", "nova-adresa@example.test")).andExpect(status().isOk());
        volaj(get("/api/ucet/email"), null).andExpect(jsonPath("$.overeny").value(false));
        volaj(post("/api/auth/overenie-emailu"), Map.of("token", odkaz)).andExpect(status().isUnprocessableEntity());
    }

    @Test
    void pushPripomienkaDnesnehoTreningu() throws Exception {
        pripravPlan("push@example.test");
        assertThat(odpoved(volaj(get("/api/push/kluc"), null).andExpect(status().isOk())).get("kluc").asText()).hasSize(87);
        Map<String, Object> odber = new java.util.HashMap<>(Map.of("endpoint", "https://fcm.googleapis.com/fcm/send/test",
            "p256dh", sk.uniza.fri.cadence.pripomienky.PushPristup.verejnyKlucPrehliadaca(), "auth", "BTBZMqHH6r4Tts7J_aSIgg",
            "cas", "07:00", "pasmo", "Europe/Bratislava"));
        volaj(put("/api/push/odber"), odber).andExpect(status().isNoContent());
        Map<String, Object> cudziaAdresa = new java.util.HashMap<>(odber);
        cudziaAdresa.put("endpoint", "https://169.254.169.254/latest");
        volaj(put("/api/push/odber"), cudziaAdresa).andExpect(status().isUnprocessableEntity());
        jdbc.update("UPDATE push_odber SET posledna = NULL");

        java.time.Instant o7 = dnes.plusDays(1).atTime(7, 0).atZone(java.time.ZoneId.of("Europe/Bratislava")).toInstant();
        sk.uniza.fri.cadence.pripomienky.PushPristup.odpovedaj(push, 201);
        assertThat(sk.uniza.fri.cadence.pripomienky.PushPristup.skontroluj(pripomienky, o7.minusSeconds(60))).isZero();
        assertThat(sk.uniza.fri.cadence.pripomienky.PushPristup.skontroluj(pripomienky, o7)).isEqualTo(1);
        assertThat(sk.uniza.fri.cadence.pripomienky.PushPristup.skontroluj(pripomienky, o7.plusSeconds(60))).isZero(); // raz za deň
        volaj(post("/api/push/skuska"), Map.of("endpoint", odber.get("endpoint"))).andExpect(jsonPath("$.odoslane").value(true));

        // zaniknutý odber sa zmaže
        sk.uniza.fri.cadence.pripomienky.PushPristup.odpovedaj(push, 410);
        volaj(post("/api/push/skuska"), Map.of("endpoint", odber.get("endpoint"))).andExpect(jsonPath("$.odoslane").value(false));
        volaj(post("/api/push/skuska"), Map.of("endpoint", odber.get("endpoint"))).andExpect(status().isNotFound());

        // odhlásenie zo všetkých zariadení zruší aj oznámenia
        volaj(put("/api/push/odber"), odber).andExpect(status().isNoContent());
        volaj(post("/api/ucet/odhlasenie-vsade"), null).andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM push_odber", Integer.class)).isZero();
    }

    private MockHttpServletRequestBuilder ako(MockHttpServletRequestBuilder r, long zverenec) {
        return r.header("X-Cyklista", String.valueOf(zverenec));
    }

    @Test
    void trenerVidiAUpravujePlanZverencaLenSPravom() throws Exception {
        long cudzi = registruj("trener-cudzi@example.test");
        pripravPlan("zverenec@example.test");
        long zverenec = jdbc.queryForObject("SELECT id FROM cyklista WHERE email = 'zverenec@example.test'", Long.class);
        String tokenZverenca = token;
        String kod = odpoved(volaj(post("/api/trener/pozvanka"), Map.of("mozeUpravovat", false)).andExpect(status().isCreated())).get("kod").asText();
        volaj(post("/api/trener/prijatie"), Map.of("kod", kod)).andExpect(status().isUnprocessableEntity()); // vlastný kód
        long trener = registruj("trener@example.test");
        String tokenTrenera = token;
        LocalDate den = dnes.plusDays(3);
        String jednotkyDna = "/api/plan/jednotky?od=" + den + "&do=" + den;

        // bez vzťahu tréner nevidí nič, kód platí raz
        volaj(ako(get(jednotkyDna), zverenec), null).andExpect(status().isForbidden());
        volaj(post("/api/trener/prijatie"), Map.of("kod", kod.toLowerCase())).andExpect(status().isNoContent());
        volaj(post("/api/trener/prijatie"), Map.of("kod", kod)).andExpect(status().isUnprocessableEntity());
        volaj(get("/api/trener"), null).andExpect(jsonPath("$.zverenci[0].id").value(zverenec)).andExpect(jsonPath("$.treneri.length()").value(0));

        // čítanie áno, úpravy a súkromné údaje nie
        long j = odpoved(volaj(ako(get(jednotkyDna), zverenec), null).andExpect(status().isOk())).get(0).get("id").asLong();
        volaj(ako(get("/api/prehlad"), zverenec), null).andExpect(status().isOk()).andExpect(jsonPath("$.meno").value("Eva"));
        Map<String, Object> uprava = Map.of("typ", "TEMPO", "popis", "Tempo od trénera", "trvanieMin", 70, "intenzitaIF", 0.8);
        volaj(ako(put("/api/plan/jednotky/" + j), zverenec), uprava).andExpect(status().isForbidden());
        for (String cesta : List.of("/api/profil", "/api/ucet/export", "/api/ucet/email", "/api/plan/ical", "/api/trener", "/api/prepojenia/platformy", "/api/push/kluc")) {
            volaj(ako(get(cesta), zverenec), null).andExpect(status().isForbidden());
        }
        volaj(ako(get("/api/prehlad"), cudzi), null).andExpect(status().isForbidden()); // nie je jeho zverenec
        volaj(ako(post("/api/ucet/zmazanie"), zverenec), Map.of("heslo", "bezpecneHeslo")).andExpect(status().isForbidden());

        // cyklista povolí úpravy; zmena trénera je v histórii s jeho menom
        token = tokenZverenca;
        volaj(put("/api/trener/treneri/" + trener), Map.of("mozeUpravovat", true)).andExpect(status().isNoContent());
        token = tokenTrenera;
        volaj(ako(put("/api/plan/jednotky/" + j), zverenec), uprava).andExpect(status().isOk());
        // tréner vkladá svoju šablónu do plánu zverenca
        long sablona = odpoved(volaj(post("/api/sablony"), Map.of("nazov", "Od trénera", "typ", "TEMPO", "useky", List.of(
            Map.of("druh", "JAZDA", "opakovania", 1, "trvanieS", 3600, "vykonPct", 85, "oddychS", 0, "oddychPct", 0)))).andExpect(status().isCreated())).get("id").asLong();
        volaj(ako(post("/api/plan/jednotky"), zverenec), Map.of("sablonaId", sablona, "datum", den.plusDays(1).toString(), "nahradit", true))
            .andExpect(status().isCreated());
        // preteky, dotazník a tréningy mení len cyklista
        volaj(ako(put("/api/dotaznik/dnes"), zverenec), Map.of("spanok", 1, "energia", 1, "svaly", 1, "nalada", 1)).andExpect(status().isForbidden());

        token = tokenZverenca;
        volaj(get("/api/plan/upravy"), null).andExpect(jsonPath("$[0].autor").value("Eva Skúšobná"));
        assertThat(jednotky(den, den).get(0).get("popis").asText()).isEqualTo("Tempo od trénera");
        volaj(delete("/api/trener/treneri/" + trener), null).andExpect(status().isNoContent());
        token = tokenTrenera;
        volaj(ako(get(jednotkyDna), zverenec), null).andExpect(status().isForbidden());
    }

    @Test
    void verziaServeraJeVerejna() throws Exception {
        token = null;
        String verzia = odpoved(volaj(get("/api/verzia"), null).andExpect(status().isOk())).get("verzia").asText();
        assertThat(verzia).matches("\\d+\\.\\d+\\.\\d+");
    }

    @Test
    void rannyDotaznikZlahciDnesnyTrening() throws Exception {
        pripravPlan("dotaznik@example.test");
        double povodna = jednotky(dnes, dnes).get(0).get("intenzitaIF").asDouble();

        volaj(put("/api/dotaznik/dnes"), Map.of("spanok", 1, "energia", 1, "svaly", 2, "nalada", 2)).andExpect(status().isOk())
            .andExpect(jsonPath("$.pripravenost").value("NIZKA")).andExpect(jsonPath("$.upravene").value(1));
        assertThat(jednotky(dnes, dnes).get(0).get("intenzitaIF").asDouble()).isLessThan(povodna);
        volaj(get("/api/plan/upravy"), null).andExpect(jsonPath("$[0].dovod").value("ranný dotazník – nízka pripravenosť"));

        // oprava odpovede vráti pôvodnú intenzitu a deň má stále jeden dotazník
        volaj(put("/api/dotaznik/dnes"), Map.of("spanok", 4, "energia", 4, "svaly", 4, "nalada", 5)).andExpect(status().isOk())
            .andExpect(jsonPath("$.pripravenost").value("DOBRA"));
        assertThat(jednotky(dnes, dnes).get(0).get("intenzitaIF").asDouble()).isEqualTo(povodna);
        volaj(get("/api/dotaznik"), null).andExpect(jsonPath("$.length()").value(1));
        volaj(put("/api/dotaznik/dnes"), Map.of("spanok", 6, "energia", 4, "svaly", 4, "nalada", 5)).andExpect(status().isBadRequest());
    }

    @Test
    void chorobaVynechaTreningyAZmazanieIchVrati() throws Exception {
        pripravPlan("choroba@example.test");
        assertThat(jednotky(dnes, dnes.plusDays(4)).size()).isEqualTo(5);

        Map<String, Object> choroba = Map.of("datumOd", dnes.toString(), "datumDo", dnes.plusDays(4).toString(), "druh", "CHOROBA");
        JsonNode v = odpoved(volaj(post("/api/nedostupnost"), choroba).andExpect(status().isCreated()));
        assertThat(v.get("dniNavratu").asInt()).isEqualTo(5);
        assertThat(jednotky(dnes, dnes.plusDays(4)).size()).isZero();
        for (JsonNode j : jednotky(dnes.plusDays(5), dnes.plusDays(9))) {
            assertThat(j.get("typ").asText()).isIn("VYTRVALOST", "REGENERACIA");
        }
        volaj(get("/api/plan/upravy"), null).andExpect(jsonPath("$[0].dovod").value(org.hamcrest.Matchers.startsWith("choroba ")));
        volaj(post("/api/nedostupnost"), choroba).andExpect(status().isConflict());
        volaj(post("/api/nedostupnost"), Map.of("datumOd", dnes.toString(), "datumDo", dnes.minusDays(1).toString(), "druh", "CHOROBA"))
            .andExpect(status().isUnprocessableEntity());

        // cyklista je zdravý skôr – skrátenie vráti tréningy, zmazanie obnoví celý plán
        long id = v.get("id").asLong();
        volaj(put("/api/nedostupnost/" + id), Map.of("datumOd", dnes.toString(), "datumDo", dnes.plusDays(1).toString(), "druh", "CHOROBA"))
            .andExpect(status().isOk());
        assertThat(jednotky(dnes, dnes.plusDays(4)).size()).isEqualTo(3);

        String vlastnik = token;
        registruj("cudzi@example.test");
        volaj(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/nedostupnost/" + id), null).andExpect(status().isNotFound());
        token = vlastnik;
        volaj(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/nedostupnost/" + id), null).andExpect(status().isNoContent());
        assertThat(jednotky(dnes, dnes.plusDays(4)).size()).isEqualTo(5);
    }
}
