package sk.uniza.fri.cadence.evidencia;

import java.util.List;

/** Prevzorkovanie nameraných hodnôt s časovou pečiatkou na pravidelný priebeh po 1 sekunde. */
final class Vzorky {

    private static final int MAX_MEDZERA_S = 10;

    private Vzorky() {
    }

    record Bod(long casS, int hodnota) {
    }

    static int[] poSekundach(List<Bod> body) {
        if (body.isEmpty()) {
            return new int[0];
        }
        long zaciatok = body.get(0).casS();
        long koniec = body.get(body.size() - 1).casS();
        int dlzka = (int) Math.min(koniec - zaciatok + 1, 24L * 3600);
        int[] vysledok = new int[Math.max(dlzka, 0)];
        for (int i = 0; i < body.size(); i++) {
            Bod b = body.get(i);
            long dalsi = i + 1 < body.size() ? body.get(i + 1).casS() : b.casS() + 1;
            long kon = Math.min(dalsi, b.casS() + MAX_MEDZERA_S);
            for (long t = b.casS(); t < kon; t++) {
                int idx = (int) (t - zaciatok);
                if (idx >= 0 && idx < vysledok.length) {
                    vysledok[idx] = b.hodnota();
                }
            }
        }
        return vysledok;
    }
}
