package sk.uniza.fri.cadence.evidencia;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sk.uniza.fri.cadence.profil.Platforma;
import sk.uniza.fri.cadence.profil.ProfilService;
import sk.uniza.fri.cadence.profil.PrepojeniePlatformy;
import sk.uniza.fri.cadence.profil.PrepojeniePlatformyRepository;

/**
 * Webhook Garmin Connect (režim push, úroveň Starter): Garmin sem pošle novú aktivitu hneď po uložení
 * na hodinkách/cyklopočítači. Aktivita sa priradí cyklistovi podľa Garmin userId, naimportuje a vyhodnotí.
 * Adresa obsahuje tajný segment z konfigurácie (GARMIN_PUSH_SECRET), keďže Garmin požiadavky nepodpisuje.
 */
@RestController
@RequestMapping("/api/garmin")
public class GarminWebhookController {

    private static final Logger LOG = LoggerFactory.getLogger(GarminWebhookController.class);
    private final String tajomstvo;
    private final PrepojeniePlatformyRepository prepojenia;
    private final ImportAktivit importAktivit;
    private final ProfilService profil;
    private final VyhodnotenieAktivity vyhodnotenie;

    public GarminWebhookController(@Value("${cadence.integracia.garmin.push-tajomstvo}") String tajomstvo,
                                   PrepojeniePlatformyRepository prepojenia, ImportAktivit importAktivit, ProfilService profil,
                                   VyhodnotenieAktivity vyhodnotenie) {
        this.profil = profil;
        this.vyhodnotenie = vyhodnotenie;
        this.tajomstvo = tajomstvo;
        this.prepojenia = prepojenia;
        this.importAktivit = importAktivit;
    }

    @PostMapping("/push/{kluc}")
    @Transactional
    public ResponseEntity<Void> push(@PathVariable String kluc, @RequestBody Map<String, Object> telo) {
        if (tajomstvo.isBlank() || !MessageDigest.isEqual(tajomstvo.getBytes(StandardCharsets.UTF_8), kluc.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.notFound().build();
        }
        LOG.debug("Garmin push: {}", telo);
        // používateľ zrušil prístup priamo v Garmin Connect
        if (telo.get("deregistrations") instanceof List<?> zrusene) {
            for (Object o : zrusene) {
                if (o instanceof Map<?, ?> m && m.get("userId") != null) {
                    prepojenia.findByPlatformaAndExternyPouzivatelAndAktivneTrue(Platforma.GARMIN, String.valueOf(m.get("userId")))
                        .forEach(PrepojeniePlatformy::zrus);
                }
            }
        }
        Map<String, List<UdajeAktivity>> podlaPouzivatela = GarminKlient.zPush(telo).stream()
            .collect(Collectors.groupingBy(GarminKlient.PrijataAktivita::userId,
                Collectors.mapping(GarminKlient.PrijataAktivita::udaje, Collectors.toList())));
        podlaPouzivatela.forEach((userId, udaje) -> {
            List<PrepojeniePlatformy> p = prepojenia.findByPlatformaAndExternyPouzivatelAndAktivneTrue(Platforma.GARMIN, userId);
            if (p.isEmpty()) {
                LOG.info("Garmin push: neznámy používateľ {}, {} aktivít ignorovaných.", userId, udaje.size());
                return;
            }
            ImportAktivit.Vysledok v = importAktivit.importuj(p.get(0).getCyklistaId(), udaje);
            p.get(0).synchronizovane(LocalDateTime.now());
            LOG.info("Garmin push: cyklista {} – {} nových aktivít, {} duplicít.", p.get(0).getCyklistaId(), v.nove().size(), v.preskocene());
        });
        // denné súhrny: pokojový tep (do profilu ide medián za 14 dní, ak ho cyklista neprepísal ručne)
        GarminKlient.zPushPokojovyTep(telo).stream().collect(Collectors.groupingBy(GarminKlient.PrijatyTep::userId))
            .forEach((userId, tepy) -> prepojenia.findByPlatformaAndExternyPouzivatelAndAktivneTrue(Platforma.GARMIN, userId).stream()
                .findFirst().ifPresent(p -> {
                    tepy.forEach(t -> profil.zaznamenajPokojovyTep(p.getCyklistaId(), t.tep().datum(), t.tep().tep()));
                    vyhodnotenie.aktualizujOdhadVykonnosti(p.getCyklistaId());
                }));
        return ResponseEntity.ok().build();
    }
}
