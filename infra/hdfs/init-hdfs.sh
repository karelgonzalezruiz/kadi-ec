#!/bin/bash
# Crea las zonas del data lake en HDFS. Es idempotente: se puede correr varias veces.
set -e

echo "Esperando a que HDFS salga de safe mode..."
hdfs dfsadmin -safemode wait

hdfs dfs -mkdir -p \
  /raw/msp/dengue \
  /raw/msp/leptospirosis \
  /raw/chirps \
  /raw/openmeteo \
  /raw/sentinel1 \
  /raw/poblacion \
  /raw/cartografia \
  /processed \
  /models \
  /checkpoints \
  /spark-logs

hdfs dfs -chmod -R 777 /raw /processed /models /checkpoints /spark-logs
hdfs dfs -ls -R / | grep '^d'
echo "HDFS listo."
