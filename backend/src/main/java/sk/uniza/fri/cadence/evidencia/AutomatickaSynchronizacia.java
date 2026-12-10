package sk.uniza.fri.cadence.evidencia;

import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import sk.uniza.fri.cadence.profil.PrepojeniePlatformy;
import sk.uniza.fri.cadence.profil.PrepojeniePlatformyRepository;

/**
 * Automatická synchronizácia: každú hodinu prejde aktívne prepojenia so sťahovaním (Strava, Garmin Enterprise)
 * a tie, ktoré sa nesynchronizovali aspoň {@code cadence.integracia.automaticka-synchronizacia-hodiny} hodín,
 * synchronizuje. Nové tréningy sa vyhodnotia a plán sa prispôsobí bez toho, aby cyklista otvoril aplikáciu.
 * Ukážkový klient a webhook (Garmin push) sa nesynchronizujú. Hodnota 0 automatiku vypne.
 */
@Component
public class AutomatickaSynchronizacia {

    private static final Logger LOG = LoggerFactory.getLogger(AutomatickaSynchronizacia.class);
    private final int hodiny;
    private final PrepojeniePlatformyRepository prepojenia;
    private final SynchronizaciaPlatformy synchronizacia;

    public AutomatickaSynchronizacia(@Value("${cadence.integracia.automaticka-synchronizacia-hodiny:3}") int hodiny,
                                     PrepojeniePlatformyRepository prepojenia, SynchronizaciaPlatformy synchronizacia) {
        this.hodiny = hodiny;
        this.prepojenia = prepojenia;
        this.synchronizacia = synchronizacia;
    }

    /** Interval v hodinách, null = vypnutá. */
    public Integer intervalHodin() {
        return hodiny > 0 ? hodiny : null;
    }

    @Scheduled(cron = "0 7 * * * *")
    public void spusti() {
        if (hodiny <= 0) {
            return;
        }
        // rezerva 5 min, aby hodinový krok nepreskočil prepojenie synchronizované pred necelými N hodinami
        LocalDateTime hranica = LocalDateTime.now().minusHours(hodiny).plusMinutes(5);
        for (PrepojeniePlatformy p : prepojenia.findByAktivneTrue()) {
            if (!synchronizacia.stahujeSa(p.getPlatforma())
                || (p.getSynchronizovane() != null && p.getSynchronizovane().isAfter(hranica))) {
                continue;
            }
            try {
                SynchronizaciaPlatformy.Vysledok v = synchronizacia.synchronizuj(p.getCyklistaId(), p.getPlatforma());
                LOG.info("Automatická synchronizácia {} cyklistu {}: {} nových aktivít, {} duplicít.", p.getPlatforma(),
                    p.getCyklistaId(), v.importu().nove().size(), v.importu().preskocene());
            } catch (RuntimeException e) {
                LOG.warn("Automatická synchronizácia {} cyklistu {} zlyhala: {}", p.getPlatforma(), p.getCyklistaId(), e.getMessage());
            }
        }
    }
}
