package sk.uniza.fri.cadence.sezona;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CyklistickaSezonaRepository extends JpaRepository<CyklistickaSezona, Long> {
    List<CyklistickaSezona> findByCyklistaIdOrderByZaciatokDesc(Long cyklistaId);

    Optional<CyklistickaSezona> findByIdAndCyklistaId(Long id, Long cyklistaId);
}
