# CHANGELOG - Pedidos360

## [2.0.0] - 2026-11-26

### Añadido
- `deploy/aws`: un compose por instancia (core, pagos, mensajería, frontend), script de rutas de API Gateway
  con modo de prueba y scripts de RabbitMQ y Kafka. Guía en `docs/DESPLIEGUE.md`.
- Workflow de CI (build y tests de cada módulo y del frontend) y `.gitattributes`.
- Variables `WEBPAY_*` y `ANTIFRAUDE_BLOQUEO_SEGUNDOS` en `docker-compose.yml` y `.env.example`.

### Cambiado
- Limpieza general de comentarios del código.
- README reescrito con diagrama de arquitectura; la guía de despliegue pasa a `docs/DESPLIEGUE.md`.
- Tests de `ms-pagos` ampliados (bloqueo global y validación de Webpay).

## [1.9.1] - 2026-11-25

### Añadido
- **Recomendaciones en vivo** en `ms-monitoreo`: puntaje por categoría y producto sobre los últimos 20 eventos,
  con mayor peso para agregar al carrito y decaimiento por antigüedad. Reemplaza la lista fija anterior.
- El catálogo consulta las recomendaciones cada 5 segundos.

### Corregido
- Error de compilación en el ordenamiento de recomendaciones (variable usada en lambda).
- Sin sesión, las recomendaciones consideran el historial anónimo y el del usuario de demostración.

## [1.9.0] - 2026-11-23

### Añadido
- **Webpay Plus real** (ambiente de integración de Transbank) en `ms-pagos`, configurable con `WEBPAY_*`.
- Flujo de redirección en el checkout: formulario `POST` con `token_ws`, retorno por `GET` y manejo de pago anulado.
- **Bloqueo antifraude global**: tras una alerta se rechazan todos los pagos durante
  `ANTIFRAUDE_BLOQUEO_SEGUNDOS` (600 por defecto).

### Corregido
- `ms-carrito` no deserializaba `PagoResultadoEvent` publicado por `ms-pagos`, por lo que los pedidos quedaban
  siempre en pendiente.
- Se valida que la orden y el monto de Webpay correspondan al pedido que se paga.
- El botón de prueba antifraude usa un pedido distinto en cada intento.

## [1.8.0] - 2026-11-20

### Añadido
- Despliegue en AWS: cuatro instancias EC2 y dos API Gateway HTTP (backend y frontend) con rutas explícitas.
- Imagen del frontend con `BASE_HREF` para servir la app bajo el stage `desarrollo`.
- Enlaces del dashboard a RabbitMQ y Kafka UI configurables por entorno.

### Corregido
- Contenido mixto: el frontend servido por HTTPS llamaba al backend por HTTP.
- Integraciones de API Gateway sin ruta de destino respondían 404.
- Configuración de Kafka para el broker de mensajería.

## [1.7.0] - 2026-11-16 — Corrección del faltante "sin proxy" + EP3/EP5 completos

### Corregido (faltante Evaluación 2: "No usar Proxy en el backend")
- **Eliminado por completo el proxy de pagos de `ms-carrito`**: se borraron `PagoClient`, `PagoRequest`,
  `POST /pedidos/{id}/pago`, `PUT /pedidos/{id}/confirmar-pago`, la variable `PAGOS_SERVICE_URL` y el permiso
  especial en `SecurityConfig`. El frontend ya llamaba directo a ms-pagos; ahora el backend también.
- **`ms-pagos` sin llamada HTTP de vuelta**: se eliminó `RestTemplate`/`app.carrito.url`. El resultado del pago
  se publica en RabbitMQ (`pedidos360.pagos.resultado`) y lo consume `ms-carrito` (`PagoResultadoListener`,
  ACK/NACK manual, idempotente) para actualizar el pedido, enviar el correo y registrar el evento de monitoreo.
- `docker-compose.yml` coherente con lo anterior: fuera `PAGOS_SERVICE_URL` y `app.carrito.url`; dentro
  `RABBITMQ_*` y `KAFKA_BOOTSTRAP_SERVERS` para `ms-pagos` y `depends_on` de brokers.

