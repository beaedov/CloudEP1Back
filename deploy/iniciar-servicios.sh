#!/bin/bash
# =====================================================================
# Compila y levanta los 5 microservicios en segundo plano.
# Lee las variables de deploy/.env (copiar desde deploy/.env.example).
# Logs en deploy/logs/<servicio>.log
# =====================================================================
set -e
cd "$(dirname "$0")/.."
RAIZ=$(pwd)

set -a; source deploy/.env; set +a
mkdir -p deploy/logs

iniciar() {   # $1 = carpeta, $2 = nombre
  echo ">> Compilando $2..."
  (cd "$RAIZ/$1" && chmod +x mvnw && ./mvnw -q clean package -DskipTests)
  pkill -f "$2.*\.jar" || true
  JAR=$(ls "$RAIZ/$1"/target/*.jar | grep -v original | head -1)
  nohup java -Xmx256m -jar "$JAR" > "deploy/logs/$2.log" 2>&1 &
  echo "   $2 iniciado (log: deploy/logs/$2.log)"
}

iniciar .               backend
iniciar ms-kafka-admin  ms-kafka-admin
iniciar ms-rabbit-admin ms-rabbit-admin
iniciar ms-reporteria   ms-reporteria
iniciar ms-auditoria    ms-auditoria

echo ""
echo "Servicios iniciándose. Revisa con:  tail -f deploy/logs/backend.log"
