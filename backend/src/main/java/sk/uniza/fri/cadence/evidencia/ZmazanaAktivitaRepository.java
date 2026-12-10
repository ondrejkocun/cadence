package sk.uniza.fri.cadence.evidencia;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ZmazanaAktivitaRepository extends JpaRepository<ZmazanaAktivita, Long> {

    boolean existsByCyklistaIdAndExterneId(Long cyklistaId, String externeId);

    List<ZmazanaAktivita> findByCyklistaIdAndZaciatokBetween(Long cyklistaId, LocalDateTime od, LocalDateTime doCasu);

    /** Aktivitu cyklista už raz zmazal – synchronizácia ju neimportuje znova. */
    default boolean bolaZmazana(Long cyklistaId, TreningovaAktivita a) {
        if (a.getExterneId() != null && existsByCyklistaIdAndExterneId(cyklistaId, a.getExterneId())) {
            return true;
        }
        return findByCyklistaIdAndZaciatokBetween(cyklistaId, a.getZaciatok().minusSeconds(TreningovaAktivita.MAX_ROZDIEL_ZACIATKU_S),
            a.getZaciatok().plusSeconds(TreningovaAktivita.MAX_ROZDIEL_ZACIATKU_S)).stream().anyMatch(z -> z.zodpoveda(a));
    }
}
