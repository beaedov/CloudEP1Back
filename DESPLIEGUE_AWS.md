# Despliegue de Pedidos360 en AWS (paso a paso)

Arquitectura de despliegue (la más simple posible):

| Componente | Servicio AWS |
|---|---|
| Base de datos cloud | **Amazon RDS** PostgreSQL |
| RabbitMQ (2 nodos), Kafka (3 ZK + 3 brokers), Kafka-UI y los 5 microservicios | **1 instancia EC2** con Docker Compose |
| API Manager (valida el JWT de Entra ID) | **Amazon API Gateway** (HTTP API + JWT authorizer) |
| Frontend Angular | **AWS Amplify Hosting** (o S3 + CloudFront) |
| IDaaS | **Microsoft Entra ID** (ya existente) |

```
Navegador ──► Amplify (Angular, HTTPS) ──login──► Entra ID ──► JWT
    │
    └── Bearer JWT ──► API Gateway (JWT authorizer) ──► EC2 :8081/:8095/:8096/:8097/:8099 ──► RDS
```

---

## 1. EC2 (≈15 min)

1. **EC2 → Launch instance**
   - Nombre: `pedidos360-server`
   - AMI: **Amazon Linux 2023**
   - Tipo: **t3.large** (8 GB RAM). Si no está permitido, `t3.medium` (el script agrega swap).
   - Key pair: crear/usar una (`.pem`)
   - Almacenamiento: **20 GB**
   - Security group nuevo `pedidos360-sg` con reglas de entrada:

   | Puerto | Origen | Para |
   |---|---|---|
   | 22 | My IP | SSH |
   | 8081, 8095-8099 | 0.0.0.0/0 | Microservicios (los llama API Gateway) |
   | 8090 | My IP | Kafka-UI |
   | 15672-15673 | My IP | Consolas RabbitMQ (nodo 1 y 2) |

2. **Elastic IP**: EC2 → Elastic IPs → Allocate → Associate a la instancia.
   (Así la IP no cambia si la instancia se reinicia y API Gateway sigue apuntando bien.)

3. Conectarse por SSH (o "EC2 Instance Connect" desde la consola) y ejecutar:

```bash
git clone https://github.com/beaedov/CloudEP1Back.git
cd CloudEP1Back
bash deploy/setup-ec2.sh
exit          # volver a entrar para que docker funcione sin sudo
```

## 2. RDS PostgreSQL (≈10 min de espera)

1. **RDS → Create database**
   - Standard create · **PostgreSQL**
   - Template: **Free tier** (o Dev/Test)
   - DB instance identifier: `pedidos360-db`
   - Master username: `postgres` · Master password: (anotar)
   - Instance: `db.t3.micro` · Storage 20 GB
   - Connectivity: **Connect to an EC2 compute resource** → elegir `pedidos360-server`
     (AWS configura solo los security groups para que la EC2 llegue al puerto 5432)
   - Additional configuration → **Initial database name: `pedidos360`**
2. Cuando quede *Available*, copiar el **Endpoint**.

## 3. Levantar todo en la EC2 (≈10 min)

```bash
cd CloudEP1Back
cp deploy/.env.example deploy/.env
nano deploy/.env          # pegar el endpoint de RDS y la contraseña

bash deploy/levantar-infra.sh       # RabbitMQ (2 nodos) + Kafka (3 ZK + 3 brokers) + Kafka-UI
bash deploy/iniciar-servicios.sh    # compila y levanta los 5 microservicios
tail -f deploy/logs/backend.log     # esperar "Started BackendApplication"
```

Verificar desde el navegador:
- Kafka-UI: `http://<ELASTIC-IP>:8090` → brokers 3, tópicos `pedidos-eventos` y `pedidos-metricas` (3 particiones, RF 3)
- RabbitMQ: `http://<ELASTIC-IP>:15672` (admin / admin123) → Overview muestra **2 nodos**
- Admin RabbitMQ: `http://<ELASTIC-IP>:8099/api/rabbit-admin/nodos`
- Admin Kafka: `http://<ELASTIC-IP>:8095/api/kafka-admin/topicos`

## 4. API Gateway como API Manager (≈15 min)

1. **API Gateway → Create API → HTTP API → Build**
   - Nombre: `pedidos360-api` → Next (rutas se crean después) → Stage `$default` (auto-deploy) → Create
2. **Routes → Create** (una por fila) y en cada una **Attach integration → HTTP URI**:

