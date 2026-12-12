#!/bin/sh
# Crea los tópicos que falten. Retención ilimitada para poder reproducir el histórico.
set -e

TOPICS="casos-reportados clima satelite-agua alertas-riesgo ingesta-errores"
topics() { /opt/kafka/bin/kafka-topics.sh --bootstrap-server kafka:9092 "$@"; }

existentes=$(topics --list)
for topic in $TOPICS; do
  if ! echo "$existentes" | grep -qx "$topic"; then
    topics --create --if-not-exists --topic "$topic" --partitions 3 --replication-factor 1 --config retention.ms=-1
  fi
done
echo "Kafka listo."
