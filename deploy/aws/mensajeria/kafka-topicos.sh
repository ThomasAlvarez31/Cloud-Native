#!/usr/bin/env bash
# Crea los tópicos de Pedidos360 en el broker local.
set -euo pipefail

for t in pedidos360.navegacion pedidos360.monitoreo pedidos360.alertas; do
  docker exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:19092 \
    --create --if-not-exists --topic "$t" --partitions 3 --replication-factor 1
done

docker exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:19092 --list
