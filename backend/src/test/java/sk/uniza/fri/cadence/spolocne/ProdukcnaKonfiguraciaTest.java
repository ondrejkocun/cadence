package sk.uniza.fri.cadence.spolocne;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class ProdukcnaKonfiguraciaTest {

    private static final String KLUC_A = "a".repeat(40);
    private static final String KLUC_B = "b".repeat(40);

    @Test
    void bezpecnaKonfiguraciaPrejde() {
        assertThat(ProdukcnaKonfiguracia.skontroluj(KLUC_A, KLUC_B, "silne-heslo-db-123", false, false, "https://cadence.example.sk/"))
            .isEmpty();
    }

    @Test
    void vyvojovePredvolbySaOdmietnu() {
        // predvolené hodnoty z application.yml (verejný repozitár)
        var problemy = ProdukcnaKonfiguracia.skontroluj("cadence-vyvojovy-kluc-na-podpis-tokenov-min-32-znakov",
            "cadence-vyvojovy-kluc-na-sifrovanie-tokenov", "cadence", true, true, "http://localhost:8080/");
        assertThat(problemy).hasSize(6);
        assertThat(String.join(" ", problemy)).contains("JWT_SECRET", "TOKEN_KEY", "DB_PASSWORD", "DEMO_DATA", "INTEGRACIA_DEMO", "OAUTH_REDIRECT");
    }

    @Test
    void kratkyAleboRovnakyKlucSaOdmietne() {
        assertThat(ProdukcnaKonfiguracia.skontroluj("kratky", KLUC_B, "silne-heslo-db-123", false, false, "https://x.sk/"))
            .anyMatch(s -> s.startsWith("JWT_SECRET musí mať aspoň"));
        assertThat(ProdukcnaKonfiguracia.skontroluj(KLUC_A, KLUC_A, "silne-heslo-db-123", false, false, "https://x.sk/"))
            .containsExactly("JWT_SECRET a TOKEN_KEY musia byť rôzne.");
    }

    @Test
    void serverSaSNebezpecnouKonfiguraciouNespusti() {
        org.springframework.mock.env.MockEnvironment env = new org.springframework.mock.env.MockEnvironment();
        env.setActiveProfiles("prod");
        env.setProperty("cadence.demo-data", "true");
        assertThatThrownBy(() -> ProdukcnaKonfiguracia.over(env)).isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Produkčná konfigurácia nie je bezpečná").hasMessageContaining("DEMO_DATA");
        // mimo profilu prod (vývoj, testy) sa nekontroluje
        env.setActiveProfiles("default");
        ProdukcnaKonfiguracia.over(env);
    }
}
