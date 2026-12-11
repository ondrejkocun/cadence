package sk.uniza.fri.cadence.plan;

import java.io.ByteArrayOutputStream;
import java.io.StringWriter;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;
import sk.uniza.fri.cadence.plan.StrukturaTreningu.Blok;
import sk.uniza.fri.cadence.plan.StrukturaTreningu.Druh;
import sk.uniza.fri.cadence.plan.StrukturaTreningu.Intervaly;
import sk.uniza.fri.cadence.plan.StrukturaTreningu.Usek;

/**
 * Export štruktúrovaného tréningu: Zwift (.zwo, XML) a Garmin (.fit, súbor typu workout podľa FIT SDK). Výkon je
 * v podiele FTP, takže tréning sa prispôsobí FTP nastavenému v aplikácii alebo zariadení.
 */
public final class ExportTreningu {

    private ExportTreningu() {
    }

    // ---------------------------------------------------------------- Zwift (.zwo)

    public static String zwo(String nazov, String popis, List<Blok> bloky, boolean en) {
        try {
            StringWriter out = new StringWriter();
            XMLStreamWriter x = XMLOutputFactory.newFactory().createXMLStreamWriter(out);
            x.writeStartElement("workout_file");
            prvok(x, "author", "Cadence");
            prvok(x, "name", nazov);
            prvok(x, "description", popis);
            prvok(x, "sportType", "bike");
            x.writeEmptyElement("tags");
            x.writeStartElement("workout");
            for (Blok b : bloky) {
                if (b instanceof Intervaly i) {
                    x.writeEmptyElement("IntervalsT");
                    x.writeAttribute("Repeat", String.valueOf(i.pocet()));
                    x.writeAttribute("OnDuration", String.valueOf(i.zataz().trvanieS()));
                    x.writeAttribute("OffDuration", String.valueOf(i.oddych().trvanieS()));
                    x.writeAttribute("OnPower", podiel(i.zataz().vykonOd()));
                    x.writeAttribute("OffPower", podiel(i.oddych().vykonOd()));
                    if (i.zataz().kadencia() != null) {
                        x.writeAttribute("Cadence", String.valueOf(i.zataz().kadencia()));
                    }
                } else if (b instanceof Usek u) {
                    String prvok = switch (u.druh()) {
                        case ROZCVICENIE -> "Warmup";
                        case VYJAZDENIE -> "Cooldown";
                        default -> "SteadyState";
                    };
                    x.writeEmptyElement(prvok);
                    x.writeAttribute("Duration", String.valueOf(u.trvanieS()));
                    if ("SteadyState".equals(prvok)) {
                        x.writeAttribute("Power", podiel(u.vykonOd()));
                    } else {
                        x.writeAttribute("PowerLow", podiel(u.vykonOd()));
                        x.writeAttribute("PowerHigh", podiel(u.vykonDo()));
                    }
                }
            }
            x.writeEndElement();
            x.writeEndElement();
            x.close();
            return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" + out;
        } catch (XMLStreamException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void prvok(XMLStreamWriter x, String nazov, String text) throws XMLStreamException {
        x.writeStartElement(nazov);
        x.writeCharacters(text);
        x.writeEndElement();
    }

    private static String podiel(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    // ---------------------------------------------------------------- Garmin (.fit)

    /** Sekundy medzi epochou Unixu a epochou FIT (31. 12. 1989 00:00 UTC). */
    private static final long FIT_EPOCHA = 631_065_600L;
    private static final int NAZOV_TRENINGU = 40;
    private static final int NAZOV_KROKU = 16;
    private static final byte ENUM = 0x00;
    private static final byte UINT16 = (byte) 0x84;
    private static final byte UINT32 = (byte) 0x86;
    private static final byte UINT32Z = (byte) 0x8C;
    private static final byte STRING = 0x07;

    public static byte[] fit(String nazov, List<Blok> bloky, boolean en, Instant vytvorene) {
        List<Krok> kroky = new ArrayList<>();
        for (Blok b : bloky) {
            if (b instanceof Intervaly i) {
                int prvy = kroky.size();
                kroky.add(Krok.z(i.zataz(), en));
                kroky.add(Krok.z(i.oddych(), en));
                kroky.add(Krok.opakuj(prvy, i.pocet()));
            } else {
                kroky.add(Krok.z((Usek) b, en));
            }
        }

        ByteArrayOutputStream d = new ByteArrayOutputStream();
        // file_id (0): type = workout (5), manufacturer = development (255)
        definicia(d, 0, 0, new int[][] {{0, 1, ENUM}, {1, 2, UINT16}, {2, 2, UINT16}, {3, 4, UINT32Z}, {4, 4, UINT32}});
        ByteBuffer b = data(0, 13);
        b.put((byte) 5).putShort((short) 255).putShort((short) 0).putInt(1).putInt((int) (vytvorene.getEpochSecond() - FIT_EPOCHA));
        d.writeBytes(b.array());
        // workout (26): wkt_name, sport = cycling (2), num_valid_steps
        definicia(d, 1, 26, new int[][] {{8, NAZOV_TRENINGU, STRING}, {4, 1, ENUM}, {6, 2, UINT16}});
        b = data(1, NAZOV_TRENINGU + 3);
        b.put(text(nazov, NAZOV_TRENINGU)).put((byte) 2).putShort((short) kroky.size());
        d.writeBytes(b.array());
        // workout_step (27)
        definicia(d, 2, 27, new int[][] {{254, 2, UINT16}, {0, NAZOV_KROKU, STRING}, {1, 1, ENUM}, {2, 4, UINT32}, {3, 1, ENUM},
            {4, 4, UINT32}, {5, 4, UINT32}, {6, 4, UINT32}, {7, 1, ENUM}});
        for (int i = 0; i < kroky.size(); i++) {
            Krok k = kroky.get(i);
            b = data(2, 2 + NAZOV_KROKU + 1 + 4 + 1 + 4 + 4 + 4 + 1);
            b.putShort((short) i).put(text(k.nazov(), NAZOV_KROKU)).put((byte) k.typTrvania()).putInt((int) k.hodnotaTrvania())
                .put((byte) k.typCiela()).putInt((int) k.hodnotaCiela()).putInt((int) k.od()).putInt((int) k.po()).put((byte) k.intenzita());
            d.writeBytes(b.array());
        }

        byte[] telo = d.toByteArray();
        ByteBuffer hlavicka = ByteBuffer.allocate(14).order(ByteOrder.LITTLE_ENDIAN);
        hlavicka.put((byte) 14).put((byte) 0x20).putShort((short) 2132).putInt(telo.length).put(".FIT".getBytes(StandardCharsets.US_ASCII));
        hlavicka.putShort((short) crc(hlavicka.array(), 0, 12, 0));
        ByteBuffer subor = ByteBuffer.allocate(14 + telo.length + 2).order(ByteOrder.LITTLE_ENDIAN);
        subor.put(hlavicka.array()).put(telo);
        subor.putShort((short) crc(subor.array(), 0, 14 + telo.length, 0));
        return subor.array();
    }

    /** Krok tréningu vo FIT; neplatné (nepoužité) hodnoty podľa FIT SDK sú 0xFF a 0xFFFFFFFF. */
    private record Krok(String nazov, int typTrvania, long hodnotaTrvania, int typCiela, long hodnotaCiela, long od, long po, int intenzita) {

        static final long NEPLATNE = 0xFFFFFFFFL;

        static Krok z(Usek u, boolean en) {
            String nazov = switch (u.druh()) {
                case ROZCVICENIE -> en ? "Warm-up" : "Rozcvičenie";
                case JAZDA -> en ? "Endurance" : "Vytrvalosť";
                case ZATAZ -> en ? "Interval" : "Interval";
                case ODDYCH -> en ? "Recovery" : "Oddych";
                case VYJAZDENIE -> en ? "Cool-down" : "Vyjazdenie";
            };
            int intenzita = switch (u.druh()) {
                case ROZCVICENIE -> 2;
                case VYJAZDENIE -> 3;
                case ODDYCH -> 1;
                default -> 0;
            };
            long od = Math.round(Math.min(u.vykonOd(), u.vykonDo()) * 100);
            long po = Math.round(Math.max(u.vykonOd(), u.vykonDo()) * 100);
            if (od == po) { // pásmo ±5 % FTP okolo cieľa
                od -= 5;
                po += 5;
            }
            // trvanie = čas v ms (0), cieľ = výkon (4) s vlastným rozsahom v % FTP (hodnota 0 = vlastný rozsah)
            return new Krok(nazov, 0, u.trvanieS() * 1000L, 4, 0, od, po, intenzita);
        }

        /** Opakovanie krokov od {@code prvy} (repeat_until_steps_cmplt), spolu {@code pocet}-krát. */
        static Krok opakuj(int prvy, int pocet) {
            return new Krok("", 6, prvy, 0xFF, pocet, NEPLATNE, NEPLATNE, 0xFF);
        }
    }

    private static void definicia(ByteArrayOutputStream d, int lokalna, int globalna, int[][] polia) {
        d.write(0x40 | lokalna);
        d.write(0);
        d.write(0); // little-endian
        d.write(globalna & 0xFF);
        d.write(globalna >> 8);
        d.write(polia.length);
        for (int[] p : polia) {
            d.write(p[0]);
            d.write(p[1]);
            d.write(p[2]);
        }
    }

    private static ByteBuffer data(int lokalna, int velkost) {
        return ByteBuffer.allocate(1 + velkost).order(ByteOrder.LITTLE_ENDIAN).put((byte) lokalna);
    }

    /** Text v UTF-8 doplnený nulami na pevnú dĺžku; neorezáva uprostred znaku a vždy končí nulou. */
    static byte[] text(String s, int dlzka) {
        byte[] vysledok = new byte[dlzka];
        int pos = 0;
        for (int i = 0; i < s.length(); ) {
            int kod = s.codePointAt(i);
            byte[] znak = new String(Character.toChars(kod)).getBytes(StandardCharsets.UTF_8);
            if (pos + znak.length > dlzka - 1) {
                break;
            }
            System.arraycopy(znak, 0, vysledok, pos, znak.length);
            pos += znak.length;
            i += Character.charCount(kod);
        }
        return vysledok;
    }

    private static final int[] CRC_TABULKA = {0x0000, 0xCC01, 0xD801, 0x1400, 0xF001, 0x3C00, 0x2800, 0xE401,
        0xA001, 0x6C00, 0x7800, 0xB401, 0x5000, 0x9C01, 0x8801, 0x4400};

    /** CRC-16 podľa FIT SDK. */
    static int crc(byte[] data, int od, int po, int crc) {
        for (int i = od; i < po; i++) {
            int bajt = data[i] & 0xFF;
            int tmp = CRC_TABULKA[crc & 0xF];
            crc = (crc >> 4) & 0x0FFF;
            crc = crc ^ tmp ^ CRC_TABULKA[bajt & 0xF];
            tmp = CRC_TABULKA[crc & 0xF];
            crc = (crc >> 4) & 0x0FFF;
            crc = crc ^ tmp ^ CRC_TABULKA[(bajt >> 4) & 0xF];
        }
        return crc;
    }
}
