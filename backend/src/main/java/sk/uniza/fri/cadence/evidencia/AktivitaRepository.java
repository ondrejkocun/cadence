package sk.uniza.fri.cadence.evidencia;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Ukladanie a vyhľadávanie aktivít, overenie existencie odtlačku (návrhový model, kapitola 12). */
public interface AktivitaRepository extends JpaRepository<TreningovaAktivita, Long> {

    boolean existsByCyklistaIdAndHashZaznamu(Long cyklistaId, String hashZaznamu);

    boolean existsByCyklistaIdAndExterneId(Long cyklistaId, String externeId);

    boolean existsByJednotkaId(Long jednotkaId);

    Optional<TreningovaAktivita> findFirstByCyklistaIdAndExterneId(Long cyklistaId, String externeId);

    Optional<TreningovaAktivita> findByIdAndCyklistaId(Long id, Long cyklistaId);

    Optional<TreningovaAktivita> findFirstByCyklistaIdOrderByZaciatokAsc(Long cyklistaId);

    @Query("select a from TreningovaAktivita a where a.cyklistaId = :cyklistaId and a.zaciatok >= :od and a.zaciatok < :pred order by a.zaciatok")
    List<TreningovaAktivita> najdiMedzi(Long cyklistaId, LocalDateTime od, LocalDateTime pred);

    default boolean existujeHash(Long cyklistaId, String hash) {
        return existsByCyklistaIdAndHashZaznamu(cyklistaId, hash);
    }

    /** Už uložený záznam toho istého tréningu (z inej platformy či zariadenia), ak existuje. */
    default Optional<TreningovaAktivita> najdiTenIstyTrening(Long cyklistaId, TreningovaAktivita a) {
        return najdiMedzi(cyklistaId, a.getZaciatok().minusSeconds(TreningovaAktivita.MAX_ROZDIEL_ZACIATKU_S),
            a.getZaciatok().plusSeconds(TreningovaAktivita.MAX_ROZDIEL_ZACIATKU_S + 1)).stream()
            .filter(x -> !Objects.equals(x.getId(), a.getId()) && x.jeTenIstyTrening(a)).findFirst();
    }

    /** Duplicita: rovnaký odtlačok záznamu alebo ten istý tréning zaznamenaný inde. */
    default boolean jeDuplicita(Long cyklistaId, TreningovaAktivita a) {
        return existujeHash(cyklistaId, a.getHashZaznamu()) || najdiTenIstyTrening(cyklistaId, a).isPresent();
    }

    default List<TreningovaAktivita> najdiVObdobi(Long cyklistaId, LocalDate od, LocalDate doDna) {
        return najdiMedzi(cyklistaId, od.atStartOfDay(), doDna.plusDays(1).atStartOfDay());
    }
}
