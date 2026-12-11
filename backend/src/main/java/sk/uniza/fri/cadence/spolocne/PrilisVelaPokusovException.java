package sk.uniza.fri.cadence.spolocne;

/** Prekročený limit pokusov (prihlásenie, registrácia, obnova hesla) – HTTP 429. */
public class PrilisVelaPokusovException extends RuntimeException {

    private final long minut;

    public PrilisVelaPokusovException(String sprava, long minut) {
        super(sprava + " Skúste to znova o " + minut + " min.");
        this.minut = minut;
    }

    public long getMinut() {
        return minut;
    }
}
