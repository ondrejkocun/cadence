package sk.uniza.fri.cadence.plan;

import static org.assertj.core.api.Assertions.assertThat;

import com.garmin.fit.Decode;
import com.garmin.fit.FileIdMesg;
import com.garmin.fit.Intensity;
import com.garmin.fit.Mesg;
import com.garmin.fit.MesgNum;
import com.garmin.fit.Sport;
import com.garmin.fit.WktStepDuration;
import com.garmin.fit.WktStepTarget;
import com.garmin.fit.WorkoutMesg;
import com.garmin.fit.WorkoutStepMesg;
import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import sk.uniza.fri.cadence.plan.StrukturaTreningu.Blok;
import sk.uniza.fri.cadence.plan.StrukturaTreningu.Intervaly;
import sk.uniza.fri.cadence.plan.StrukturaTreningu.Usek;

/** Štruktúra tréningu a jej export pre Zwift (.zwo) a Garmin (.fit) – FIT sa overuje oficiálnym FIT SDK. */
class ExportTreninguTest {

    private static TreningovaJednotka jednotka(TypJednotky typ, String popis, int minut, double intenzita) {
        TreningoveObdobie o = new TreningoveObdobie(new TreningovyPlan(1L), TypObdobia.BUDOVANIE, LocalDate.of(2027, 1, 1),
            LocalDate.of(2027, 1, 31), null);
        return o.pridajJednotku(LocalDate.of(2027, 1, 12), typ, popis, minut, intenzita);
    }

    private static int spolu(List<Blok> bloky) {
        return bloky.stream().mapToInt(Blok::trvanieS).sum();
    }

    @Test
    void intervalyZPopisuAPlanovaneTrvanie() {
        List<Blok> bloky = StrukturaTreningu.zostav(jednotka(TypJednotky.INTERVALY, "Intervaly 4 × 8 min (sweet spot)", 90, 0.86));
        assertThat(spolu(bloky)).isEqualTo(90 * 60);
        Intervaly i = bloky.stream().filter(Intervaly.class::isInstance).map(Intervaly.class::cast).findFirst().orElseThrow();
        assertThat(i.pocet()).isEqualTo(4);
        assertThat(i.zataz().trvanieS()).isEqualTo(480);
        assertThat(i.zataz().vykonOd()).isEqualTo(0.90);
        assertThat(i.oddych().trvanieS()).isEqualTo(240);
        assertThat(((Usek) bloky.get(0)).druh()).isEqualTo(StrukturaTreningu.Druh.ROZCVICENIE);
        assertThat(((Usek) bloky.get(bloky.size() - 1)).druh()).isEqualTo(StrukturaTreningu.Druh.VYJAZDENIE);
    }

    @Test
    void kratkyTreningZnizPocetIntervalovAVytrvalostBezIntervalov() {
        List<Blok> vo2 = StrukturaTreningu.zostav(jednotka(TypJednotky.INTERVALY, "Intervaly 5 × 3 min (VO2max)", 35, 0.85));
        assertThat(spolu(vo2)).isEqualTo(35 * 60);
        Intervaly i = (Intervaly) vo2.stream().filter(Intervaly.class::isInstance).findFirst().orElseThrow();
        assertThat(i.pocet()).isEqualTo(4); // 5 × (3 + 3) min sa do 35 min s rozcvičením a vyjazdením nezmestí
        assertThat(i.zataz().vykonOd()).isEqualTo(1.15);

        List<Blok> z2 = StrukturaTreningu.zostav(jednotka(TypJednotky.VYTRVALOST, "Vytrvalostná jazda v Z2", 75, 0.65));
        assertThat(spolu(z2)).isEqualTo(75 * 60);
        assertThat(z2).noneMatch(Intervaly.class::isInstance).hasSize(3);
    }

    @Test
    void zwoJeXmlProZwift() throws Exception {
        List<Blok> bloky = StrukturaTreningu.zostav(jednotka(TypJednotky.INTERVALY, "Intervaly 3 × 10 min (prah)", 75, 0.88));
        String zwo = ExportTreningu.zwo("Prah <3 × 10> & \"úsilie\"", "popis", bloky, false);
        Document d = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(new ByteArrayInputStream(zwo.getBytes("UTF-8")));
        assertThat(d.getDocumentElement().getNodeName()).isEqualTo("workout_file");
        assertThat(d.getElementsByTagName("name").item(0).getTextContent()).isEqualTo("Prah <3 × 10> & \"úsilie\"");
        assertThat(d.getElementsByTagName("sportType").item(0).getTextContent()).isEqualTo("bike");
        Element intervaly = (Element) d.getElementsByTagName("IntervalsT").item(0);
        assertThat(intervaly.getAttribute("Repeat")).isEqualTo("3");
        assertThat(intervaly.getAttribute("OnDuration")).isEqualTo("600");
        assertThat(intervaly.getAttribute("OnPower")).isEqualTo("0.98");
        int sucet = 0;
        Node n = d.getElementsByTagName("workout").item(0).getFirstChild();
        for (; n != null; n = n.getNextSibling()) {
            if (n instanceof Element e) {
                sucet += e.hasAttribute("Repeat")
                    ? Integer.parseInt(e.getAttribute("Repeat")) * (Integer.parseInt(e.getAttribute("OnDuration")) + Integer.parseInt(e.getAttribute("OffDuration")))
                    : Integer.parseInt(e.getAttribute("Duration"));
            }
        }
        assertThat(sucet).isEqualTo(75 * 60);
    }

