package sk.uniza.fri.cadence.evidencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import sk.uniza.fri.cadence.spolocne.Cas;

/** Import binárneho súboru FIT (UC13) – súbor sa skladá priamo v teste podľa špecifikácie FIT. */
class FitParserTest {

    private static final long START = 1_100_000_000L; // sekundy od epochy FIT (31. 12. 1989)
    private final FitParser parser = new FitParser();

    @Test
    void nacitaZaznamyASession() {
        byte[] fit = fit(600, true);
        UdajeAktivity u = parser.parsuj(fit);

        assertThat(u.zaciatok()).isEqualTo(Cas.miestny(Instant.ofEpochSecond(START + FitParser.FIT_EPOCHA)));
        assertThat(u.trvanieS()).isEqualTo(600);
        assertThat(u.vzdialenostM()).isEqualTo(5000);
        assertThat(u.trasa()).hasSize(599); // prvý záznam je bez signálu GPS
        assertThat(u.trasa().get(0).sirka()).isCloseTo(-45.0, org.assertj.core.api.Assertions.within(0.001));
        assertThat(u.trasa().get(0).dlzka()).isCloseTo(90.0, org.assertj.core.api.Assertions.within(0.001));
        assertThat(u.prevysenieM()).isEqualTo(42);
        assertThat(u.normalizovanyVykon()).isEqualTo(200);
        assertThat(u.priemernyTep()).isEqualTo(140);
    }

    @Test
    void bezSessionPouzijeZaznamy() {
        UdajeAktivity u = parser.parsuj(fit(300, false));
        assertThat(u.trvanieS()).isEqualTo(299);
        assertThat(u.vzdialenostM()).isEqualTo(299 * 8);
        assertThat(u.vykonW()).hasSize(300);
    }

    @Test
    void odmietneSuborKtoryNieJeFit() {
        assertThatThrownBy(() -> parser.parsuj("toto nie je FIT súbor".getBytes())).isInstanceOf(IllegalArgumentException.class);
    }

    /** Súbor FIT: definícia správy record (20), n záznamov po 1 s, voliteľne správa session (18). */
    static byte[] fit(int pocet, boolean session) {
        ByteArrayOutputStream d = new ByteArrayOutputStream();
        // definícia: lokálna 0, little-endian, globálna 20, polia timestamp(253), power(7), heart_rate(3), distance(5)
        d.writeBytes(new byte[] {0x40, 0, 0, 20, 0, 6, 0, 4, (byte) 0x85, 1, 4, (byte) 0x85, (byte) 253, 4, (byte) 0x86, 7, 2, (byte) 0x84, 3, 1, 2, 5, 4, (byte) 0x86});
        for (int i = 0; i < pocet; i++) {
            ByteBuffer b = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN);
            b.put((byte) 0).putInt(i == 0 ? 0x7FFFFFFF : -(1 << 29)).putInt(i == 0 ? 0x7FFFFFFF : 1 << 30).putInt((int) (START + i)).putShort((short) 200).put((byte) 140).putInt(i * 800);
            d.write(b.array(), 0, 20);
        }
        if (session) {
            // definícia: lokálna 1, globálna 18, polia start_time(2), total_timer_time(8), total_distance(9), total_ascent(22)
            d.writeBytes(new byte[] {0x41, 0, 0, 18, 0, 4, 2, 4, (byte) 0x86, 8, 4, (byte) 0x86, 9, 4, (byte) 0x86, 22, 2, (byte) 0x84});
            ByteBuffer b = ByteBuffer.allocate(15).order(ByteOrder.LITTLE_ENDIAN);
            b.put((byte) 1).putInt((int) START).putInt(pocet * 1000).putInt(500_000).putShort((short) 42);
            d.write(b.array(), 0, 15);
        }
        byte[] data = d.toByteArray();
        ByteBuffer subor = ByteBuffer.allocate(14 + data.length + 2).order(ByteOrder.LITTLE_ENDIAN);
        subor.put((byte) 14).put((byte) 0x20).putShort((short) 2132).putInt(data.length).put(".FIT".getBytes()).putShort((short) 0);
        subor.put(data).putShort((short) 0);
        return subor.array();
    }
}
