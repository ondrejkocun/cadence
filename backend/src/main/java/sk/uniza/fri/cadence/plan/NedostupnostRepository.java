package sk.uniza.fri.cadence.plan;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface NedostupnostRepository extends JpaRepository<Nedostupnost, Long> {

    @Query("select n from Nedostupnost n where n.cyklistaId = :cyklistaId and n.datumDo >= :od and n.datumOd <= :doDna order by n.datumOd")
    List<Nedostupnost> najdiVObdobi(Long cyklistaId, LocalDate od, LocalDate doDna);

    Optional<Nedostupnost> findByIdAndCyklistaId(Long id, Long cyklistaId);
}
