package sk.uniza.fri.cadence.profil;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VykonnostnyProfilRepository extends JpaRepository<VykonnostnyProfil, Long> {
    Optional<VykonnostnyProfil> findByCyklistaId(Long cyklistaId);
}
