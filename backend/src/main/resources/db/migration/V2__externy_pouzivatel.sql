-- Identifikátor používateľa na externej platforme (Garmin userId), podľa ktorého sa priraďujú aktivity
-- prijaté cez webhook (push). Pri Strave sa ukladá id športovca.
ALTER TABLE prepojenie_platformy ADD COLUMN externy_pouzivatel VARCHAR(64);
CREATE INDEX ix_prepojenie_externy ON prepojenie_platformy (platforma, externy_pouzivatel);
