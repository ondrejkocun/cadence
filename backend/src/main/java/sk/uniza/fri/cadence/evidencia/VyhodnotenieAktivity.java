package sk.uniza.fri.cadence.evidencia;

/**
 * Rozhranie, ktoré záznam tréningu používa na vyhodnotenie záťaže. Implementuje ho VyhodnotenieZatazeService
 * v balíčku Vyhodnotenie – závislosť tak smeruje len z Vyhodnotenia do Evidencie (inverzia závislosti, bez cyklu).
 */
public interface VyhodnotenieAktivity {

    /** Odhad TSS pred uložením – na zobrazenie pri kontrole údajov. */
    double odhadniTSS(Long cyklistaId, UdajeAktivity udaje, Integer rpe);

    /** Výpočet TSS, zmena stavu jednotky, aktualizácia štatistiky a prípadná úprava plánu (UC15, UC16). */
    VysledokVyhodnotenia vyhodnot(TreningovaAktivita aktivita);

    /** Po uložení nových tréningov: aktualizácia automaticky odhadovaných hodnôt výkonnostného profilu (FTP, max. tep). */
    void aktualizujOdhadVykonnosti(Long cyklistaId);

    /** Opätovné vyhodnotenie uloženej aktivity (napr. po doplnení RPE). */
    VysledokVyhodnotenia prehodnot(TreningovaAktivita aktivita);
}
