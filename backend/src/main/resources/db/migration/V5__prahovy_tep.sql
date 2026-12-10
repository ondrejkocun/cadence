-- Prahový tep (LTHR): z tréningov sa ukladá najvyšší 20-minútový priemerný tep jazdy
ALTER TABLE treningova_aktivita ADD COLUMN tep_20min SMALLINT;
ALTER TABLE vykonnostny_profil ADD COLUMN prahovy_tep SMALLINT,
    ADD COLUMN prahovy_tep_automaticky BOOLEAN NOT NULL DEFAULT FALSE;
