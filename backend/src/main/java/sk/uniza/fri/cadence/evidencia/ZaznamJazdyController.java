package sk.uniza.fri.cadence.evidencia;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sk.uniza.fri.cadence.profil.VykonnostnyProfil;
import sk.uniza.fri.cadence.profil.VykonnostnyProfilRepository;
import sk.uniza.fri.cadence.spolocne.JwtSluzba;
import sk.uniza.fri.cadence.spolocne.NenajdeneException;

/** Detail jazdy (priebeh výkonu a tepu, čas v zónach, trasa) a výkonová krivka. */
@RestController
@Transactional
public class ZaznamJazdyController {

    /** Najviac bodov priebehu poslaných do prehliadača – graf je široký niekoľko stoviek pixelov. */
    private static final int MAX_BODOV = 600;
    private static final String[] ZONY_TEPU = {"Z1 Regenerácia", "Z2 Vytrvalosť", "Z3 Tempo", "Z4 Prah", "Z5 VO2max"};
    /** Dolné hranice tepových zón v podiele prahového tepu (Friel). */
    private static final double[] HRANICE_TEPU = {0, 0.81, 0.90, 0.94, 1.0};

    private final AktivitaRepository aktivity;
    private final ZaznamJazdyRepository zaznamy;
    private final ZaznamyJazd priebehy;
    private final VykonnostnyProfilRepository profily;

    public ZaznamJazdyController(AktivitaRepository aktivity, ZaznamJazdyRepository zaznamy, ZaznamyJazd priebehy,
                                 VykonnostnyProfilRepository profily) {
        this.aktivity = aktivity;
        this.zaznamy = zaznamy;
        this.priebehy = priebehy;
        this.profily = profily;
    }

    @GetMapping("/api/aktivity/{id}/zaznam")
    public ZaznamDTO zaznam(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        Long c = JwtSluzba.cyklistaId(jwt);
        TreningovaAktivita a = aktivity.findByIdAndCyklistaId(id, c).orElseThrow(() -> new NenajdeneException("Aktivita neexistuje."));
        Optional<ZaznamJazdy> zaznam = priebehy.najdi(a);
        if (zaznam.isEmpty()) {
            return new ZaznamDTO(false, 1, List.of(), List.of(), List.of(), List.of(), List.of());
        }
        int[] vykon = zaznam.get().getVykon();
        int[] tep = zaznam.get().getTep();
        int krok = Math.max(1, (int) Math.ceil(Math.max(vykon.length, tep.length) / (double) MAX_BODOV));
        Optional<VykonnostnyProfil> p = profily.findByCyklistaId(c);
        return new ZaznamDTO(true, krok, zriedene(vykon, krok), zriedene(tep, krok), zonyVykonu(vykon, p), zonyTepu(tep, p),
            zaznam.get().getTrasa());
    }

    /** Najlepšie výkony za posledných {@code dni} dní a za celú históriu. */
    @GetMapping("/api/statistiky/krivka")
    public List<BodKrivkyDTO> krivka(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "90") int dni) {
        LocalDate od = LocalDate.now().minusDays(Math.min(Math.max(dni, 1), 3650));
        List<ZaznamJazdyRepository.KrivkaJazdy> jazdy = zaznamy.krivky(JwtSluzba.cyklistaId(jwt));
        List<int[]> hodnoty = jazdy.stream().map(j -> ZaznamJazdy.cisla(j.getKrivka())).toList();
        List<BodKrivkyDTO> body = new ArrayList<>();
        for (int k = 0; k < VykonovaKrivka.TRVANIA.length; k++) {
            NajlepsiDTO obdobie = null;
            NajlepsiDTO celkovo = null;
            for (int i = 0; i < jazdy.size(); i++) {
                int w = k < hodnoty.get(i).length ? hodnoty.get(i)[k] : 0;
                LocalDate den = jazdy.get(i).getZaciatok().toLocalDate();
                if (w > 0 && (celkovo == null || w > celkovo.vykonW())) {
                    celkovo = new NajlepsiDTO(w, den, jazdy.get(i).getAktivitaId());
                }
                if (w > 0 && !den.isBefore(od) && (obdobie == null || w > obdobie.vykonW())) {
                    obdobie = new NajlepsiDTO(w, den, jazdy.get(i).getAktivitaId());
                }
            }
            if (celkovo != null) {
                body.add(new BodKrivkyDTO(VykonovaKrivka.TRVANIA[k], obdobie, celkovo));
            }
        }
        return body;
    }

    /** Priemery po {@code krok} sekundách. */
    static List<Integer> zriedene(int[] hodnoty, int krok) {
        List<Integer> body = new ArrayList<>();
        for (int i = 0; i < hodnoty.length; i += krok) {
            long sucet = 0;
            int koniec = Math.min(i + krok, hodnoty.length);
            for (int j = i; j < koniec; j++) {
                sucet += hodnoty[j];
            }
            body.add((int) Math.round((double) sucet / (koniec - i)));
        }
        return body;
    }

    private static List<ZonaDTO> zonyVykonu(int[] vykon, Optional<VykonnostnyProfil> p) {
        List<VykonnostnyProfil.Zona> zony = p.map(VykonnostnyProfil::vypocitajZony).orElse(List.of());
        return casVZonach(vykon, zony.stream().map(VykonnostnyProfil.Zona::nazov).toList(),
            zony.stream().map(VykonnostnyProfil.Zona::odW).toList(), false);
    }

    private static List<ZonaDTO> zonyTepu(int[] tep, Optional<VykonnostnyProfil> p) {
        Integer prah = p.map(VykonnostnyProfil::odhadPrahovehoTepu).orElse(null);
        return prah == null ? List.of() : casVZonach(tep, List.of(ZONY_TEPU),
            java.util.Arrays.stream(HRANICE_TEPU).mapToObj(h -> (int) Math.round(h * prah)).toList(), true);
    }

    /** Čas v zónach; nula pri tepe znamená výpadok snímača, pri výkone jazdu bez šliapania (patrí do Z1). */
    static List<ZonaDTO> casVZonach(int[] hodnoty, List<String> nazvy, List<Integer> od, boolean bezNul) {
        if (hodnoty.length == 0 || od.isEmpty()) {
            return List.of();
        }
        int[] sekundy = new int[od.size()];
        for (int h : hodnoty) {
            if (h == 0 && bezNul) {
                continue;
            }
            int z = od.size() - 1;
            while (z > 0 && h < od.get(z)) {
                z--;
            }
            sekundy[z]++;
        }
        List<ZonaDTO> zony = new ArrayList<>();
        for (int i = 0; i < sekundy.length; i++) {
            zony.add(new ZonaDTO(nazvy.get(i), od.get(i), i == sekundy.length - 1 ? null : od.get(i + 1) - 1, sekundy[i]));
        }
        return zony;
    }

    public record ZonaDTO(String nazov, int od, @com.fasterxml.jackson.annotation.JsonProperty("do") Integer doHodnoty, int sekundy) {
    }

    /** krokS = koľko sekúnd priemeruje jeden bod priebehu; trasa = dvojice šírka, dĺžka. */
    public record ZaznamDTO(boolean dostupny, int krokS, List<Integer> vykon, List<Integer> tep, List<ZonaDTO> zonyVykonu,
                            List<ZonaDTO> zonyTepu, List<double[]> trasa) {
    }

    public record NajlepsiDTO(int vykonW, LocalDate datum, Long aktivitaId) {
    }

    public record BodKrivkyDTO(int trvanieS, NajlepsiDTO obdobie, NajlepsiDTO celkovo) {
    }
}
