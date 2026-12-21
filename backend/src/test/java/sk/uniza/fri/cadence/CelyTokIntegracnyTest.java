package sk.uniza.fri.cadence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Integračný test hlavného scenára nad skutočnou databázou PostgreSQL (Testcontainers):
 * registrácia → profil → sezóna a preteky → návrh a potvrdenie plánu → záznam tréningu → štatistiky.
 */
@SpringBootTest(properties = {"cadence.demo-data=false", "cadence.ulozisko=target/test-subory",
    "cadence.integracia.garmin.push-tajomstvo=tajny-kluc-webhooku", "cadence.limity.registracie-za-hodinu=100",
    // testy nesmú použiť skutočné kľúče zo súboru .env – bežia s ukážkovými klientmi
    "cadence.integracia.strava.client-id=", "cadence.integracia.garmin.client-id="})
@AutoConfigureMockMvc
@Testcontainers
class CelyTokIntegracnyTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:16");

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;

    @Autowired
    sk.uniza.fri.cadence.profil.PrepojeniePlatformyRepository prepojenia;
    @Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;

    private String token;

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
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    @Test
    void hlavnyScenar() throws Exception {
        mvc.perform(get("/api/prehlad")).andExpect(status().isUnauthorized());

        token = odpoved(volaj(post("/api/auth/registracia"), Map.of("meno", "Jana", "priezvisko", "Testová",
            "email", "jana@example.test", "heslo", "bezpecneHeslo")).andExpect(status().isCreated())).get("token").asText();
        volaj(post("/api/auth/registracia"), Map.of("meno", "J", "priezvisko", "T", "email", "JANA@example.test", "heslo", "ineHeslo1"))
            .andExpect(status().isConflict());

        LocalDate dnes = LocalDate.now();
        long sezona = odpoved(volaj(post("/api/sezony"), Map.of("nazov", "Sezóna", "zaciatok", dnes.minusDays(20).toString(),
            "koniec", dnes.plusMonths(9).toString())).andExpect(status().isCreated())).get("id").asLong();

        // A1 – chýbajú FTP, dostupnosť aj preteky
        volaj(post("/api/plan/navrh"), Map.of("sezonaId", sezona)).andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.detaily.length()").value(3));

        volaj(post("/api/sezony/" + sezona + "/preteky"), Map.of("nazov", "Hlavné preteky", "datum", dnes.plusMonths(5).toString(),
            "disciplina", "CESTA", "narocnost", 4, "priorita", "A", "dlzkaKm", 140)).andExpect(status().isCreated());
        volaj(put("/api/profil/vykonnost"), Map.of("ftpW", 240, "maxTep", 186, "pokojovyTep", 50)).andExpect(status().isOk())
            .andExpect(jsonPath("$.vykonnost.zony.length()").value(6));
        volaj(put("/api/profil/dostupnost"), java.util.List.of(Map.of("den", 2, "minuty", 60), Map.of("den", 4, "minuty", 60),
            Map.of("den", 6, "minuty", 180), Map.of("den", 7, "minuty", 120))).andExpect(status().isOk());

        JsonNode navrh = odpoved(volaj(post("/api/plan/navrh"), Map.of("sezonaId", sezona)).andExpect(status().isOk()));
        assertThat(navrh.get("stav").asText()).isEqualTo("NAVRH");
        assertThat(navrh.get("obdobia").get(0).get("datumOd").asText()).isEqualTo(dnes.toString());
        long planId = navrh.get("id").asLong();
        volaj(post("/api/plan/" + planId + "/potvrd"), null).andExpect(status().isOk()).andExpect(jsonPath("$.stav").value("POTVRDENY"));
        volaj(post("/api/plan/navrh"), Map.of("sezonaId", sezona)).andExpect(status().isConflict());

        // export tréningu pre Zwift a Garmin; preteky ako tréning nie
        JsonNode jednotky = odpoved(volaj(get("/api/plan/jednotky?od=" + dnes + "&do=" + dnes.plusMonths(6)), null));
        long treningId = -1;
        long pretekyId = -1;
        for (JsonNode j : jednotky) {
            if ("PRETEKY".equals(j.get("typ").asText())) {
                pretekyId = j.get("id").asLong();
            } else if (treningId < 0) {
                treningId = j.get("id").asLong();
            }
        }
        volaj(get("/api/plan/jednotky/" + treningId + "/export?format=zwo"), null).andExpect(status().isOk())
            .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.matchesPattern("attachment; filename=\"cadence-.+\\.zwo\"")))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string(
                org.hamcrest.Matchers.containsString("<workout_file>")));
        byte[] fit = volaj(get("/api/plan/jednotky/" + treningId + "/export?format=fit"), null).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(fit, 8, 4, java.nio.charset.StandardCharsets.US_ASCII)).isEqualTo(".FIT");
        volaj(get("/api/plan/jednotky/" + treningId + "/export?format=pdf"), null).andExpect(status().isUnprocessableEntity());
        volaj(get("/api/plan/jednotky/" + pretekyId + "/export?format=zwo"), null).andExpect(status().isUnprocessableEntity());

        // import súboru FIT a jeho uloženie
        MockMultipartFile subor = new MockMultipartFile("subor", "jazda.fit", "application/octet-stream",
            sk.uniza.fri.cadence.evidencia.FitParserTestData.fit());
        JsonNode nahlad = odpoved(mvc.perform(multipart("/api/aktivity/subor/nahlad").file(subor).header("Authorization", "Bearer " + token))
            .andExpect(status().isOk()));
        assertThat(nahlad.get("normVykonW").asInt()).isEqualTo(200);
        assertThat(nahlad.get("duplicita").asBoolean()).isFalse();

        Map<String, Object> potvrdenie = new java.util.HashMap<>();
        potvrdenie.put("zdroj", "SUBOR");
        potvrdenie.put("zaciatok", nahlad.get("zaciatok").asText());
        potvrdenie.put("trvanieS", nahlad.get("trvanieS").asInt());
        potvrdenie.put("vzdialenostM", nahlad.get("vzdialenostM").asInt());
        potvrdenie.put("normVykonW", 200);
        potvrdenie.put("bezParovania", true);
        potvrdenie.put("suborToken", nahlad.get("suborToken").asText());
        JsonNode zaznam = odpoved(volaj(post("/api/aktivity"), potvrdenie).andExpect(status().isCreated()));
        // 600 s pri 200 W a FTP 240 W: TSS = 600 · 200 · 0,833 / (240 · 3600) · 100 = 11,6
        assertThat(zaznam.get("vyhodnotenie").get("skutocnyTSS").asDouble()).isEqualTo(11.6);
        volaj(post("/api/aktivity"), potvrdenie).andExpect(status().isConflict());
        // detail jazdy: priebeh, čas v zónach (200 W pri FTP 240 W je Z3), trasa a výkonová krivka
        JsonNode priebeh = odpoved(volaj(get("/api/aktivity/" + zaznam.get("aktivita").get("id").asLong() + "/zaznam"), null).andExpect(status().isOk()));
        assertThat(priebeh.get("vykon").size()).isEqualTo(600);
        assertThat(priebeh.get("zonyVykonu").get(2).get("sekundy").asInt()).isEqualTo(600);
        assertThat(priebeh.get("trasa").size()).isEqualTo(599);
        volaj(get("/api/statistiky/krivka?dni=30000"), null).andExpect(status().isOk())
            .andExpect(jsonPath("$[0].trvanieS").value(5)).andExpect(jsonPath("$[0].celkovo.vykonW").value(200))
            .andExpect(jsonPath("$.length()").value(6)); // 600 s jazda nemá 20 min ani 1 h

        // ručný záznam spárovaný s dnešným plánovaným tréningom (ak nejaký je)
        JsonNode manual = odpoved(volaj(post("/api/aktivity/manualne/nahlad"), Map.of("zaciatok", dnes + "T06:30:00",
            "trvanieMin", 75, "vzdialenostKm", 30, "rpe", 6)).andExpect(status().isOk()));
        Map<String, Object> m = new java.util.HashMap<>();
        m.put("zdroj", "MANUALNE");
        m.put("zaciatok", manual.get("zaciatok").asText());
        m.put("trvanieS", 4500);
        m.put("vzdialenostM", 30000);
        m.put("rpe", 6);
        m.put("jednotkaId", manual.get("jednotka").isNull() ? null : manual.get("jednotka").get("id").asLong());
        m.put("bezParovania", manual.get("jednotka").isNull());
        volaj(post("/api/aktivity"), m).andExpect(status().isCreated());

        JsonNode statistiky = odpoved(volaj(get("/api/statistiky?dni=42"), null).andExpect(status().isOk()));
        assertThat(statistiky.get("aktualne").get("ctl").asDouble()).isPositive();
        assertThat(statistiky.get("priebeh").size()).isGreaterThanOrEqualTo(1);

        // porovnanie sezón: prebiehajúca sezóna (začala pred 20 dňami) má 3 týždne; jazda z FIT súboru (2024) do nej nepatrí
        JsonNode porovnanie = odpoved(volaj(get("/api/statistiky/sezony"), null).andExpect(status().isOk()));
        assertThat(porovnanie.size()).isEqualTo(1);
        JsonNode s1 = porovnanie.get(0);
        assertThat(s1.get("prebieha").asBoolean()).isTrue();
        assertThat(s1.get("tyzdnov").asInt()).isEqualTo(3);
        assertThat(s1.get("treningov").asInt()).isEqualTo(1);
        assertThat(s1.get("km").asDouble()).isEqualTo(30.0);
        assertThat(s1.get("priebeh").get(2).get("hodiny").asDouble()).isEqualTo(s1.get("hodiny").asDouble());
        assertThat(s1.get("pretekov").asInt()).isEqualTo(1);
        assertThat(s1.get("odjazdenychPretekov").asInt()).isZero();

        volaj(get("/api/prehlad"), null).andExpect(status().isOk()).andExpect(jsonPath("$.najblizsiePreteky[0].nazov").value("Hlavné preteky"))
            .andExpect(jsonPath("$.obdobie.typ").value("ZAKLADNE"));
        volaj(get("/api/aktivity?od=2020-01-01&do=" + dnes), null).andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void webhookGarminNaimportujeAktivituSpravnemuCyklistovi() throws Exception {
        JsonNode reg = odpoved(volaj(post("/api/auth/registracia"), Map.of("meno", "Gabo", "priezvisko", "Garmin",
            "email", "gabo@example.test", "heslo", "bezpecneHeslo")).andExpect(status().isCreated()));
        token = reg.get("token").asText();
        sk.uniza.fri.cadence.profil.PrepojeniePlatformy p = new sk.uniza.fri.cadence.profil.PrepojeniePlatformy(reg.get("id").asLong(),
            sk.uniza.fri.cadence.profil.Platforma.GARMIN, "x", "y");
        p.nastavExternehoPouzivatela("g-user-1");
        prepojenia.save(p);
        String telo = json.writeValueAsString(sk.uniza.fri.cadence.evidencia.GarminKlientTest.push());

        mvc.perform(post("/api/garmin/push/zly-kluc").contentType(MediaType.APPLICATION_JSON).content(telo)).andExpect(status().isNotFound());
        mvc.perform(post("/api/garmin/push/tajny-kluc-webhooku").contentType(MediaType.APPLICATION_JSON).content(telo))
            .andExpect(status().isOk());
        mvc.perform(post("/api/garmin/push/tajny-kluc-webhooku").contentType(MediaType.APPLICATION_JSON).content(telo))
            .andExpect(status().isOk()); // opakované doručenie nevytvorí duplicitu
        // tá istá jazda ešte raz s iným id, o minútu posunutá a s inými číslami (ako keby prišla z druhej platformy)
        mvc.perform(post("/api/garmin/push/tajny-kluc-webhooku").contentType(MediaType.APPLICATION_JSON).content("""
                {"activities":[{"userId":"g-user-1","summaryId":"999","activityType":"CYCLING","startTimeInSeconds":1765000060,
                  "durationInSeconds":1700,"distanceInMeters":14800}]}"""))
            .andExpect(status().isOk());

        volaj(get("/api/aktivity?od=2020-01-01&do=" + LocalDate.now()), null).andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].externeId").value("garmin-777"))
            .andExpect(jsonPath("$[0].sport").value("CYKLISTIKA"))
            .andExpect(jsonPath("$[1].sport").value("BEH"))
            .andExpect(jsonPath("$[1].jednotkaId").doesNotExist())
            .andExpect(jsonPath("$[0].normVykonW").value(220))
            .andExpect(jsonPath("$[0].zdroj").value("SYNCHRONIZACIA"));

        mvc.perform(post("/api/garmin/push/tajny-kluc-webhooku").contentType(MediaType.APPLICATION_JSON)
            .content("{\"deregistrations\":[{\"userId\":\"g-user-1\"}]}")).andExpect(status().isOk());
        assertThat(prepojenia.findByPlatformaAndExternyPouzivatelAndAktivneTrue(sk.uniza.fri.cadence.profil.Platforma.GARMIN, "g-user-1"))
            .isEmpty();
    }

    @Test
    void profilSaOdhadneZTreningovAleOstavaUpravitelny() throws Exception {
        JsonNode reg = odpoved(volaj(post("/api/auth/registracia"), Map.of("meno", "Olga", "priezvisko", "Odhad",
            "email", "odhad@example.test", "heslo", "bezpecneHeslo")).andExpect(status().isCreated()));
        token = reg.get("token").asText();
        sk.uniza.fri.cadence.profil.PrepojeniePlatformy p = new sk.uniza.fri.cadence.profil.PrepojeniePlatformy(reg.get("id").asLong(),
            sk.uniza.fri.cadence.profil.Platforma.GARMIN, "x", "y");
        p.nastavExternehoPouzivatela("g-odhad");
        prepojenia.save(p);
        // jazda pred dvoma dňami: 25 min po 260 W a tep do 176
        long start = java.time.Instant.now().minus(java.time.Duration.ofDays(2)).getEpochSecond();
        java.util.List<Map<String, Object>> vzorky = new java.util.ArrayList<>();
        for (int i = 0; i < 1500; i++) {
            vzorky.add(Map.of("startTimeInSeconds", start + i, "powerInWatts", 260, "heartRate", 150 + i / 60));
        }
        String telo = json.writeValueAsString(Map.of("activityDetails", java.util.List.of(Map.of("userId", "g-odhad", "summaryId", "555-detail",
            "summary", Map.of("activityType", "ROAD_BIKING", "startTimeInSeconds", start, "durationInSeconds", 1500,
                "distanceInMeters", 14_000), "samples", vzorky))));
        mvc.perform(post("/api/garmin/push/tajny-kluc-webhooku").contentType(MediaType.APPLICATION_JSON).content(telo)).andExpect(status().isOk());

        // prázdny profil sa vyplní z odhadu: FTP = 95 % z 260 W = 247 W, max. tep 174 (5 s), prah 95 % zo 20-min priemeru tepu
        volaj(get("/api/profil"), null).andExpect(status().isOk())
            .andExpect(jsonPath("$.vykonnost.ftpW").value(247))
            .andExpect(jsonPath("$.vykonnost.ftpAutomaticky").value(true))
            .andExpect(jsonPath("$.vykonnost.maxTep").value(174))
            .andExpect(jsonPath("$.vykonnost.maxTepAutomaticky").value(true))
            .andExpect(jsonPath("$.vykonnost.prahovyTepAutomaticky").value(true));
        volaj(get("/api/profil/odhad"), null).andExpect(status().isOk()).andExpect(jsonPath("$.najlepsich20MinW").value(260));

        // denné súhrny Garminu: pokojový tep = medián posledných dní (54 je jednorazový výkyv)
        java.util.List<Map<String, Object>> dni = new java.util.ArrayList<>();
        int[] hodnoty = {49, 50, 54};
        for (int i = 0; i < hodnoty.length; i++) {
            dni.add(Map.of("userId", "g-odhad", "summaryId", "den-" + i, "calendarDate", LocalDate.now().minusDays(i).toString(),
                "restingHeartRateInBeatsPerMinute", hodnoty[i]));
        }
        mvc.perform(post("/api/garmin/push/tajny-kluc-webhooku").contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("dailies", dni)))).andExpect(status().isOk());
        volaj(get("/api/profil"), null).andExpect(jsonPath("$.vykonnost.pokojovyTep").value(50))
            .andExpect(jsonPath("$.vykonnost.pokojovyTepAutomaticky").value(true));
        // záťaž sa prepočítala podľa nového FTP: 25 min pri IF 260/247 ≈ 46 TSS
        volaj(get("/api/aktivity?od=" + LocalDate.now().minusDays(5) + "&do=" + LocalDate.now()), null)
            .andExpect(jsonPath("$[0].tss").value(46.2));

        // ručná úprava FTP: ostane ručná, max. tep ďalej automatický
        volaj(put("/api/profil/vykonnost"), Map.of("ftpW", 230, "maxTep", 174, "pokojovyTep", 50)).andExpect(status().isOk())
            .andExpect(jsonPath("$.vykonnost.ftpW").value(230))
            .andExpect(jsonPath("$.vykonnost.ftpAutomaticky").value(false))
            .andExpect(jsonPath("$.vykonnost.maxTepAutomaticky").value(true))
            .andExpect(jsonPath("$.vykonnost.pokojovyTepAutomaticky").value(true));
        // späť na odhad
        volaj(post("/api/profil/odhad"), Map.of("ftp", true, "maxTep", false)).andExpect(status().isOk())
            .andExpect(jsonPath("$.vykonnost.ftpW").value(247))
            .andExpect(jsonPath("$.vykonnost.ftpAutomaticky").value(true));
    }

    @Test
    void rpeKSynchronizovanejPosilnovniPrepocitaZataz() throws Exception {
        JsonNode reg = odpoved(volaj(post("/api/auth/registracia"), Map.of("meno", "Rita", "priezvisko", "Rpe",
            "email", "rpe@example.test", "heslo", "bezpecneHeslo")).andExpect(status().isCreated()));
        token = reg.get("token").asText();
        sk.uniza.fri.cadence.profil.PrepojeniePlatformy p = new sk.uniza.fri.cadence.profil.PrepojeniePlatformy(reg.get("id").asLong(),
            sk.uniza.fri.cadence.profil.Platforma.GARMIN, "x", "y");
        p.nastavExternehoPouzivatela("g-rpe");
        prepojenia.save(p);
        long start = java.time.Instant.now().minus(java.time.Duration.ofDays(1)).getEpochSecond();
        String telo = json.writeValueAsString(Map.of("activities", java.util.List.of(Map.of("userId", "g-rpe", "summaryId", "777",
            "activityType", "STRENGTH_TRAINING", "startTimeInSeconds", start, "durationInSeconds", 3600))));
        mvc.perform(post("/api/garmin/push/tajny-kluc-webhooku").contentType(MediaType.APPLICATION_JSON).content(telo)).andExpect(status().isOk());
        JsonNode a = odpoved(volaj(get("/api/aktivity?od=" + LocalDate.now().minusDays(3) + "&do=" + LocalDate.now()), null)).get(0);
        assertThat(a.get("tss").asDouble()).isEqualTo(36.0); // bez tepu a RPE: predpokladaná intenzita posilňovne
        // RPE 8 → IF 0,88 → 77,4 TSS; odpoveď už obsahuje prepočítanú hodnotu
        volaj(put("/api/aktivity/" + a.get("id").asLong() + "/rpe"), Map.of("rpe", 8)).andExpect(status().isOk())
            .andExpect(jsonPath("$.aktivita.tss").value(77.4)).andExpect(jsonPath("$.aktivita.rpe").value(8));
        volaj(put("/api/aktivity/" + a.get("id").asLong() + "/rpe"), Map.of("rpe", 11)).andExpect(status().isBadRequest());

        // zmazaná synchronizovaná aktivita sa pri ďalšom odoslaní z platformy znova nenačíta
        volaj(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/aktivity/" + a.get("id").asLong()), null)
            .andExpect(status().isNoContent());
        mvc.perform(post("/api/garmin/push/tajny-kluc-webhooku").contentType(MediaType.APPLICATION_JSON).content(telo)).andExpect(status().isOk());
        volaj(get("/api/aktivity?od=" + LocalDate.now().minusDays(3) + "&do=" + LocalDate.now()), null)
            .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void upravaAMazanieTreninguVKalendari() throws Exception {
        token = odpoved(volaj(post("/api/auth/registracia"), Map.of("meno", "Oľga", "priezvisko", "Oprava",
            "email", "oprava@example.test", "heslo", "bezpecneHeslo")).andExpect(status().isCreated())).get("token").asText();
        LocalDate dnes = LocalDate.now();
        long sezona = odpoved(volaj(post("/api/sezony"), Map.of("nazov", "Sezóna", "zaciatok", dnes.minusDays(20).toString(),
            "koniec", dnes.plusMonths(9).toString())).andExpect(status().isCreated())).get("id").asLong();
        volaj(post("/api/sezony/" + sezona + "/preteky"), Map.of("nazov", "A", "datum", dnes.plusMonths(5).toString(),
            "disciplina", "CESTA", "narocnost", 4, "priorita", "A")).andExpect(status().isCreated());
        volaj(put("/api/profil/vykonnost"), Map.of("ftpW", 240, "maxTep", 186, "pokojovyTep", 50)).andExpect(status().isOk());
        volaj(put("/api/profil/dostupnost"), java.util.List.of(Map.of("den", 2, "minuty", 60), Map.of("den", 4, "minuty", 60),
            Map.of("den", 6, "minuty", 180), Map.of("den", 7, "minuty", 120))).andExpect(status().isOk());
        long planId = odpoved(volaj(post("/api/plan/navrh"), Map.of("sezonaId", sezona)).andExpect(status().isOk())).get("id").asLong();
        volaj(post("/api/plan/" + planId + "/potvrd"), null).andExpect(status().isOk());

        // ručná úprava a zrušenie budúceho tréningu
        JsonNode jednotky = odpoved(volaj(get("/api/plan/jednotky?od=" + dnes.plusDays(1) + "&do=" + dnes.plusDays(14)), null));
        JsonNode jednotka = null;
        for (JsonNode x : jednotky) {
            if (!"PRETEKY".equals(x.get("typ").asText())) { jednotka = x; break; }
        }
        assertThat(jednotka).isNotNull();
        long jid = jednotka.get("id").asLong();
        volaj(put("/api/plan/jednotky/" + jid), Map.of("typ", "VYTRVALOST", "popis", "Opravený tréning", "trvanieMin", 90, "intenzitaIF", 0.7))
            .andExpect(status().isOk()).andExpect(jsonPath("$.planovanyTSS").value(73.5)).andExpect(jsonPath("$.popis").value("Opravený tréning"));
        volaj(put("/api/plan/jednotky/" + jid), Map.of("typ", "VYTRVALOST", "popis", "x", "trvanieMin", 5, "intenzitaIF", 0.7))
            .andExpect(status().isBadRequest());
        volaj(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/plan/jednotky/" + jid), null)
            .andExpect(status().isNoContent());
        JsonNode poZruseni = odpoved(volaj(get("/api/plan/jednotky?od=" + dnes.plusDays(1) + "&do=" + dnes.plusDays(14)), null));
        for (JsonNode x : poZruseni) {
            assertThat(x.get("id").asLong()).isNotEqualTo(jid);
        }
        JsonNode upravy = odpoved(volaj(get("/api/plan/upravy?dni=1"), null));
        assertThat(upravy.findValuesAsText("druh")).contains("UPRAVA", "ZRUSENIE");

        // pridanie pretekov do potvrdeného plánu – kalendár dostane preteky, aktiváciu deň pred nimi a zápis do histórie
        LocalDate denPretekov = dnes.plusDays(8).with(java.time.temporal.TemporalAdjusters.nextOrSame(java.time.DayOfWeek.SUNDAY));
        long pid = odpoved(volaj(post("/api/sezony/" + sezona + "/preteky"), Map.of("nazov", "Kysucká stovka", "datum", denPretekov.toString(),
            "disciplina", "CESTA", "narocnost", 3, "priorita", "B")).andExpect(status().isCreated())).get("id").asLong();
        JsonNode okolie = odpoved(volaj(get("/api/plan/jednotky?od=" + denPretekov.minusDays(1) + "&do=" + denPretekov), null));
        assertThat(okolie.findValuesAsText("typ")).contains("PRETEKY", "AKTIVACIA");
        assertThat(odpoved(volaj(get("/api/plan/upravy?dni=1"), null)).findValuesAsText("druh")).contains("PREPOCET");
        // presun pretekov ťahaním o týždeň neskôr – plán nasleduje nový termín
        LocalDate novyDen = denPretekov.plusDays(7);
        volaj(put("/api/sezony/preteky/" + pid + "/presun"), Map.of("datum", novyDen.toString())).andExpect(status().isOk())
            .andExpect(jsonPath("$.datum").value(novyDen.toString()));
        assertThat(odpoved(volaj(get("/api/plan/jednotky?od=" + denPretekov + "&do=" + denPretekov), null)).findValuesAsText("typ"))
            .doesNotContain("PRETEKY");
        assertThat(odpoved(volaj(get("/api/plan/jednotky?od=" + novyDen.minusDays(1) + "&do=" + novyDen), null)).findValuesAsText("typ"))
            .contains("PRETEKY", "AKTIVACIA");
        volaj(put("/api/sezony/preteky/" + pid + "/presun"), Map.of("datum", dnes.minusDays(1).toString())).andExpect(status().isUnprocessableEntity());
        denPretekov = novyDen;
        volaj(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/sezony/preteky/" + pid), null)
            .andExpect(status().is2xxSuccessful());
        assertThat(odpoved(volaj(get("/api/plan/jednotky?od=" + denPretekov + "&do=" + denPretekov), null)).findValuesAsText("typ"))
            .doesNotContain("PRETEKY");

        // oprava a zmazanie omylom zaznamenaného tréningu – záťaž a kondícia sa prepočítajú
        Map<String, Object> m = new java.util.HashMap<>();
        m.put("zdroj", "MANUALNE");
        m.put("zaciatok", dnes.minusDays(2) + "T07:00:00");
        m.put("trvanieS", 3600);
        m.put("vzdialenostM", 30000);
        m.put("rpe", 5);
        m.put("bezParovania", true);
        long aid = odpoved(volaj(post("/api/aktivity"), m).andExpect(status().isCreated())).get("aktivita").get("id").asLong();
        Map<String, Object> u = new java.util.HashMap<>();
        u.put("zaciatok", dnes.minusDays(3) + "T07:00:00");
        u.put("trvanieS", 7200);
        u.put("vzdialenostM", 60000);
        u.put("rpe", 5);
        u.put("sport", "BEH");
        u.put("nazov", "Ranný beh");
        JsonNode upravena = odpoved(volaj(put("/api/aktivity/" + aid), u).andExpect(status().isOk()));
        assertThat(upravena.get("aktivita").get("sport").asText()).isEqualTo("BEH");
        assertThat(upravena.get("aktivita").get("zaciatok").asText()).startsWith(dnes.minusDays(3).toString());
        assertThat(upravena.get("aktivita").get("tss").asDouble()).isGreaterThan(odpoved(volaj(get("/api/aktivity?od="
            + dnes.minusDays(5) + "&do=" + dnes), null)).get(0).get("tss").asDouble() - 0.01);
        u.put("zaciatok", dnes.plusDays(3) + "T07:00:00");
        volaj(put("/api/aktivity/" + aid), u).andExpect(status().isUnprocessableEntity());
        assertThat(odpoved(volaj(get("/api/statistiky?dni=7"), null)).get("aktualne").get("ctl").asDouble()).isPositive();

        volaj(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/aktivity/" + aid), null)
            .andExpect(status().isNoContent());
        volaj(get("/api/aktivity?od=" + dnes.minusDays(10) + "&do=" + dnes), null).andExpect(jsonPath("$.length()").value(0));
        assertThat(odpoved(volaj(get("/api/statistiky?dni=7"), null)).get("aktualne").get("ctl").asDouble()).isZero();
        volaj(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/aktivity/" + aid), null)
            .andExpect(status().isNotFound());
    }

    @Test
    void odberKalendaraCezTajnuAdresu() throws Exception {
        JsonNode reg = odpoved(volaj(post("/api/auth/registracia"), Map.of("meno", "Ivana", "priezvisko", "Ical",
            "email", "ical@example.test", "heslo", "bezpecneHeslo")).andExpect(status().isCreated()));
        token = reg.get("token").asText();
        volaj(get("/api/plan/ical"), null).andExpect(jsonPath("$.aktivny").value(false));
        String url = odpoved(volaj(post("/api/plan/ical"), null).andExpect(status().isOk())).get("url").asText();
        String cesta = url.substring(url.indexOf("/api/ical/"));
        // kalendárová aplikácia sa neprihlasuje – stačí tajná adresa
        mvc.perform(get(cesta)).andExpect(status().isOk())
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string(
                org.hamcrest.Matchers.startsWith("BEGIN:VCALENDAR")));
        mvc.perform(get("/api/ical/neplatny-token.ics")).andExpect(status().isNotFound());
        // anglické rozhranie dostane anglickú adresu odberu
        String urlEn = odpoved(volaj(post("/api/plan/ical").header("Accept-Language", "en"), null)).get("url").asText();
        assertThat(urlEn).endsWith(".ics?jazyk=en");
        cesta = urlEn.substring(urlEn.indexOf("/api/ical/"));
        mvc.perform(get(cesta)).andExpect(status().isOk());
        volaj(get("/api/plan/ical"), null).andExpect(jsonPath("$.aktivny").value(true));
        volaj(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/plan/ical"), null).andExpect(status().isOk());
        mvc.perform(get(cesta)).andExpect(status().isNotFound());
    }

    @Test
    void sucasneHesloSaNedaHadat() throws Exception {
        token = odpoved(volaj(post("/api/auth/registracia"), Map.of("meno", "H", "priezvisko", "T",
            "email", "hadanie@example.test", "heslo", "spravneHeslo1")).andExpect(status().isCreated())).get("token").asText();
        for (int i = 0; i < 5; i++) {
            volaj(put("/api/ucet/heslo"), Map.of("stareHeslo", "zleHeslo" + i, "noveHeslo", "noveHeslo123"))
                .andExpect(status().isUnprocessableEntity());
        }
        // ani správne heslo už neprejde, kým neuplynie okno
        volaj(put("/api/ucet/heslo"), Map.of("stareHeslo", "spravneHeslo1", "noveHeslo", "noveHeslo123"))
            .andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
        volaj(post("/api/ucet/zmazanie"), Map.of("heslo", "spravneHeslo1")).andExpect(status().isTooManyRequests());
    }

    @Test
    void prepojenieOverujeStav() throws Exception {
        token = odpoved(volaj(post("/api/auth/registracia"), Map.of("meno", "S", "priezvisko", "T",
            "email", "stav@example.test", "heslo", "bezpecneHeslo")).andExpect(status().isCreated())).get("token").asText();
        // bez nastaveného client-id beží ukážkový klient – autorizácia nie je potrebná, prepojí sa priamo
        volaj(get("/api/prepojenia/platformy"), null).andExpect(status().isOk()).andExpect(jsonPath("$.STRAVA.rezim").value("UKAZKA"));
        volaj(post("/api/prepojenia/STRAVA"), Map.of()).andExpect(status().isCreated());
        volaj(post("/api/aktivity/synchronizacia/STRAVA"), null).andExpect(status().isOk()).andExpect(jsonPath("$.nove.length()").value(2));
        volaj(post("/api/aktivity/synchronizacia/STRAVA"), null).andExpect(status().isOk()).andExpect(jsonPath("$.nove.length()").value(0));
    }

    @Test
    void spravaUctuOdhlasenieObnovaHeslaAGdpr() throws Exception {
        token = null;
        String prvy = odpoved(volaj(post("/api/auth/registracia"), Map.of("meno", "Ucet", "priezvisko", "Testovaci",
            "email", "ucet@example.test", "heslo", "povodneHeslo1")).andExpect(status().isCreated())).get("token").asText();

        // odhlásenie: token prestane platiť ešte pred uplynutím platnosti
        token = prvy;
        volaj(post("/api/ucet/odhlasenie"), null).andExpect(status().isNoContent());
        volaj(get("/api/profil"), null).andExpect(status().isUnauthorized());

        token = null;
        String druhy = odpoved(volaj(post("/api/auth/prihlasenie"), Map.of("email", "ucet@example.test", "heslo", "povodneHeslo1"))
            .andExpect(status().isOk())).get("token").asText();
        String treti = odpoved(volaj(post("/api/auth/prihlasenie"), Map.of("email", "ucet@example.test", "heslo", "povodneHeslo1"))
            .andExpect(status().isOk())).get("token").asText();

        // zmena hesla: zlé súčasné heslo sa odmietne, správne zneplatní všetky prihlásenia a vráti nový token
        token = druhy;
        volaj(put("/api/ucet/heslo"), Map.of("stareHeslo", "zle-heslo", "noveHeslo", "noveHeslo123")).andExpect(status().isUnprocessableEntity());
        String novy = odpoved(volaj(put("/api/ucet/heslo"), Map.of("stareHeslo", "povodneHeslo1", "noveHeslo", "noveHeslo123"))
            .andExpect(status().isOk())).get("token").asText();
        volaj(get("/api/profil"), null).andExpect(status().isUnauthorized());
        token = treti;
        volaj(get("/api/profil"), null).andExpect(status().isUnauthorized());
        token = novy;
        volaj(get("/api/profil"), null).andExpect(status().isOk());

        // zmena e-mailu: obsadený e-mail sa odmietne
        token = null;
        volaj(post("/api/auth/registracia"), Map.of("meno", "Iny", "priezvisko", "Ucet", "email", "obsadeny@example.test",
            "heslo", "ineHeslo123")).andExpect(status().isCreated());
        token = novy;
        volaj(put("/api/ucet/email"), Map.of("heslo", "noveHeslo123", "email", "obsadeny@example.test")).andExpect(status().isConflict());
        volaj(put("/api/ucet/email"), Map.of("heslo", "noveHeslo123", "email", "Ucet2@Example.test")).andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value("ucet2@example.test"));

        // odhlásenie zo všetkých zariadení
        volaj(post("/api/ucet/odhlasenie-vsade"), null).andExpect(status().isNoContent());
        volaj(get("/api/profil"), null).andExpect(status().isUnauthorized());

        // obnova zabudnutého hesla: odpoveď je rovnaká pre existujúci aj neexistujúci účet, odkaz je jednorazový
        token = null;
        volaj(post("/api/auth/zabudnute-heslo"), Map.of("email", "ucet2@example.test")).andExpect(status().isAccepted());
        volaj(post("/api/auth/zabudnute-heslo"), Map.of("email", "nikto@example.test")).andExpect(status().isAccepted());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM obnova_hesla o JOIN cyklista c ON c.id = o.cyklista_id "
            + "WHERE c.email = 'ucet2@example.test'", Integer.class)).isEqualTo(1);
        long id = jdbc.queryForObject("SELECT id FROM cyklista WHERE email = 'ucet2@example.test'", Long.class);
        jdbc.update("DELETE FROM obnova_hesla WHERE cyklista_id = ?", id);
        jdbc.update("INSERT INTO obnova_hesla (cyklista_id, token_hash, plati_do) VALUES (?, ?, ?)", id,
            sk.uniza.fri.cadence.profil.Cyklista.odtlacok("testovaci-odkaz"), java.time.Instant.now().plusSeconds(600).getEpochSecond());
        volaj(post("/api/auth/obnova-hesla"), Map.of("token", "zly-odkaz", "heslo", "obnoveneHeslo1")).andExpect(status().isUnprocessableEntity());
        token = odpoved(volaj(post("/api/auth/obnova-hesla"), Map.of("token", "testovaci-odkaz", "heslo", "obnoveneHeslo1"))
            .andExpect(status().isOk())).get("token").asText();
        volaj(get("/api/profil"), null).andExpect(status().isOk());
        String poObnove = token;
        token = null;
        volaj(post("/api/auth/obnova-hesla"), Map.of("token", "testovaci-odkaz", "heslo", "inaZmena123")).andExpect(status().isUnprocessableEntity());

        // obmedzenie pokusov: po 5 neúspešných prihláseniach sa ďalšie (aj so správnym heslom) odmietne s 429
        for (int i = 0; i < 5; i++) {
            volaj(post("/api/auth/prihlasenie"), Map.of("email", "ucet2@example.test", "heslo", "zle" + i)).andExpect(status().isUnprocessableEntity());
        }
        volaj(post("/api/auth/prihlasenie"), Map.of("email", "ucet2@example.test", "heslo", "obnoveneHeslo1"))
            .andExpect(status().isTooManyRequests()).andExpect(r -> assertThat(r.getResponse().getHeader("Retry-After")).isNotBlank());

        // GDPR: export obsahuje údaje, ale nie heslo ani tokeny; zmazanie vyžaduje heslo a odstráni účet
        token = poObnove;
        String export = volaj(get("/api/ucet/export"), null).andExpect(status().isOk())
            .andExpect(jsonPath("$.ucet[0].email").value("ucet2@example.test")).andReturn().getResponse().getContentAsString();
        assertThat(export).doesNotContain("heslo_hash").doesNotContain("access_token_enc");
        volaj(post("/api/ucet/zmazanie"), Map.of("heslo", "zle-heslo")).andExpect(status().isUnprocessableEntity());
        volaj(post("/api/ucet/zmazanie"), Map.of("heslo", "obnoveneHeslo1")).andExpect(status().isNoContent());
        volaj(get("/api/profil"), null).andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cyklista WHERE id = ?", Integer.class, id)).isZero();
    }
}
