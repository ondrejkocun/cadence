package sk.uniza.fri.cadence.pripomienky;

import java.time.Instant;

/** Sprístupní balíčkové triedy integračným testom. */
public final class PushPristup {

    private PushPristup() {
    }

    public static int skontroluj(PripomienkyJob job, Instant teraz) {
        return job.skontroluj(teraz);
    }

    public static String verejnyKlucPrehliadaca() {
        return PushSifrovanie.do64(PushSifrovanie.bod((java.security.interfaces.ECPublicKey) PushSifrovanie.novyPar().getPublic()));
    }

    /** Push služba v teste odpovie zadaným stavom HTTP. */
    public static void odpovedaj(PushSluzba sluzba, int stav) {
        org.mockito.Mockito.doReturn(java.util.concurrent.CompletableFuture.completedFuture(stav)).when(sluzba).odosli(org.mockito.ArgumentMatchers.any());
    }
}
