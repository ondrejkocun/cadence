package sk.uniza.fri.cadence.spolocne;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Obmedzenie počtu pokusov v časovom okne (kĺzavé okno v pamäti servera) – ochrana pred hádaním hesiel
 * a hromadnou registráciou. Kľúčom je napr. „prihlasenie:email:…“ alebo „registracia:ip:…“.
 */
@Component
public class ObmedzeniePokusov {

    private static final long NAJDLHSIE_OKNO_MS = Duration.ofDays(1).toMillis();
    private final Map<String, Deque<Long>> pokusy = new ConcurrentHashMap<>();

    /** Ak kľúč za posledné okno dosiahol limit, vyhodí {@link PrilisVelaPokusovException}. */
    public void over(String kluc, int limit, Duration okno, String sprava) {
        Deque<Long> d = pokusy.get(kluc);
        if (d == null) {
            return;
        }
        long teraz = System.currentTimeMillis();
        synchronized (d) {
            orez(d, teraz - okno.toMillis());
            if (d.size() >= limit) {
                long zostava = d.peekFirst() + okno.toMillis() - teraz;
                throw new PrilisVelaPokusovException(sprava, Math.max(1, (zostava + 59_999) / 60_000));
            }
        }
    }

    /** Over limit a hneď zaznamenaj pokus (registrácia, žiadosť o obnovu hesla). */
    public void overAZaznamenaj(String kluc, int limit, Duration okno, String sprava) {
        over(kluc, limit, okno, sprava);
        zaznamenaj(kluc);
    }

    public void zaznamenaj(String kluc) {
        Deque<Long> d = pokusy.computeIfAbsent(kluc, k -> new ArrayDeque<>());
        synchronized (d) {
            d.addLast(System.currentTimeMillis());
        }
    }

    public void vymaz(String kluc) {
        pokusy.remove(kluc);
    }

    @Scheduled(fixedDelay = 600_000)
    void uprac() {
        long hranica = System.currentTimeMillis() - NAJDLHSIE_OKNO_MS;
        pokusy.entrySet().removeIf(e -> {
            synchronized (e.getValue()) {
                orez(e.getValue(), hranica);
                return e.getValue().isEmpty();
            }
        });
    }

    private static void orez(Deque<Long> d, long hranica) {
        while (!d.isEmpty() && d.peekFirst() < hranica) {
            d.pollFirst();
        }
    }
}
