package sk.uniza.fri.cadence.plan;

/** Druh zmeny v pláne zapísanej do histórie úprav. */
public enum DruhUpravy {
    /** pružné prispôsobenie intenzity podľa záťaže a formy */
    INTENZITA,
    /** vynechaný náročný tréning presunutý na voľnejší deň */
    PRESUN_VYNECHANEHO,
    /** cyklista presunul tréning v kalendári */
    PRESUN,
    /** cyklista obnovil pôvodnú intenzitu */
    OBNOVA,
    /** cyklista ručne zmenil typ, trvanie alebo intenzitu tréningu */
    UPRAVA,
    /** cyklista tréning zrušil */
    ZRUSENIE,
    /** Prepočet plánu po pridaní, zmene alebo odstránení pretekov či zmene sezóny. */
    PREPOCET
}
