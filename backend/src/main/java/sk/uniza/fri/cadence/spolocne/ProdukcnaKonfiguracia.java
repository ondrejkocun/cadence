package sk.uniza.fri.cadence.spolocne;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Profiles;

/**
 * Kontrola pri štarte v profile {@code prod}: server sa nespustí s vývojovými kľúčmi, predvoleným heslom databázy,
 * ukážkovými dátami ani bez HTTPS adresy. Repozitár je verejný – predvolené hodnoty z application.yml pozná každý.
 * Beží hneď po načítaní konfigurácie, ešte pred pripojením k databáze, aby chyba bola zrozumiteľná.
 */
public class ProdukcnaKonfiguracia implements ApplicationListener<ApplicationEnvironmentPreparedEvent> {

    static final int MIN_DLZKA_KLUCA = 32;

    @Override
    public void onApplicationEvent(ApplicationEnvironmentPreparedEvent udalost) {
        over(udalost.getEnvironment());
    }

    static void over(ConfigurableEnvironment env) {
        if (!env.acceptsProfiles(Profiles.of("prod"))) {
            return;
        }
        List<String> problemy = new ArrayList<>(skontroluj(env.getProperty("cadence.jwt-secret", ""), env.getProperty("cadence.token-kluc", ""),
            env.getProperty("spring.datasource.password", ""), env.getProperty("cadence.demo-data", Boolean.class, false),
            env.getProperty("cadence.integracia.demo", Boolean.class, false), env.getProperty("cadence.integracia.redirect-uri", "")));
        if (!env.getProperty("cadence.verejna-adresa", "").startsWith("https://")) {
            problemy.add("VEREJNA_ADRESA musí začínať na https:// – použije sa v odkazoch v e-mailoch.");
        }
        if (!problemy.isEmpty()) {
            throw new IllegalStateException("Produkčná konfigurácia nie je bezpečná:\n - " + String.join("\n - ", problemy));
        }
    }

    static List<String> skontroluj(String jwtSecret, String tokenKluc, String hesloDb, boolean demoData, boolean demoIntegracia,
                                   String redirectUri) {
        List<String> p = new ArrayList<>();
        kluc(p, "JWT_SECRET", jwtSecret);
        kluc(p, "TOKEN_KEY", tokenKluc);
        if (jwtSecret != null && !jwtSecret.isBlank() && jwtSecret.equals(tokenKluc)) {
            p.add("JWT_SECRET a TOKEN_KEY musia byť rôzne.");
        }
        if (hesloDb == null || hesloDb.isBlank() || hesloDb.equals("cadence") || hesloDb.length() < 12) {
            p.add("DB_PASSWORD musí byť nastavené, mať aspoň 12 znakov a nesmie byť predvolené „cadence“.");
        }
        if (demoData) {
            p.add("DEMO_DATA musí byť false – ukážkový účet má verejné heslo z README.");
        }
        if (demoIntegracia) {
            p.add("INTEGRACIA_DEMO musí byť false – ukážkový klient vracia vymyslené jazdy.");
        }
        if (redirectUri == null || !redirectUri.startsWith("https://")) {
            p.add("OAUTH_REDIRECT musí byť verejná adresa s https:// (napr. https://cadence.example.sk/).");
        }
        return p;
    }

    private static void kluc(List<String> p, String nazov, String hodnota) {
        if (hodnota == null || hodnota.isBlank()) {
            p.add(nazov + " nie je nastavený.");
        } else if (hodnota.contains("vyvojovy")) {
            p.add(nazov + " je vývojový kľúč z verejného repozitára.");
        } else if (hodnota.length() < MIN_DLZKA_KLUCA) {
            p.add(nazov + " musí mať aspoň " + MIN_DLZKA_KLUCA + " znakov (napr. openssl rand -base64 48).");
        }
    }
}
