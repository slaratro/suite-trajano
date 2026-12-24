#!/usr/bin/env bash
# ==============================================================================
# Suite Trajano - Aplicador automático de actualizaciones sin molestar jugadores
# Revisa /opt/minecraft-server-data/plugins/update/*.jar cada 5 min (via cron).
# Si existen JARs pendientes Y hay 0 jugadores online, reinicia limpiamente el
# contenedor para que Paper aplique los nuevos plugins sin interrumpir a nadie.
# ==============================================================================
set -euo pipefail

UPDATE_DIR="/opt/minecraft-server-data/plugins/update"
LOG_FILE="/var/log/trajano-auto-update.log"

shopt -s nullglob
JARS=("$UPDATE_DIR"/*.jar)
if [ ${#JARS[@]} -eq 0 ]; then
  exit 0
fi

CONTAINER_ID=$(docker ps --filter "name=minecraft_minecraft-server" --format "{{.ID}}" | head -n 1)
if [ -z "$CONTAINER_ID" ]; then
  echo "$(date -Iseconds) Contenedor minecraft-server no encontrado." >> "$LOG_FILE"
  exit 0
fi

# Comprobamos jugadores online vía mc-monitor (incluido en itzg/minecraft-server)
ONLINE=$(docker exec "$CONTAINER_ID" mc-monitor status --host localhost --port 25555 2>/dev/null \
  | sed -n 's/.*online=\([0-9]*\).*/\1/p' || echo "0")

if [ "${ONLINE:-0}" -gt 0 ]; then
  echo "$(date -Iseconds) Hay ${#JARS[@]} plugin(s) en update/, esperando a 0 jugadores (actualmente: $ONLINE)." >> "$LOG_FILE"
  exit 0
fi

echo "$(date -Iseconds) 0 jugadores online. Aplicando ${#JARS[@]} actualización(es): ${JARS[*]}" >> "$LOG_FILE"
docker restart "$CONTAINER_ID" >> "$LOG_FILE" 2>&1
echo "$(date -Iseconds) Reinicio completado." >> "$LOG_FILE"
