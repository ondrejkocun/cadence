package sk.uniza.fri.cadence.evidencia;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sk.uniza.fri.cadence.profil.Platforma;
import sk.uniza.fri.cadence.profil.PrepojeniePlatformy;
import sk.uniza.fri.cadence.profil.PrepojeniePlatformyRepository;
import sk.uniza.fri.cadence.spolocne.JwtSluzba;
import sk.uniza.fri.cadence.spolocne.NeplatnaPoziadavkaException;
import sk.uniza.fri.cadence.spolocne.TokenSifrovanie;

/**
 * Prepojenie účtu Strava / Garmin Connect cez OAuth 2.0 (UC14, FR-15):
 * 1. klient si vyžiada autorizačnú adresu (so state a pri Garmine s PKCE),
 * 2. cyklista povolí prístup na stránke platformy, tá ho vráti s parametrom code,
 * 3. klient pošle code a state sem, server ho vymení za tokeny a uloží ich zašifrované.
 */
@RestController
@RequestMapping("/api/prepojenia")
@Transactional
public class PrepojenieController {

    private final AutomatickaSynchronizacia automatika;
    private static final Logger LOG = LoggerFactory.getLogger(PrepojenieController.class);
    private final Map<Platforma, ExternaPlatformaKlient> klienti;
    private final PrepojeniePlatformyRepository prepojenia;
    private final TokenSifrovanie sifrovanie;
    private final OAuthStavy stavy;

    public PrepojenieController(Map<Platforma, ExternaPlatformaKlient> klienti, PrepojeniePlatformyRepository prepojenia,
                                TokenSifrovanie sifrovanie, OAuthStavy stavy, AutomatickaSynchronizacia automatika) {
        this.automatika = automatika;
        this.klienti = klienti;
        this.prepojenia = prepojenia;
        this.sifrovanie = sifrovanie;
        this.stavy = stavy;
    }

    /** Ktoré platformy server pozná a v akom režime (UKAZKA, STAHOVANIE, PUSH). */
    @GetMapping("/platformy")
    public Map<Platforma, Map<String, Object>> platformy() {
        Map<Platforma, Map<String, Object>> vysledok = new EnumMap<>(Platforma.class);
        klienti.forEach((p, k) -> {
            Map<String, Object> info = new HashMap<>();
            info.put("rezim", k.rezim().name());
            info.put("demo", k.jeDemo());
            info.put("automatickyHodin", k.rezim() == ExternaPlatformaKlient.Rezim.STAHOVANIE ? automatika.intervalHodin() : null);
            vysledok.put(p, info);
        });
        return vysledok;
    }

    @PostMapping("/{platforma}/autorizacia")
    public Map<String, String> autorizacia(@AuthenticationPrincipal Jwt jwt, @PathVariable Platforma platforma) {
        ExternaPlatformaKlient klient = klient(platforma);
        if (klient.jeDemo()) {
            throw new NeplatnaPoziadavkaException("Ukážkový klient nepotrebuje autorizáciu – prepojí sa priamo.");
        }
        OAuthStavy.Novy s = stavy.vytvor(JwtSluzba.cyklistaId(jwt), platforma);
        return Map.of("url", klient.autorizacnaUrl(s.stav(), s.codeChallenge()));
    }

    /** Návrat z platformy: telo {kod, stav, scope}; ukážkový klient sa prepojí bez nich. */
    @PostMapping("/{platforma}")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> prepoj(@AuthenticationPrincipal Jwt jwt, @PathVariable Platforma platforma,
                                      @RequestBody(required = false) Map<String, String> telo) {
        Long cyklistaId = JwtSluzba.cyklistaId(jwt);
        ExternaPlatformaKlient klient = klient(platforma);
        Map<String, String> t = telo == null ? Map.of() : telo;
        OAuthToken token;
        if (klient.jeDemo()) {
            token = klient.autorizuj(null, null);
        } else {
            String kod = t.get("kod");
            if (kod == null || kod.isBlank()) {
                throw new NeplatnaPoziadavkaException("Chýba autorizačný kód platformy.");
            }
            OAuthStavy.Stav s = stavy.pouzi(t.get("stav"), cyklistaId, platforma);
            klient.overOpravnenia(t.get("scope"));
            token = klient.autorizuj(kod, s.codeVerifier());
        }
        String access = sifrovanie.zasifruj(token.accessToken());
        String refresh = sifrovanie.zasifruj(token.refreshToken());
        PrepojeniePlatformy p = prepojenia.findByCyklistaIdAndPlatforma(cyklistaId, platforma)
            .orElseGet(() -> new PrepojeniePlatformy(cyklistaId, platforma, access, refresh));
        p.obnovTokeny(access, refresh);
        p.nastavExternehoPouzivatela(klient.externyPouzivatel(token));
        p.synchronizovane(null); // nové prepojenie: prvá synchronizácia načíta posledných 90 dní
        prepojenia.save(p);
        return Map.of("platforma", platforma, "aktivne", true, "rezim", klient.rezim().name());
    }

    /** Zrušenie prepojenia; prístup sa odvolá aj na strane platformy, ak je to možné. */
    @DeleteMapping("/{platforma}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void zrus(@AuthenticationPrincipal Jwt jwt, @PathVariable Platforma platforma) {
        prepojenia.findByCyklistaIdAndPlatforma(JwtSluzba.cyklistaId(jwt), platforma).filter(PrepojeniePlatformy::isAktivne)
            .ifPresent(p -> {
                ExternaPlatformaKlient klient = klienti.get(platforma);
                if (klient != null && !klient.jeDemo()) {
                    try {
                        klient.odhlas(klient.obnov(sifrovanie.desifruj(p.getRefreshTokenEnc())));
                    } catch (RuntimeException e) {
                        LOG.warn("Odvolanie prístupu na platforme {} zlyhalo: {}", platforma, e.getMessage());
                    }
                }
                p.zrus();
            });
    }

    private ExternaPlatformaKlient klient(Platforma platforma) {
        ExternaPlatformaKlient k = klienti.get(platforma);
        if (k == null) {
            throw new NeplatnaPoziadavkaException("Platforma " + platforma + " nie je na serveri nakonfigurovaná.");
        }
        return k;
    }
}
