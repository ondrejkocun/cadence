package sk.uniza.fri.cadence.evidencia;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;
import sk.uniza.fri.cadence.spolocne.Cas;

/**
 * Parser binárneho formátu FIT (Garmin, Wahoo, …). Číta definičné a dátové správy a z nich správy
 * record (20) – čas, výkon, tep, vzdialenosť, nadmorská výška – a session (18) – súhrn aktivity.
 */
@Component
public class FitParser implements ParserSuboru {

    /** Začiatok epochy FIT: 31. 12. 1989 00:00 UTC. */
    static final long FIT_EPOCHA = 631_065_600L;
    private static final int SPRAVA_SESSION = 18;
    private static final int SPRAVA_RECORD = 20;
    private static final int POLE_CAS = 253;

    @Override
    public boolean podporuje(String pripona) {
        return "fit".equalsIgnoreCase(pripona);
    }

    @Override
    public UdajeAktivity parsuj(byte[] data) {
        if (data.length < 14 || data[8] != '.' || data[9] != 'F' || data[10] != 'I' || data[11] != 'T') {
            throw new IllegalArgumentException("Súbor nie je platný súbor FIT.");
        }
        int hlavicka = data[0] & 0xFF;
        long dlzkaDat = u32(data, 4, false);
        int koniec = (int) Math.min(data.length, hlavicka + dlzkaDat);

        Definicia[] definicie = new Definicia[16];
        List<Vzorky.Bod> vykon = new ArrayList<>();
        List<Vzorky.Bod> tep = new ArrayList<>();
        List<UdajeAktivity.Poloha> trasa = new ArrayList<>();
        long prvyCas = -1;
        long poslednyCas = -1;
        long vzdialenostRecord = -1;
        double stupanie = 0;
        Double referencnaVyska = null;
        Long sessionStart = null;
        Long sessionTrvanieMs = null;
        Long sessionVzdialenostCm = null;
        Integer sessionStupanie = null;
        Integer sessionNp = null;
        Integer sessionTep = null;

        int pos = hlavicka;
        while (pos < koniec) {
            int h = data[pos++] & 0xFF;
            Definicia def;
            Long komprimovanyCas = null;
            if ((h & 0x80) != 0) {
                def = definicie[(h >> 5) & 0x03];
                int posun = h & 0x1F;
                long t = (poslednyCas & ~0x1FL) + posun;
                if (posun < (poslednyCas & 0x1F)) {
                    t += 0x20;
                }
                komprimovanyCas = t;
            } else if ((h & 0x40) != 0) {
                Definicia d = new Definicia();
                pos++; // rezervovaný bajt
                d.bigEndian = data[pos++] == 1;
                d.globalne = d.bigEndian ? ((data[pos] & 0xFF) << 8) | (data[pos + 1] & 0xFF) : (data[pos] & 0xFF) | ((data[pos + 1] & 0xFF) << 8);
                pos += 2;
                int pocet = data[pos++] & 0xFF;
                d.cisla = new int[pocet];
                d.velkosti = new int[pocet];
                for (int i = 0; i < pocet; i++) {
                    d.cisla[i] = data[pos] & 0xFF;
                    d.velkosti[i] = data[pos + 1] & 0xFF;
                    pos += 3;
                }
                if ((h & 0x20) != 0) {
                    int vyvojarske = data[pos++] & 0xFF;
                    for (int i = 0; i < vyvojarske; i++) {
                        d.vyvojarskaVelkost += data[pos + 1] & 0xFF;
                        pos += 3;
                    }
                }
                definicie[h & 0x0F] = d;
                continue;
            } else {
                def = definicie[h & 0x0F];
            }
            if (def == null) {
                throw new IllegalArgumentException("Poškodený súbor FIT – dátová správa bez definície.");
            }

            Long cas = komprimovanyCas;
            Integer p = null;
            Integer hr = null;
            Long vzd = null;
            Double vyska = null;
            Double sirka = null;
            Double dlzka = null;
            for (int i = 0; i < def.cisla.length; i++) {
                int velkost = def.velkosti[i];
                Long hodnota = velkost == 1 || velkost == 2 || velkost == 4 ? citaj(data, pos, velkost, def.bigEndian) : null;
                pos += velkost;
                if (hodnota == null) {
                    continue;
                }
                int pole = def.cisla[i];
                if (pole == POLE_CAS) {
                    cas = hodnota;
                    continue;
                }
                if (def.globalne == SPRAVA_RECORD) {
                    switch (pole) {
                        case 0 -> sirka = stupne(hodnota);
                        case 1 -> dlzka = stupne(hodnota);
                        case 7 -> p = hodnota.intValue();
                        case 3 -> hr = hodnota.intValue();
                        case 5 -> vzd = hodnota;
                        case 2 -> vyska = vyska == null ? hodnota / 5.0 - 500 : vyska;
                        case 78 -> vyska = hodnota / 5.0 - 500;
                        default -> { }
                    }
                } else if (def.globalne == SPRAVA_SESSION) {
                    switch (pole) {
                        case 2 -> sessionStart = hodnota;
                        case 8 -> sessionTrvanieMs = hodnota;
                        case 7 -> sessionTrvanieMs = sessionTrvanieMs == null ? hodnota : sessionTrvanieMs;
                        case 9 -> sessionVzdialenostCm = hodnota;
                        case 22 -> sessionStupanie = hodnota.intValue();
                        case 34 -> sessionNp = hodnota.intValue();
                        case 16 -> sessionTep = hodnota.intValue();
                        default -> { }
                    }
                }
            }
            pos += def.vyvojarskaVelkost;
            if (cas != null) {
                poslednyCas = cas;
            }
            if (def.globalne == SPRAVA_RECORD && cas != null) {
                if (prvyCas < 0) {
                    prvyCas = cas;
                }
                if (p != null) {
                    vykon.add(new Vzorky.Bod(cas, p));
                }
                if (hr != null) {
                    tep.add(new Vzorky.Bod(cas, hr));
                }
                if (sirka != null && dlzka != null) {
                    trasa.add(new UdajeAktivity.Poloha(sirka, dlzka));
                }
                if (vzd != null) {
                    vzdialenostRecord = vzd;
                }
                if (vyska != null) {
                    if (referencnaVyska == null || vyska < referencnaVyska) {
                        referencnaVyska = vyska;
                    } else if (vyska - referencnaVyska >= 3) {
                        stupanie += vyska - referencnaVyska;
                        referencnaVyska = vyska;
                    }
                }
            }
        }

        long start = sessionStart != null ? sessionStart : prvyCas;
        if (start < 0) {
            throw new IllegalArgumentException("Súbor FIT neobsahuje záznam aktivity.");
        }
        int trvanie = sessionTrvanieMs != null ? (int) (sessionTrvanieMs / 1000) : (int) (poslednyCas - prvyCas);
        int vzdialenost = sessionVzdialenostCm != null ? (int) (sessionVzdialenostCm / 100)
            : vzdialenostRecord >= 0 ? (int) (vzdialenostRecord / 100) : 0;
        int prevysenie = sessionStupanie != null ? sessionStupanie : (int) Math.round(stupanie);
        return new UdajeAktivity(Cas.miestny(Instant.ofEpochSecond(start + FIT_EPOCHA)), trvanie, vzdialenost, prevysenie,
            Vzorky.poSekundach(vykon), Vzorky.poSekundach(tep), vykon.isEmpty() ? sessionNp : null,
            tep.isEmpty() ? sessionTep : null, null).sTrasou(trasa);
    }

