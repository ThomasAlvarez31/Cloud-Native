#!/usr/bin/env bash
# Ejecutar en la instancia de mensajería: ./rabbitmq-extras.sh
set -euo pipefail

rmq() { docker exec rabbitmq rabbitmqadmin -u guest -p guest "$@"; }

rmq declare exchange name=pedidos360.topic type=topic durable=true
rmq declare queue name=pedidos360.notificaciones.dlq durable=true
rmq declare queue name=pedidos360.notificaciones durable=true \
    arguments='{"x-dead-letter-exchange":"","x-dead-letter-routing-key":"pedidos360.notificaciones.dlq"}'
rmq declare binding source=pedidos360.topic destination=pedidos360.notificaciones routing_key='pedido.#'

docker exec rabbitmq rabbitmqctl list_queues name messages consumers
