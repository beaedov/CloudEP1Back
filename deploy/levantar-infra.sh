#!/bin/bash
# Levanta el clúster RabbitMQ (2 nodos) y la arquitectura Kafka (3 ZooKeeper + 3 brokers + Kafka-UI)
set -e
cd "$(dirname "$0")/.."

docker compose -f infra/rabbitmq/docker-compose.yml up -d
docker compose -f infra/kafka/docker-compose.yml up -d

echo "Esperando 40 s a que arranquen los brokers..."
sleep 40
docker ps --format "table {{.Names}}\t{{.Status}}\t{{.Ports}}"

# Verificación del clúster RabbitMQ (deben aparecer los 2 nodos en 'Running Nodes')
docker exec $(docker ps -qf "name=rabbitmq-1") rabbitmq-diagnostics cluster_status | sed -n '/Running Nodes/,/^$/p'
