-- Režim trénera: cyklista pozve trénera kódom a určí, či smie plán aj upravovať
CREATE TABLE trener_vztah (
    id             BIGSERIAL PRIMARY KEY,
    trener_id      BIGINT    NOT NULL REFERENCES cyklista (id) ON DELETE CASCADE,
    cyklista_id    BIGINT    NOT NULL REFERENCES cyklista (id) ON DELETE CASCADE,
    moze_upravovat BOOLEAN   NOT NULL,
    od             TIMESTAMP NOT NULL,
    CONSTRAINT uq_trener_vztah UNIQUE (trener_id, cyklista_id),
    CONSTRAINT ck_trener_iny CHECK (trener_id <> cyklista_id)
);
CREATE INDEX ix_trener_vztah_cyklista ON trener_vztah (cyklista_id);

CREATE TABLE trener_pozvanka (
    cyklista_id    BIGINT PRIMARY KEY REFERENCES cyklista (id) ON DELETE CASCADE,
    kod_hash       VARCHAR(64) NOT NULL UNIQUE,
    moze_upravovat BOOLEAN     NOT NULL,
    plati_do       BIGINT      NOT NULL
);

-- kto zmenu plánu urobil, ak to nebol sám cyklista alebo systém
ALTER TABLE uprava_planu ADD COLUMN autor VARCHAR(110);
