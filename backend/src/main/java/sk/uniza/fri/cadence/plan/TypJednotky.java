package sk.uniza.fri.cadence.plan;

/** Druh plánovaného tréningu. */
public enum TypJednotky {
    VYTRVALOST, DLHA_JAZDA, TEMPO, INTERVALY, SILA, REGENERACIA, AKTIVACIA, PRETEKY;

    /** Kľúčové tréningy s vysokou záťažou – medzi nimi má byť deň ľahšieho tréningu alebo voľna. */
    public boolean jeNarocna() {
        return this == INTERVALY || this == TEMPO || this == SILA || this == DLHA_JAZDA;
    }
}