| Método | Ruta | Integración (HTTP URI) |
|---|---|---|
| ANY | `/api/pedidos` | `http://<ELASTIC-IP>:8081/api/pedidos` |
| ANY | `/api/pedidos/{proxy+}` | `http://<ELASTIC-IP>:8081/api/pedidos/{proxy}` |
| GET | `/api/reportes/{proxy+}` | `http://<ELASTIC-IP>:8096/api/reportes/{proxy}` |
| GET | `/api/auditoria/{proxy+}` | `http://<ELASTIC-IP>:8097/api/auditoria/{proxy}` |
| ANY | `/api/kafka-admin/{proxy+}` | `http://<ELASTIC-IP>:8095/api/kafka-admin/{proxy}` |
| ANY | `/api/rabbit-admin/{proxy+}` | `http://<ELASTIC-IP>:8099/api/rabbit-admin/{proxy}` |

3. **Authorization → Manage authorizers → Create → JWT**
   - Name: `entra-id`
   - Identity source: `$request.header.Authorization`
   - **Issuer** y **Audience**: iniciar sesión en el frontend local, copiar el token (DevTools → Network →
     petición a `/api/pedidos` → header `Authorization`, sin "Bearer ") y pegarlo en https://jwt.ms
     - Issuer = valor de `iss` (ej. `https://sts.windows.net/2c0cebc1-13dd-4019-a6cc-ea325b462603/`)
     - Audience = valor de `aud` (ej. `api://evaluacion1cloud.onmicrosoft.com/pedidos360`)
   - **Attach** el authorizer a **todas las rutas** (Authorization → seleccionar ruta → `entra-id`)
4. **CORS → Configure**
   - Allow origins: `http://localhost:4200` y la URL del frontend de Amplify (paso 5)
   - Allow methods: `GET, POST, PUT, DELETE, OPTIONS`
   - Allow headers: `authorization, content-type`
5. Copiar la **Invoke URL** (ej. `https://abc123.execute-api.us-east-1.amazonaws.com`).

Prueba del JWT (para el video):
```bash
curl -i https://<INVOKE-URL>/api/pedidos                                   # 401 Unauthorized (sin token)
curl -i -H "Authorization: Bearer token-falso" https://<INVOKE-URL>/api/pedidos   # 401
curl -i -H "Authorization: Bearer <TOKEN-REAL>" https://<INVOKE-URL>/api/pedidos  # 200 OK
```

## 5. Frontend en Amplify (≈10 min)

1. En el repo del frontend, editar `src/environments/environment.prod.ts` → `apiBaseUrl` = Invoke URL.
2. Compilar:
   ```bash
   npm install
   npx ng build --configuration production
   ```
3. Comprimir **el contenido** de `dist/pedidos360-frontend/` (el `index.html` debe quedar en la raíz del .zip).
4. **AWS Amplify → Create new app → Deploy without Git** → arrastrar el .zip → Save and deploy.
   Copiar la URL (`https://dev.xxxxx.amplifyapp.com`).
   > Si la cuenta no permite Amplify: subir el contenido a un bucket **S3** y crear una distribución
   > **CloudFront** con ese bucket como origen y *Default root object* `index.html`.
5. **Entra ID → App registrations → (app del frontend) → Authentication → Single-page application →
   Add URI** → pegar la URL de Amplify. (Entra ID exige HTTPS para URLs que no son localhost.)
6. Agregar la URL de Amplify en el CORS de API Gateway (paso 4.4).

## 6. Checklist para el video

- [ ] Consola AWS: API Gateway con rutas, authorizer JWT e integraciones
- [ ] curl/Postman: 401 sin token, 401 token inválido, 200 token válido
- [ ] Entra ID: tenant + usuarios + app registrada
- [ ] Frontend en Amplify: login → JWT (jwt.ms) → listar/crear/eliminar pedidos (DevTools → Network muestra la Invoke URL)
- [ ] EC2 corriendo, `docker ps`, RDS *Available*
- [ ] RabbitMQ: 2 nodos, 3 colas + 3 DLQ, exchanges `pedidos.topic` (topic) y `pedidos.dlx` (direct)
- [ ] Crear pedido con producto "error" → mensaje en DLQ → log `[DLQ] Mensaje no entregado`
- [ ] Kafka-UI: 3 brokers, 2 tópicos con 3 particiones y 3 réplicas, mensajes y consumer groups
- [ ] Postman: ms-rabbit-admin y ms-kafka-admin creando y eliminando recursos

## Importante (AWS Academy / Learner Lab)

- Al terminar la sesión del laboratorio las instancias se **detienen**. Al volver: iniciar la EC2 y ejecutar
  `bash deploy/levantar-infra.sh && bash deploy/iniciar-servicios.sh`.
- **Grabar el video con todo encendido** y luego detener la EC2 y RDS para no gastar créditos.
