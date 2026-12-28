#!/usr/bin/env bash
# ==============================================================================
# Suite Trajano - Aplicador automático de actualizaciones sin molestar jugadores
# Revisa /opt/minecraft-server-data/plugins/update/*.jar cada 5 min (via cron).
# Si existen JARs pendientes Y hay 0 jugadores online, mueve los JARs (tanto
# actualizaciones como módulos nuevos de la Suite) a plugins/ y reinicia limpio.
# ==============================================================================
set -euo pipefail

PLUGINS_DIR="/opt/minecraft-server-data/plugins"
UPDATE_DIR="$PLUGINS_DIR/update"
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

ONLINE=$(docker exec "$CONTAINER_ID" mc-monitor status --host localhost --port 25555 2>/dev/null \
  | sed -n 's/.*online=\([0-9]*\).*/\1/p' || echo "0")

if [ "${ONLINE:-0}" -gt 0 ]; then
  echo "$(date -Iseconds) Hay ${#JARS[@]} plugin(s) en update/, esperando a 0 jugadores (actualmente: $ONLINE)." >> "$LOG_FILE"
  exit 0
fi

echo "$(date -Iseconds) 0 jugadores online. Instalando ${#JARS[@]} JAR(s): ${JARS[*]}" >> "$LOG_FILE"
for jar in "${JARS[@]}"; do
  base=$(basename "$jar")
  # Si es un plugin nuevo (aún no existe en plugins/), lo movemos directo;
  # si ya existe, también lo reemplazamos de forma atómica justo antes de reiniciar.
  mv -f "$jar" "$PLUGINS_DIR/$base"
done

docker restart "$CONTAINER_ID" >> "$LOG_FILE" 2>&1
echo "$(date -Iseconds) Reinicio completado." >> "$LOG_FILE"
