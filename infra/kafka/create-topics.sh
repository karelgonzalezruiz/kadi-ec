#!/bin/sh
# Crea los tópicos del sistema. Retención ilimitada para poder reproducir el histórico.
set -e

BOOTSTRAP=kafka:9092
TOPICS="casos-reportados clima satelite-agua alertas-riesgo ingesta-errores"

for topic in $TOPICS; do
  /opt/kafka/bin/kafka-topics.sh --bootstrap-server "$BOOTSTRAP" \
    --create --if-not-exists --topic "$topic" \
    --partitions 3 --replication-factor 1 \
    --config retention.ms=-1
done

/opt/kafka/bin/kafka-topics.sh --bootstrap-server "$BOOTSTRAP" --list
echo "Kafka listo."
