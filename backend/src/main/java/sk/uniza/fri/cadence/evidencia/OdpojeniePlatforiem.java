package sk.uniza.fri.cadence.evidencia;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import sk.uniza.fri.cadence.profil.Platforma;
import sk.uniza.fri.cadence.profil.PrepojeniePlatformy;
import sk.uniza.fri.cadence.spolocne.TokenSifrovanie;

/** Zrušenie prepojenia s platformou; prístup sa odvolá aj na strane platformy, ak je to možné. */
@Component
public class OdpojeniePlatforiem {

    private static final Logger LOG = LoggerFactory.getLogger(OdpojeniePlatforiem.class);
    private final Map<Platforma, ExternaPlatformaKlient> klienti;
    private final TokenSifrovanie sifrovanie;

    public OdpojeniePlatforiem(Map<Platforma, ExternaPlatformaKlient> klienti, TokenSifrovanie sifrovanie) {
        this.klienti = klienti;
        this.sifrovanie = sifrovanie;
    }

    public void odpoj(PrepojeniePlatformy p) {
        if (!p.isAktivne()) {
            return;
        }
        ExternaPlatformaKlient klient = klienti.get(p.getPlatforma());
        if (klient != null && !klient.jeDemo()) {
            try {
                klient.odhlas(klient.obnov(sifrovanie.desifruj(p.getRefreshTokenEnc())));
            } catch (RuntimeException e) {
                LOG.warn("Odvolanie prístupu na platforme {} zlyhalo: {}", p.getPlatforma(), e.getMessage());
            }
        }
        p.zrus();
    }
}
