#!/bin/bash
# Copia a HDFS (/raw) todo lo que la ingesta dejó en ./data/raw. Sobrescribe lo existente.
# Uso: docker compose exec namenode bash /opt/kadi/hdfs/cargar-raw.sh
set -e

ORIGEN=/kadi-data/raw
if [ ! -d "$ORIGEN" ]; then
  echo "No existe $ORIGEN; corre primero la ingesta." >&2
  exit 1
fi

for dir in msp chirps openmeteo sentinel1 poblacion cartografia opendengue; do
  if [ -d "$ORIGEN/$dir" ]; then
    hdfs dfs -mkdir -p "/raw/$dir"
    hdfs dfs -put -f "$ORIGEN/$dir/." "/raw/$dir/"
    echo "/raw/$dir: $(hdfs dfs -count /raw/$dir | awk '{print $2 " archivos, " $3 " bytes"}')"
  fi
done
[ -f "$ORIGEN/calendario_semanas.csv" ] && hdfs dfs -put -f "$ORIGEN/calendario_semanas.csv" /raw/
echo "Carga a /raw terminada."
