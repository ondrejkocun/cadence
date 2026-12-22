# Zmeny vo verziách

Verzie sa číslujú podľa [SemVer](https://semver.org/lang/sk/): `HLAVNÁ.VEDĽAJŠIA.OPRAVA`. Ako vydať verziu, je v README (Verzie).

## 1.1.1 – 2026-12-22

### Opravené
- Tlačidlo „Prepočítať od zajtra“ zapíše prepočet do histórie úprav plánu a nové tréningy prispôsobí aktuálnej forme.

## 1.1.0 – 2026-12-21

### Pridané
- Predikcia kondície a formy na deň pretekov podľa plánu.
- Choroba, zranenie a dovolenka: plán dni vynechá a zaradí postupný návrat.
- Ranný dotazník, ktorý pri zlom stave zľahčí dnešný tréning.
- Vlastné šablóny tréningov z úsekov a profil tréningu.
- Detail jazdy: priebeh výkonu a tepu, čas v zónach a trasa na mape.
- Výkonová krivka v štatistikách.
- Overenie e-mailu po registrácii a po zmene adresy.
- Pripomienky tréningov cez Web Push aj pri zavretej aplikácii.
- Režim trénera: pozvánka kódom, práva na čítanie alebo úpravy, plán zverenca.
- Šifrovaná kópia záloh mimo servera.
- Verzia aplikácie v menu a upozornenie, keď je na serveri novšia.

### Opravené
- Aplikácia sa otvorí offline už po prvej návšteve (predtým ostala prázdna).
- Údaje uložené na offline použitie sa pri odhlásení z prehliadača vymažú.

### Zmenené
- Zostavený server sa volá `cadence.jar`, bez čísla verzie v názve.

### Aktualizácia
- Databáza sa pri štarte upraví sama (migrácie V12 až V18). Pred aktualizáciou urobte zálohu.

## 1.0.0 – 2026-12-11

Prvá verzia: profil a ciele, sezóna a preteky, periodizovaný plán, evidencia tréningov (ručne, FIT/GPX, Strava, Garmin),
vyhodnotenie záťaže a pružná úprava plánu, kalendár, štatistiky, angličtina, správa účtu a produkčné nasadenie.
