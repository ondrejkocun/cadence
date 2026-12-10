package sk.uniza.fri.cadence.plan;

/** Stavy životného cyklu tréningovej jednotky (stavový diagram, kapitola 11). */
public enum StavJednotky {
    NAPLANOVANA, UPRAVENA, ABSOLVOVANA, CIASTOCNE, VYNECHANA, VYHODNOTENA, ZRUSENA;

    /** Zložený stav „Aktívna“ – jednotka patrí do platného plánu a nemá priradenú aktivitu. */
    public boolean jeAktivna() {
        return this == NAPLANOVANA || this == UPRAVENA;
    }
}
