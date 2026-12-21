package sk.uniza.fri.cadence.evidencia;

import static sk.uniza.fri.cadence.evidencia.VolaniePlatformy.cislo;
import static sk.uniza.fri.cadence.evidencia.VolaniePlatformy.volaj;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import sk.uniza.fri.cadence.profil.Platforma;
import sk.uniza.fri.cadence.spolocne.Cas;
import sk.uniza.fri.cadence.spolocne.NeplatnaPoziadavkaException;

/**
 * Klient Garmin Connect Activity API (OAuth 2.0 s PKCE). Prístup vyžaduje schválenú aplikáciu
 * v Garmin Connect Developer Program:
 * <ul>
 *   <li>úroveň Starter – Garmin posiela nové aktivity na webhook (režim PUSH, {@link #zPush(Map)}),</li>
 *   <li>úroveň Enterprise – server si aktivity sťahuje po 24-hodinových oknách (režim STAHOVANIE).</li>
 * </ul>
 */
public class GarminKlient implements ExternaPlatformaKlient {

    public record Nastavenia(String clientId, String clientSecret, String redirectUri, URI apiUrl, String authUrl, String tokenUrl,
                             boolean push) {
    }

    /** Aktivita prijatá cez webhook spolu s id používateľa Garmin, ktorému patrí. */
    /** Pokojový tep z denného súhrnu (dailies) prijatého cez webhook. */
    public record PrijatyTep(String userId, DennyTep tep) {
    }

    public record PrijataAktivita(String userId, UdajeAktivity udaje) {
    }

    private static final ParameterizedTypeReference<List<Map<String, Object>>> ZOZNAM = new ParameterizedTypeReference<>() { };
    private static final ParameterizedTypeReference<Map<String, Object>> OBJEKT = new ParameterizedTypeReference<>() { };
    private final Nastavenia n;
    private final RestClient http;

    public GarminKlient(RestClient.Builder builder, Nastavenia nastavenia) {
        this.n = nastavenia;
        this.http = builder.baseUrl(nastavenia.apiUrl().toString()).build();
    }

    @Override
    public Platforma platforma() {
        return Platforma.GARMIN;
    }

    @Override
    public Rezim rezim() {
        return n.push() ? Rezim.PUSH : Rezim.STAHOVANIE;
    }

    @Override
    public String autorizacnaUrl(String stav, String codeChallenge) {
        return UriComponentsBuilder.fromUriString(n.authUrl())
            .queryParam("client_id", n.clientId()).queryParam("response_type", "code")
            .queryParam("code_challenge", codeChallenge).queryParam("code_challenge_method", "S256")
            .queryParam("redirect_uri", n.redirectUri()).queryParam("state", stav).build().toUriString();
    }

    @Override
    public OAuthToken autorizuj(String kod, String codeVerifier) {
        return token(Map.of("grant_type", "authorization_code", "code", kod, "code_verifier", codeVerifier,
            "redirect_uri", n.redirectUri()));
    }

    @Override
    public OAuthToken obnov(String refreshToken) {
        return token(Map.of("grant_type", "refresh_token", "refresh_token", refreshToken));
    }