    @Test
    void fitJePlatnySuborTreninguPodlaFitSdk() throws Exception {
        List<Blok> bloky = StrukturaTreningu.zostav(jednotka(TypJednotky.INTERVALY, "Intervaly 4 × 8 min (sweet spot)", 90, 0.86));
        byte[] fit = ExportTreningu.fit("Intervals 4 × 8 min (sweet spot) – veľmi dlhý názov", bloky, true, Instant.parse("2027-01-10T08:00:00Z"));

        assertThat(new Decode().checkFileIntegrity(new ByteArrayInputStream(fit))).isTrue();
        List<Mesg> spravy = new ArrayList<>();
        new Decode().read(new ByteArrayInputStream(fit), spravy::add);

        FileIdMesg id = new FileIdMesg(spravy.stream().filter(m -> m.getNum() == MesgNum.FILE_ID).findFirst().orElseThrow());
        assertThat(id.getType()).isEqualTo(com.garmin.fit.File.WORKOUT);
        WorkoutMesg w = new WorkoutMesg(spravy.stream().filter(m -> m.getNum() == MesgNum.WORKOUT).findFirst().orElseThrow());
        assertThat(w.getSport()).isEqualTo(Sport.CYCLING);
        assertThat(w.getWktName()).startsWith("Intervals 4 × 8 min");
        List<WorkoutStepMesg> kroky = spravy.stream().filter(m -> m.getNum() == MesgNum.WORKOUT_STEP).map(WorkoutStepMesg::new).toList();
        assertThat(w.getNumValidSteps()).isEqualTo(kroky.size());
        assertThat(kroky).hasSize(7); // rozcvičenie, jazda, interval, oddych, opakovanie, jazda, vyjazdenie

        WorkoutStepMesg rozcvicenie = kroky.get(0);
        assertThat(rozcvicenie.getIntensity()).isEqualTo(Intensity.WARMUP);
        assertThat(rozcvicenie.getWktStepName()).isEqualTo("Warm-up");
        assertThat(rozcvicenie.getDurationType()).isEqualTo(WktStepDuration.TIME);
        assertThat(rozcvicenie.getDurationTime()).isEqualTo(600f);
        WorkoutStepMesg interval = kroky.get(2);
        assertThat(interval.getTargetType()).isEqualTo(WktStepTarget.POWER);
        assertThat(interval.getCustomTargetPowerLow()).isEqualTo(85L);
        assertThat(interval.getCustomTargetPowerHigh()).isEqualTo(95L);
        WorkoutStepMesg opakovanie = kroky.get(4);
        assertThat(opakovanie.getDurationType()).isEqualTo(WktStepDuration.REPEAT_UNTIL_STEPS_CMPLT);
        assertThat(opakovanie.getDurationStep()).isEqualTo(2L);
        assertThat(opakovanie.getRepeatSteps()).isEqualTo(4L);
        assertThat(kroky.get(6).getIntensity()).isEqualTo(Intensity.COOLDOWN);

        float cas = 0;
        for (WorkoutStepMesg k : kroky) {
            if (k.getDurationType() == WktStepDuration.TIME) {
                cas += k.getDurationTime();
            }
        }
        assertThat(cas + 3 * (kroky.get(2).getDurationTime() + kroky.get(3).getDurationTime())).isEqualTo(90 * 60f);
    }

    @Test
    void textNaPevnuDlzkuNeorezavaZnaky() {
        byte[] t = ExportTreningu.text("Rozcvičenie", 6);
        assertThat(new String(t, 0, 5, java.nio.charset.StandardCharsets.UTF_8)).isEqualTo("Rozcv");
        assertThat(t[5]).isZero();
        assertThat(ExportTreningu.text("ččč", 6)).containsExactly(0xC4 - 256, 0x8D - 256, 0xC4 - 256, 0x8D - 256, 0, 0);
    }
}
