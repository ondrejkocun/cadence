package sk.uniza.fri.cadence.profil;

/** Zmenilo sa FTP alebo tepové hodnoty cyklistu – záťaž tréningov treba prepočítať (TSS závisí od profilu). */
public record VykonnostZmenenaEvent(Long cyklistaId) {
}
