package sk.uniza.fri.cadence.profil;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface CasovaDostupnostRepository extends JpaRepository<CasovaDostupnost, Long> {
    List<CasovaDostupnost> findByCyklistaIdOrderByDenVTyzdni(Long cyklistaId);

    @Modifying
    @Query("delete from CasovaDostupnost d where d.cyklistaId = :cyklistaId")
    void zmazVsetky(Long cyklistaId);
}
