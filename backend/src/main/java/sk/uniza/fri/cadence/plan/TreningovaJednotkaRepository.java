package sk.uniza.fri.cadence.plan;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface TreningovaJednotkaRepository extends JpaRepository<TreningovaJednotka, Long> {

    /** Jednotky potvrdených plánov cyklistu v období (bez zrušených) – kalendár. */
    @Query("select j from TreningovaJednotka j join fetch j.obdobie o join o.plan p, CyklistickaSezona s "
        + "where p.sezonaId = s.id and s.cyklistaId = :cyklistaId and p.stav = sk.uniza.fri.cadence.plan.StavPlanu.POTVRDENY "
        + "and j.stav <> sk.uniza.fri.cadence.plan.StavJednotky.ZRUSENA and j.datum between :od and :doDna order by j.datum")
    List<TreningovaJednotka> najdiVObdobi(Long cyklistaId, LocalDate od, LocalDate doDna);

    /** Jednotka konkrétneho dňa, ku ktorej ešte nie je priradená aktivita (párovanie záznamu s plánom). */
    @Query("select j from TreningovaJednotka j join j.obdobie o join o.plan p, CyklistickaSezona s "
        + "where p.sezonaId = s.id and s.cyklistaId = :cyklistaId and p.stav = sk.uniza.fri.cadence.plan.StavPlanu.POTVRDENY "
        + "and j.datum = :den and j.stav in (sk.uniza.fri.cadence.plan.StavJednotky.NAPLANOVANA, "
        + "sk.uniza.fri.cadence.plan.StavJednotky.UPRAVENA, sk.uniza.fri.cadence.plan.StavJednotky.VYNECHANA) order by j.planovanyTSS desc")
    List<TreningovaJednotka> najdiNaParovanie(Long cyklistaId, LocalDate den);

    @Query("select j from TreningovaJednotka j join j.obdobie o join o.plan p, CyklistickaSezona s "
        + "where j.id = :id and p.sezonaId = s.id and s.cyklistaId = :cyklistaId")
    Optional<TreningovaJednotka> najdiVlastnu(Long id, Long cyklistaId);

    /** Aktívne jednotky s uplynutým termínom – kandidáti na stav Vynechaná. */
    @Query("select new sk.uniza.fri.cadence.plan.JednotkaCyklistu(j, s.cyklistaId) from TreningovaJednotka j join j.obdobie o "
        + "join o.plan p, CyklistickaSezona s where p.sezonaId = s.id and p.stav = sk.uniza.fri.cadence.plan.StavPlanu.POTVRDENY "
        + "and j.datum < :dnes and j.stav in (sk.uniza.fri.cadence.plan.StavJednotky.NAPLANOVANA, sk.uniza.fri.cadence.plan.StavJednotky.UPRAVENA)")
    List<JednotkaCyklistu> najdiUplynuteAktivne(LocalDate dnes);
}
