package sk.uniza.fri.cadence.vyhodnotenie;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RannyDotaznikRepository extends JpaRepository<RannyDotaznik, Long> {

    Optional<RannyDotaznik> findByCyklistaIdAndDatum(Long cyklistaId, LocalDate datum);

    List<RannyDotaznik> findByCyklistaIdAndDatumGreaterThanEqualOrderByDatum(Long cyklistaId, LocalDate od);
}