    private OAuthToken token(Map<String, String> parametre) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id", n.clientId());
        form.add("client_secret", n.clientSecret());
        parametre.forEach(form::add);
        Map<String, Object> o = volaj("Garmin", () -> http.post().uri(URI.create(n.tokenUrl()))
            .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form).retrieve().body(OBJEKT));
        if (o == null || o.get("access_token") == null) {
            throw new NeplatnaPoziadavkaException("Garmin nevrátil prístupový token.");
        }
        long platnost = o.get("expires_in") instanceof Number s ? s.longValue() : 86_400;
        return new OAuthToken((String) o.get("access_token"), (String) o.get("refresh_token"), Instant.now().plusSeconds(platnost));
    }

    @Override
    public String externyPouzivatel(OAuthToken token) {
        Map<String, Object> o = volaj("Garmin", () -> http.get().uri("/wellness-api/rest/user/id")
            .header("Authorization", "Bearer " + token.accessToken()).retrieve().body(OBJEKT));
        return o == null || o.get("userId") == null ? null : String.valueOf(o.get("userId"));
    }

    @Override
    public void odhlas(OAuthToken token) {
        volaj("Garmin", () -> http.delete().uri("/wellness-api/rest/user/registration")
            .header("Authorization", "Bearer " + token.accessToken()).retrieve().toBodilessEntity());
    }

    /** Režim Enterprise (ping/pull): podrobnosti aktivít po 24-hodinových oknách podľa času nahratia. */
    @Override
    public List<UdajeAktivity> stiahniAktivity(OAuthToken token, LocalDateTime od) {
        if (n.push()) {
            return List.of(); // aktivity prichádzajú cez webhook
        }
        List<UdajeAktivity> vysledok = new ArrayList<>();
        long teraz = Instant.now().getEpochSecond();
        for (long okno = od.atZone(Cas.ZONA).toEpochSecond(); okno < teraz; okno += 86_400) {
            long zaciatokOkna = okno;
            long koniecOkna = Math.min(okno + 86_400, teraz);
            List<Map<String, Object>> zoznam = volaj("Garmin", () -> http.get()
                .uri(u -> u.path("/wellness-api/rest/activityDetails")
                    .queryParam("uploadStartTimeInSeconds", zaciatokOkna).queryParam("uploadEndTimeInSeconds", koniecOkna).build())
                .header("Authorization", "Bearer " + token.accessToken()).retrieve().body(ZOZNAM));
            if (zoznam != null) {
                zoznam.stream().map(GarminKlient::prevod).filter(u -> u != null).forEach(vysledok::add);
            }
        }
        return vysledok;
    }

    /** Režim Enterprise (ping/pull): denné súhrny (dailies) s pokojovým tepom po 24-hodinových oknách. */
    @Override
    public List<DennyTep> stiahniPokojovyTep(OAuthToken token, LocalDateTime od) {
        if (n.push()) {
            return List.of(); // denné súhrny prichádzajú cez webhook
        }
        List<DennyTep> vysledok = new ArrayList<>();
        long teraz = Instant.now().getEpochSecond();
        for (long okno = od.atZone(Cas.ZONA).toEpochSecond(); okno < teraz; okno += 86_400) {
            long zaciatokOkna = okno;
            long koniecOkna = Math.min(okno + 86_400, teraz);
            List<Map<String, Object>> zoznam = volaj("Garmin", () -> http.get()
                .uri(u -> u.path("/wellness-api/rest/dailies")
                    .queryParam("uploadStartTimeInSeconds", zaciatokOkna).queryParam("uploadEndTimeInSeconds", koniecOkna).build())
                .header("Authorization", "Bearer " + token.accessToken()).retrieve().body(ZOZNAM));
            if (zoznam != null) {
                zoznam.stream().map(GarminKlient::pokojovyTep).filter(t -> t != null).forEach(vysledok::add);
            }
        }
        return vysledok;
    }

    /** Denné súhrny z notifikácie push (pole dailies) – pokojový tep podľa používateľa. */
    @SuppressWarnings("unchecked")
    public static List<PrijatyTep> zPushPokojovyTep(Map<String, Object> telo) {
        List<PrijatyTep> vysledok = new ArrayList<>();
        if (telo.get("dailies") instanceof List<?> zoznam) {
            for (Object o : zoznam) {
                if (o instanceof Map<?, ?> m && m.get("userId") != null) {
                    DennyTep t = pokojovyTep((Map<String, Object>) m);
                    if (t != null) {
                        vysledok.add(new PrijatyTep(String.valueOf(m.get("userId")), t));
                    }
                }
            }
        }
        return vysledok;
    }

    /** Denný súhrn → pokojový tep dňa; null, ak súhrn nemá dátum alebo platný pokojový tep. */
    static DennyTep pokojovyTep(Map<String, Object> suhrn) {
        if (!(suhrn.get("calendarDate") instanceof String den) || !(suhrn.get("restingHeartRateInBeatsPerMinute") instanceof Number t)
            || !DennyTep.platny(t.intValue())) {
            return null;
        }
        try {
            return new DennyTep(java.time.LocalDate.parse(den), t.intValue());
        } catch (java.time.format.DateTimeParseException e) {
            return null;
        }
    }

    /**
     * Obsah notifikácie push: polia activityDetails (súhrn + sekundové vzorky), activities a manuallyUpdatedActivities
     * (len súhrn). Ak príde súhrn aj podrobnosti tej istej aktivity, použijú sa podrobnosti.
     */
    @SuppressWarnings("unchecked")
    public static List<PrijataAktivita> zPush(Map<String, Object> telo) {
        Map<String, PrijataAktivita> podlaId = new LinkedHashMap<>();
        for (String kluc : List.of("activityDetails", "activities", "manuallyUpdatedActivities")) {
            if (!(telo.get(kluc) instanceof List<?> zoznam)) {
                continue;
            }
            for (Object o : zoznam) {
                if (o instanceof Map<?, ?> m && m.get("userId") != null) {
                    UdajeAktivity u = prevod((Map<String, Object>) m);
                    if (u != null) {
                        podlaId.putIfAbsent(u.externeId(), new PrijataAktivita(String.valueOf(m.get("userId")), u));
                    }
                }
            }
        }
        return new ArrayList<>(podlaId.values());
    }

    /** Druh športu podľa activityType Garminu (napr. ROAD_BIKING, RUNNING, STRENGTH_TRAINING). */
    static DruhSportu druh(Object activityType) {
        String typ = String.valueOf(activityType).toUpperCase(Locale.ROOT);
        if (typ.contains("CYCL") || typ.contains("BIK") || typ.contains("RIDE")) {
            return DruhSportu.CYKLISTIKA;
        }
        if (typ.contains("RUN")) {
            return DruhSportu.BEH;
        }
        if (typ.contains("STRENGTH") || typ.contains("FITNESS") || typ.contains("CARDIO") || typ.contains("HIIT")
            || typ.contains("ELLIPTICAL") || typ.contains("STAIR") || typ.contains("ROWING")) {
            return DruhSportu.POSILNOVNA;
        }
        return DruhSportu.INE;
    }

    /** Záznam z Activity API (súhrn alebo podrobnosti) na údaje Cadence; null, ak chýba začiatok alebo trvanie. */
    @SuppressWarnings("unchecked")
    static UdajeAktivity prevod(Map<String, Object> zaznam) {
        Map<String, Object> s = zaznam.get("summary") instanceof Map<?, ?> m ? (Map<String, Object>) m : zaznam;
        if (!(s.get("startTimeInSeconds") instanceof Number start) || cislo(s.get("durationInSeconds")) <= 0) {
            return null;
        }
        DruhSportu druh = druh(s.get("activityType"));
        String id = String.valueOf(zaznam.getOrDefault("summaryId", s.getOrDefault("summaryId", zaznam.get("activityId"))))
            .replace("-detail", "");
        List<Vzorky.Bod> vykon = new ArrayList<>();
        List<Vzorky.Bod> tep = new ArrayList<>();
        List<UdajeAktivity.Poloha> trasa = new ArrayList<>();
        if (zaznam.get("samples") instanceof List<?> vzorky) {
            for (Object v : vzorky) {
                if (v instanceof Map<?, ?> b && b.get("startTimeInSeconds") instanceof Number t) {
                    if (b.get("powerInWatts") instanceof Number w) {
                        vykon.add(new Vzorky.Bod(t.longValue(), w.intValue()));
                    }
                    if (b.get("latitudeInDegree") instanceof Number sirka && b.get("longitudeInDegree") instanceof Number dlzka) {
                        trasa.add(new UdajeAktivity.Poloha(sirka.doubleValue(), dlzka.doubleValue()));
                    }
                    Object hr = b.get("heartRate") != null ? b.get("heartRate") : b.get("heartrate");
                    if (hr instanceof Number h && h.intValue() > 0) {
                        tep.add(new Vzorky.Bod(t.longValue(), h.intValue()));
                    }
                }
            }
        }
        Integer priemTep = tep.isEmpty() && s.get("averageHeartRateInBeatsPerMinute") != null
            ? cislo(s.get("averageHeartRateInBeatsPerMinute")) : null;
        return new UdajeAktivity(Cas.miestny(Instant.ofEpochSecond(start.longValue())), cislo(s.get("durationInSeconds")),
            cislo(s.get("distanceInMeters")), cislo(s.get("totalElevationGainInMeters")),
            Vzorky.poSekundach(vykon), Vzorky.poSekundach(tep), null, priemTep, "garmin-" + id)
            .sTrasou(trasa)
            .sport(druh, s.get("activityName") instanceof String n ? n : null)
            .sMaxTepom(s.get("maxHeartRateInBeatsPerMinute") != null ? cislo(s.get("maxHeartRateInBeatsPerMinute")) : null);
    }
}
