#!/usr/bin/env bash
# Capa batch de KADI en macOS, Linux o Git Bash: compila kadi-core y corre el job en el clúster.
# Requiere el clúster levantado (docker compose up -d) y Java 17 o superior.
# Uso, desde la raíz del repositorio:
#   bash scripts/batch.sh
#   bash scripts/batch.sh --desde-disco   # lee data/raw en vez de HDFS /raw
set -euo pipefail
cd "$(dirname "$0")/.."
export MSYS_NO_PATHCONV=1   # Git Bash: no convertir las rutas de los contenedores a rutas de Windows

RAW=()
for arg in "$@"; do
  case "$arg" in
    --desde-disco) RAW=(--raw file:///data/raw) ;;
    *) echo "Opción desconocida: $arg" >&2; exit 1 ;;
  esac
done

paso() { printf '\n==> %s\n' "$1"; }

paso "Compilando kadi-core"
(cd kadi-core && ./gradlew build :kadi-batch:dist -q --console=plain)

paso "Ejecutando la capa batch en Spark (/raw -> /processed)"
docker compose exec -T spark-master /opt/spark/bin/spark-submit \
  --class ec.kadi.batch.BatchApp \
  --conf spark.executor.memory=2g \
  /opt/kadi/jobs/kadi-batch.jar ${RAW[@]+"${RAW[@]}"}

paso "Listo. Resultados en HDFS /processed (http://localhost:9870)"