### Añadido / completado
- **EP3 en `ms-pagos`**: starter AMQP, `RabbitConfig` (DirectExchange + cola + DLQ + binding) y
  `PagoEventPublisher.publicarResultadoPago(...)`.
- **EP5 en `ms-pagos`**: `spring-kafka` y publicación real de alertas antifraude en `pedidos360.alertas`
  (antes solo existía el consumidor). La alerta viaja con la excepción `TransaccionFraudeException` y se
  persiste aunque la transacción se bloquee (`noRollbackFor`).
- **Clickstream de carrito**: `ms-carrito` publica `AGREGAR_CARRITO` en `pedidos360.navegacion` con
  `MonitorPublisher.publicarNavegacion(...)` (usuario, producto, categoría, precio) → alimenta DynamoDB y
  recomendaciones.
- **DynamoDB real en `ms-monitoreo`**: AWS SDK v2 (`software.amazon.awssdk:dynamodb`), tabla
  `pedidos360_navegacion` (PK `usuarioId` + SK `eventoId`), creación automática, consultas y conteos; mantiene
  fallback en memoria si DynamoDB no está disponible (`DYNAMODB_ENABLED=false` lo fuerza).
- **Frontend**: `emailCliente` en `SolicitudPago` (correo MSAL) para que el comprobante salga por RabbitMQ;
  `apiPagosUrl`/`apiMonitoreoUrl` agregadas al `protectedResourceMap` de MSAL (evita 401 en producción); botón
  **"Ver detalle"** en el catálogo que llama `GET /productos/{id}` y dispara `VER_PRODUCTO`.
- **Nombres centralizados** en `application.yml` para RabbitMQ (ms-carrito/ms-pagos), tópicos Kafka
  (ms-monitoreo) y DynamoDB (tabla/endpoint/region).

### Pruebas
- `ms-pagos`: 13 pruebas (8 de servicio + 5 nuevas de la regla antifraude).
- `ms-carrito`: 22 pruebas (resultado de pago por evento, idempotencia y restauración del carrito).
- `ms-monitoreo`: 8 pruebas (consumidores de monitoreo/navegación/alertas y store).
- **Total: 62 pruebas en verde** (7 + 2 + 22 + 13 + 10 + 8) y build de Angular sin errores.

## [1.6.0] - 2026-10-07 — Login real, correo Gmail y stack verificado end-to-end
### Añadido
- **`environment.docker.ts`** (nuevo): perfil de build para el contenedor frontend con **login real de Microsoft Entra ID** (`authBypass: false`), `redirectUri http://localhost:4200/` y URLs de localhost (18081/8082/8083). Se elige con la variable `NG_BUILD_CONFIG=docker` del `.env`.
- **`NG_BUILD_CONFIG` en el frontend**: `Dockerfile` con `ARG NG_BUILD_CONFIG=production` y `docker-compose.yml` con `NG_BUILD_CONFIG: ${NG_BUILD_CONFIG:-production}`. Sin `.env` el build es de producción (`environment.prod.ts` = login + API Gateway) — listo para que Tomy suba a AWS sin cambios.
- **Frontend en Docker publica `80:80` y `4200:80`**: el `4200` es la URI de redirección que Azure tiene registrada para pruebas locales y el login así funciona sin tocar nada.
- **Fix de Kafka en modo KRaft**: `KAFKA_LISTENERS` sin IP (solo puerto) porque el modo KRaft de `apache/kafka:3.9.0` rechaza `0.0.0.0` como host no enrutable; ahora `ms-monitoreo` consume el tópico y el monitoreo queda end-to-end.
- **Correo real por Gmail (SMTP) configurado**: credenciales solo en el `.env` (`.env.example` documenta `MAIL_USERNAME`/`MAIL_PASSWORD`/`MAIL_FROM`); verificado enviando 4 correos reales a `diegoxmegalala@gmail.com` (pedidos registrado/aprobado/rechazado), colas en 0.
- `.env.example`, `README.md` y `despliege.tommy` actualizados con el nuevo build, los puertos 80/4200 y el estado real de lo verificado.

