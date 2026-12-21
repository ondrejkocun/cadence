#!/bin/sh
# Denná záloha databázy (pg_dump, vlastný formát) a nahratých súborov FIT/GPX do priečinka /zalohy.
# Zálohy staršie ako ZALOHA_DNI (predvolene 14) sa mažú. Obnova je opísaná v README (Zálohy a obnova).
set -eu
DNI="${ZALOHA_DNI:-14}"
INTERVAL="${ZALOHA_INTERVAL_S:-86400}"
export PGHOST="${PGHOST:-db}"

while true; do
  cas=$(date +%Y-%m-%d_%H%M)
  if pg_dump -U cadence -d cadence_db -Fc -f "/zalohy/databaza-$cas.dump.tmp"; then
    mv "/zalohy/databaza-$cas.dump.tmp" "/zalohy/databaza-$cas.dump"
    tar -czf "/zalohy/subory-$cas.tar.gz.tmp" -C /data subory
    mv "/zalohy/subory-$cas.tar.gz.tmp" "/zalohy/subory-$cas.tar.gz"
    find /zalohy -maxdepth 1 \( -name 'databaza-*.dump' -o -name 'subory-*.tar.gz' \) -mtime +"$((DNI - 1))" -delete
    echo "$(date -Iseconds) záloha $cas hotová"
  else
    rm -f "/zalohy/databaza-$cas.dump.tmp"
    echo "$(date -Iseconds) ZÁLOHA ZLYHALA" >&2
  fi
  # ručná záloha: docker compose -f docker-compose.prod.yml run --rm -e ZALOHA_JEDNORAZOVO=1 zaloha
  [ -n "${ZALOHA_JEDNORAZOVO:-}" ] && exit 0
  sleep "$INTERVAL"
done
