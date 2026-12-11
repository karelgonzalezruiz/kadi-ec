#!/usr/bin/env bash
# Capa de velocidad de KADI en macOS, Linux o Git Bash.
# Requiere el clúster levantado y los modelos entrenados (scripts/modelo.sh).
#
# Terminal 1, el streaming (queda escuchando; Ctrl+C para detenerlo):
#   bash scripts/streaming.sh
# Terminal 2, el reproductor del histórico hacia Kafka:
#   bash scripts/streaming.sh --reproducir [--desde 2023-40] [--hasta 2024-20] [--segundos 5]
# Las alertas se ven en Kafka UI (http://localhost:8090), tópico alertas-riesgo.
set -euo pipefail
cd "$(dirname "$0")/.."
export MSYS_NO_PATHCONV=1   # Git Bash: no convertir las rutas de los contenedores a rutas de Windows

REPRODUCIR=0; DESDE=2025-1; HASTA=2099-53; SEGUNDOS=10
while [ $# -gt 0 ]; do
  case "$1" in
    --reproducir) REPRODUCIR=1; shift ;;
    --desde) DESDE="$2"; shift 2 ;;
    --hasta) HASTA="$2"; shift 2 ;;
    --segundos) SEGUNDOS="$2"; shift 2 ;;
    *) echo "Opción desconocida: $1" >&2; exit 1 ;;
  esac
done

paso() { printf '\n==> %s\n' "$1"; }

if [ "$REPRODUCIR" = 1 ]; then
  [ -f dist/kadi-producers.jar ] || { echo "Falta dist/kadi-producers.jar; corre primero bash scripts/streaming.sh" >&2; exit 1; }
  paso "Reproduciendo $DESDE a $HASTA hacia Kafka (una semana cada $SEGUNDOS s)"
  docker compose exec -T spark-master /opt/spark/bin/spark-submit \
    --conf spark.cores.max=2 --class ec.kadi.producers.ReplayApp \
    /opt/kadi/jobs/kadi-producers.jar --desde "$DESDE" --hasta "$HASTA" --segundos "$SEGUNDOS"
  exit 0
fi

paso "Compilando kadi-core"
(cd kadi-core && ./gradlew build :kadi-producers:dist :kadi-streaming:dist -q --console=plain)

paso "Streaming: Kafka -> modelos -> alertas-riesgo (Ctrl+C para detener)"
docker compose exec -T spark-master /opt/spark/bin/spark-submit \
  --packages org.apache.spark:spark-sql-kafka-0-10_2.12:3.5.10 \
  --conf spark.jars.ivy=/tmp/.ivy2 \
  --conf spark.executor.memory=1g --conf spark.cores.max=4 \
  --class ec.kadi.streaming.StreamingApp \
  /opt/kadi/jobs/kadi-streaming.jar
