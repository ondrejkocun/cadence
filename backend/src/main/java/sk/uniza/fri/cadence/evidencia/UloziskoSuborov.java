package sk.uniza.fri.cadence.evidencia;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Úložisko originálov súborov FIT/GPX na aplikačnom serveri. */
@Component
public class UloziskoSuborov {

    private static final Pattern TOKEN = Pattern.compile("[0-9a-f\\-]{36}\\.(fit|gpx)");
    private final Path koren;

    public UloziskoSuborov(@Value("${cadence.ulozisko}") String koren) {
        this.koren = Path.of(koren).toAbsolutePath().normalize();
    }

    /** Uloží nahratý súbor do dočasného priečinka do potvrdenia záznamu; vráti token súboru. */
    public String ulozDocasne(byte[] data, String pripona) {
        String token = UUID.randomUUID() + "." + pripona.toLowerCase();
        try {
            Path tmp = koren.resolve("tmp");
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
            Path zdroj = koren.resolve("tmp").resolve(token);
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
}
