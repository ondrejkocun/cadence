package sk.uniza.fri.cadence.profil;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CyklistaRepository extends JpaRepository<Cyklista, Long> {
    Optional<Cyklista> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    Optional<Cyklista> findByIcalTokenHash(String icalTokenHash);
}
