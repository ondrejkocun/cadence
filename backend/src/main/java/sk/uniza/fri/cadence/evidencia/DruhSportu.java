package sk.uniza.fri.cadence.evidencia;

/**
 * Druh športu aktivity. Plán a jeho jednotky sú cyklistické; ostatné športy sa započítajú len do celkovej záťaže
 * (CTL, ATL, forma), nepárujú sa s plánom a nezvyšujú najazdené kilometre.
 */
public enum DruhSportu {
    CYKLISTIKA(0.65),
    BEH(0.75),
    POSILNOVNA(0.60),
    INE(0.55);

    /** Predpokladaný faktor intenzity, ak aktivita nemá výkon, tep ani RPE. */
    private final double predpokladanaIntenzita;

    DruhSportu(double predpokladanaIntenzita) {
        this.predpokladanaIntenzita = predpokladanaIntenzita;
    }

    public double predpokladanaIntenzita() {
        return predpokladanaIntenzita;
    }
}