    /** Poloha vo FIT je sint32 v polkruhoch (180° = 2^31); 0x7FFFFFFF znamená bez signálu GPS. */
    private static Double stupne(long polkruhy) {
        return polkruhy == 0x7FFFFFFFL ? null : (int) polkruhy * (180.0 / 2_147_483_648.0);
    }

    /** Hodnota poľa alebo null, ak má neplatnú hodnotu podľa špecifikácie FIT (samé jednotky). */
    private static Long citaj(byte[] d, int pos, int velkost, boolean bigEndian) {
        long v;
        long neplatna;
        if (velkost == 1) {
            v = d[pos] & 0xFF;
            neplatna = 0xFF;
        } else if (velkost == 2) {
            v = bigEndian ? ((d[pos] & 0xFF) << 8) | (d[pos + 1] & 0xFF) : (d[pos] & 0xFF) | ((d[pos + 1] & 0xFF) << 8);
            neplatna = 0xFFFF;
        } else {
            v = u32(d, pos, bigEndian);
            neplatna = 0xFFFFFFFFL;
        }
        return v == neplatna ? null : v;
    }

    private static long u32(byte[] d, int pos, boolean bigEndian) {
        if (bigEndian) {
            return ((long) (d[pos] & 0xFF) << 24) | ((d[pos + 1] & 0xFF) << 16) | ((d[pos + 2] & 0xFF) << 8) | (d[pos + 3] & 0xFF);
        }
        return (d[pos] & 0xFF) | ((d[pos + 1] & 0xFF) << 8) | ((d[pos + 2] & 0xFF) << 16) | ((long) (d[pos + 3] & 0xFF) << 24);
    }

    private static final class Definicia {
        boolean bigEndian;
        int globalne;
        int[] cisla;
        int[] velkosti;
        int vyvojarskaVelkost;
    }
}
