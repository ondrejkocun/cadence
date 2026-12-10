package sk.uniza.fri.cadence.evidencia;

/** Vzorový súbor FIT pre integračný test (jazda z novembra 2024). */
public final class FitParserTestData {

    private FitParserTestData() {
    }

    public static byte[] fit() {
        return FitParserTest.fit(600, true);
    }
}