### Verificado (2026-10-07, stack completo de 9 contenedores)
- Kafka + monitoreo end-to-end: comprar → evento visible en `GET /monitoreo/eventos`.
- Correos reales por SMTP Gmail vía RabbitMQ → `ms-email`.
- Login real habilitado (backends devuelven 401 sin JWT; el frontend en 4200 con `authBypass: false` redirige al login de Microsoft).

## [1.5.0] - 2026-10-05 — Monitoreo con Kafka
### Añadido
- **Kafka como log de eventos de negocio (monitoreo)**, en paralelo a RabbitMQ (que sigue siendo quien entrega los correos): el tópico `pedidos360.monitoreo` recibe los mismos 4 eventos que la cola (`PEDIDO_REGISTRADO`, `PAGO_APROBADO`, `PAGO_RECHAZADO`, `CAMBIO_ESTADO`) con clave = `pedidoId` para que todos los eventos de un pedido se escriban en la misma partición y se lean en orden.
- **Productor en `ms-carrito`**: dependencia `spring-kafka`, variable `KAFKA_BOOTSTRAP_SERVERS` (por defecto `localhost:9092`) y clase `messaging/MonitorPublisher.java`, llamada desde `CarritoController` en checkout, pago aprobado, pago rechazado y cambio de estado. Si Kafka no está disponible solo se registra el error: la compra nunca falla.
- **Nuevo microservicio `ms-monitoreo`** (Spring Boot, puerto 8086, `Dockerfile` propio): consume el tópico con `@KafkaListener` (grupo de consumidor `ms-monitoreo`, JSON ilegible no detiene al consumidor), expone los últimos 500 eventos con su `topico`/`particion`/`offset` en `EventoMonitor`, mantiene contadores acumulados por tipo (`EventoStore`) y publica `GET /monitoreo/eventos?tipo=...` y `GET /monitoreo/estadisticas`; CORS y bypass igual que el resto de servicios.
- **`docker-compose.yml`**: servicio `kafka` (`apache/kafka:3.9.0` en modo KRaft, sin ZooKeeper, auto-creación de tópico, expuesto solo en `127.0.0.1:9094`), servicio `ms-monitoreo` (`depends_on: kafka`) y `KAFKA_BOOTSTRAP_SERVERS: kafka:9092` para `ms-carrito`. Total del stack: 9 contenedores.
- **6 pruebas nuevas en `ms-monitoreo`** (`EventoStoreTest` 4, `EventoConsumerTest` 2); `ms-carrito` sigue en 21. Total del proyecto: 54 pruebas en verde.
- Documentación de Kafka (qué es, tabla RabbitMQ vs Kafka, diagrama, API y receta de verificación) en `README.md` y `despliege.tommy`.
- `README.md` y `despliege.tommy` actualizados con `ms-monitoreo`, el puerto 8086, el servicio `kafka` y la sección de monitoreo.

### Limitaciones conocidas
- El flujo end-to-end con broker real (comprar y ver el evento en `GET /monitoreo/eventos`) quedó verificado posteriormente; la receta exacta está en `despliege.tommy`.
- `ms-monitoreo` guarda los eventos en memoria (ventana de 500): al reiniciarse se pierde el histórico local, pero el log completo permanece en Kafka.

