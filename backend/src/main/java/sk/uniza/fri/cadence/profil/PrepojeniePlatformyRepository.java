package sk.uniza.fri.cadence.profil;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PrepojeniePlatformyRepository extends JpaRepository<PrepojeniePlatformy, Long> {
    List<PrepojeniePlatformy> findByCyklistaId(Long cyklistaId);

    List<PrepojeniePlatformy> findByAktivneTrue();

    Optional<PrepojeniePlatformy> findByCyklistaIdAndPlatforma(Long cyklistaId, Platforma platforma);

    List<PrepojeniePlatformy> findByPlatformaAndExternyPouzivatelAndAktivneTrue(Platforma platforma, String externyPouzivatel);
}
