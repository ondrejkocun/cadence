-- Aktivity zo Stravy a Garminu môžu byť aj beh či posilňovňa: započítajú sa do záťaže, s plánom sa párujú len jazdy.
ALTER TABLE treningova_aktivita
    ADD COLUMN sport VARCHAR(15) NOT NULL DEFAULT 'CYKLISTIKA'
        CHECK (sport IN ('CYKLISTIKA', 'BEH', 'POSILNOVNA', 'INE')),
    ADD COLUMN nazov VARCHAR(120);