## [1.4.0] - 2026-10-01 — Segunda evaluación
### Añadido
- **Métodos de pago simulados** en `ms-carrito`: `EstadoPago` (`PENDIENTE`/`APROBADO`/`RECHAZADO`), `MetodoPago` (`TARJETA_CREDITO`/`TARJETA_DEBITO`/`TRANSFERENCIA`) y flujo de checkout en dos pasos sin duplicar pedidos: `POST /carrito/checkout` crea el pedido en `PENDIENTE_PAGO` y vacía el carrito; `POST /pedidos/{id}/pago` aprueba (`CONFIRMADO`+`APROBADO`) o rechaza (`CANCELADO`+`RECHAZADO`, restaurando el carrito). Un pago repetido devuelve 400.
- **Estados de pedido ampliados**: `PENDIENTE_PAGO`, `CONFIRMADO` (pagado), `EN_PREPARACION`, `ENVIADO`, `ENTREGADO`, `CANCELADO`; `PUT /pedidos/{id}/estado` para avanzar estados con validación de transiciones.
- **Gestión completa de cantidades del carrito**: `PUT /carrito/items/{id}` para aumentar/disminuir, validación de cantidades y de stock, y propiedad por usuario (403 si un usuario toca el carrito de otro).
- **Catálogo con filtros e imágenes**: `imagenUrl` en `Producto`, `GET /productos/categorias`, filtros combinados `?nombre=&categoria=` en `GET /productos` y datos de ejemplo con fotografías reales.
- **Tres eventos de correo** publicados por `ms-carrito`: `PEDIDO_REGISTRADO`, `PAGO_APROBADO`, `PAGO_RECHAZADO` (una sola vez por evento), con plantillas HTML en `PlantillaEmails`.
- **Reintentos y DLQ**: cola `pedidos360.emails` con `x-dead-letter-*` a `pedidos360.emails.dlq` declarada en ambos servicios, y `spring.rabbitmq.listener.simple` con 3 intentos en `ms-email`.
- **Nuevo microservicio `ms-pagos`** (Spring Boot, puerto 8085): microservicio separado que decide y registra el pago simulado (`POST /pagos`, `GET /pagos/pedido/{id}`), con entidad `Pago` (a lo sumo uno por pedido), JWT de Azure validado, CORS y pruebas unitarias. *(En 1.7.0 el `PagoClient` se eliminó: el frontend lo llama directo y el resultado vuelve por RabbitMQ; ver "sin proxy".)*
- **Frontend rediseñado como tienda comercial**: página de inicio (banner, categorías, destacados, footer), catálogo con chips de categoría y búsqueda, carrito con stepper de cantidades y resumen, **checkout con selección de método de pago** y resultados de compra, historial de pedidos filtrable y expandible, navbar con buscador/campana/contador de carrito y notificaciones visuales (toasts + campana).
- `.env.example` con todas las variables (sin credenciales) y volúmenes `carrito-data` y `pagos-data` en `docker-compose.yml` para que pedidos y pagos sobrevivan a reinicios.

### Corregido
- El evento de correo del checkout pasó de `PEDIDO_CONFIRMADO` a `PEDIDO_REGISTRADO`: con el pago simulado, el checkout ya no "confirma" la compra, solo la registra.
- `PRODUCTOS_SERVICE_URL` en `docker-compose.yml` (apuntaba a `localhost`, dentro del contenedor debe ser `http://ms-productos:8081/productos`).
- CORS de `ms-identidad` alineado con el resto de servicios (incluye el origen desplegado en `https://44.200.146.153`).
- `sourceEncoding` UTF-8 en los cuatro `pom.xml` (evita errores de compilación por tildes).
- Import de `filter` faltante en `navbar.component.ts` y ruta de importación de `toast.service` en `toast-container.component.ts` (el build de Angular fallaba).

### Cambiado
- `environment.ts` (local) queda con `authBypass: false`: el login con Microsoft Entra ID es el comportamiento por defecto también en local; `true` queda documentado como alternativa solo para pruebas sin Azure.
- `DatosDeEjemplo` (ms-productos) ya no depende de `AUTH_BYPASS`: siembra los 8 productos cuando la base arranca vacía (variable `CATALOGO_SEED`, por defecto `true`), para que el catálogo no salga en blanco en el primer despliegue con autenticación real.
- `despliege.tommy` ampliada con la sección **Dónde cambiar el tenant / client ID** (tabla archivo → línea exacta para un registro de Azure nuevo) y con el checklist de verificación actualizado al flujo real de checkout en dos pasos.

