package sk.uniza.fri.cadence.vyhodnotenie;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sk.uniza.fri.cadence.evidencia.AktivitaRepository;
import sk.uniza.fri.cadence.plan.JednotkaCyklistu;
import sk.uniza.fri.cadence.plan.PlanService;
import sk.uniza.fri.cadence.plan.TreningovaJednotkaRepository;
import sk.uniza.fri.cadence.profil.CyklistaRepository;

/**
 * Plánovaná úloha, ktorá každú noc vyhodnotí časovú udalosť when(datum &lt; dnes) stavového diagramu:
 * aktívne jednotky bez aktivity prejdú do stavu Vynechaná, štatistiky sa doplnia po dnešok a plán sa prispôsobí.
 */
@Component
public class KontrolaVynechanychJob {

    private static final Logger LOG = LoggerFactory.getLogger(KontrolaVynechanychJob.class);
    private final TreningovaJednotkaRepository jednotky;
    private final AktivitaRepository aktivity;
    private final CyklistaRepository cyklisti;
    private final VyhodnotenieZatazeService vyhodnotenie;
    private final PlanService plan;

    public KontrolaVynechanychJob(TreningovaJednotkaRepository jednotky, AktivitaRepository aktivity, CyklistaRepository cyklisti,
                                  VyhodnotenieZatazeService vyhodnotenie, PlanService plan) {
        this.plan = plan;
        this.jednotky = jednotky;
        this.aktivity = aktivity;
        this.cyklisti = cyklisti;
        this.vyhodnotenie = vyhodnotenie;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void priStarte() {
        skontroluj();
    }

    @Scheduled(cron = "0 5 0 * * *")
    @Transactional
    public void skontroluj() {
        LocalDate dnes = LocalDate.now();
        Map<Long, LocalDate> najskorsie = new HashMap<>();
        int pocet = 0;
        int presunute = 0;
        for (JednotkaCyklistu jc : jednotky.najdiUplynuteAktivne(dnes)) {
            if (!aktivity.existsByJednotkaId(jc.jednotka().getId())) {
                jc.jednotka().oznacVynechanu();
                najskorsie.merge(jc.cyklistaId(), jc.jednotka().getDatum(), (a, b) -> a.isBefore(b) ? a : b);
                pocet++;
                // čerstvo vynechaný kľúčový tréning sa presunie (staré vynechané, napr. po dlhšej odstávke servera, nie)
                if (!jc.jednotka().getDatum().isBefore(dnes.minusDays(2))
                    && plan.presunVynechanu(jc.cyklistaId(), jc.jednotka(), dnes).isPresent()) {
                    presunute++;
                }
            }
        }
        najskorsie.forEach(vyhodnotenie::aktualizujStatistiku);
        cyklisti.findAll().forEach(c -> vyhodnotenie.doplnStatistiky(c.getId()));
        // vynechané tréningy znižujú skutočnú záťaž oproti plánu – plán na ďalší týždeň sa prispôsobí
        najskorsie.keySet().forEach(vyhodnotenie::prisposobPlan);
        LOG.info("Kontrola vynechaných tréningov: {} jednotiek označených ako vynechané, {} presunutých.", pocet, presunute);
    }
}
