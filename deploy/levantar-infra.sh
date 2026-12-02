#!/bin/bash
set -e
cd "$(dirname "$0")/.."

docker compose -f infra/rabbitmq/docker-compose.yml up -d
docker compose -f infra/kafka/docker-compose.yml up -d

echo "Esperando 40 s a que arranquen los brokers..."
sleep 40
docker ps --format "table {{.Names}}\t{{.Status}}\t{{.Ports}}"

docker exec $(docker ps -qf "name=rabbitmq-1") rabbitmq-diagnostics cluster_status | sed -n '/Running Nodes/,/^$/p'
