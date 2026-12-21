package sk.uniza.fri.cadence.evidencia;

import static sk.uniza.fri.cadence.evidencia.VolaniePlatformy.cislo;
import static sk.uniza.fri.cadence.evidencia.VolaniePlatformy.volaj;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
 * Klient REST API Stravy v3 (OAuth 2.0, oprávnenie activity:read_all).
 * Zoznam aktivít sa číta po stranách. Importujú sa všetky športy: jazdy sa párujú s plánom, beh, posilňovňa
 * a ostatné sa započítajú do záťaže. Pri jazdách s wattmetrom alebo pulzomerom sa stiahnu aj sekundové
 * záznamy (streams), aby sa normalizovaný výkon vypočítal rovnako ako pri importe súboru FIT.
 */
public class StravaKlient implements ExternaPlatformaKlient {

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(StravaKlient.class);

    static final Set<String> CYKLISTICKE = Set.of("Ride", "VirtualRide", "GravelRide", "MountainBikeRide", "EBikeRide",
        "EMountainBikeRide", "Velomobile", "Handcycle");
    static final Set<String> BEH = Set.of("Run", "TrailRun", "VirtualRun");
    static final Set<String> POSILNOVNA = Set.of("WeightTraining", "Crossfit", "Workout", "HighIntensityIntervalTraining",
        "Elliptical", "StairStepper", "Rowing", "VirtualRow");
    static final int NA_STRANU = 100;
    static final int MAX_STRAN = 5;
    /** Strava povoľuje 100 čítaní za 15 minút – sekundové záznamy sa stiahnu najviac pre 30 jázd naraz. */
    static final int MAX_ZAZNAMOV = 30;
    private static final ParameterizedTypeReference<List<Map<String, Object>>> ZOZNAM = new ParameterizedTypeReference<>() { };
    private static final ParameterizedTypeReference<Map<String, Object>> OBJEKT = new ParameterizedTypeReference<>() { };

    private final URI baseUrl;
    private final String clientId;
    private final String clientSecret;
    private final String redirectUri;
    private final RestClient http;

    public StravaKlient(RestClient.Builder builder, URI baseUrl, String clientId, String clientSecret, String redirectUri) {
        this.baseUrl = baseUrl;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.redirectUri = redirectUri;
        this.http = builder.baseUrl(baseUrl.toString()).build();
    }

    @Override
    public Platforma platforma() {
        return Platforma.STRAVA;
    }

    @Override
    public String autorizacnaUrl(String stav, String codeChallenge) {
        return UriComponentsBuilder.fromUri(baseUrl).path("/oauth/authorize")
            .queryParam("client_id", clientId).queryParam("response_type", "code")
            .queryParam("redirect_uri", redirectUri).queryParam("approval_prompt", "auto")
            .queryParam("scope", "read,activity:read_all").queryParam("state", stav).build().toUriString();
    }

    @Override
    public void overOpravnenia(String udeleneScope) {
        if (udeleneScope == null || !udeleneScope.contains("activity:read")) {
            throw new NeplatnaPoziadavkaException("Na Strave ste nepovolili prístup k aktivitám. Prepojte účet znova "
                + "a ponechajte zaškrtnuté „Zobraziť údaje o vašich aktivitách“.");
        }
    }

    @Override
    public OAuthToken autorizuj(String kod, String codeVerifier) {
        return token(Map.of("grant_type", "authorization_code", "code", kod));
    }

    @Override
    public OAuthToken obnov(String refreshToken) {
        return token(Map.of("grant_type", "refresh_token", "refresh_token", refreshToken));
    }

