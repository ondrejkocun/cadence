-- Ručná úprava a zrušenie tréningu v kalendári sa zapisujú do histórie úprav plánu
ALTER TABLE uprava_planu DROP CONSTRAINT IF EXISTS uprava_planu_druh_check;
ALTER TABLE uprava_planu ADD CONSTRAINT uprava_planu_druh_check
    CHECK (druh IN ('INTENZITA', 'PRESUN_VYNECHANEHO', 'PRESUN', 'OBNOVA', 'UPRAVA', 'ZRUSENIE'));

-- Synchronizované aktivity, ktoré cyklista zmazal – ďalšia synchronizácia ich znova neimportuje
CREATE TABLE zmazana_aktivita (
    id           BIGSERIAL PRIMARY KEY,
    cyklista_id  BIGINT      NOT NULL REFERENCES cyklista (id) ON DELETE CASCADE,
    externe_id   VARCHAR(100),
    hash_zaznamu VARCHAR(64),
    zaciatok     TIMESTAMP   NOT NULL,
    trvanie_s    INTEGER     NOT NULL,
    zmazana      TIMESTAMP   NOT NULL
);
CREATE INDEX zmazana_aktivita_cyklista ON zmazana_aktivita (cyklista_id, zaciatok);
