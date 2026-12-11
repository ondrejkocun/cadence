package sk.uniza.fri.cadence.sezona;

/**
 * Udalosť po pridaní, zmene alebo odstránení pretekov. Balíček Tréningový plán na ňu reaguje prepočtom plánu –
 * vďaka udalosti balíček Sezóna a preteky nezávisí od plánu (balíčky ostávajú bez cyklu).
 */
public record PretekyZmeneneEvent(Long cyklistaId, Long sezonaId, String dovod) {
}
