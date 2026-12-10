package sk.uniza.fri.cadence.plan;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TreningovyPlanRepository extends JpaRepository<TreningovyPlan, Long> {
    Optional<TreningovyPlan> findBySezonaId(Long sezonaId);
}
