package sk.uniza.fri.cadence.plan;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Formát iCalendar (RFC 5545) pre odber plánu. */
class IcalKalendarTest {

    @Test
    void udalostiEscapovanieAZalamovanie() {
        TreningoveObdobie o = new TreningoveObdobie(new TreningovyPlan(1L), TypObdobia.ZAKLADNE, LocalDate.of(2027, 1, 1),
            LocalDate.of(2027, 1, 31), null);
        TreningovaJednotka j = o.pridajJednotku(LocalDate.of(2027, 1, 12), TypJednotky.INTERVALY,
            "Intervaly 4 × 8 min; kadencia 95, regenerácia 4 min – " + "veľmi dlhý popis ".repeat(6), 60, 0.80);
        String ics = IcalKalendar.vytvor("Cadence – Raklo", List.of(j), List.of(),
            ZonedDateTime.of(2027, 1, 10, 8, 0, 0, 0, ZoneId.of("Europe/Bratislava")), false);

        assertThat(ics).startsWith("BEGIN:VCALENDAR\r\n").endsWith("END:VCALENDAR\r\n");
        assertThat(ics).contains("DTSTART;VALUE=DATE:20270112\r\n", "DTEND;VALUE=DATE:20270113\r\n", "DTSTAMP:20270110T070000Z\r\n",
            "SUMMARY:Intervaly · 60 min\r\n");
        String rozvinute = ics.replace("\r\n ", "");
        assertThat(rozvinute).contains("Intervaly 4 × 8 min\\; kadencia 95\\, regenerácia").contains("\\n60 min · IF 0\\,80 · 64 TSS\\nStav: naplánovaná");
        for (String riadok : ics.split("\r\n")) {
            assertThat(riadok.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(75);
        }
        assertThat(ics.replace("\r\n", "")).doesNotContain("\n");
    }

    @Test
    void anglickyOdber() {
        TreningoveObdobie o = new TreningoveObdobie(new TreningovyPlan(1L), TypObdobia.ZAKLADNE, LocalDate.of(2027, 1, 1),
            LocalDate.of(2027, 1, 31), null);
        TreningovaJednotka j = o.pridajJednotku(LocalDate.of(2027, 1, 12), TypJednotky.TEMPO, "Tempo 2 × 20 min v Z3", 90, 0.78);
        String ics = IcalKalendar.vytvor("Cadence", List.of(j), List.of(), ZonedDateTime.of(2027, 1, 10, 8, 0, 0, 0, ZoneId.of("UTC")), true)
            .replace("\r\n ", "");
        assertThat(ics).contains("SUMMARY:Tempo · 90 min", "Tempo 2 × 20 min in Z3\\n90 min · IF 0.78", "Status: planned");
    }
}
