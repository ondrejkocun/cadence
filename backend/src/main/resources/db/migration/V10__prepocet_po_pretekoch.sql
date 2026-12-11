-- Prepočet plánu po zmene pretekov sa zapisuje do histórie úprav plánu
ALTER TABLE uprava_planu DROP CONSTRAINT IF EXISTS uprava_planu_druh_check;
ALTER TABLE uprava_planu ADD CONSTRAINT uprava_planu_druh_check
    CHECK (druh IN ('INTENZITA', 'PRESUN_VYNECHANEHO', 'PRESUN', 'OBNOVA', 'UPRAVA', 'ZRUSENIE', 'PREPOCET'));
