package sk.uniza.fri.cadence.vyhodnotenie;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StatistikaRepository extends JpaRepository<StatistikaVykonnosti, Long> {

    List<StatistikaVykonnosti> findByCyklistaIdAndDatumBetweenOrderByDatum(Long cyklistaId, LocalDate od, LocalDate doDna);

    Optional<StatistikaVykonnosti> findTopByCyklistaIdAndDatumLessThanOrderByDatumDesc(Long cyklistaId, LocalDate datum);

    Optional<StatistikaVykonnosti> findTopByCyklistaIdOrderByDatumDesc(Long cyklistaId);

    Optional<StatistikaVykonnosti> findByCyklistaIdAndDatum(Long cyklistaId, LocalDate datum);
}
