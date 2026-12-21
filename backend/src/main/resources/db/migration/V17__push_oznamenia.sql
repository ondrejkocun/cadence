-- Web Push: kľúč servera (VAPID, vytvorí sa pri prvom použití, súkromná časť je šifrovaná) a prihlásené prehliadače
CREATE TABLE push_kluc (
    id        INT  PRIMARY KEY CHECK (id = 1),
    verejny   TEXT NOT NULL,
    sukromny  TEXT NOT NULL
);

CREATE TABLE push_odber (
    id          BIGSERIAL PRIMARY KEY,
    cyklista_id BIGINT       NOT NULL REFERENCES cyklista (id) ON DELETE CASCADE,
    endpoint    TEXT         NOT NULL UNIQUE,
    p256dh      VARCHAR(100) NOT NULL,
    auth        VARCHAR(40)  NOT NULL,
    cas         VARCHAR(5)   NOT NULL, -- miestny čas pripomienky HH:MM
    pasmo       VARCHAR(60)  NOT NULL,
    jazyk       VARCHAR(2)   NOT NULL,
    posledna    DATE                   -- deň poslednej pripomienky
);
CREATE INDEX ix_push_odber_cyklista ON push_odber (cyklista_id);
