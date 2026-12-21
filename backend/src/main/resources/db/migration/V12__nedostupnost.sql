-- Dni, keď cyklista nemôže trénovať; plán ich vynechá a po chorobe či zranení zaradí postupný návrat
CREATE TABLE nedostupnost (
    id          BIGSERIAL PRIMARY KEY,
    cyklista_id BIGINT      NOT NULL REFERENCES cyklista (id) ON DELETE CASCADE,
    datum_od    DATE        NOT NULL,
    datum_do    DATE        NOT NULL,
    druh        VARCHAR(12) NOT NULL CHECK (druh IN ('CHOROBA', 'ZRANENIE', 'DOVOLENKA')),
    poznamka    VARCHAR(200),
    CHECK (datum_od <= datum_do)
);
CREATE INDEX ix_nedostupnost_cyklista ON nedostupnost (cyklista_id, datum_od);
