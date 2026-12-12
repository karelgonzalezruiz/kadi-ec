#!/usr/bin/env bash
# KADI en macOS, Linux o Git Bash. Desde la raíz del repositorio:
#   bash kadi.sh encender | apagar | estado | registro | reproducir [desde] [hasta] [segundos] | actualizar | construir
set -euo pipefail
cd "$(dirname "$0")"
export MSYS_NO_PATHCONV=1   # Git Bash: no convertir las rutas de los contenedores a rutas de Windows
WEB=http://localhost:8082
MOTOR="/opt/kadi/venv/bin/python /opt/kadi/motor.py"

abrir_docker() {
  docker info > /dev/null 2>&1 && return
  case "$(uname -s)" in
    Darwin) open -a Docker ;;
    *) echo "Docker no está encendido. Ábrelo y vuelve a intentarlo." >&2; exit 1 ;;
  esac
  echo "Abriendo Docker Desktop..."
  for _ in $(seq 90); do sleep 2; docker info > /dev/null 2>&1 && return; done
  echo "Docker no respondió en 3 minutos." >&2; exit 1
}

preparar_configuracion() {
  [ -f .env ] && return
  if command -v nvidia-smi > /dev/null; then
    echo "Hay una GPU NVIDIA: se activa Ollama (descarga 5,2 GB la primera vez)."
    awk '/^COMPOSE_PROFILES=completo$/ {
           print "COMPOSE_PROFILES=completo,llm"; print "COMPOSE_PATH_SEPARATOR=,"
           print "COMPOSE_FILE=docker-compose.yml,docker-compose.gpu.yml"; next } { print }' .env.example > .env
  else
    cp .env.example .env
  fi
  echo "Configuración creada en .env"
}

leer_estado() { docker compose exec -T motor cat /tmp/kadi-estado 2> /dev/null || echo "El motor está arrancando"; }

encender() {
  SECONDS=0
  abrir_docker
  preparar_configuracion
  echo "Encendiendo KADI..."
  docker compose --progress quiet up -d --remove-orphans
  for _ in $(seq 90); do curl -fsS -m 3 "$WEB/api/alertas" > /dev/null 2>&1 && break; sleep 1; done
  echo "Web lista en $SECONDS s: $WEB"
  for _ in $(seq 60); do
    e=$(leer_estado)
    case "$e" in Listo*|Ingesta*|Copiando*|Preparando*|Entrenando*|Publicando*|"Se detuvo"*) break ;; esac
    sleep 1
  done
  case "$e" in
    Listo*) echo "Streaming listo en $SECONDS s." ;;
    *) echo "$e. Sigue solo en segundo plano; míralo con: bash kadi.sh estado" ;;
  esac
}

case "${1:-}" in
  encender) encender ;;
  apagar) SECONDS=0; docker compose --progress quiet stop; echo "KADI apagado en $SECONDS s. Los datos quedan guardados." ;;
  estado) docker compose ps --format 'table {{.Service}}\t{{.Status}}'; echo; leer_estado ;;
  registro) docker compose logs -f --tail 80 motor ;;
  reproducir) shift; docker compose exec -T motor $MOTOR reproducir "$@" ;;
  actualizar)
    abrir_docker
    echo "Baja los datos nuevos, reentrena y publica. Tarda alrededor de una hora; la web sigue funcionando."
    docker compose stop motor
    trap 'docker compose up -d motor' EXIT
    docker compose run --rm --no-deps motor actualizar ;;
  construir) abrir_docker; preparar_configuracion; docker compose build; encender ;;
  *) sed -n '2,3p' "$0" | cut -c3-; exit 1 ;;
esac