    private OAuthToken token(Map<String, String> parametre) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        parametre.forEach(form::add);
        Map<String, Object> o = volaj("Strava", () -> http.post().uri("/oauth/token")
            .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form).retrieve().body(OBJEKT));
        if (o == null || o.get("access_token") == null) {
            throw new NeplatnaPoziadavkaException("Strava nevrátila prístupový token.");
        }
        String sportovec = o.get("athlete") instanceof Map<?, ?> a && a.get("id") != null ? String.valueOf(a.get("id")) : null;
        return new OAuthToken((String) o.get("access_token"), (String) o.get("refresh_token"),
            Instant.ofEpochSecond(((Number) o.get("expires_at")).longValue()), sportovec);
    }

    @Override
    public String externyPouzivatel(OAuthToken token) {
        return token.externyPouzivatel();
    }

    @Override
    public void odhlas(OAuthToken token) {
        volaj("Strava", () -> http.post().uri("/oauth/deauthorize").header("Authorization", "Bearer " + token.accessToken())
            .retrieve().toBodilessEntity());
    }

    @Override
    public List<UdajeAktivity> stiahniAktivity(OAuthToken token, LocalDateTime od) {
        long after = od.atZone(Cas.ZONA).toEpochSecond();
        List<UdajeAktivity> vysledok = new ArrayList<>();
        int zaznamov = 0;
        int vsetkych = 0;
        for (int strana = 1; strana <= MAX_STRAN; strana++) {
            int s = strana;
            List<Map<String, Object>> zoznam = volaj("Strava", () -> http.get()
                .uri(u -> u.path("/api/v3/athlete/activities").queryParam("after", after)
                    .queryParam("per_page", NA_STRANU).queryParam("page", s).build())
                .header("Authorization", "Bearer " + token.accessToken()).retrieve().body(ZOZNAM));
            if (zoznam == null || zoznam.isEmpty()) {
                break;
            }
            vsetkych += zoznam.size();
            for (Map<String, Object> a : zoznam) {
                if (a.get("start_date") == null || Math.max(cislo(a.get("moving_time")), cislo(a.get("elapsed_time"))) <= 0) {
                    continue;
                }
                Map<String, Object> streams = null;
                boolean maSenzory = Boolean.TRUE.equals(a.get("device_watts")) || Boolean.TRUE.equals(a.get("has_heartrate"));
                // pri iných športoch stačí priemerný tep zo súhrnu – sekundové záznamy šetria limit požiadaviek
                if (druh(a) == DruhSportu.CYKLISTIKA && maSenzory && zaznamov < MAX_ZAZNAMOV) {
                    zaznamov++;
                    streams = volaj("Strava", () -> http.get()
                        .uri(u -> u.path("/api/v3/activities/{id}/streams").queryParam("keys", "time,watts,heartrate,latlng")
                            .queryParam("key_by_type", true).build(a.get("id")))
                        .header("Authorization", "Bearer " + token.accessToken()).retrieve().body(OBJEKT));
                }
                vysledok.add(prevod(a, streams));
            }
            if (zoznam.size() < NA_STRANU) {
                break;
            }
        }
        LOG.info("Strava: od {} {} aktivít, z toho {} jázd ({} so sekundovými záznamami).", od, vsetkych,
            vysledok.stream().filter(u -> u.sport() == DruhSportu.CYKLISTIKA).count(), zaznamov);
        return vysledok;
    }

    /** Druh športu podľa sport_type (novšie, podrobnejšie) alebo type. */
    static DruhSportu druh(Map<String, Object> a) {
        for (Object typ : new Object[] {a.get("sport_type"), a.get("type")}) {
            String t = String.valueOf(typ);
            if (CYKLISTICKE.contains(t)) {
                return DruhSportu.CYKLISTIKA;
            }
            if (BEH.contains(t)) {
                return DruhSportu.BEH;
            }
            if (POSILNOVNA.contains(t)) {
                return DruhSportu.POSILNOVNA;
            }
        }
        return DruhSportu.INE;
    }

    /** Súhrn aktivity (DetailedActivity/SummaryActivity) a voliteľne jej sekundové záznamy na údaje Cadence. */
    static UdajeAktivity prevod(Map<String, Object> a, Map<String, Object> streams) {
        LocalDateTime zaciatok = Cas.miestny(Instant.parse((String) a.get("start_date")));
        int trvanie = cislo(a.get("moving_time")) > 0 ? cislo(a.get("moving_time")) : cislo(a.get("elapsed_time"));
        int vzdialenost = cislo(a.get("distance"));
        int prevysenie = cislo(a.get("total_elevation_gain"));
        String externeId = "strava-" + a.get("id");
        DruhSportu druh = druh(a);
        String nazov = a.get("name") instanceof String n ? n : null;
        boolean meranyVykon = druh == DruhSportu.CYKLISTIKA && Boolean.TRUE.equals(a.get("device_watts"));

        List<?> casy = data(streams, "time");
        if (!casy.isEmpty()) {
            int[] vykon = meranyVykon ? Vzorky.poSekundach(body(casy, data(streams, "watts"))) : new int[0];
            int[] tep = Vzorky.poSekundach(body(casy, data(streams, "heartrate")));
            return new UdajeAktivity(zaciatok, trvanie, vzdialenost, prevysenie, vykon, tep, null,
                tep.length == 0 && a.get("average_heartrate") != null ? cislo(a.get("average_heartrate")) : null, externeId, druh, nazov,
                null, trasa(data(streams, "latlng"))).sMaxTepom(a.get("max_heartrate") != null ? cislo(a.get("max_heartrate")) : null);
        }
        // bez sekundových záznamov: vážený priemerný výkon Stravy je jej odhad normalizovaného výkonu
        Integer np = meranyVykon && a.get("weighted_average_watts") != null ? cislo(a.get("weighted_average_watts")) : null;
        Integer tep = a.get("average_heartrate") != null ? cislo(a.get("average_heartrate")) : null;
        return UdajeAktivity.suhrn(zaciatok, trvanie, vzdialenost, prevysenie, np, tep, externeId).sport(druh, nazov)
            .sMaxTepom(a.get("max_heartrate") != null ? cislo(a.get("max_heartrate")) : null);
    }

    private static List<?> data(Map<String, Object> streams, String kluc) {
        if (streams != null && streams.get(kluc) instanceof Map<?, ?> s && s.get("data") instanceof List<?> d) {
            return d;
        }
        return List.of();
    }

    private static List<UdajeAktivity.Poloha> trasa(List<?> body) {
        List<UdajeAktivity.Poloha> trasa = new ArrayList<>();
        for (Object b : body) {
            if (b instanceof List<?> p && p.size() == 2 && p.get(0) instanceof Number sirka && p.get(1) instanceof Number dlzka) {
                trasa.add(new UdajeAktivity.Poloha(sirka.doubleValue(), dlzka.doubleValue()));
            }
        }
        return trasa;
    }

    private static List<Vzorky.Bod> body(List<?> casy, List<?> hodnoty) {
        List<Vzorky.Bod> body = new ArrayList<>();
        for (int i = 0; i < Math.min(casy.size(), hodnoty.size()); i++) {
            if (casy.get(i) instanceof Number t && hodnoty.get(i) instanceof Number h) {
                body.add(new Vzorky.Bod(t.longValue(), (int) Math.round(h.doubleValue())));
            }
        }
        return body;
    }
}
