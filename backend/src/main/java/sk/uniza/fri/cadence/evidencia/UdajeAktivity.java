package sk.uniza.fri.cadence.evidencia;

import java.time.LocalDateTime;

/**
 * Nemenná prenosová štruktúra «dataType» – jednotný výstup troch spôsobov záznamu (manuálne, súbor, synchronizácia).
 * Priebehy výkonu a tepu sú vzorky po sekundách; ak sú prázdne, použijú sa súhrnné hodnoty npW a priemTep.
 */
public record UdajeAktivity(LocalDateTime zaciatok, int trvanieS, int vzdialenostM, int prevysenieM,
                            int[] vykonW, int[] tep, Integer npW, Integer priemTep, String externeId,
                            DruhSportu sport, String nazov, Integer maxTepSuhrn, java.util.List<Poloha> trasa) {

    /** Zemepisná poloha v stupňoch. */
    public record Poloha(double sirka, double dlzka) {
    }

    /** Cyklistická aktivita (súbor FIT/GPX, ručný záznam). */
    public UdajeAktivity(LocalDateTime zaciatok, int trvanieS, int vzdialenostM, int prevysenieM,
                         int[] vykonW, int[] tep, Integer npW, Integer priemTep, String externeId) {
        this(zaciatok, trvanieS, vzdialenostM, prevysenieM, vykonW, tep, npW, priemTep, externeId, DruhSportu.CYKLISTIKA, null, null, null);
    }

    public UdajeAktivity {
        if (zaciatok == null) {
            throw new IllegalArgumentException("Chýba čas začiatku aktivity.");
        }
        if (trvanieS <= 0) {
            throw new IllegalArgumentException("Trvanie aktivity musí byť kladné.");
        }
        vykonW = vykonW == null ? new int[0] : vykonW;
        tep = tep == null ? new int[0] : tep;
        trasa = trasa == null ? java.util.List.of() : trasa;
        sport = sport == null ? DruhSportu.CYKLISTIKA : sport;
        if (nazov != null && nazov.length() > 120) {
            nazov = nazov.substring(0, 120);
        }
    }

    /** Kópia s druhom športu a názvom z platformy; výkon sa pri iných športoch nepoužije (FTP je cyklistické). */
    public UdajeAktivity sport(DruhSportu druh, String nazovAktivity) {
        boolean bicykel = druh == null || druh == DruhSportu.CYKLISTIKA;
        return new UdajeAktivity(zaciatok, trvanieS, vzdialenostM, prevysenieM, bicykel ? vykonW : null, tep,
            bicykel ? npW : null, priemTep, externeId, druh, nazovAktivity, maxTepSuhrn, trasa);
    }

    public UdajeAktivity sTrasou(java.util.List<Poloha> body) {
        return new UdajeAktivity(zaciatok, trvanieS, vzdialenostM, prevysenieM, vykonW, tep, npW, priemTep, externeId, sport, nazov,
            maxTepSuhrn, body);
    }

    /** Kópia s maximálnym tepom zo súhrnu platformy (keď nie sú sekundové záznamy). */
    public UdajeAktivity sMaxTepom(Integer maxTep) {
        return new UdajeAktivity(zaciatok, trvanieS, vzdialenostM, prevysenieM, vykonW, tep, npW, priemTep, externeId, sport, nazov,
            maxTep != null && maxTep >= 60 && maxTep <= 230 ? maxTep : null, trasa);
    }

    /** Maximálny tep: najvyšší tep udržaný aspoň 5 sekúnd (ojedinelé výkyvy snímača sa ignorujú), inak hodnota zo súhrnu. */
    public Integer maximalnyTep() {
        Integer zoZaznamu = najvyssiUdrzany(tep, 5);
        return zoZaznamu != null ? zoZaznamu : maxTepSuhrn;
    }

    /** Najvyšší priemerný výkon za 20 minút – základ odhadu FTP (FTP ≈ 95 % tejto hodnoty). */
    public Integer najlepsich20Minut() {
        return najvyssiPriemer(vykonW, 1200);
    }

    /** Najvyšší 20-minútový priemerný tep jazdy – z neho sa odhaduje prahový tep (95 %, Friel). Pri iných športoch je prah iný. */
    public Integer najlepsich20MinTepu() {
        return sport == null || sport == DruhSportu.CYKLISTIKA ? najvyssiPriemer(tep, 1200) : null;
    }

    /** Najvyššia hodnota, ktorú záznam neprekročil smerom nadol počas celého okna (maximum z miním okien). */
    private static Integer najvyssiUdrzany(int[] hodnoty, int okno) {
        if (hodnoty.length < okno) {
            return null;
        }
        int najviac = 0;
        java.util.ArrayDeque<Integer> minima = new java.util.ArrayDeque<>(); // indexy s rastúcimi hodnotami
        for (int i = 0; i < hodnoty.length; i++) {
            while (!minima.isEmpty() && hodnoty[minima.peekLast()] >= hodnoty[i]) {
                minima.pollLast();
            }
            minima.addLast(i);
            if (minima.peekFirst() <= i - okno) {
                minima.pollFirst();
            }
            if (i >= okno - 1) {
                najviac = Math.max(najviac, hodnoty[minima.peekFirst()]);
            }
        }
        return najviac > 0 ? najviac : null;
    }

    private static Integer najvyssiPriemer(int[] hodnoty, int okno) {
        if (hodnoty.length < okno) {
            return null;
        }
        long sucet = 0;
        long najviac = 0;
        for (int i = 0; i < hodnoty.length; i++) {
            sucet += hodnoty[i];
            if (i >= okno) {
                sucet -= hodnoty[i - okno];
            }
            if (i >= okno - 1) {
                najviac = Math.max(najviac, sucet);
            }
        }
        int priemer = (int) Math.round((double) najviac / okno);
        return priemer > 0 ? priemer : null;
    }

    public static UdajeAktivity suhrn(LocalDateTime zaciatok, int trvanieS, int vzdialenostM, int prevysenieM,
                                      Integer npW, Integer priemTep, String externeId) {
        return new UdajeAktivity(zaciatok, trvanieS, vzdialenostM, prevysenieM, null, null, npW, priemTep, externeId);
    }

    /** Normalizovaný výkon: 30 s kĺzavý priemer, štvrtá mocnina, priemer, štvrtá odmocnina. */
    public Integer normalizovanyVykon() {
        if (npW != null) {
            return npW;
        }
        if (vykonW.length < 30) {
            return null;
        }
        double sucet = 0;
        double okno = 0;
        int pocet = 0;
        for (int i = 0; i < vykonW.length; i++) {
            okno += vykonW[i];
            if (i >= 30) {
                okno -= vykonW[i - 30];
            }
            if (i >= 29) {
                sucet += Math.pow(okno / 30.0, 4);
                pocet++;
            }
        }
        long np = Math.round(Math.pow(sucet / pocet, 0.25));
        return np > 0 ? (int) np : null;
    }

    public Integer priemernyTep() {
        if (priemTep != null) {
            return priemTep;
        }
        long sucet = 0;
        int pocet = 0;
        for (int t : tep) {
            if (t > 0) {
                sucet += t;
                pocet++;
            }
        }
        return pocet == 0 ? null : (int) Math.round((double) sucet / pocet);
    }
}
