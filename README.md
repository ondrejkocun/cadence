# Cadence – implementácia

Webová aplikácia na plánovanie cyklistickej sezóny pre amatérskych cyklistov.

| Vrstva | Technológia (podľa kap. 7 – architektúra) |
|---|---|
| Webový klient (SPA, PWA) | React 19 + TypeScript, Vite, vlastné SVG grafy |
| Aplikačný server | Java 17, Spring Boot 3.5 (Web, Data JPA, Security, Validation) |
| Databáza | PostgreSQL 16, schéma cez migrácie Flyway |
| Komunikácia | REST/JSON, autentifikácia tokenom JWT (HS256), heslá BCrypt |
| Externé platformy | Strava API v3, Garmin Activity API (OAuth 2.0); bez kľúčov sa použije ukážkový klient |

## Spustenie

### Najjednoduchšie – Docker

```powershell
docker compose up --build
```

Aplikácia beží na <http://localhost:8080>. Databáza aj nahraté súbory sa ukladajú do zväzkov Dockeru.
Nová databáza od nuly: `docker compose down -v`.

### Vývoj

Potrebné: JDK 17, Node.js 20+ a Docker (pre databázu a testy).

```powershell
docker compose up -d db
```

```powershell
cd frontend; npm install; npm run build
```

```powershell
cd backend; .\mvnw.cmd spring-boot:run
```

`npm run build` zostaví klienta do `backend/src/main/resources/static`, takže ho servíruje priamo Spring Boot.
Pri vývoji klienta je pohodlnejšie `npm run dev` (Vite na <http://localhost:5173>, požiadavky na `/api`
sa presmerujú na server na porte 8080).

### Ukážkový účet

Pri prvom štarte (ak `DEMO_DATA` nie je `false`) sa vytvorí účet s pripravenou sezónou:

- e-mail: `demo@cadence.sk`
- heslo: `cadence-demo`

Obsahuje 5 pretekov (dvoje s prioritou A), potvrdený plán, osem týždňov zaznamenaných tréningov a prepojenie
na Stravu v ukážkovom režime. Dátumy sa počítajú od dňa prvého spustenia, takže ukážka je vždy aktuálna.
V časti **Tréningy → Synchronizácia** sa dajú „stiahnuť“ dve vzorové jazdy z predošlých dní, ktoré sa
automaticky spárujú s plánom a vyhodnotia.

### Testy

```powershell
cd backend; .\mvnw.cmd test          # server (vyžaduje bežiaci Docker)
cd frontend; npm test               # webový klient: Vitest
cd frontend; npm run e2e            # end-to-end v prehliadači proti bežiacemu serveru (http://localhost:8080)
```

- **Server – jednotkové:** algoritmus periodizácie, prechody stavov tréningovej jednotky, výpočet TSS, CTL, ATL
  a TSB, parsery FIT a GPX (aj ochrana pred XXE), klienti Stravy a Garminu, produkčná konfigurácia.
- **Server – integračné:** nad skutočným PostgreSQL v Testcontainers – hlavný scenár (registrácia → profil →
  sezóna a preteky → plán → import FIT → štatistiky), webhook Garminu, úpravy v kalendári, odber kalendára
  a správa účtu (odhlásenie, zmena hesla, obnova hesla, limit prihlásení, export a zmazanie údajov).
- **Webový klient (Vitest):** formáty dátumov a čísel, preklady rozhrania aj textov zo servera, obrazovka
  prihlásenia so zabudnutým heslom.
- **End-to-end (Playwright):** registrácia → plán sezóny → kalendár → angličtina → zmazanie účtu, obnova hesla
  bez prihlásenia a režim trénera (kód → plán zverenca → odobratie prístupu). Testy si vytvoria vlastné účty a zmažú ich. Prvýkrát treba `npx playwright install chromium`.

**CI:** `.github/workflows/ci.yml` po každom pushi a pull requeste spustí testy servera, kontrolu prekladov, typov
a testy klienta, end-to-end testy proti spustenej aplikácii a zostavenie Docker obrazu.

### Verzie

