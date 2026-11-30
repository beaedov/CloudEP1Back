# Pedidos360 · Backend (microservicios)

Backend del sistema **Pedidos360** — asignatura **DSY1107 Desarrollo Cloud Native I** (EFT).

Solución distribuida basada en microservicios Spring Boot, integrada con:
**Microsoft Entra ID** (IDaaS), **API Manager**, **clúster RabbitMQ** (2 nodos) y **arquitectura Kafka** (3 ZooKeeper + 3 brokers).

## Arquitectura

```
Frontend Angular ──login OIDC──► Microsoft Entra ID (tenant) ──► JWT
       │
       │  Authorization: Bearer <JWT>
       ▼
  API Manager (valida JWT) ──► backend Pedidos360 (:8081) ──► PostgreSQL cloud
                                     │                │
                     RabbitMQ (topic)│                │Kafka (pedidos-eventos)
                                     ▼                ▼
             ┌──────── pedidos.topic ────────┐   ms-auditoria (:8097) / ms-reporteria (:8096)
             │ pedido.*      pedido.creado   │          │
             ▼               ▼          ▼    │          └──► pedidos-metricas
     notificaciones.queue  tickets  documentos
             │ (nack)        │          │
             └──── pedidos.dlx (direct) ────► 3 DLQ ──► DeadLetterConsumer (log)

  ms-rabbit-admin (:8099)  -> administra colas, exchanges y bindings
  ms-kafka-admin  (:8095)  -> administra tópicos, configuraciones y consumer groups
```

## Componentes

| Carpeta | Puerto | Rol |
|---|---|---|
| `/` (backend) | 8081 | API REST de pedidos (CRUD), valida JWT de Entra ID, JPA, productor RabbitMQ y Kafka, consumidores RabbitMQ y DLQ |
| `ms-auditoria` | 8097 | Consumidor Kafka de `pedidos-eventos` (registro de auditoría) |
| `ms-reporteria` | 8096 | Consumidor Kafka de `pedidos-eventos`, productor de `pedidos-metricas` |
| `ms-kafka-admin` | 8095 | Administración Kafka: crear / modificar / eliminar tópicos y configuraciones |
| `ms-rabbit-admin` | 8099 | Administración RabbitMQ: crear / eliminar colas, exchanges y bindings |
| `infra/rabbitmq` | 5672-5673 / 15672-15673 | docker-compose del clúster RabbitMQ (2 nodos) |
| `infra/kafka` | 9092-9094 / UI 8090 | docker-compose de 3 ZooKeeper + 3 brokers + Kafka-UI |

## RabbitMQ

- **Exchange topic** `pedidos.topic`: enruta eventos `pedido.creado`, `pedido.actualizado`, `pedido.eliminado`.
- **Exchange direct** `pedidos.dlx`: Dead Letter Exchange.
- **3 colas de negocio**, cada una con su **DLQ**:

| Cola | Binding | DLQ |
|---|---|---|
| `pedidos.notificaciones.queue` | `pedido.*` | `pedidos.notificaciones.dlq` |
| `pedidos.tickets.queue` | `pedido.creado` | `pedidos.tickets.dlq` |
| `pedidos.documentos.queue` | `pedido.creado` | `pedidos.documentos.dlq` |

Si el consumidor falla hace `basicNack(requeue=false)` → el mensaje pasa por `pedidos.dlx` a su DLQ →
`DeadLetterConsumer` lo registra en el log con cola de origen, motivo e intentos (header `x-death`).

**Prueba:** crear un pedido cuyo producto contenga la palabra `error` → aparece `[DLQ] Mensaje no entregado` en el log.

## Kafka

- 3 nodos ZooKeeper (quórum: tolera la caída de 1) y 3 brokers (`replication-factor 3`, `min.insync.replicas 2`).
- Tópicos `pedidos-eventos` y `pedidos-metricas`: **3 particiones y 3 réplicas** cada uno (+ sus `.DLT`).
- Productor con `acks=all` e idempotencia; consumer groups independientes en auditoría y reportería.

## Variables de entorno

| Variable | Ejemplo | Uso |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://<host>:5432/pedidos360?sslmode=require` | Base de datos cloud (sin ella usa H2 en memoria) |
| `DB_USER` / `DB_PASS` | | Credenciales de la BD |
| `RABBIT_ADDRESSES` | `<ip>:5672,<ip>:5673` | Nodos del clúster RabbitMQ |
| `RABBIT_USER` / `RABBIT_PASS` | `admin` / `admin123` | |
| `RABBIT_MGMT_URL` | `http://<ip>:15672` | Consola RabbitMQ (ms-rabbit-admin) |
| `KAFKA_BOOTSTRAP` | `<ip>:9092,<ip>:9093,<ip>:9094` | Brokers Kafka |
| `FRONTEND_URL` | `https://<frontend-desplegado>` | Origen CORS permitido |

## Cómo levantar

```bash
# 1. Infraestructura
cd infra/rabbitmq && docker compose up -d
cd ../kafka && docker compose up -d          # Kafka-UI: http://<host>:8090

# 2. Microservicios (cada uno en su carpeta)
./mvnw clean package
java -jar target/*.jar
```

## Despliegue en AWS

Ver **[DESPLIEGUE_AWS.md](DESPLIEGUE_AWS.md)** (EC2 + RDS + API Gateway + Amplify) y los scripts en `deploy/`.

## Endpoints principales

**Backend** (`/api/pedidos`, requiere JWT): `GET`, `GET /{id}`, `POST` (scope `Pedidos.Create`), `PUT /{id}`, `DELETE /{id}`

**ms-rabbit-admin** (`/api/rabbit-admin`):
`GET /nodos` · `GET|POST /colas` · `GET|DELETE /colas/{nombre}` · `DELETE /colas/{nombre}/mensajes` ·
`GET|POST /exchanges` · `DELETE /exchanges/{nombre}` · `GET|POST|DELETE /bindings`

```json
POST /api/rabbit-admin/colas      { "nombre": "demo.queue", "deadLetterExchange": "pedidos.dlx", "deadLetterRoutingKey": "demo.dead" }
POST /api/rabbit-admin/exchanges  { "nombre": "demo.topic", "tipo": "topic" }
POST /api/rabbit-admin/bindings   { "cola": "demo.queue", "exchange": "demo.topic", "routingKey": "demo.#" }
```

**ms-kafka-admin** (`/api/kafka-admin`):
`GET /cluster` · `GET|POST /topicos` · `GET|DELETE /topicos/{nombre}` · `PUT /topicos/{nombre}/configuracion` ·
`PUT /topicos/{nombre}/particiones` · `GET /grupos` · `GET|DELETE /grupos/{grupo}`

## Autores

Benjamín Aedo
