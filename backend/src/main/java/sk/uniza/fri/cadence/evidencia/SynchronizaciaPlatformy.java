package sk.uniza.fri.cadence.evidencia;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sk.uniza.fri.cadence.profil.Platforma;
import sk.uniza.fri.cadence.profil.PrepojeniePlatformy;
import sk.uniza.fri.cadence.profil.PrepojeniePlatformyRepository;
import sk.uniza.fri.cadence.profil.ProfilService;
import sk.uniza.fri.cadence.spolocne.ExternaPlatformaException;
import sk.uniza.fri.cadence.spolocne.NeplatnaPoziadavkaException;
import sk.uniza.fri.cadence.spolocne.TokenSifrovanie;

/**
 * UC14 – stiahnutie nových aktivít (a pri Garmine denného pokojového tepu) z externej platformy.
 * Spúšťa ho cyklista tlačidlom aj plánovaná automatická synchronizácia. Obnovený token sa uloží aj vtedy,
 * keď sťahovanie zlyhá (Strava pri obnove vydáva nový obnovovací token).
 */
@Service
@Transactional(noRollbackFor = {NeplatnaPoziadavkaException.class, ExternaPlatformaException.class})
public class SynchronizaciaPlatformy {

    /** Prvá synchronizácia siaha 90 dní dozadu, ďalšie od poslednej s rezervou 2 dni (oneskorene nahraté aktivity). */
    static final int DNI_PRVEJ_SYNCHRONIZACIE = 90;

    public record Vysledok(ImportAktivit.Vysledok importu, boolean demo) {
    }

    private final Map<Platforma, ExternaPlatformaKlient> klienti;
    private final PrepojeniePlatformyRepository prepojenia;
    private final TokenSifrovanie sifrovanie;
    private final ImportAktivit importAktivit;
    private final ProfilService profil;
    private final VyhodnotenieAktivity vyhodnotenie;

    public SynchronizaciaPlatformy(Map<Platforma, ExternaPlatformaKlient> klienti, PrepojeniePlatformyRepository prepojenia,
                                   TokenSifrovanie sifrovanie, ImportAktivit importAktivit, ProfilService profil,
                                   VyhodnotenieAktivity vyhodnotenie) {
        this.klienti = klienti;
        this.prepojenia = prepojenia;
        this.sifrovanie = sifrovanie;
        this.importAktivit = importAktivit;
        this.profil = profil;
        this.vyhodnotenie = vyhodnotenie;
    }

    /** Platforma sa dá synchronizovať sťahovaním (nie ukážkový klient ani webhook). */
    public boolean stahujeSa(Platforma platforma) {
        ExternaPlatformaKlient k = klienti.get(platforma);
        return k != null && k.rezim() == ExternaPlatformaKlient.Rezim.STAHOVANIE;
    }

    public Vysledok synchronizuj(Long cyklistaId, Platforma platforma) {
        ExternaPlatformaKlient klient = klienti.get(platforma);
        PrepojeniePlatformy p = prepojenia.findByCyklistaIdAndPlatforma(cyklistaId, platforma)
            .filter(PrepojeniePlatformy::isAktivne)
            .orElseThrow(() -> new NeplatnaPoziadavkaException("Najprv prepojte účet " + platforma + " v profile."));
        if (klient == null) {
            throw new NeplatnaPoziadavkaException("Platforma " + platforma + " nie je na serveri nakonfigurovaná.");
        }
        if (klient.rezim() == ExternaPlatformaKlient.Rezim.PUSH) {
            return new Vysledok(new ImportAktivit.Vysledok(List.of(), 0), false);
        }
        OAuthToken token = klient.obnov(sifrovanie.desifruj(p.getRefreshTokenEnc()));
        p.obnovTokeny(sifrovanie.zasifruj(token.accessToken()), sifrovanie.zasifruj(token.refreshToken()));
        prepojenia.saveAndFlush(p);
        LocalDateTime od = p.getSynchronizovane() != null ? p.getSynchronizovane().minusDays(2)
            : LocalDateTime.now().minusDays(DNI_PRVEJ_SYNCHRONIZACIE);

        ImportAktivit.Vysledok v = importAktivit.importuj(cyklistaId, klient.stiahniAktivity(token, od));
        List<DennyTep> pokojove = klient.stiahniPokojovyTep(token, od);
        if (!pokojove.isEmpty()) {
            pokojove.forEach(t -> profil.zaznamenajPokojovyTep(cyklistaId, t.datum(), t.tep()));
            vyhodnotenie.aktualizujOdhadVykonnosti(cyklistaId);
        }
        p.synchronizovane(LocalDateTime.now());
        return new Vysledok(v, klient.jeDemo());
    }
}
