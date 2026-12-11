#!/usr/bin/env bash
# Ingesta completa de KADI en macOS, Linux o Git Bash.
# Uso, desde la raíz del repositorio:
#   bash scripts/ingesta.sh
#   bash scripts/ingesta.sh --con-earthengine
#   bash scripts/ingesta.sh --sin-descarga-msp --sin-hdfs
set -euo pipefail
export PYTHONUTF8=1
cd "$(dirname "$0")/.."
export MSYS_NO_PATHCONV=1   # Git Bash: no convertir las rutas de los contenedores a rutas de Windows

CON_GEE=0; DESCARGA_MSP=1; HDFS=1
for arg in "$@"; do
  case "$arg" in
    --con-earthengine) CON_GEE=1 ;;
    --sin-descarga-msp) DESCARGA_MSP=0 ;;
    --sin-hdfs) HDFS=0 ;;
    *) echo "Opción desconocida: $arg" >&2; exit 1 ;;
  esac
done

paso() { printf '\n==> %s\n' "$1"; }

if [ -x .venv/bin/python ]; then PY=.venv/bin/python
elif [ -x .venv/Scripts/python.exe ]; then PY=.venv/Scripts/python.exe
else
  paso "Creando entorno virtual de Python (.venv)"
  if command -v python3 >/dev/null; then python3 -m venv .venv; else python -m venv .venv; fi
  if [ -x .venv/bin/python ]; then PY=.venv/bin/python; else PY=.venv/Scripts/python.exe; fi
fi

paso "Instalando dependencias"
"$PY" -m pip install -q -r ingestion/requirements.txt

if [ "$DESCARGA_MSP" = 1 ]; then
  paso "Descargando gacetas del MSP (unos 800 MB, puede tardar 15-30 min)"
  "$PY" -m ingestion.msp.descargar --desde 2020 --hasta 2026
fi
paso "Extrayendo tablas de las gacetas (15-25 min)"
"$PY" -m ingestion.msp.extraer

paso "Cartografía, población y densidad"
"$PY" -m ingestion.cartografia.descargar

paso "Calendario de semanas epidemiológicas"
"$PY" -m ingestion.comun.semanas

paso "Clima diario (Open-Meteo)"
"$PY" -m ingestion.clima.openmeteo

paso "OpenDengue (validación)"
"$PY" -m ingestion.validacion.opendengue

paso "Reporte de calidad de la extracción"
"$PY" -m ingestion.validacion.reporte_msp

if [ "$CON_GEE" = 1 ]; then
  paso "Lluvia CHIRPS (Earth Engine)"
  "$PY" -m ingestion.satelite.gee_semanal --fuente chirps
  paso "Lluvia CHIRPS reciente (UCSB)"
  "$PY" -m ingestion.satelite.chirps_ucsb
  paso "Agua estancada Sentinel-1 (Earth Engine)"
  "$PY" -m ingestion.satelite.gee_semanal --fuente sentinel1
fi

if [ "$HDFS" = 1 ]; then
  paso "Copiando data/raw a HDFS (/raw)"
  docker compose exec -T namenode bash /opt/kadi/hdfs/cargar-raw.sh
fi

printf '\nIngesta terminada.\n'
