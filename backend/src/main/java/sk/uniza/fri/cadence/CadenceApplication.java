package sk.uniza.fri.cadence;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Cadence – systém na plánovanie cyklistickej sezóny amatérskeho cyklistu.
 * Balíčky zodpovedajú analýze balíčkov (kapitola 10): profil → sezona → plan → evidencia → vyhodnotenie.
 */
@SpringBootApplication
@EnableScheduling
public class CadenceApplication {
    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(CadenceApplication.class);
        app.addListeners(new sk.uniza.fri.cadence.spolocne.ProdukcnaKonfiguracia());
        app.run(args);
    }
}