Aplikácia má jedno číslo verzie podľa [SemVer](https://semver.org/lang/sk/) (nekompatibilná zmena . nová funkcia . oprava).
Vidno ho v menu vedľa odhlásenia a vracia ho `GET /api/verzia` spolu s commitom a časom zostavenia. Zmeny sú
v [CHANGELOG.md](CHANGELOG.md). Keď sa server aktualizuje, otvorená aplikácia ponúkne obnovenie stránky.

```powershell
cd frontend
npm run verzia -- 1.2.0    # prepíše pom.xml, package.json aj package-lock.json a pripraví záznam v CHANGELOG.md
npm run verzia             # kontrola zhody (spúšťa ju aj CI)
```

Po doplnení zmien a commite sa verzia vydá značkou: `git tag v1.2.0` a `git push origin v1.2.0`. Workflow `vydanie.yml`
overí, že značka zodpovedá kódu, a vytvorí vydanie na GitHube. Commit sa do produkčného obrazu zapíše cez premennú
`COMMIT`, napr. `COMMIT=$(git rev-parse --short HEAD) docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --build`.

### Produkcia (HTTPS)

`docker-compose.prod.yml` spustí Caddy (reverse proxy s automatickým certifikátom Let's Encrypt, HSTS a limitom veľkosti
požiadaviek, súbor `deploy/Caddyfile`; CSP posiela aplikácia), aplikáciu v profile `prod` a PostgreSQL vo vnútornej sieti bez
prístupu zvonka. Navonok sú otvorené len porty 80 a 443.

```bash
cp .env.prod.example .env.prod      # doplniť DOMENA, JWT_SECRET, TOKEN_KEY, DB_PASSWORD (openssl rand -base64 48)
docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --build
```

V profile `prod` sa server nespustí, kým nie sú splnené tieto podmienky:
- `JWT_SECRET` a `TOKEN_KEY` sú nastavené, majú aspoň 32 znakov, sú rôzne a nie sú to vývojové kľúče z repozitára;
- heslo databázy má aspoň 12 znakov a nie je predvolené;
- ukážkový účet aj ukážkový klient platforiem sú vypnuté;
- `OAUTH_REDIRECT` a `VEREJNA_ADRESA` začínajú na `https://`.

Vývojový `docker-compose.yml` sprístupní databázu aj aplikáciu len na `127.0.0.1`.

#### Zálohy a obnova

Služba `zaloha` v `docker-compose.prod.yml` raz denne uloží databázu (`pg_dump`) a nahraté súbory FIT/GPX
do priečinka `zalohy/` vedľa compose súboru a zálohy staršie ako 14 dní zmaže (`ZALOHA_DNI`).

```bash
# ručná záloha hneď
docker compose -f docker-compose.prod.yml --env-file .env.prod run --rm -e ZALOHA_JEDNORAZOVO=1 zaloha
# obnova databázy zo zálohy (prepíše aktuálne údaje)
docker compose -f docker-compose.prod.yml --env-file .env.prod exec -T db \
  pg_restore -U cadence -d cadence_db --clean --if-exists --no-owner < zalohy/databaza-2026-12-11_0300.dump
# obnova nahratých súborov
docker compose -f docker-compose.prod.yml --env-file .env.prod run --rm -v "$PWD/zalohy:/zalohy" --entrypoint sh app \
  -c 'tar -xzf /zalohy/subory-2026-12-11_0300.tar.gz -C /data'
```

**Kópia mimo servera.** Služba `zaloha-mimo` každú hodinu skopíruje nové zálohy cez [rclone](https://rclone.org) do
úložiska podľa výberu (S3, SFTP, WebDAV, Google Drive…). Obsah aj názvy súborov sa šifrujú ešte na serveri. Kópie staršie
ako 30 dní (`ZALOHA_MIMO_DNI`) sa mažú, len ak je v cieli čerstvá záloha. Bez nastaveného cieľa je služba vypnutá.

1. Pripojte úložisko a pomenujte ho napríklad `ciel` (prihlasovacie údaje ostanú v priečinku `rclone/`, ktorý sa necommituje):
   `docker compose -f docker-compose.prod.yml --env-file .env.prod run --rm --entrypoint rclone zaloha-mimo config`
2. V `.env.prod` nastavte `ZALOHA_CIEL=ciel:cadence` a `ZALOHA_HESLO` (aspoň 16 znakov).
3. **`ZALOHA_HESLO` a `TOKEN_KEY` si uložte aj mimo servera.** Bez hesla sa kópie nedajú rozšifrovať, bez `TOKEN_KEY`
   treba po obnove znova prepojiť platformy.

```bash
# spustenie po nastavení a okamžitá skúška
docker compose -f docker-compose.prod.yml --env-file .env.prod up -d zaloha-mimo
docker compose -f docker-compose.prod.yml --env-file .env.prod run --rm zaloha-mimo raz
# stiahnutie záloh z úložiska do priečinka obnova/ (napr. na novom serveri)
docker compose -f docker-compose.prod.yml --env-file .env.prod run --rm -v "$PWD/obnova:/obnova" zaloha-mimo stiahni
```

Ak sa kópia nepodarí viac ako 26 hodín, `docker compose ps` ukáže službu ako `unhealthy`.

#### Monitoring

- `https://<doména>/zdravie` vracia `{"status":"UP"}`, keď beží aplikácia aj databáza – vhodné pre externý
  monitoring dostupnosti (UptimeRobot, Uptime Kuma). Docker podľa neho označí kontajner ako
  nezdravý (`docker compose ps`) a Caddy sa spustí až po štarte zdravej aplikácie.
- Metriky pre Prometheus (`/actuator/prometheus`: požiadavky, chyby, odozva, JVM, databázový pool) sú na porte
  8081 len vo vnútornej sieti Dockeru – navonok nie sú dostupné.
- Logy sú v produkcii štruktúrované (JSON, Elastic Common Schema): `docker compose logs app`, prípadne zber
  do Loki/Elasticsearch.

## Konfigurácia (premenné prostredia)

| Premenná | Predvolená hodnota | Význam |
|---|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | `jdbc:postgresql://localhost:5432/cadence_db`, `cadence`, `cadence` | databáza |
| `JWT_SECRET` | vývojový kľúč | podpis tokenov – **v produkcii zmeniť** |
| `TOKEN_KEY` | vývojový kľúč | šifrovanie tokenov Strava/Garmin (AES-GCM) – **v produkcii zmeniť** |
| `ULOZISKO` | `./data/subory` | originály nahratých súborov FIT/GPX |
| `DEMO_DATA` | `true` | vytvorenie ukážkového účtu |
| `STRAVA_CLIENT_ID`, `STRAVA_CLIENT_SECRET` | – | skutočné napojenie na Stravu |
| `GARMIN_CLIENT_ID`, `GARMIN_CLIENT_SECRET` | – | skutočné napojenie na Garmin Connect |
| `GARMIN_REZIM` | `push` | `push` = Garmin posiela aktivity na webhook (Starter), `pull` = sťahovanie (Enterprise) |
| `GARMIN_PUSH_SECRET` | – | tajný segment adresy webhooku; prázdne = webhook vypnutý |
| `OAUTH_REDIRECT` | `http://localhost:8080/` | návratová adresa po autorizácii |
| `AUTO_SYNC_HODINY` | `3` | automatická synchronizácia Stravy po N hodinách (0 = vypnutá) |

Premenné sa dajú zapísať aj do súboru `.env` v priečinku `cadence-app` (vzor je v `.env.example`). Načíta ho backend
spustený cez Maven aj `docker compose`. Súbor `.env` je v `.gitignore`.

## Napojenie na Stravu a Garmin Connect

Bez kľúčov beží **ukážkový klient**: po prepojení vráti dve vzorové jazdy, takže sa dá predviesť celý tok
(prepojenie → synchronizácia → spárovanie s plánom → vyhodnotenie → úprava plánu).

### Strava (synchronizácia tlačidlom aj automaticky)

1. Na https://www.strava.com/settings/api vytvorte aplikáciu. **Authorization Callback Domain** = `localhost`.
2. Do `.env` zapíšte `STRAVA_CLIENT_ID` a `STRAVA_CLIENT_SECRET` a reštartujte backend.
3. V aplikácii: **Profil → Prepojiť (Strava)**. Na Strave ponechajte povolené „Zobraziť údaje o vašich aktivitách“.
4. **Tréningy → Synchronizovať** stiahne pri prvej synchronizácii jazdy za posledných 90 dní (aby sa dala hneď vypočítať kondícia CTL), ďalej len od poslednej synchronizácie.

Čo sa číta: zoznam aktivít (`/athlete/activities`, po 100 na stranu) a pri jazdách s wattmetrom alebo pulzomerom
sekundové záznamy (`/activities/{id}/streams`). Z nich sa NP a TSS počítajú rovnako ako z FIT súboru.
Importujú sa aj iné športy: **beh**, **posilňovňa** (WeightTraining, Workout, Crossfit…) a **ostatné** (chôdza,
turistika…). Započítajú sa do záťaže (CTL, ATL, forma) – TSS sa im počíta z priemerného tepu, inak z predpokladanej
intenzity športu. S plánom sa párujú len jazdy a do najazdených kilometrov sa rátajú len jazdy. Duplicity sa rozpoznajú podľa id Stravy, podľa obsahu záznamu aj podľa času (pozri nižšie „Strava aj Garmin naraz“).

Obmedzenia:
- Nová aplikácia na Strave má limit 1 športovca (dá sa zvýšiť na 10).
- Limit je 100 čítaní za 15 minút, preto sa sekundové záznamy stiahnu najviac pre 30 jázd naraz. Pri prekročení
  aplikácia zobrazí hlásenie, že treba chvíľu počkať.
- Od roku 2026 Strava pre vývojárov vyžaduje predplatné Strava na účte, ktorý aplikáciu vytvára.

### Garmin Connect (automaticky cez webhook)

Garmin API je dostupné len pre aplikácie schválené v **Garmin Connect Developer Program**. Úroveň Starter podporuje
iba push: Garmin po uložení jazdy sám pošle údaje na adresu servera.

1. Po schválení zapíšte do `.env` `GARMIN_CLIENT_ID`, `GARMIN_CLIENT_SECRET` a dlhý náhodný `GARMIN_PUSH_SECRET`.
2. Server musí byť dostupný z internetu cez HTTPS. Na lokálne skúšanie stačí tunel, napr.
   `cloudflared tunnel --url http://localhost:8080` alebo `ngrok http 8080`.
3. V portáli Garmin nastavte endpoint pre **Activity Details** (a **Activities**, **Deregistrations**) na
   `https://<verejna-adresa>/api/garmin/push/<GARMIN_PUSH_SECRET>`.
4. V aplikácii: **Profil → Prepojiť (Garmin Connect)**. Prihlásenie prebieha cez OAuth 2.0 s PKCE.
   Server si uloží Garmin userId, podľa ktorého potom priraďuje prichádzajúce jazdy.
5. Každá nová jazda sa po synchronizácii hodiniek naimportuje, spáruje s plánom a vyhodnotí bez kliknutia.

Pri úrovni Enterprise nastavte `GARMIN_REZIM=pull`; potom funguje tlačidlo **Synchronizovať** ako pri Strave.
Ak používateľ zruší prístup priamo v Garmin Connect, Garmin pošle *deregistration* a prepojenie sa deaktivuje.

> Garmin API sa nedá vyskúšať bez schváleného prístupu. Formát notifikácií je preto overený testami podľa verejného
> popisu Activity API (`GarminKlientTest`, `CelyTokIntegracnyTest`). Po získaní prístupu odporúčame porovnať názvy
> polí so skutočnou notifikáciou. Celé telo notifikácie sa vypíše do logu
> pri `LOGGING_LEVEL_SK_UNIZA_FRI_CADENCE_EVIDENCIA=DEBUG`.

### Strava aj Garmin naraz

Ak sú prepojené obe platformy (Garmin navyše často posiela jazdy aj na Stravu), ten istý tréning príde dvakrát
a s rozdielnymi číslami: Strava ráta čas v pohybe, Garmin celkový čas, vzdialenosť sa mierne líši. Aplikácia ho preto
rozpozná podľa času: ak sa začiatky líšia najviac o 10 minút a záznamy sa prekrývajú aspoň z polovice kratšieho
z nich, ide o ten istý tréning (dva tréningy naraz sa absolvovať nedajú). Uloží sa ten, ktorý prišiel skôr, druhý sa
započíta medzi „preskočené duplicity“. To isté platí pri importe súboru FIT/GPX a ručnom zázname.

### Pružná úprava plánu po tréningu

Po každom novom tréningu (aj synchronizovanom behu či posilňovni) sa porovná skutočná záťaž za posledných 7 dní
s plánovanou a intenzita jednotiek na najbližších 7 dní sa nastaví od pôvodnej hodnoty (úpravy sa nesčítavajú):
o viac ako 20 % nad plánom → ľahšie úmerne prebytku (najviac −15 %), forma TSB pod −30 → −15 %, o viac ako 20 % pod
plánom a TSB nad −10 → mierne náročnejšie (najviac +8 %), inak pôvodný plán. Náročné jednotky sa menia naplno, ľahké
polovičným krokom, regenerácia sa nesťažuje, preteky a aktivácia sa nemenia. Rovnako sa plán prispôsobí po nočnej
kontrole vynechaných jednotiek. Staršie tréningy (import histórie) plán nemenia.

### Odhad výkonnostného profilu

Z tréningov sa ukladá najvyšší tep udržaný 5 s, najlepší 20-minútový priemerný výkon a pri jazdách aj najlepší
20-minútový priemerný tep. Odhad (karta v Profile, `GET/POST /api/profil/odhad`):

| Hodnota | Odhad | Zdroj |
|---|---|---|
| FTP | 95 % najlepších 20 min výkonu za 90 dní | jazdy s wattmetrom |
| Prahový tep | 95 % najvyššieho 20-min priemeru tepu za 90 dní (Friel) | jazdy so snímačom tepu |
| Max. tep | najvyšší tep udržaný 5 s za 12 mesiacov | všetky športy |
| Pokojový tep | medián denných hodnôt za 14 dní | denné súhrny Garmin Connect |

Hodnoty zvolené z odhadu (alebo prázdne) sa po každom importe aktualizujú samé; ručne prepísaná hodnota ostáva,
kým cyklista znova nezvolí odhad. Po zmene profilu sa prepočíta TSS tréningov za rok a s ním CTL/ATL/TSB.
TSS bez wattmetra (hrTSS) počíta s prahovým tepom; ak chýba, s 90 % max. tepu. Pri behu, posilňovni a iných
športoch má prednosť RPE, ktoré sa dá k synchronizovanému tréningu doplniť v histórii (`PUT /api/aktivity/{id}/rpe`).

### Presun vynechaného tréningu a história úprav

Nočná kontrola označí neodjazdené jednotky ako vynechané. Vynechaný kľúčový tréning (intervaly, tempo, sila, dlhá
jazda) presunie namiesto najbližšej ľahkej jednotky (vytrvalosť, regenerácia) do 4 dní, ak je pred ňou aj po nej deň bez
náročného tréningu a do 2 dní nie sú preteky; trvanie sa prispôsobí časovej dostupnosti dňa. Každá zmena plánu –
prispôsobenie intenzity, presun vynechaného, ručný presun (aj ťahaním v kalendári) a obnovenie – sa zapíše s dôvodom
do histórie (`GET /api/plan/upravy`, stránka Plán). Kalendár ukazuje v poslednom stĺpci plánovaný a skutočný TSS týždňa.

### Úprava a mazanie v kalendári

Kliknutím na položku v kalendári sa dá opraviť chyba. Naplánovaný tréning možno upraviť (typ, trvanie, intenzita, popis)
alebo zrušiť; vynechaný odstrániť. Zmena sa zapíše do histórie úprav a plnenie plánu sa prepočíta. Absolvovaný
tréning možno upraviť (čas, šport, trvanie, vzdialenosť, výkon, tep, RPE) alebo zmazať. Po zmazaní sa spárovaná
jednotka vráti do stavu bez záznamu (v minulosti ako vynechaná, inak znova naplánovaná) a od dňa tréningu sa prepočíta
kondícia, únava, forma a odhad profilu. Nadchádzajúce tréningy sa potom pružne prispôsobia novej záťaži. Pri zmene dňa
sa tréning odpojí od pôvodnej jednotky a spáruje s voľnou jednotkou nového dňa. Zmazaná synchronizovaná aktivita
sa zapamätá (`zmazana_aktivita`), takže ju ďalšia synchronizácia nevráti späť.

Pridanie, úprava alebo odstránenie pretekov (aj zmena termínov sezóny) prepočíta potvrdený plán od zajtra. Vzniknú nové
tréningové obdobia s ladením formy na A a B preteky, deň pretekov, aktivácia deň pred nimi a regenerácia deň po nich.
Prepočet sa zapíše do histórie úprav plánu (`PREPOCET` s dôvodom, napr. „pridané preteky …“). Potom sa prepočíta plnenie
plánu a nové tréningy sa pružne prispôsobia aktuálnej forme. Kalendár sa obnoví a ukáže hlásenie. Budúce preteky sa dajú
presunúť aj potiahnutím na iný deň sezóny (`PUT /api/sezony/preteky/{id}/presun`), rovnako ako tréningy; plán sa
prepočíta podľa nového termínu.

### Choroba, zranenie a dovolenka

V kalendári (**Choroba / voľno**) sa zapíšu dni bez tréningu. Plán v nich tréningy vynechá, preteky ponechá. Potom
nasleduje postupný návrat: po chorobe 3 – 10 dní, po zranení 5 – 21 dní a po dovolenke dlhšej ako týždeň 3 dni len ľahkých
jázd, ktorých trvanie rastie od 60 % po 90 %. Skrátenie alebo zrušenie výpadku tréningy do plánu vráti. Tréningy vynechané
počas výpadku sa nepočítajú ako nesplnený plán. Výpadky zohľadní každý ďalší prepočet plánu aj predikcia formy.

### Ranný dotazník

Na Prehľade cyklista ráno ohodnotí spánok, energiu, svaly a náladu (1 – 5). Zo skóre vyjde pripravenosť: dobrá, znížená
(pod 50 bodov alebo vyčerpanie či silná bolesť svalov) alebo nízka (pod 30). Náročný dnešný tréning sa zľahčí na 90 % alebo
80 % intenzity, ľahký o polovicu menej. Preteky sa nemenia. Úprava sa počíta od pôvodnej intenzity, takže zmena odpovede ju
nahradí. Rozhoduje prísnejšia z úprav podľa stavu a podľa záťaže za 7 dní.

### Detail jazdy a výkonová krivka

Z importovaného súboru aj zo synchronizácie sa uloží sekundový priebeh výkonu a tepu a trasa (`zaznam_jazdy`). Detail jazdy
v histórii tréningov a v kalendári ukazuje graf, čas vo výkonových (Coggan) a tepových (Friel) zónach a trasu. Mapový podklad
z OpenStreetMap sa načíta až po kliknutí, aby sa poloha jázd neposielala tretej strane bez vedomia cyklistu.
Výkonová krivka v štatistikách porovnáva najlepší priemerný výkon za 5 s až 1 h vo zvolenom období s celou históriou.

### Režim trénera

Cyklista v profile vytvorí jednorazový kód (platí 7 dní) a pošle ho trénerovi; tréner ho zadá vo svojom účte. Cyklista určí,
či tréner smie plán len čítať alebo aj upravovať, a prístup môže kedykoľvek zrušiť. Tréner má v profile zoznam zverencov
s kondíciou, formou a plnením plánu a jedným kliknutím otvorí ich plán. Klient potom posiela hlavičku `X-Cyklista` a
`FilterTrenera` po overení vzťahu vymení v požiadavke cyklistu. Povolené sú len vymenované cesty: profil, účet, prepojenia,
oznámenia ani tajná adresa kalendára medzi nimi nie sú a preteky, tréningy či dotazník mení len cyklista. Zmeny trénera sú
v histórii úprav s jeho menom. Do plánu zverenca vkladá tréner svoje šablóny tréningov.

### Vlastné šablóny tréningov

V Tréningovom pláne si cyklista poskladá tréning z rozcvičenia, ustálenej jazdy, intervalov a vyjazdenia (trvanie a výkon
v % FTP). IF a TSS sa vypočítajú z normalizovaného výkonu úsekov. Tlačidlom **+ Tréning** v kalendári sa šablóna vloží na
zvolený deň, kde nahradí naplánovaný tréning alebo sa pridá k nemu. Vlastný tréning sa exportuje pre Zwift aj Garmin so
svojimi úsekmi a prepočet plánu ho zachová; ustúpi len pretekom a výpadku. Detail každého tréningu ukazuje jeho profil.

### Týždenné zobrazenie, pripomienky a porovnanie sezón

- **Kalendár** má prepínač **Mesiac / Týždeň**. Týždeň je zoznam dní s celým popisom tréningov, stavom a TSS. Na úzkej
  obrazovke (mobil) je predvolený a voľba sa pamätá v prehliadači. Presun tréningu robíte na mobile cez jeho detail.
- **Pripomienky tréningov** (Profil → Pripomienky tréningov): oznámenie prehliadača s dnešnými naplánovanými
  tréningmi v zvolenom čase, najviac raz za deň. Cez **Web Push** ho posiela server, takže príde aj pri zavretej
  aplikácii (Chrome, Edge, Firefox, Safari; na iPhone treba aplikáciu najprv pridať na plochu). Vyžaduje HTTPS alebo
  localhost. Kľúč VAPID si server vytvorí sám a uloží šifrovaný, obsah oznámenia je šifrovaný pre prehliadač (RFC 8291).
  Ak prehliadač push nepodporuje, oznámenie príde len pri otvorenej aplikácii, prípadne pri najbližšom otvorení
  v ten deň. Kliknutie na oznámenie otvorí kalendár. Ak prehliadač oznámenia nepovolí (zablokované alebo
  zamietnuté), pripomienky sa dajú zapnúť aj tak a pripomienka sa ukáže ako hlásenie priamo v aplikácii.
- **Predikcia formy** (Štatistiky): kondícia, únava a forma pokračujú od dneška podľa plánovanej záťaže a pri každých
  pretekoch je forma ráno pred štartom. Ak cyklista plní plán na menej ako 95 %, ukáže sa aj hodnota pri doterajšom
  plnení (`GET /api/statistiky/predikcia`).
- **Porovnanie sezón** (Štatistiky): kumulatívne hodiny, kilometre alebo TSS podľa týždňa sezóny. Sezóny s rôznym
  začiatkom sa tak dajú porovnať týždeň po týždni. Tabuľka ukazuje súčty, počet tréningov a pretekov a pri
  prebiehajúcej sezóne aj hodnotu starších sezón k rovnakému týždňu (`GET /api/statistiky/sezony`).

### Export tréningu pre Zwift a Garmin

V detaile naplánovaného tréningu sú tlačidlá **Zwift (.zwo)** a **Garmin (.fit)**
(`GET /api/plan/jednotky/{id}/export?format=zwo|fit`). Štruktúru zostaví `StrukturaTreningu`:

- rozcvičenie, vytrvalostná jazda, intervaly s oddychom a vyjazdenie;
- intervaly sa čítajú z popisu („4 × 8 min“), ich výkon z druhu tréningu (sweet spot 90 %, prah 98 %, VO2max 115 %
  FTP…);
- ak plán jednotku pružne upravil, výkon sa zmení v rovnakom pomere;
- súčet úsekov sa rovná plánovanému trvaniu.

Výkon je v % FTP, takže sa prispôsobí FTP v Zwifte alebo v zariadení. Súbor FIT (typ *workout*) sa v testoch
overuje oficiálnym FIT SDK od Garminu. Kam súbory skopírovať:

- súbor `.zwo` do `Documents/Zwift/Workouts/<ID>`;
- súbor `.fit` cez USB do `Garmin/NewFiles`, prípadne ho importujte v Garmin Connect.

Názov a popis tréningu sú v jazyku rozhrania. Rovnako aj odber kalendára: adresa vytvorená v anglickom rozhraní
má `?jazyk=en`.

### Účet, prihlásenie a súkromie

- **Obmedzenie pokusov:** po 5 neúspešných prihláseniach na jeden e-mail (alebo 30 z jednej adresy) za 15 minút
  server ďalšie pokusy odmietne (HTTP 429 s hlavičkou `Retry-After`). Registrácie sú obmedzené na 10 za hodinu
  z jednej adresy. Limity sa dajú zmeniť v `cadence.limity.*`.
- **Odhlásenie naozaj platí:** token nesie identifikátor a verziu prihlásenia. Odhlásenie token zneplatní na serveri,
  zmena hesla a „Odhlásiť zo všetkých zariadení“ zvýšia verziu – staršie tokeny prestanú platiť. Platnosť tokenu je
  8 hodín (`JWT_PLATNOST_HODIN`).
- **Overenie e-mailu:** po registrácii a po zmene e-mailu príde odkaz platný 7 dní. Overenie nič neblokuje – neoverený
  účet vidí len výzvu s možnosťou poslať odkaz znova. Bez nastaveného SMTP sa e-mail neposiela a výzva sa nezobrazí;
  výpadok SMTP registráciu nezdrží ani nezhodí.
- **Zmena e-mailu a hesla** v profile (vyžaduje súčasné heslo).
- **Zabudnuté heslo:** odkaz na obnovu (platí 1 hodinu, jednorazový) príde e-mailom. Server SMTP sa nastaví
  premennými `MAIL_HOST`, `MAIL_PORT`, `MAIL_USER`, `MAIL_PASSWORD`, `MAIL_FROM` a adresa aplikácie `VEREJNA_ADRESA`.
  Bez pošty sa pri vývoji odkaz vypíše do logu servera; v produkcii je obnova bez pošty vypnutá.
- **GDPR:** v profile si cyklista stiahne všetky svoje údaje (JSON, bez hesla a prístupových tokenov) alebo zmaže účet –
  zruší sa prepojenie so Stravou a Garminom, zmažú sa nahraté súbory a všetky záznamy v databáze. Stránka
  `#/sukromie` so zásadami ochrany osobných údajov je dostupná aj bez prihlásenia; **pred verejným spustením doplňte
  prevádzkovateľa** v `frontend/src/stranky/Sukromie.tsx`.

### Bezpečnosť

Prehľad ochrany (kontrolované v kóde a pokryté testami):

- **Prístup k údajom:** každá operácia s ID (sezóna, preteky, plán, jednotka, aktivita, cieľ) hľadá záznam spolu
  s ID prihláseného cyklistu. Cudzí záznam vráti 404.
- **Heslá:**
  - hashované cez BCrypt;
  - prihlásenie, registrácia a obnova hesla majú limity pokusov;
  - overenie súčasného hesla (zmena hesla či e-mailu, zmazanie účtu) sa po 5 chybách za 15 minút zablokuje.
- **Tokeny:**
  - JWT s platnosťou 8 h a možnosťou zneplatnenia;
  - tokeny Stravy a Garminu sú v databáze šifrované (AES-GCM);
  - odkaz na obnovu hesla aj token odberu kalendára sú uložené len ako odtlačok.
- **OAuth so Stravou a Garminom:** parameter `state` je viazaný na cyklistu a platformu, jednorazový a s PKCE.
  Webhook Garminu je chránený tajným segmentom cesty, ktorý sa porovnáva v konštantnom čase.
- **Nahrávanie súborov:**
  - FIT a GPX do 25 MB, GPX parser bez externých entít (XXE);
  - dočasný súbor patrí len cyklistovi, ktorý ho nahral;
  - nepotvrdené súbory sa po dni zmažú;
  - cesta k súboru sa skladá len z overeného tokenu (bez path traversal).
- **Prehliadač:** server posiela `Content-Security-Policy` (len vlastné skripty, bez vložených), `X-Frame-Options: DENY`
  a `Referrer-Policy`. Caddy pridáva HSTS. End-to-end testy overujú, že CSP nič v aplikácii neblokuje.
- **Prevádzka:**
  - kontajner beží pod neprivilegovaným používateľom;
  - databáza a metriky nie sú dostupné zvonka;
  - produkčný profil odmietne štart s vývojovými kľúčmi;
  - `npm audit` je bez nálezov.

Odporúčania pred ostrým nasadením:

- pravidelne aktualizovať závislosti (napr. Dependabot);
- nastaviť kópiu záloh mimo servera (`ZALOHA_CIEL`) a obnovu si vyskúšať;
- pri viacerých inštanciách presunúť limity pokusov z pamäte do zdieľaného úložiska (Redis).

### Jazyk rozhrania (slovenčina / angličtina)

Predvolená je slovenčina; prepínač **SK / EN** v bočnom menu (aj na prihlasovacej obrazovke) zapne angličtinu a voľba
sa uloží v prehliadači. Texty rozhrania sú v kóde obalené funkciou `t('…')` (`frontend/src/jazyk.ts`), kľúčom je
slovenský text a preklad je v `frontend/src/preklady/en.ts`. Texty, ktoré posiela server (chybové hlásenia, popisy
tréningov, história úprav plánu), prekladá funkcia `tr()` – presnou zhodou alebo vzorom s dátumami a číslami.
Dátumy a čísla sa formátujú podľa zvoleného jazyka. Klient posiela hlavičku `Accept-Language`, takže aj hlásenia
validácie formulárov prichádzajú v zvolenom jazyku. Dáta, ktoré zadal používateľ (názvy pretekov, cieľov, sezóny),
ostávajú v pôvodnom znení. Odber kalendára (.ics) a export tréningu pre Zwift a Garmin sú v jazyku rozhrania
(texty plánu na serveri prekladá `TextyPlanu`).

`npm run preklady` overí, že každý text rozhrania má anglický preklad; kontrola beží aj pri `npm run build`.

### Automatická synchronizácia a odber kalendára

Každú hodinu sa synchronizujú prepojenia so sťahovaním (Strava), ktoré sa nesynchronizovali aspoň `AUTO_SYNC_HODINY`
hodín; nové tréningy sa vyhodnotia a plán sa prispôsobí bez otvorenia aplikácie. Na stránke Plán sa dá vytvoriť tajná
adresa `/api/ical/{token}.ics` s plánom a pretekmi na rok dopredu (RFC 5545) pre Google, Apple či Outlook kalendár.
V databáze je len odtlačok tokenu, adresa sa ukáže iba pri vytvorení. Google Kalendár ju načíta len zo servera
dostupného z internetu; lokálne stačí súbor .ics stiahnuť a importovať.

## Mapovanie na dokumentáciu

### Balíky (kap. 10 – diagram balíkov)

Závislosti medzi balíkmi sú acyklické. Poradie je `spolocne` ← `profil` ← `sezona` ← `plan` ← `evidencia` ← `vyhodnotenie`.

| Balík | Obsah | Prípady použitia |
|---|---|---|
| `spolocne` | bezpečnosť (JWT, BCrypt), spracovanie chýb, šifrovanie tokenov | NFR-03 |
| `profil` | `Cyklista`, `VykonnostnyProfil` (zóny výkonu), `TreningovyCiel`, `CasovaDostupnost`, `PrepojeniePlatformy` | UC01–UC03 |
| `sezona` | `CyklistickaSezona`, `Preteky`, `VysledokPretekov` | UC04–UC07 |
| `plan` | `TreningovyPlan`, `TreningoveObdobie`, `TreningovaJednotka` (stavový diagram), algoritmus `Periodizacia` | UC08–UC11 |
| `evidencia` | `TreningovaAktivita`, parsery `FitParser`/`GpxParser`, klienti `StravaKlient`/`GarminKlient`/`DemoKlient` | UC12–UC14 |
| `vyhodnotenie` | `VyhodnotenieZatazeService` (TSS, CTL/ATL/TSB, úprava plánu), `StatistikaVykonnosti`, nočná kontrola vynechaných tréningov | UC15–UC18 |
| `demo` | ukážkové dáta | – |

Dve miesta, kde by vznikol cyklus, sú vyriešené takto:

- **Udalosť** `PretekyZmeneneEvent`: `sezona` ju vyšle a `plan` na ňu reaguje prepočtom plánu.
- **Obrátenie závislosti:** rozhranie `VyhodnotenieAktivity` je v balíku `evidencia`, implementácia
  `VyhodnotenieZatazeService` je v balíku `vyhodnotenie`.

### Sekvenčné diagramy a stavový diagram

- **Tvorba plánu (UC08):** `TvorbaPlanuController` → `PlanService.navrhniPlan`.
  - Najprv kontroly A1: chýba FTP, chýba dostupnosť alebo nie sú nadchádzajúce preteky A/B. Vtedy server vráti 422
    so zoznamom chýb.
  - Potom `TreningovyPlan.vytvorPeriodizaciu`, plán čaká v stave NAVRH, nasleduje `potvrd()`.
- **Záznam tréningu (UC12–UC15):** `ZaznamTreninguController`:
  - náhľad;
  - kontrola duplicity (hash záznamu);
  - párovanie s jednotkou;
  - `VyhodnotenieZatazeService.vyhodnot`, ktorá vypočíta TSS, zmení stav jednotky a aktualizuje štatistiky.
    Pri odchýlke nad 20 % alebo pri TSB < −30 upraví intenzitu na 7 dní.
- **Stavový diagram jednotky:**
  - prechody sú metódy triedy `TreningovaJednotka`, nepovolený prechod vyhodí výnimku;
  - časovú udalosť `when(datum < dnes)` rieši `KontrolaVynechanychJob` (každú noc o 0:05 a pri štarte).

### Vzorce

- `IF = NP / FTP`, `TSS = t[s] · NP · IF / (FTP · 3600) · 100`
- Bez výkonu sa TSS odhadne z tepu (podľa prahového tepu) alebo z RPE.
- Plánovaný `TSS = hodiny · IF² · 100`.
- `CTL += (TSS − CTL) / 42`, `ATL += (TSS − ATL) / 7`, `TSB = CTL − ATL`.
- Jednotka je absolvovaná, ak skutočný TSS ≥ 80 % plánovaného, inak je čiastočne absolvovaná.

### Odchýlky od ERD

Do databázovej schémy (`V1__schema.sql`) pribudli stĺpce, ktoré si vyžiadala implementácia:

- `treningova_jednotka.popis`: textový popis tréningu (napr. „Intervaly 4 × 8 min v Z4“);
- `treningova_jednotka.povodna_intenzita_if`: pôvodná intenzita pred automatickou úpravou, potrebná pre „obnoviť pôvodný“;
- `treningova_jednotka.skutocny_tss`: na rozhodnutie Absolvovaná / Čiastočne bez spájania s aktivitou;
- `treningova_aktivita.subor`: cesta k uloženému originálu FIT/GPX;
- `statistika_vykonnosti.tss_dna`: denný súčet TSS, z ktorého sa počíta CTL a ATL.

## REST API (prehľad)

Všetky adresy okrem `/api/auth/**`, webhooku Garmin a odberu kalendára vyžadujú hlavičku `Authorization: Bearer <token>`.

| Metóda a cesta | Účel |
|---|---|
| `POST /api/auth/registracia`, `POST /api/auth/prihlasenie` | účet, vráti token |
| `GET/PUT /api/profil`, `PUT /api/profil/vykonnost`, `PUT /api/profil/dostupnost`, `POST/DELETE /api/profil/ciele` | profil a ciele |
| `GET/POST /api/sezony`, `PUT /api/sezony/{id}` | sezóny |
| `GET/POST /api/sezony/{id}/preteky`, `PUT/DELETE /api/sezony/preteky/{id}`, `PUT …/vysledok` | preteky a výsledky |
| `GET /api/plan?sezonaId=`, `POST /api/plan/navrh`, `POST /api/plan/{id}/potvrd`, `POST /api/plan/{id}/prepocitaj` | plán |
| `GET /api/plan/jednotky?od=&do=`, `PUT …/{id}/presun`, `POST …/{id}/obnov`, `PUT`/`DELETE …/{id}` | tréningové jednotky |
| `GET /api/plan/upravy?dni=` | história úprav plánu |
| `GET/POST /api/sablony`, `PUT/DELETE /api/sablony/{id}`, `POST /api/plan/jednotky`, `GET /api/plan/jednotky/{id}/struktura` | vlastné šablóny a ich vloženie |
| `GET /api/aktivity/{id}/zaznam`, `GET /api/statistiky/krivka?dni=` | priebeh jazdy, čas v zónach, trasa, výkonová krivka |
| `GET /api/push/kluc`, `PUT /api/push/odber`, `POST /api/push/zrusenie`, `POST /api/push/skuska` | pripomienky cez Web Push |
| `GET /api/trener`, `POST /api/trener/pozvanka`, `POST /api/trener/prijatie`, `PUT/DELETE /api/trener/treneri/{id}`, `DELETE /api/trener/zverenci/{id}` | režim trénera |
| `GET /api/verzia` | verzia servera (bez prihlásenia) |
| `GET /api/dotaznik?dni=`, `PUT /api/dotaznik/dnes` | ranný dotazník |
| `GET /api/nedostupnost?od=&do=`, `POST /api/nedostupnost`, `PUT/DELETE /api/nedostupnost/{id}` | choroba, zranenie, dovolenka |
| `GET/POST/DELETE /api/plan/ical`, `GET /api/ical/{token}.ics[?jazyk=en]` | odber plánu v kalendári (iCal) |
| `GET /api/plan/jednotky/{id}/export?format=zwo\|fit` | tréning pre Zwift alebo Garmin |
| `POST /api/aktivity/manualne/nahlad`, `POST /api/aktivity/subor/nahlad`, `POST /api/aktivity`, `GET /api/aktivity?od=&do=`, `PUT /api/aktivity/{id}/rpe`, `PUT`/`DELETE /api/aktivity/{id}` | záznam tréningov |
| `GET/POST /api/profil/odhad` | odhad výkonnostného profilu z tréningov |
| `POST /api/aktivity/synchronizacia/{STRAVA\|GARMIN}`, `GET/POST/DELETE /api/prepojenia/…`, `POST /api/prepojenia/{p}/autorizacia` | externé platformy |
| `POST /api/garmin/push/{tajomstvo}` | webhook Garmin (bez prihlásenia, chránený tajným segmentom) |
| `GET /api/statistiky?dni=`, `GET /api/statistiky/sezony`, `GET /api/statistiky/predikcia`, `GET /api/prehlad` | štatistiky, porovnanie sezón a úvodná obrazovka |
| `POST /api/auth/zabudnute-heslo`, `POST /api/auth/obnova-hesla`, `PUT /api/ucet/heslo`, `GET/PUT /api/ucet/email`, `POST /api/ucet/overenie-emailu`, `POST /api/auth/overenie-emailu`, `POST /api/ucet/odhlasenie`, `POST /api/ucet/odhlasenie-vsade`, `GET /api/ucet/export`, `POST /api/ucet/zmazanie` | správa účtu a GDPR |

## Riešenie problémov

- **`Unable to establish loopback connection` pri štarte na Windows.** Java nevie vytvoriť pomocný soket
  v dočasnom priečinku. Pomôže spustiť ju s
  `-Djdk.net.unixdomain.tmpdir=C:\Users\Public`, napr. `java -Djdk.net.unixdomain.tmpdir=C:\Users\Public -jar target\cadence.jar`.
- **`java -version` ukazuje Javu 8.** Nastavte `JAVA_HOME` na JDK 17. `mvnw` používa `JAVA_HOME`.
