-- Odber plánu v kalendári (iCal): uloží sa len odtlačok SHA-256 tajného tokenu z adresy
ALTER TABLE cyklista ADD COLUMN ical_token_hash VARCHAR(64) UNIQUE;
