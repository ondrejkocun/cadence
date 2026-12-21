package sk.uniza.fri.cadence.plan;

/** Prečo cyklista netrénuje; od druhu závisí dĺžka postupného návratu. */
public enum DruhNedostupnosti {
    CHOROBA, ZRANENIE, DOVOLENKA;

    /**
     * Počet dní ľahkého tréningu po výpadku. Po chorobe toľko, koľko trvala (3 – 10 dní), po zranení polovica (5 – 21 dní),
     * po dovolenke len ak trvala aspoň týždeň.
     */
    int dniNavratu(int dlzka) {
        return switch (this) {
            case CHOROBA -> Math.max(3, Math.min(10, dlzka));
            case ZRANENIE -> Math.max(5, Math.min(21, dlzka / 2));
            case DOVOLENKA -> dlzka >= 7 ? 3 : 0;
        };
    }

    String nazov() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
