-- História úprav plánu: pružné prispôsobenie intenzity, presun vynechaného tréningu a ručné zmeny
CREATE TABLE uprava_planu (
    id             BIGSERIAL PRIMARY KEY,
    cyklista_id    BIGINT       NOT NULL REFERENCES cyklista (id) ON DELETE CASCADE,
    vytvorena      TIMESTAMP    NOT NULL,
    jednotka_id    BIGINT       REFERENCES treningova_jednotka (id) ON DELETE SET NULL,
    datum_jednotky DATE,
    druh           VARCHAR(20)  NOT NULL CHECK (druh IN ('INTENZITA', 'PRESUN_VYNECHANEHO', 'PRESUN', 'OBNOVA')),
    popis          VARCHAR(400) NOT NULL,
    dovod          VARCHAR(400)
);
CREATE INDEX uprava_planu_cyklista ON uprava_planu (cyklista_id, vytvorena);
