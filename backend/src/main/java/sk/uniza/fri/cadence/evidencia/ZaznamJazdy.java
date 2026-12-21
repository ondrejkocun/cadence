package sk.uniza.fri.cadence.evidencia;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** Sekundový priebeh aktivity oddelený od súhrnu, aby zoznamy tréningov nenačítavali veľké texty. */
@Entity
@Table(name = "zaznam_jazdy")
public class ZaznamJazdy {

    /** Viac bodov trasy na mape nevidno. */
    static final int MAX_BODOV_TRASY = 1500;

    @Id
    @Column(name = "aktivita_id")
    private Long aktivitaId;
    private String vykon;
    private String tep;
    private String trasa;
    private String krivka;

    protected ZaznamJazdy() {
    }

    ZaznamJazdy(Long aktivitaId, UdajeAktivity u) {
        this.aktivitaId = aktivitaId;
        this.vykon = text(u.vykonW());
        this.tep = text(u.tep());
        this.krivka = u.vykonW().length == 0 ? null : text(VykonovaKrivka.najlepsie(u.vykonW()));
        if (u.trasa().size() > 1) {
            int krok = Math.max(1, (int) Math.ceil(u.trasa().size() / (double) MAX_BODOV_TRASY));
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < u.trasa().size(); i++) {
                if (i % krok == 0 || i == u.trasa().size() - 1) {
                    s.append(s.isEmpty() ? "" : ";")
                        .append(String.format(Locale.ROOT, "%.5f,%.5f", u.trasa().get(i).sirka(), u.trasa().get(i).dlzka()));
                }
            }
            this.trasa = s.toString();
        }
    }

    static boolean maPriebeh(UdajeAktivity u) {
        return u.vykonW().length > 0 || u.tep().length > 0 || u.trasa().size() > 1;
    }

    private static String text(int[] hodnoty) {
        return hodnoty.length == 0 ? null : Arrays.stream(hodnoty).mapToObj(Integer::toString).collect(Collectors.joining(","));
    }

    static int[] cisla(String text) {
        return text == null || text.isEmpty() ? new int[0] : Arrays.stream(text.split(",")).mapToInt(Integer::parseInt).toArray();
    }

    public int[] getVykon() { return cisla(vykon); }
    public int[] getTep() { return cisla(tep); }

    public List<double[]> getTrasa() {
        List<double[]> body = new ArrayList<>();
        if (trasa != null) {
            for (String b : trasa.split(";")) {
                String[] s = b.split(",");
                body.add(new double[] {Double.parseDouble(s[0]), Double.parseDouble(s[1])});
            }
        }
        return body;
    }
}
