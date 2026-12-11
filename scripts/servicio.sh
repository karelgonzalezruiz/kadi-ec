#!/usr/bin/env bash
# Capa de servicio de KADI en macOS, Linux o Git Bash: publica en PostgreSQL/PostGIS las vistas
# que consulta la API (provincias con geometría, semanas, predicciones, métricas, modelos,
# regresión logística y variables por semana) y levanta la API.
# Requiere el modelo ya entrenado (scripts/modelo.sh).
# Uso, desde la raíz del repositorio:
#   bash scripts/servicio.sh
set -euo pipefail
cd "$(dirname "$0")/.."
export MSYS_NO_PATHCONV=1   # Git Bash: no convertir las rutas de los contenedores a rutas de Windows

paso() { printf '\n==> %s\n' "$1"; }

paso "Compilando kadi-core"
(cd kadi-core && ./gradlew build :kadi-serving:dist -q --console=plain)

paso "Publicando las vistas batch en PostGIS"
docker compose exec -T spark-master /opt/spark/bin/spark-submit \
  --class ec.kadi.serving.ServicioApp \
  --conf spark.executor.memory=1g --conf spark.driver.memory=1g \
  /opt/kadi/jobs/kadi-serving.jar

paso "Construyendo y levantando la API"
docker compose up -d --build api

paso "Listo. API en http://localhost:8081/api/estado"
