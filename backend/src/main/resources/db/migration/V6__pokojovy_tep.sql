-- Pokojový tep z denných súhrnov Garmin Connect; do profilu sa berie medián za posledných 14 dní
CREATE TABLE denny_pokojovy_tep (
    id          BIGSERIAL PRIMARY KEY,
    cyklista_id BIGINT   NOT NULL REFERENCES cyklista (id) ON DELETE CASCADE,
    datum       DATE     NOT NULL,
    tep         SMALLINT NOT NULL CHECK (tep BETWEEN 25 AND 120),
    UNIQUE (cyklista_id, datum)
);
ALTER TABLE vykonnostny_profil ADD COLUMN pokojovy_tep_automaticky BOOLEAN NOT NULL DEFAULT FALSE;
