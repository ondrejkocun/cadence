-- Ranný dotazník: subjektívny stav pred tréningom, 1 = najhoršie, 5 = najlepšie
CREATE TABLE ranny_dotaznik (
    id          BIGSERIAL PRIMARY KEY,
    cyklista_id BIGINT   NOT NULL REFERENCES cyklista (id) ON DELETE CASCADE,
    datum       DATE     NOT NULL,
    spanok      SMALLINT NOT NULL CHECK (spanok BETWEEN 1 AND 5),
    energia     SMALLINT NOT NULL CHECK (energia BETWEEN 1 AND 5),
    svaly       SMALLINT NOT NULL CHECK (svaly BETWEEN 1 AND 5),
    nalada      SMALLINT NOT NULL CHECK (nalada BETWEEN 1 AND 5),
    UNIQUE (cyklista_id, datum)
);
