package sk.uniza.fri.cadence.evidencia;

import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Ukladanie sekundových priebehov aktivít zo súborov a platforiem. */
@Service
@Transactional
public class ZaznamyJazd {

    private static final Logger LOG = LoggerFactory.getLogger(ZaznamyJazd.class);

    private final ZaznamJazdyRepository zaznamy;
    private final UloziskoSuborov ulozisko;
    private final List<ParserSuboru> parsery;

    public ZaznamyJazd(ZaznamJazdyRepository zaznamy, UloziskoSuborov ulozisko, List<ParserSuboru> parsery) {
        this.zaznamy = zaznamy;
        this.ulozisko = ulozisko;
        this.parsery = parsery;
    }

    /** Uloží priebeh, ak ho údaje obsahujú a aktivita ho ešte nemá (aktivita už musí mať id). */
    public void uloz(TreningovaAktivita a, UdajeAktivity u) {
        if (ZaznamJazdy.maPriebeh(u) && !zaznamy.existsById(a.getId())) {
            zaznamy.save(new ZaznamJazdy(a.getId(), u));
        }
    }

    /** Priebeh aktivity; pri aktivitách zo súboru sa v prípade potreby doplní z uloženého originálu. */
    public Optional<ZaznamJazdy> najdi(TreningovaAktivita a) {
        Optional<ZaznamJazdy> z = zaznamy.findById(a.getId());
        if (z.isPresent() || a.getSubor() == null) {
            return z;
        }
        ulozZoSuboru(a);
        return zaznamy.findById(a.getId());
    }

    public void ulozZoSuboru(TreningovaAktivita a) {
        if (a.getSubor() == null) {
            return;
        }
        String pripona = a.getSubor().substring(a.getSubor().lastIndexOf('.') + 1);
        try {
            byte[] data = ulozisko.nacitaj(a.getSubor());
            parsery.stream().filter(p -> p.podporuje(pripona)).findFirst().ifPresent(p -> uloz(a, p.parsuj(data)));
        } catch (java.io.IOException | IllegalArgumentException e) { // súhrn tréningu ostáva použiteľný aj bez priebehu
            LOG.warn("Priebeh aktivity {} sa nepodarilo načítať zo súboru: {}", a.getId(), e.getMessage());
        }
    }
}
