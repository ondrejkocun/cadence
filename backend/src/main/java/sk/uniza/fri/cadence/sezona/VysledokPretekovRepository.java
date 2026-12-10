package sk.uniza.fri.cadence.sezona;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VysledokPretekovRepository extends JpaRepository<VysledokPretekov, Long> {
    Optional<VysledokPretekov> findByPretekyId(Long pretekyId);

    List<VysledokPretekov> findByPretekyIdIn(List<Long> pretekyIds);
}