### Limitaciones conocidas
- El pago es **simulado**: no hay conexión con bancos ni se piden datos reales de tarjeta (los del formulario solo existen en el navegador).
- Con Docker Desktop + WSL2 instalados en el entorno local, `docker compose up -d --build` quedó verificado end-to-end (7 contenedores, compra aprobada/rechazada, RabbitMQ publica → consume → 3 reintentos → `pedidos360.emails.dlq`). Sigue sin verificarse el envío real por SMTP (falta una app password) y el login real con Microsoft Entra ID.

## [1.3.0] - 2026-09-28
### Añadido
- Nuevo microservicio **`ms-email`** (Spring Boot, puerto 8084): consume la cola durable `pedidos360.emails` en RabbitMQ y envía los correos por SMTP (`spring-boot-starter-mail`), con endpoint manual `POST /emails/enviar`, validación de JWT de Azure AD y pruebas unitarias (`EmailServiceTest`, `EmailListenerTest`).
- Integración de **RabbitMQ** en `ms-carrito`: al confirmar el checkout se publica el evento `PEDIDO_CONFIRMADO` (`{destino, asunto, cuerpo, tipo}`) en JSON. Si el broker no está disponible la compra no falla, solo se registra el error.
- Servicio `rabbitmq:3.13-management-alpine` en `docker-compose.yml` (AMQP 5672 + consola 15672) y variables `RABBITMQ_HOST/USERNAME/PASSWORD` para `ms-carrito` y `ms-email`.
- Credenciales SMTP por variables de entorno (`MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`), eliminando secretos del código.

## [1.2.0] - 2026-09-07
### Añadido
- Migración del frontend a **Angular**, implementando componentes modulares, enrutamiento, servicios tipados (`producto.service.ts`, `carrito.service.ts`, `usuario.service.ts`) y configuración moderna con MSAL para autenticación.
- Creación completa del microservicio **`ms-carrito`** (Spring Boot), incluyendo gestión de carritos, ítems, pedidos y modelos de persistencia JPA.
- Creación del microservicio **`ms-identidad`** (Spring Boot) para el manejo de usuarios y roles del sistema.
- Implementación completa del microservicio **`ms-productos`**, que hasta la versión anterior solo contaba con clases vacías: entidad, repositorio, servicio y controlador con endpoints CRUD funcionales.
- Implementación de pruebas unitarias para la lógica de servicios (`ProductoServiceTest`, `UsuarioServiceTest`, `CarritoServiceTest`).
- Creación de contenedores individuales mediante **Dockerfiles** para cada microservicio y el frontend, junto con la configuración de Nginx.
### Corregido
- Ruta del `application.yml` de `ms-productos`, que estaba en `src/resources/` y no era reconocida por Maven; se movió a `src/main/resources/`.
### Pendiente
- Registro de la aplicación en Azure Entra ID (App Registration, client ID, tenant ID, scope).
- Configuración de AWS API Gateway como entrypoint hacia los microservicios en EC2.
- Despliegue de los microservicios en EC2 y del frontend.
- Conexión a la base de datos cloud definitiva.

## [1.1.0] - 2026-08-24
### Añadido
- Microservicio de Productos (Java / Spring Boot): estructura inicial de clases y paquetes.
- Configuración de dependencias en pom.xml (Spring Boot 3.x).
- Esqueleto de configuración de seguridad OAuth2 con Customizer.withDefaults() actualizada a Spring Security 6.1+.
### Corregido
- Corrección de la estructura de paquetes Java (com.pedidos360.productos) y resolución de dependencias de Maven.

## [1.0.0] - 2026-08-24
### Añadido
- Estructura inicial del proyecto: frontend en React (scaffold de páginas Login, Catálogo y Carrito) y esqueleto de microservicios de Productos y Carrito en Spring Boot.
- Definición de la arquitectura objetivo: autenticación con Azure AD (MSAL), backend en Spring Boot sobre EC2, expuesto mediante AWS API Gateway.