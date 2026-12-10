package sk.uniza.fri.cadence.profil;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TreningovyCielRepository extends JpaRepository<TreningovyCiel, Long> {
    List<TreningovyCiel> findByCyklistaIdOrderByTerminAsc(Long cyklistaId);

    Optional<TreningovyCiel> findByIdAndCyklistaId(Long id, Long cyklistaId);
}
