#!/bin/sh
# Šifrovaná kópia záloh mimo servera cez rclone (S3, SFTP, WebDAV, Google Drive…). Cieľ určuje ZALOHA_CIEL,
# napr. „ciel:cadence“; bez neho je služba vypnutá. Súbory aj ich názvy sa šifrujú heslom ZALOHA_HESLO ešte na serveri.
# Použitie: bez argumentu beží stále, „raz“ skopíruje hneď, „stiahni“ stiahne zálohy z cieľa do /obnova.
set -eu
DNI="${ZALOHA_MIMO_DNI:-30}"

if [ -z "${ZALOHA_CIEL:-}" ]; then
  echo "Kópia záloh mimo servera je vypnutá (ZALOHA_CIEL nie je nastavené)."
  [ -n "${1:-}" ] && exit 1
  while true; do sleep 86400; done
fi
if [ "$(printf %s "${ZALOHA_HESLO:-}" | wc -c)" -lt 16 ]; then
  echo "ZALOHA_HESLO musí mať aspoň 16 znakov." >&2
  exit 1
fi
export RCLONE_CONFIG_SIFRA_TYPE=crypt RCLONE_CONFIG_SIFRA_REMOTE="$ZALOHA_CIEL"
RCLONE_CONFIG_SIFRA_PASSWORD=$(printf %s "$ZALOHA_HESLO" | rclone obscure -)
export RCLONE_CONFIG_SIFRA_PASSWORD

kopiruj() {
  rclone copy /zalohy sifra: --include 'databaza-*.dump' --include 'subory-*.tar.gz' || return 1
  # staré kópie sa mažú, len keď v cieli je čerstvá záloha – pri výpadku zálohovania ostanú posledné dobré
  if [ -z "$(rclone lsf sifra: --max-age 2d --include 'databaza-*.dump')" ]; then
    echo "V cieli nie je záloha mladšia ako 2 dni." >&2
    return 1
  fi
  rclone delete sifra: --min-age "${DNI}d" --include 'databaza-*.dump' --include 'subory-*.tar.gz'
}

case "${1:-}" in
  raz)
    kopiruj || exit 1
    echo "Zálohy sú skopírované."
    exit 0 ;;
  stiahni)
    rclone copy sifra: /obnova
    echo "Zálohy sú stiahnuté."
    exit 0 ;;
  "") ;;
  *)
    echo "Neznámy argument: $1 (raz, stiahni)" >&2
    exit 1 ;;
esac
while true; do
  if kopiruj; then
    touch /tmp/ok
    echo "$(date '+%Y-%m-%d %H:%M') kópia záloh mimo servera hotová"
  else
    echo "$(date '+%Y-%m-%d %H:%M') KÓPIA ZÁLOH MIMO SERVERA ZLYHALA" >&2
  fi
  sleep "${ZALOHA_MIMO_INTERVAL_S:-3600}"
done
