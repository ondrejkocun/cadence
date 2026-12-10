-- Údaje na odhad výkonnostného profilu zo zaznamenaných tréningov.
ALTER TABLE treningova_aktivita
    ADD COLUMN max_tep SMALLINT,
    ADD COLUMN vykon_20min_w SMALLINT;

-- Hodnota profilu sa buď zadáva ručne, alebo sa automaticky aktualizuje z tréningov (cyklista to môže kedykoľvek zmeniť).
ALTER TABLE vykonnostny_profil
    ADD COLUMN ftp_automaticky BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN max_tep_automaticky BOOLEAN NOT NULL DEFAULT FALSE;
