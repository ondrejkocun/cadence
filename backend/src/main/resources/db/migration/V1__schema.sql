-- Dátový model Cadence (kapitola 13 dokumentácie), PostgreSQL 16.

CREATE TABLE cyklista (
    id              BIGSERIAL PRIMARY KEY,
    meno            VARCHAR(50)  NOT NULL,
    priezvisko      VARCHAR(50)  NOT NULL,
    email           VARCHAR(120) NOT NULL UNIQUE,
    heslo_hash      VARCHAR(255) NOT NULL,
    datum_narodenia DATE,
    hmotnost_kg     NUMERIC(5,1)
);

CREATE TABLE vykonnostny_profil (
    id            BIGSERIAL PRIMARY KEY,
    cyklista_id   BIGINT    NOT NULL UNIQUE REFERENCES cyklista(id) ON DELETE CASCADE,
    ftp_w         SMALLINT,
    max_tep       SMALLINT,
    pokojovy_tep  SMALLINT,
    aktualizovany TIMESTAMP NOT NULL
);

CREATE TABLE prepojenie_platformy (
    id                BIGSERIAL PRIMARY KEY,
    cyklista_id       BIGINT      NOT NULL REFERENCES cyklista(id) ON DELETE CASCADE,
    platforma         VARCHAR(20) NOT NULL CHECK (platforma IN ('STRAVA', 'GARMIN')),
    access_token_enc  TEXT        NOT NULL,
    refresh_token_enc TEXT        NOT NULL,
    aktivne           BOOLEAN     NOT NULL,
    synchronizovane   TIMESTAMP,
    UNIQUE (cyklista_id, platforma)
);

CREATE TABLE treningovy_ciel (
    id              BIGSERIAL PRIMARY KEY,
    cyklista_id     BIGINT       NOT NULL REFERENCES cyklista(id) ON DELETE CASCADE,
    popis           VARCHAR(200) NOT NULL,
    metrika         VARCHAR(20)  NOT NULL CHECK (metrika IN ('FTP', 'CTL', 'OBJEM_KM', 'UMIESTNENIE', 'INE')),
    cielova_hodnota NUMERIC(8,1) NOT NULL,
    termin          DATE
);

CREATE TABLE casova_dostupnost (
    id           BIGSERIAL PRIMARY KEY,
    cyklista_id  BIGINT   NOT NULL REFERENCES cyklista(id) ON DELETE CASCADE,
    den_v_tyzdni SMALLINT NOT NULL CHECK (den_v_tyzdni BETWEEN 1 AND 7),
    minuty       SMALLINT NOT NULL CHECK (minuty BETWEEN 0 AND 600),
    UNIQUE (cyklista_id, den_v_tyzdni)
);

CREATE TABLE cyklisticka_sezona (
    id          BIGSERIAL PRIMARY KEY,
    cyklista_id BIGINT      NOT NULL REFERENCES cyklista(id) ON DELETE CASCADE,
    nazov       VARCHAR(80) NOT NULL,
    zaciatok    DATE        NOT NULL,
    koniec      DATE        NOT NULL,
    CHECK (zaciatok < koniec)
);

CREATE TABLE preteky (
    id         BIGSERIAL PRIMARY KEY,
    sezona_id  BIGINT       NOT NULL REFERENCES cyklisticka_sezona(id) ON DELETE CASCADE,
    nazov      VARCHAR(100) NOT NULL,
    datum      DATE         NOT NULL,
    disciplina VARCHAR(10)  NOT NULL CHECK (disciplina IN ('CESTA', 'CASOVKA', 'KRITERIUM', 'XCO', 'XCM', 'GRAVEL', 'CX')),
    narocnost  SMALLINT     NOT NULL CHECK (narocnost BETWEEN 1 AND 5),
    priorita   CHAR(1)      NOT NULL CHECK (priorita IN ('A', 'B', 'C')),
    dlzka_km   NUMERIC(6,1)
);

CREATE TABLE vysledok_pretekov (
    id          BIGSERIAL PRIMARY KEY,
    preteky_id  BIGINT NOT NULL UNIQUE REFERENCES preteky(id) ON DELETE CASCADE,
    umiestnenie INTEGER,
    cas_s       INTEGER,
    poznamka    VARCHAR(200)
);

