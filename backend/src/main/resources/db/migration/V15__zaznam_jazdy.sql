-- Sekundový priebeh tréningu (výkon, tep), trasa a najlepšie priemerné výkony pre výkonovú krivku
CREATE TABLE zaznam_jazdy (
    aktivita_id BIGINT PRIMARY KEY REFERENCES treningova_aktivita (id) ON DELETE CASCADE,
    vykon       TEXT, -- W po sekundách oddelené čiarkou
    tep         TEXT, -- údery/min po sekundách
    trasa       TEXT, -- šírka,dĺžka oddelené bodkočiarkou
    krivka      TEXT  -- najlepší priemer vo wattoch pre trvania VykonovaKrivka.TRVANIA
);
