-- Bezpečnosť účtu: zneplatnenie prihlásení (odhlásenie, zmena hesla) a obnova zabudnutého hesla.
-- Verzia prihlásenia sa zvýši pri zmene hesla alebo odhlásení zo všetkých zariadení – staršie tokeny prestanú platiť.
ALTER TABLE cyklista ADD COLUMN verzia_prihlasenia INT NOT NULL DEFAULT 0;

-- Jednotlivo odhlásené tokeny (identifikátor jti) do konca ich platnosti; čas je v sekundách od 1. 1. 1970.
CREATE TABLE zneplatnene_prihlasenie (
    jti      VARCHAR(64) PRIMARY KEY,
    plati_do BIGINT      NOT NULL
);

-- Jednorazové odkazy na obnovu hesla; uloží sa len odtlačok SHA-256 tokenu z odkazu.
CREATE TABLE obnova_hesla (
    id          BIGSERIAL PRIMARY KEY,
    cyklista_id BIGINT      NOT NULL REFERENCES cyklista (id) ON DELETE CASCADE,
    token_hash  VARCHAR(64) NOT NULL UNIQUE,
    plati_do    BIGINT      NOT NULL
);
