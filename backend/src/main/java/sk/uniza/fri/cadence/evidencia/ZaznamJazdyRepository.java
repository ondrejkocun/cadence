package sk.uniza.fri.cadence.evidencia;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ZaznamJazdyRepository extends JpaRepository<ZaznamJazdy, Long> {

    /** Krivka jednej jazdy bez načítania sekundových priebehov. */
    interface KrivkaJazdy {
        Long getAktivitaId();
        LocalDateTime getZaciatok();
        String getKrivka();
    }

    @Query("select a.id as aktivitaId, a.zaciatok as zaciatok, z.krivka as krivka from ZaznamJazdy z, TreningovaAktivita a "
        + "where a.id = z.aktivitaId and a.cyklistaId = :cyklistaId and z.krivka is not null "
        + "and a.sport = sk.uniza.fri.cadence.evidencia.DruhSportu.CYKLISTIKA order by a.zaciatok")
    List<KrivkaJazdy> krivky(Long cyklistaId);
}
