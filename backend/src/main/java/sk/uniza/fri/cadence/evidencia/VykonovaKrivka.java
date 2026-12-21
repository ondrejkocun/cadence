package sk.uniza.fri.cadence.evidencia;

/** Výkonová krivka: najvyšší priemerný výkon jazdy pre zvolené trvania úsilia. */
public final class VykonovaKrivka {

    /** Trvania v sekundách: 5 s šprint, 1 min anaeróbne, 5 min VO2max, 20 min a 1 h prah. */
    public static final int[] TRVANIA = {5, 15, 30, 60, 300, 600, 1200, 3600};

    private VykonovaKrivka() {
    }

    /** Najlepšie priemery v poradí TRVANIA; 0 = jazda bola kratšia alebo bez výkonu. */
    static int[] najlepsie(int[] vykon) {
        long[] sucty = new long[vykon.length + 1];
        for (int i = 0; i < vykon.length; i++) {
            sucty[i + 1] = sucty[i] + vykon[i];
        }
        int[] vysledok = new int[TRVANIA.length];
        for (int k = 0; k < TRVANIA.length; k++) {
            int okno = TRVANIA[k];
            long najviac = 0;
            for (int i = okno; i <= vykon.length; i++) {
                najviac = Math.max(najviac, sucty[i] - sucty[i - okno]);
            }
            vysledok[k] = (int) Math.round((double) najviac / okno);
        }
        return vysledok;
    }
}
