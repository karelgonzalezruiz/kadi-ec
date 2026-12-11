#!/usr/bin/env bash
# Fase 3 de KADI en macOS, Linux o Git Bash: compila kadi-core y entrena los modelos en el clúster.
# Requiere el clúster levantado y la capa batch ya ejecutada (scripts/batch.sh).
# Uso, desde la raíz del repositorio:
#   bash scripts/modelo.sh
set -euo pipefail
cd "$(dirname "$0")/.."
export MSYS_NO_PATHCONV=1   # Git Bash: no convertir las rutas de los contenedores a rutas de Windows

paso() { printf '\n==> %s\n' "$1"; }

paso "Compilando kadi-core"
(cd kadi-core && ./gradlew build :kadi-ml:dist -q --console=plain)

paso "Entrenando y evaluando modelos en Spark (10-15 min)"
docker compose exec -T spark-master /opt/spark/bin/spark-submit \
  --class ec.kadi.ml.MlApp \
  --conf spark.executor.memory=2g --conf spark.driver.memory=2g \
  /opt/kadi/jobs/kadi-ml.jar

paso "Listo. Modelos y métricas en HDFS /models; predicciones en /processed/predicciones"
