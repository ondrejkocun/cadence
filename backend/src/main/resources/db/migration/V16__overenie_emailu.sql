-- Overenie e-mailu odkazom; doterajšie účty sa považujú za overené
ALTER TABLE cyklista ADD COLUMN email_overeny BOOLEAN NOT NULL DEFAULT TRUE;

CREATE TABLE overenie_emailu (
    cyklista_id BIGINT PRIMARY KEY REFERENCES cyklista (id) ON DELETE CASCADE,
    email       VARCHAR(120) NOT NULL, -- odkaz platí len pre adresu, na ktorú bol poslaný
    token_hash  VARCHAR(64)  NOT NULL UNIQUE,
    plati_do    BIGINT       NOT NULL
);
