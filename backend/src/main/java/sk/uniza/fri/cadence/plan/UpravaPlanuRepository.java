package sk.uniza.fri.cadence.plan;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UpravaPlanuRepository extends JpaRepository<UpravaPlanu, Long> {

    List<UpravaPlanu> findByCyklistaIdAndVytvorenaGreaterThanEqualOrderByVytvorenaDescIdDesc(Long cyklistaId, LocalDateTime od);
}
