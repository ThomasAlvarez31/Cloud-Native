# Pedidos360

![CI](https://github.com/Sxtnix/Cloud-Native/actions/workflows/ci.yml/badge.svg)

E-commerce con arquitectura de microservicios, desarrollado para **Desarrollo Cloud Native I (DSY1107)**.
Login con Microsoft Entra ID, pagos con **Webpay Plus** (ambiente de pruebas de Transbank), motor
**antifraude**, correos asíncronos con **RabbitMQ**, monitoreo con **Kafka**, recomendaciones en vivo sobre
**DynamoDB** y despliegue en **AWS** (EC2 + API Gateway).

## Stack

| Capa | Tecnología |
|---|---|
| Frontend | Angular 17 (standalone), MSAL, nginx |
| Backend | Java 17, Spring Boot 3.2, Spring Security (JWT), Spring Data JPA, H2 |
| Mensajería | RabbitMQ (colas con DLQ), Apache Kafka (KRaft) |
| NoSQL | DynamoDB Local |
| Pagos | Transbank Webpay Plus (integración) |
| Infra | Docker Compose, AWS EC2, API Gateway HTTP |

## Arquitectura

```mermaid
flowchart LR
    U([Navegador]) --> FE[Frontend Angular + nginx]
    U -->|HTTPS| GW[API Gateway]
    GW --> PR[ms-productos :8081]
    GW --> ID[ms-identidad :8082]
    GW --> CA[ms-carrito :8083]
    GW --> PA[ms-pagos :8085]
    GW --> MO[ms-monitoreo :8086]

    PA -->|resultado del pago| RMQ{{RabbitMQ}}
    RMQ -->|pagos.resultado| CA
    CA -->|emails| RMQ
    RMQ -->|emails| EM[ms-email :8084]
    EM --> SMTP[(SMTP)]

    PR -->|navegacion| K{{Kafka}}
    CA -->|navegacion / monitoreo| K
    PA -->|alertas| K
    K --> MO
    MO --> DDB[(DynamoDB)]
    PA <-->|crear y confirmar| WP[Transbank Webpay]
```

- **ms-productos**: catálogo y búsqueda.
- **ms-identidad**: perfil y rol del usuario autenticado.
- **ms-carrito**: carrito, pedidos y estados logísticos. Consume el resultado del pago.
- **ms-pagos**: pago con tarjeta, transferencia o Webpay; antifraude; publica el resultado en RabbitMQ.
- **ms-email**: envía los comprobantes consumiendo la cola `pedidos360.emails`.
- **ms-monitoreo**: consume Kafka, calcula recomendaciones, expone métricas y administración de brokers.

### Pago con Webpay

1. El frontend crea el pedido (`POST /carrito/checkout`) y llama a `POST /pagos/webpay/iniciar`.
2. `ms-pagos` crea la transacción en Transbank y devuelve `token` y `url`.
3. El navegador se redirige a Webpay (formulario `POST` con `token_ws`).
4. Webpay vuelve a `/checkout?token_ws=...`; el frontend envía el token a `POST /pagos/procesar`.
5. `ms-pagos` confirma con Transbank, valida que la orden y el monto correspondan al pedido, guarda el pago y
   publica el resultado.

Tarjeta de prueba: VISA `4051 8856 0044 6623`, CVV `123`, cualquier fecha futura. En el banco simulado:
RUT `11.111.111-1`, clave `123`.

### Antifraude

Si una misma tarjeta se repite **más de 3 veces en 10 segundos** se bloquea la transacción, se guarda la alerta
(también se publica en `pedidos360.alertas`) y se bloquean **todos** los pagos durante
`ANTIFRAUDE_BLOQUEO_SEGUNDOS` (600 por defecto).

### Recomendaciones en vivo

`GET /analytics/recomendaciones` puntúa el catálogo según los últimos 20 eventos de navegación del usuario:
agregar al carrito pesa el triple que ver un producto y cada evento más antiguo pesa la mitad. El catálogo del
frontend consulta el endpoint cada 5 segundos.

## Estructura

```
├── ms-productos/  ms-identidad/  ms-carrito/  ms-pagos/  ms-email/  ms-monitoreo/
├── pedidos360-frontend/
├── deploy/aws/            compose por instancia, rutas de API Gateway, scripts de RabbitMQ y Kafka
├── docs/DESPLIEGUE.md     guía de despliegue en AWS
├── docker-compose.yml     stack completo local
└── .github/workflows/     CI (build y tests)
```

## Ejecución local

Requisitos: Docker. Opcional para desarrollo: Java 17, Maven y Node 20.

```bash
cp .env.example .env
docker compose up --build
```

| Servicio | URL |
|---|---|
| Tienda | http://localhost:4200 |
| RabbitMQ | http://localhost:15672 (guest / guest) |
| Kafka UI | http://localhost:8088 |

Para probar sin Azure pon `AUTH_BYPASS=true` en `.env`.

Tests de un módulo: `mvn -f ms-pagos/pom.xml verify`. Frontend: `cd pedidos360-frontend && npm ci && npm run build`.

## Despliegue en AWS

Cuatro instancias EC2 (frontend, core, pagos y mensajería) detrás de dos API Gateway HTTP, uno para el
backend y otro para servir el frontend por HTTPS. Los pasos están en [docs/DESPLIEGUE.md](docs/DESPLIEGUE.md).

Los valores de AWS del frontend están en `pedidos360-frontend/src/environments/environment.prod.ts`
(`API`, `FRONTEND` y `MENSAJERIA`): cámbialos por los de tu cuenta.

## Endpoints

Todos van por el API Gateway (`/desarrollo/...`) o directo al puerto del servicio.

| Servicio | Rutas |
|---|---|
| ms-productos | `GET/POST /productos`, `GET /productos/categorias`, `GET/PUT/DELETE /productos/{id}` |
| ms-identidad | `GET /usuarios`, `GET /usuarios/me`, `GET /usuarios/{id}`, `PUT /usuarios/{id}/rol` |
| ms-carrito | `GET /carrito`, `POST /carrito/items`, `PUT/DELETE /carrito/items/{id}`, `POST /carrito/checkout`, `GET /pedidos`, `GET /pedidos/{id}`, `PUT /pedidos/{id}/estado` |
| ms-pagos | `POST /pagos/procesar`, `GET /pagos/pedido/{id}`, `GET /pagos/alertas-fraude`, `POST /pagos/webpay/iniciar`, `POST /pagos/webpay/confirmar` |
| ms-monitoreo | `GET /monitoreo/eventos`, `GET /monitoreo/estadisticas`, `GET /analytics/recomendaciones`, `GET /analytics/metricas-en-vivo`, `POST /analytics/eventos` |
| ms-email | `POST /emails/enviar` |

## Limitaciones conocidas

- Webpay usa el ambiente de integración de Transbank; para producción hay que cambiar `WEBPAY_*`.
- El WebSocket del dashboard (`ws://`) no funciona si la página se sirve por HTTPS; el dashboard usa las
  métricas por REST.
- Las rutas de API Gateway del despliegue no tienen autorizador JWT: cada microservicio valida el token de Azure.
- `ms-monitoreo` guarda los últimos 500 eventos en memoria y DynamoDB Local es volátil.
- Bases H2 en disco: para producción conviene MySQL o PostgreSQL (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`).

## Integrantes

- Thomas Alvarez
- Diego Diaz
