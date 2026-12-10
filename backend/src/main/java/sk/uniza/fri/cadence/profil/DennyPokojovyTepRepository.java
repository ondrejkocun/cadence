package sk.uniza.fri.cadence.profil;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DennyPokojovyTepRepository extends JpaRepository<DennyPokojovyTep, Long> {

    Optional<DennyPokojovyTep> findByCyklistaIdAndDatum(Long cyklistaId, LocalDate datum);

    List<DennyPokojovyTep> findByCyklistaIdAndDatumGreaterThanEqualOrderByDatum(Long cyklistaId, LocalDate od);
}
