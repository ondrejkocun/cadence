package sk.uniza.fri.cadence.evidencia;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Úložisko originálov súborov FIT/GPX na aplikačnom serveri. */
@Component
public class UloziskoSuborov {

    private static final Pattern TOKEN = Pattern.compile("[0-9a-f\\-]{36}\\.(fit|gpx)");
    private final Path koren;

    public UloziskoSuborov(@Value("${cadence.ulozisko}") String koren) {
        this.koren = Path.of(koren).toAbsolutePath().normalize();
    }

    /**
     * Uloží nahratý súbor do dočasného priečinka cyklistu do potvrdenia záznamu; vráti token súboru. Token platí len
     * pre toho istého cyklistu a nepotvrdené súbory sa po dni zmažú.
     */
    public String ulozDocasne(byte[] data, String pripona, Long cyklistaId) {
        String token = UUID.randomUUID() + "." + pripona.toLowerCase();
        try {
            Path tmp = koren.resolve("tmp").resolve("c" + cyklistaId);
            Files.createDirectories(tmp);
            Files.write(tmp.resolve(token), data);
            return token;
        } catch (IOException e) {
            throw new UncheckedIOException("Súbor sa nepodarilo uložiť.", e);
        }
    }

    /** Presunie dočasný súbor k cyklistovi; vráti relatívnu cestu alebo null, ak súbor neexistuje. */
    public String potvrd(String token, Long cyklistaId) {
        if (token == null || !TOKEN.matcher(token).matches()) {
            return null;
        }
        try {
            Path zdroj = koren.resolve("tmp").resolve("c" + cyklistaId).resolve(token);
            if (!Files.exists(zdroj)) {
                return null;
            }
            Path ciel = koren.resolve("c" + cyklistaId);
            Files.createDirectories(ciel);
            Files.move(zdroj, ciel.resolve(token), StandardCopyOption.REPLACE_EXISTING);
            return "c" + cyklistaId + "/" + token;
        } catch (IOException e) {
            throw new UncheckedIOException("Súbor sa nepodarilo presunúť.", e);
        }
    }

    /** Obsah potvrdeného súboru podľa relatívnej cesty uloženej pri aktivite. */
    byte[] nacitaj(String cesta) throws IOException {
        return Files.readAllBytes(koren.resolve(cesta));
    }

    /** Zmaže všetky uložené súbory cyklistu (zmazanie účtu). */
    public void zmazVsetko(Long cyklistaId) {
        Path priecinok = koren.resolve("c" + cyklistaId);
        if (!Files.exists(priecinok)) {
            return;
        }
        try (var subory = Files.walk(priecinok)) {
            for (Path p : subory.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.delete(p);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Súbory sa nepodarilo zmazať.", e);
        }
    }

    /** Raz za hodinu zmaže nepotvrdené dočasné súbory staršie ako deň (náhľad bez uloženia záznamu). */
    @Scheduled(fixedDelay = 3_600_000, initialDelay = 60_000)
    void upracDocasne() {
        Path tmp = koren.resolve("tmp");
        if (!Files.isDirectory(tmp)) {
            return;
        }
        java.time.Instant hranica = java.time.Instant.now().minus(java.time.Duration.ofDays(1));
        try (java.util.stream.Stream<Path> subory = Files.walk(tmp)) {
            subory.filter(Files::isRegularFile).filter(p -> {
                try {
                    return Files.getLastModifiedTime(p).toInstant().isBefore(hranica);
                } catch (IOException e) {
                    return false;
                }
            }).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException e) {
                    // pokus sa zopakuje pri ďalšom upratovaní
                }
            });
        } catch (IOException | UncheckedIOException e) {
            // priečinok sa práve mení – upratovanie počká na ďalší beh
        }
    }
}
