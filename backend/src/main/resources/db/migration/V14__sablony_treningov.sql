-- Vlastné šablóny tréningov poskladané z úsekov (JSON) a tréningy z nich vložené do plánu
CREATE TABLE sablona_treningu (
    id          BIGSERIAL PRIMARY KEY,
    cyklista_id BIGINT      NOT NULL REFERENCES cyklista (id) ON DELETE CASCADE,
    nazov       VARCHAR(80) NOT NULL,
    typ         VARCHAR(15) NOT NULL,
    useky       TEXT        NOT NULL
);
CREATE INDEX ix_sablona_cyklista ON sablona_treningu (cyklista_id);

-- vlastna = tréning vložil cyklista, prepočet plánu ho zachová; struktura = úseky tréningu (inak sa odvodia z popisu)
ALTER TABLE treningova_jednotka ADD COLUMN vlastna BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE treningova_jednotka ADD COLUMN struktura TEXT;
-- formulár dovoľuje popis do 200 znakov
ALTER TABLE treningova_jednotka ALTER COLUMN popis TYPE VARCHAR(200);
