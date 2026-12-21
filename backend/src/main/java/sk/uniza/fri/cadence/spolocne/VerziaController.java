package sk.uniza.fri.cadence.spolocne;

import java.time.Instant;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Verzia bežiaceho servera; klient podľa nej zistí, že je k dispozícii novšia. */
@RestController
public class VerziaController {

    private final VerziaDTO verzia;

    public VerziaController(ObjectProvider<BuildProperties> zostavenie) {
        BuildProperties b = zostavenie.getIfAvailable(); // pri spustení z vývojového prostredia chýba
        verzia = b == null ? new VerziaDTO("vývoj", null, null) : new VerziaDTO(b.getVersion(), b.get("commit"), b.getTime());
    }

    @GetMapping("/api/verzia")
    public VerziaDTO verzia() {
        return verzia;
    }

    public record VerziaDTO(String verzia, String commit, Instant zostavene) {
    }
}
