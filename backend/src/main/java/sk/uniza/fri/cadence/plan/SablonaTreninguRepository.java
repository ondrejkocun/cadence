package sk.uniza.fri.cadence.plan;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SablonaTreninguRepository extends JpaRepository<SablonaTreningu, Long> {

    List<SablonaTreningu> findByCyklistaIdOrderByNazov(Long cyklistaId);

    Optional<SablonaTreningu> findByIdAndCyklistaId(Long id, Long cyklistaId);

    long countByCyklistaId(Long cyklistaId);
}
