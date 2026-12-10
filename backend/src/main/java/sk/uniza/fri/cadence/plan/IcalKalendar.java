package sk.uniza.fri.cadence.plan;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import sk.uniza.fri.cadence.sezona.Preteky;

/** Plán a preteky vo formáte iCalendar (RFC 5545) – celodenné udalosti pre Google, Apple alebo Outlook kalendár. */
public final class IcalKalendar {

    private static final DateTimeFormatter DEN = DateTimeFormatter.BASIC_ISO_DATE;
    private static final DateTimeFormatter CAS_UTC = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");
    private static final Locale SK = Locale.forLanguageTag("sk");

    private IcalKalendar() {
    }

    public static String vytvor(String nazov, List<TreningovaJednotka> jednotky, List<Preteky> preteky, ZonedDateTime teraz) {
        StringBuilder sb = new StringBuilder();
        riadok(sb, "BEGIN:VCALENDAR");
        riadok(sb, "VERSION:2.0");
        riadok(sb, "PRODID:-//Cadence//Treningovy plan//SK");
        riadok(sb, "CALSCALE:GREGORIAN");
        riadok(sb, "METHOD:PUBLISH");
        riadok(sb, "X-WR-CALNAME:" + text(nazov));
        riadok(sb, "X-PUBLISHED-TTL:PT3H");
        String stamp = teraz.withZoneSameInstant(ZoneOffset.UTC).format(CAS_UTC);
        for (TreningovaJednotka j : jednotky) {
            String popis = String.format(SK, "%s%n%d min · IF %.2f · %.0f TSS%nStav: %s", j.getPopis(), j.getPlanovaneTrvanieMin(),
                j.getIntenzitaIF(), j.getPlanovanyTSS(), stav(j.getStav()));
            udalost(sb, "jednotka-" + j.getId() + "@cadence", stamp, j.getDatum(), typ(j.getTyp()) + " · " + j.getPlanovaneTrvanieMin() + " min",
                popis, j.getStav() == StavJednotky.VYNECHANA ? "CANCELLED" : "CONFIRMED");
        }
        for (Preteky p : preteky) {
            String popis = p.getDisciplina() + (p.getDlzkaKm() != null ? String.format(SK, " · %.0f km", p.getDlzkaKm()) : "")
                + " · priorita " + p.getPriorita();
            udalost(sb, "preteky-" + p.getId() + "@cadence", stamp, p.getDatum(), "🏁 " + p.getNazov(), popis, "CONFIRMED");
        }
        riadok(sb, "END:VCALENDAR");
        return sb.toString();
    }

    private static void udalost(StringBuilder sb, String uid, String stamp, LocalDate den, String nazov, String popis, String stav) {
        riadok(sb, "BEGIN:VEVENT");
        riadok(sb, "UID:" + uid);
        riadok(sb, "DTSTAMP:" + stamp);
        riadok(sb, "DTSTART;VALUE=DATE:" + den.format(DEN));
        riadok(sb, "DTEND;VALUE=DATE:" + den.plusDays(1).format(DEN));
        riadok(sb, "SUMMARY:" + text(nazov));
        riadok(sb, "DESCRIPTION:" + text(popis));
        riadok(sb, "STATUS:" + stav);
        riadok(sb, "TRANSP:TRANSPARENT");
        riadok(sb, "END:VEVENT");
    }

    static String stav(StavJednotky s) {
        return switch (s) {
            case NAPLANOVANA -> "naplánovaná";
            case UPRAVENA -> "upravená podľa záťaže";
            case ABSOLVOVANA, VYHODNOTENA -> "absolvovaná";
            case CIASTOCNE -> "čiastočne absolvovaná";
            case VYNECHANA -> "vynechaná";
            case ZRUSENA -> "zrušená";
        };
    }

    static String typ(TypJednotky t) {
        return switch (t) {
            case VYTRVALOST -> "Vytrvalosť";
            case DLHA_JAZDA -> "Dlhá jazda";
            case TEMPO -> "Tempo";
            case INTERVALY -> "Intervaly";
            case SILA -> "Sila";
            case REGENERACIA -> "Regenerácia";
            case AKTIVACIA -> "Aktivácia";
            case PRETEKY -> "Preteky";
        };
    }

    /** Escapovanie textu podľa RFC 5545 (spätná lomka, bodkočiarka, čiarka, nový riadok). */
    static String text(String s) {
        return s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\r\n", "\\n").replace("\n", "\\n");
    }

    /** Riadok ukončený CRLF, zalomený po 75 bajtoch UTF-8 (pokračovanie začína medzerou), bez rozdelenia znaku. */
    static void riadok(StringBuilder sb, String r) {
        int bajty = 0;
        int i = 0;
        while (i < r.length()) {
            int kod = r.codePointAt(i);
            int dlzka = new String(Character.toChars(kod)).getBytes(StandardCharsets.UTF_8).length;
            if (bajty + dlzka > 75) {
                sb.append("\r\n ");
                bajty = 1;
            }
            sb.appendCodePoint(kod);
            bajty += dlzka;
            i += Character.charCount(kod);
        }
        sb.append("\r\n");
    }
}
