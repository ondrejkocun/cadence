package sk.uniza.fri.cadence.sezona;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PretekyRepository extends JpaRepository<Preteky, Long> {
    List<Preteky> findBySezonaIdOrderByDatum(Long sezonaId);

    @Query("select p from Preteky p, CyklistickaSezona s where p.sezonaId = s.id and s.cyklistaId = :cyklistaId "
        + "and p.datum between :od and :doDna order by p.datum")
    List<Preteky> najdiVObdobi(Long cyklistaId, LocalDate od, LocalDate doDna);
}
