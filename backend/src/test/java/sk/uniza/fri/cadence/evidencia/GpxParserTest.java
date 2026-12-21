package sk.uniza.fri.cadence.evidencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** Import súboru GPX (UC13) vrátane rozšírení Garmin TrackPointExtension. */
class GpxParserTest {

    private final GpxParser parser = new GpxParser();

    private static String bod(double lat, double ele, String cas, int hr, int w) {
        return """
            <trkpt lat="%s" lon="18.74"><ele>%s</ele><time>%s</time>
              <extensions><power>%d</power><gpxtpx:TrackPointExtension><gpxtpx:hr>%d</gpxtpx:hr></gpxtpx:TrackPointExtension></extensions>
            </trkpt>""".formatted(lat, ele, cas, w, hr);
    }

    @Test
    void vzdialenostPrevysenieTepAVykon() {
        String gpx = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1" creator="test" xmlns="http://www.topografix.com/GPX/1/1"
                 xmlns:gpxtpx="http://www.garmin.com/xmlschemas/TrackPointExtension/v1">
              <trk><trkseg>
            """ + bod(49.20, 400, "2026-12-05T08:00:00Z", 130, 180) + bod(49.21, 410, "2026-12-05T08:05:00Z", 140, 200)
            + bod(49.22, 405, "2026-12-05T08:10:00Z", 150, 220) + "</trkseg></trk></gpx>";

        UdajeAktivity u = parser.parsuj(gpx.getBytes(StandardCharsets.UTF_8));

        assertThat(u.trvanieS()).isEqualTo(600);
        assertThat((double) u.vzdialenostM()).isCloseTo(2224, within(5.0));
        assertThat(u.prevysenieM()).isEqualTo(10);
        assertThat(u.priemernyTep()).isBetween(135, 145);
        assertThat(u.vykonW()).isNotEmpty();
        assertThat(u.trasa()).hasSize(3);
        assertThat(u.zaciatok().getHour()).isEqualTo(9); // 08:00 UTC = 09:00 v Bratislave (zimný čas)
    }

    @Test
    void odmietneDoctypeAPoskodenySubor() {
        String xxe = "<?xml version=\"1.0\"?><!DOCTYPE gpx [<!ENTITY x SYSTEM \"file:///etc/passwd\">]><gpx>&x;</gpx>";
        assertThatThrownBy(() -> parser.parsuj(xxe.getBytes())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> parser.parsuj("<gpx><trk>".getBytes())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void bezCasovNieJeAktivita() {
        String gpx = "<gpx><trk><trkseg><trkpt lat=\"49.2\" lon=\"18.7\"/><trkpt lat=\"49.3\" lon=\"18.7\"/></trkseg></trk></gpx>";
        assertThatThrownBy(() -> parser.parsuj(gpx.getBytes())).isInstanceOf(IllegalArgumentException.class);
    }
}
