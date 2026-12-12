#!/bin/bash
# Crea las carpetas base de HDFS. Se corre en cada arranque: las que ya existen no se tocan.
set -e
hdfs dfs -mkdir -p /raw /processed /models /checkpoints /spark-logs
echo "HDFS listo."