CREATE TABLE treningovy_plan (
    id           BIGSERIAL PRIMARY KEY,
    sezona_id    BIGINT      NOT NULL UNIQUE REFERENCES cyklisticka_sezona(id) ON DELETE CASCADE,
    stav         VARCHAR(12) NOT NULL CHECK (stav IN ('NAVRH', 'POTVRDENY')),
    tyzdenny_tss NUMERIC(6,1),
    vytvoreny    TIMESTAMP   NOT NULL,
    potvrdeny    TIMESTAMP
);

CREATE TABLE treningove_obdobie (
    id               BIGSERIAL PRIMARY KEY,
    plan_id          BIGINT      NOT NULL REFERENCES treningovy_plan(id) ON DELETE CASCADE,
    ciel_preteky_id  BIGINT      REFERENCES preteky(id) ON DELETE SET NULL,
    typ              VARCHAR(12) NOT NULL CHECK (typ IN ('ZAKLADNE', 'BUDOVANIE', 'VRCHOL', 'REGENERACIA')),
    datum_od         DATE        NOT NULL,
    datum_do         DATE        NOT NULL,
    objem_hod_tyzden NUMERIC(4,1),
    CHECK (datum_od <= datum_do)
);

CREATE TABLE treningova_jednotka (
    id                    BIGSERIAL PRIMARY KEY,
    obdobie_id            BIGINT       NOT NULL REFERENCES treningove_obdobie(id) ON DELETE CASCADE,
    datum                 DATE         NOT NULL,
    typ                   VARCHAR(15)  NOT NULL,
    popis                 VARCHAR(120),
    planovane_trvanie_min SMALLINT     NOT NULL,
    intenzita_if          NUMERIC(3,2) NOT NULL,
    planovany_tss         NUMERIC(5,1),
    povodna_intenzita_if  NUMERIC(3,2),
    skutocny_tss          NUMERIC(5,1),
    stav                  VARCHAR(15)  NOT NULL CHECK (stav IN ('NAPLANOVANA', 'UPRAVENA', 'ABSOLVOVANA', 'CIASTOCNE',
                                                                'VYNECHANA', 'VYHODNOTENA', 'ZRUSENA'))
);
CREATE INDEX ix_jednotka_obdobie_datum ON treningova_jednotka (obdobie_id, datum);

CREATE TABLE treningova_aktivita (
    id            BIGSERIAL PRIMARY KEY,
    cyklista_id   BIGINT      NOT NULL REFERENCES cyklista(id) ON DELETE CASCADE,
    jednotka_id   BIGINT      UNIQUE REFERENCES treningova_jednotka(id) ON DELETE SET NULL,
    zaciatok      TIMESTAMP   NOT NULL,
    trvanie_s     INTEGER     NOT NULL CHECK (trvanie_s > 0),
    vzdialenost_m INTEGER,
    prevysenie_m  INTEGER,
    norm_vykon_w  SMALLINT,
    priem_tep     SMALLINT,
    rpe           SMALLINT CHECK (rpe BETWEEN 1 AND 10),
    tss           NUMERIC(6,1),
    zdroj         VARCHAR(15) NOT NULL CHECK (zdroj IN ('MANUALNE', 'SUBOR', 'SYNCHRONIZACIA')),
    externe_id    VARCHAR(40),
    hash_zaznamu  CHAR(64)    NOT NULL,
    subor         VARCHAR(255),
    UNIQUE (cyklista_id, hash_zaznamu)
);
CREATE INDEX ix_aktivita_cyklista_zaciatok ON treningova_aktivita (cyklista_id, zaciatok);

CREATE TABLE statistika_vykonnosti (
    id                BIGSERIAL PRIMARY KEY,
    cyklista_id       BIGINT       NOT NULL REFERENCES cyklista(id) ON DELETE CASCADE,
    datum             DATE         NOT NULL,
    ctl               NUMERIC(6,2) NOT NULL,
    atl               NUMERIC(6,2) NOT NULL,
    tss_dna           NUMERIC(6,1) NOT NULL DEFAULT 0,
    tyzdenny_tss      NUMERIC(7,1),
    plnenie_planu_pct NUMERIC(5,2),
    UNIQUE (cyklista_id, datum)
);
