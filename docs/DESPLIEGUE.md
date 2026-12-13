# Despliegue en AWS

Arquitectura usada: cuatro instancias EC2 y dos API Gateway HTTP (stage `desarrollo`).

| Instancia | Contenido | Puertos |
|---|---|---|
| FRONTEND | nginx con la SPA | 80 |
| CORE | ms-productos, ms-identidad, ms-carrito | 8081, 8082, 8083 |
| PAGOS-MONITOREO | ms-pagos, ms-monitoreo, ms-email | 8085, 8086, 8084 |
| MENSAJERIA | RabbitMQ, Kafka, Kafka UI, DynamoDB Local | 5672, 15672, 9092, 8088, 8000 |

Los Security Groups deben permitir entre instancias los puertos de la tabla (y 15672 / 8088 desde tu IP
para las consolas). Con IP elástica las instancias conservan su dirección al detenerse; los datos de Docker
se conservan en los volúmenes, salvo DynamoDB Local, que es en memoria.

## 1. Preparar cada instancia

```bash
git clone https://github.com/Sxtnix/Cloud-Native.git
cd Cloud-Native/deploy/aws
cp .env.example .env
```

Completa en `.env` las IP privadas o públicas (`CORE_HOST`, `PAGOS_HOST`, `MENSAJERIA_HOST`) y las
credenciales de correo.

## 2. Levantar los servicios

Primero la mensajería, luego el resto.

```bash
# MENSAJERIA
docker compose -f docker-compose.mensajeria.yml up -d
./mensajeria/kafka-topicos.sh
./mensajeria/rabbitmq-extras.sh      # exchange topic y cola de notificaciones con DLQ (opcional)

# CORE
docker compose -f docker-compose.core.yml up -d --build

# PAGOS-MONITOREO
docker compose -f docker-compose.pagos.yml up -d --build

# FRONTEND
docker compose -f docker-compose.frontend.yml up -d --build
```

## 3. API Gateway

El frontend se sirve por HTTPS, así que el backend también debe ser HTTPS (si no, el navegador bloquea las
llamadas por contenido mixto). Se usan dos APIs HTTP con stage `desarrollo`:

1. Una para el **backend** con las rutas explícitas de cada microservicio.
2. Otra para el **frontend** con `GET /` y `GET /{archivo}` hacia la instancia FRONTEND.

Desde CloudShell:

```bash
export AWS_PAGER=""
cd deploy/aws/api-gateway

python3 sincronizar_rutas.py backend --api-id <ID_BACKEND> --core <IP_CORE> --pagos <IP_PAGOS>
python3 sincronizar_rutas.py backend --api-id <ID_BACKEND> --core <IP_CORE> --pagos <IP_PAGOS> --aplicar

python3 sincronizar_rutas.py frontend --api-id <ID_FRONTEND> --frontend <IP_FRONTEND> --aplicar
```

Sin `--aplicar` solo muestra el plan. Configura el CORS de la API de backend con el origen de la API del
frontend (métodos `GET,POST,PUT,PATCH,DELETE,OPTIONS`, cabeceras `authorization,content-type`).

## 4. Frontend

Edita `pedidos360-frontend/src/environments/environment.prod.ts`:

- `API`: URL del API Gateway de backend, incluido el stage.
- `FRONTEND`: URL del API Gateway del frontend con `/` final. Debe coincidir exactamente con la redirect URI
  registrada en Azure Entra ID (SPA).
- `MENSAJERIA`: host usado por los enlaces del dashboard a RabbitMQ y Kafka UI.

La imagen se construye con `--base-href=/desarrollo/` (variable `BASE_HREF`) porque la app cuelga del stage.

## 5. Comprobar

```bash
curl https://<API_BACKEND>/desarrollo/productos
docker compose -f docker-compose.pagos.yml logs -f ms-pagos
docker exec rabbitmq rabbitmqctl list_queues name messages consumers
```

## Webpay y antifraude

- Variables de `ms-pagos`: `WEBPAY_BASE_URL`, `WEBPAY_COMMERCE_CODE`, `WEBPAY_API_KEY` (por defecto las de
  integración de Transbank).
- `ANTIFRAUDE_BLOQUEO_SEGUNDOS` define cuánto dura el bloqueo global tras una alerta (600 por defecto).
- Para probar el bloqueo usa el botón de prueba antifraude del checkout y espera a que expire para volver a pagar.
