package sk.uniza.fri.cadence.vyhodnotenie;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import sk.uniza.fri.cadence.sezona.PrioritaPretekov;

/**
 * Predikcia kondície, únavy a formy podľa plánu: od dnešného stavu pokračujú rovnaké kĺzavé priemery ako v štatistikách
 * (CTL 42 dní, ATL 7 dní), len namiesto skutočnej záťaže sa použije plánovaná.
 */
public final class PredikciaFormy {

    /** Forma na štarte, pri ktorej býva cyklista odpočinutý a kondícia ešte neklesá. */
    static final double IDEAL_OD = 5;
    static final double IDEAL_DO = 25;

    private PredikciaFormy() {
    }

    /** Stav na konci dňa. */
    public record Bod(LocalDate datum, double ctl, double atl, double tsb, double tss) {
    }

    /** Hodnotenie formy na štarte vzhľadom na prioritu pretekov. */
    public enum Hodnotenie { UNAVENY, IDEALNA, PRILIS_ODPOCINUTY, BEZ_VYLADENIA }

    /**
     * @param ctlVcera   kondícia na konci včerajška
     * @param atlVcera   únava na konci včerajška
     * @param dnesnyTSS  odjazdená záťaž dneška spolu s tréningom, ktorý ešte dnes čaká
     * @param planTSS    plánovaná záťaž podľa dňa od zajtrajška
     * @param plnenie    podiel plánu, ktorý sa zvyčajne odjazdí (1 = presne podľa plánu)
     * @return body od dneška po koniec vrátane
     */
    static List<Bod> vypocitaj(double ctlVcera, double atlVcera, LocalDate dnes, double dnesnyTSS, Map<LocalDate, Double> planTSS,
                               double plnenie, LocalDate koniec) {
        List<Bod> body = new ArrayList<>();
        double ctl = ctlVcera;
        double atl = atlVcera;
        for (LocalDate d = dnes; !d.isAfter(koniec); d = d.plusDays(1)) {
            double tss = d.equals(dnes) ? dnesnyTSS : planTSS.getOrDefault(d, 0.0) * plnenie;
            ctl += (tss - ctl) / VyhodnotenieZatazeService.K_CTL;
            atl += (tss - atl) / VyhodnotenieZatazeService.K_ATL;
            body.add(new Bod(d, r(ctl), r(atl), r(ctl - atl), r(tss)));
        }
        return body;
    }

    /** Forma, s akou sa cyklista postaví na štart – stav na konci predošlého dňa, samotné preteky ju ešte nezaťažili. */
    static Bod naStarte(List<Bod> body, LocalDate denPretekov) {
        return body.stream().filter(b -> b.datum().equals(denPretekov.minusDays(1))).findFirst().orElse(null);
    }

    /** Na preteky C sa forma neladí; pri B stačí, ak cyklista nie je vyčerpaný. */
    static Hodnotenie hodnotenie(double tsb, PrioritaPretekov priorita) {
        if (priorita == PrioritaPretekov.C) {
            return Hodnotenie.BEZ_VYLADENIA;
        }
        double od = priorita == PrioritaPretekov.A ? IDEAL_OD : -5;
        if (tsb < od) {
            return Hodnotenie.UNAVENY;
        }
        return tsb > IDEAL_DO ? Hodnotenie.PRILIS_ODPOCINUTY : Hodnotenie.IDEALNA;
    }

    private static double r(double h) {
        return Math.round(h * 10) / 10.0;
    }
}
