# Productos financieros y solicitudes de apertura

[![Build and test](https://github.com/CesarAHidalgo/pruebaNovatec/actions/workflows/ci.yml/badge.svg)](https://github.com/CesarAHidalgo/pruebaNovatec/actions/workflows/ci.yml)

Prueba técnica de Líder Técnico Java. **products-service** administra el catálogo; **applications-service** registra y aprueba solicitudes. Cada servicio es propietario exclusivo de su base PostgreSQL. No hay consultas ni claves foráneas entre bases.

[Resultados de validación](docs/validacion.md) · [Guía de defensa técnica](docs/defensa-tecnica.md)

## 1. Solución y decisiones

| Componente | Decisión |
| --- | --- |
| Java / Spring | Java 21, Spring Boot 3.5.16, Spring MVC, JPA y Bean Validation |
| Construcción | Maven 3.9.11 con Wrapper; repositorio multimódulo, dos ejecutables |
| Datos | PostgreSQL 17, una instancia y usuario por servicio; Flyway; `ddl-auto=validate` |
| REST | RestClient; timeout de conexión y lectura de 2,5 s cada uno; circuit breaker Resilience4j |
| API y frontend | OpenAPI/Swagger con springdoc 2.8.17; Angular 21 standalone con signals y formularios reactivos |
| Eventos | RabbitMQ, cola durable y mensajes persistentes; apropiado para este flujo de notificaciones |
| Consistencia | Outbox transaccional, confirmaciones del broker y consumo idempotente |
| Concurrencia | Índice único parcial de pendientes, bloqueo local por producto y versiones optimistas |
| Pruebas | JUnit 5, Mockito, servidor HTTP simulado, Testcontainers y aceptación con Compose |
| Operación | Aplicaciones sin root, healthchecks, correlación en logs y CI |

Código organizado en API, aplicación, dominio e infraestructura. `ProductGateway` separa los casos de uso del cliente HTTP. Es una arquitectura por capas pequeña, no una implementación hexagonal estricta: las entidades usan JPA y los servicios usan repositorios Spring Data.

### Fallos y consistencia

- Producto inexistente/inactivo, moneda distinta o monto insuficiente: se crea una solicitud `REJECTED` con motivo y se responde **201**, porque se persistió un recurso nuevo.
- Petición mal formada o valores inválidos: **400**. Código duplicado o solicitud pendiente duplicada: **409**. Combinación tipo/moneda de producto no permitida: **422**. Consulta inexistente: **404**.
- Productos inaccesible, timeout, respuesta inválida o circuito abierto: **503** y `Retry-After: 5`. La transacción no crea ni aprueba la solicitud. No se reintentan escrituras automáticamente.
- Circuit breaker Resilience4j: ventana de 10 llamadas, mínimo 5, umbral de fallo 50 %, espera de 15 segundos y 2 llamadas de prueba en HALF_OPEN. Un 404 es un resultado de negocio válido y no cuenta como fallo técnico. Mientras está OPEN no se envían llamadas HTTP a productos. La primera llamada posterior a la espera prueba recuperación. El estado es local a cada instancia, no distribuido.
- Producto y evento de outbox se guardan en una sola transacción. El publicador periódico espera confirmación del broker y comprueba que el mensaje tenga ruta antes de marcar `sent_at`. Si RabbitMQ falla, el evento queda pendiente para reintentar.
- La entrega es **al menos una vez**, no exactamente una vez. Una caída entre envío y confirmación persistida puede duplicar un evento. El consumidor solo cambia pendientes y conserva la última versión desactivada, sin alterar aprobadas ni rechazadas.
- Tras cuatro intentos fallidos de consumo, el mensaje pasa a `applications.product-deactivated.dlq`. El diagnóstico y reenvío son manuales desde la consola del broker, después de corregir la causa.

### Carrera entre creación y desactivación

La solicitud guarda la versión usada al validar el producto. Creación, aprobación y consumo toman un bloqueo de fila en `product_lifecycle`, dentro de la base de solicitudes. Si el evento llegó antes de insertar, su versión impide crear una pendiente obsoleta; si llega después, la rechaza. Una reactivación genera una versión nueva, protegida de eventos antiguos.

La aprobación vuelve a consultar productos y usa control optimista. **No hay una transacción distribuida**: una desactivación posterior a esa consulta puede coincidir con la aprobación. Una solicitud ya aprobada no se revoca, conforme al alcance. Exigir orden global estricto requeriría otro protocolo de negocio.

## 2. Requisitos previos

- Git y Docker Engine con Compose v2, o Docker Desktop iniciado. Verificado localmente con Docker 29.2.0.
- Internet para descargar imágenes y dependencias en la primera ejecución.
- Puertos 4200, 8081, 8082 y 15672 disponibles, configurables en `.env`.
- Recomendación práctica: al menos 4 GB disponibles para Docker.

**No se necesita Java, Maven, Node.js, PostgreSQL ni RabbitMQ local.** Para desarrollo fuera de Docker: JDK 21; Maven se descarga con `mvnw`. El frontend local requiere Node.js 22 (>=22.12) y npm.

## 3. Instalación desde cero

```bash
git clone https://github.com/CesarAHidalgo/pruebaNovatec.git
cd pruebaNovatec
cp .env.example .env
docker compose up
```

Compose construye ambos JAR y el frontend Angular dentro de Docker, inicia bases y broker, ejecuta las migraciones y espera dependencias con healthchecks. La primera construcción descarga dependencias. En otra terminal:

```bash
docker compose ps
curl http://localhost:8081/actuator/health
curl http://localhost:8082/actuator/health
```

Alternativamente, iniciar en segundo plano y esperar que esté saludable:

```bash
docker compose up -d --build --wait --wait-timeout 180
docker compose logs -f products-service applications-service
```

`.env.example` contiene únicamente credenciales de demostración. Las bases no publican puertos y las APIs y consola RabbitMQ se publican en `127.0.0.1`.

Detener conservando datos:

```bash
docker compose down
```

Solo para reiniciar deliberadamente el entorno y **borrar sus datos locales**:

```bash
docker compose down -v
```

Cambiar las contraseñas en `.env` no cambia las credenciales ya persistidas de las bases o el broker; deben actualizarse también, o recrearse los volúmenes si son descartables.

## 4. Direcciones y configuración

| Servicio | Dirección predeterminada |
| --- | --- |
| Frontend Angular | http://localhost:4200 |
| Productos | http://localhost:8081/api/products |
| Solicitudes | http://localhost:8082/api/applications |
| Swagger productos | http://localhost:8081/swagger-ui/index.html |
| Swagger solicitudes | http://localhost:8082/swagger-ui/index.html |
| OpenAPI JSON | http://localhost:8081/v3/api-docs y http://localhost:8082/v3/api-docs |
| Estado del circuit breaker | http://localhost:8082/actuator/info |
| Salud | http://localhost:8081/actuator/health y http://localhost:8082/actuator/health |
| RabbitMQ | http://localhost:15672; usuario `novatec`, contraseña `RABBITMQ_PASSWORD` de `.env` |

El frontend ofrece catálogo con filtros/paginación, formulario de solicitud, consulta por documento, aprobación y gestión de productos (crear, editar, desactivar y reactivar). Es un entorno de demostración **sin autenticación ni restricciones de roles**; las acciones del asesor y administrador se identifican como demo.

En una instalación vacía, pulsa **Cargar catálogo de demostración**, o entra a **Gestión de productos → Cargar demo**. Se crean seis productos reales a través de la API; no se muestran respuestas simuladas. Repetir la carga conserva los códigos existentes. También puedes registrar tus propios productos. Los ejemplos HTTP están en [docs/examples.http](docs/examples.http).

Swagger documenta esquemas, ejemplos, operaciones y códigos de respuesta, incluido 201 para rechazos de negocio y 503 para indisponibilidad. No requiere credenciales. La API puede probarse desde **Try it out**. Los contratos se verifican mediante pruebas de integración.

Variables de aplicación: `DB_URL`, `DB_USER`, `DB_PASSWORD`, `RABBIT_HOST`, `RABBIT_USER`, `RABBIT_PASSWORD`; solicitudes añade `PRODUCTS_URL` y `PRODUCTS_TIMEOUT_MS`. Compose las suministra. `FRONTEND_PORT`, `PRODUCTS_PORT`, `APPLICATIONS_PORT` y `RABBITMQ_MANAGEMENT_PORT` cambian los puertos del host.

Parámetros del circuit breaker en `.env`: `PRODUCTS_CB_WINDOW_SIZE`, `PRODUCTS_CB_MINIMUM_CALLS`, `PRODUCTS_CB_FAILURE_THRESHOLD`, `PRODUCTS_CB_OPEN_SECONDS`, `PRODUCTS_CB_HALF_OPEN_CALLS`. Tras cambiarlos, ejecutar `docker compose up -d`. Sus transiciones aparecen en logs y su estado/métricas de ventana en `/actuator/info`; `failureRate=-1` indica que aún no hay suficientes muestras. El estado del circuito no marca como caído todo el servicio de solicitudes, que sigue permitiendo consultas locales.

## 5. Pruebas automáticas

### Unitarias, validación y cliente HTTP

Con solo Docker:

```bash
docker compose --profile test run --rm tests
```

Con JDK 21:

```bash
./mvnw verify
```

El cliente REST se prueba contra un servidor HTTP local simulado: éxito, 404, 500, timeout, JSON inválido y respuesta incompleta. Los fallos técnicos no se convierten en una aprobación ni en un rechazo de negocio inventado. Se verifican apertura del circuito, bloqueo del tráfico HTTP, recuperación HALF_OPEN/CLOSED, reapertura ante fallos y exclusión de 404 del conteo de errores.

### Integración con PostgreSQL real y Flyway

Con JDK 21 y Docker:

```bash
./mvnw -Pintegration verify
```

Con solo Docker:

```bash
docker compose -f compose.yaml -f compose.integration.yaml --profile test run --rm integration-tests
```

El contenedor de integración usa el socket Docker para que Testcontainers cree bases temporales. Cubre API, migraciones, filtros, outbox, índice único parcial, peticiones simultáneas, eventos repetidos y eventos antiguos tras reactivación. No se omiten silenciosamente pruebas si falta Docker.

### Aceptación con ambos servicios y RabbitMQ

Después de levantar la plataforma:

```bash
docker compose --profile test run --rm smoke
```

Prueba el recorrido real REST/eventos. Deja datos sintéticos `SMOKE_...` y es repetible. Python se ejecuta dentro de Docker, sin instalarlo en el host.

### Pruebas de navegador: escritorio, móvil y Swagger

Con la plataforma levantada y solo Docker:

```bash
docker compose --profile test run --rm frontend-tests
```

El contenedor descarga dependencias y ejecuta Playwright/Chromium. La primera descarga de esta imagen es considerable. Las pruebas usan datos sintéticos únicos y cubren alta/edición de productos, validación, rechazo por monto, duplicados, aprobación, eventos, reactivación, errores 503, carga de demo, navegación móvil y Swagger. Los reportes quedan en `frontend/playwright-report` y `frontend/test-results`.

Con Node.js 22 instalado, alternativamente:

```bash
cd frontend
npm ci
npx playwright install chromium
npm run test:e2e
```

### Comprobación real del circuit breaker

Con la plataforma levantada y Python 3 en el host (opcional):

```bash
python3 scripts/circuit-breaker-check.py
```

Detiene temporalmente **solo products-service de este proyecto**, comprueba 503 y conservación de la solicitud pendiente, y lo reinicia en un bloque `finally`. Verifica OPEN, rechazo sin consulta remota y retorno a CLOSED tras la recuperación. Ejecutar sin otras pruebas concurrentes. CI también ejecuta esta comprobación. Si personalizas puertos, usa `PRODUCTS_URL` y `APPLICATIONS_URL` como variables para el script.

Reportes JUnit: `*/target/surefire-reports` y `*/target/failsafe-reports`. JaCoCo: `*/target/site/jacoco/index.html`. CI ejecuta las pruebas Java, construye Angular, levanta Compose y corre aceptación, pruebas de navegador y recuperación del circuito. No se fijó un porcentaje artificial de cobertura; se priorizan invariantes y fallos de integración.

## 6. Uso de la API

Tipos: `SAVINGS_ACCOUNT`, `CHECKING_ACCOUNT`, `CDT`, `CREDIT_CARD`, `CONSUMER_LOAN`. Monedas: `COP`, `USD`. Productos: `ACTIVE`, `INACTIVE`. Solicitudes: `PENDING`, `APPROVED`, `REJECTED`.

```bash
# Crear producto
curl -i -X POST http://localhost:8081/api/products \
  -H 'Content-Type: application/json' -H 'X-Correlation-ID: demo-001' \
  -d '{"code":"AHORRO_COP","name":"Ahorro flexible","type":"SAVINGS_ACCOUNT","description":"Cuenta de ahorros en pesos","annualRate":5.25,"minimumAmount":100000,"currency":"COP","status":"ACTIVE"}'

# Consultar por código y filtrar catálogo
curl http://localhost:8081/api/products/AHORRO_COP
curl 'http://localhost:8081/api/products?type=SAVINGS_ACCOUNT&status=ACTIVE&minRate=1&maxRate=10&page=0&size=10'

# Actualizar manteniendo el mismo código; el estado se cambia por separado
curl -i -X PUT http://localhost:8081/api/products/AHORRO_COP \
  -H 'Content-Type: application/json' \
  -d '{"code":"AHORRO_COP","name":"Ahorro flexible","type":"SAVINGS_ACCOUNT","description":"Descripción actualizada","annualRate":6,"minimumAmount":100000,"currency":"COP","status":"ACTIVE"}'

# Crear solicitud: copiar el id retornado
curl -i -X POST http://localhost:8082/api/applications \
  -H 'Content-Type: application/json' -H 'X-Correlation-ID: demo-001' \
  -d '{"customerDocument":"100000001","productCode":"AHORRO_COP","initialAmount":150000,"currency":"COP"}'

curl 'http://localhost:8082/api/applications?customerDocument=100000001&page=0&size=20'
```

Con el UUID devuelto:

```bash
REQUEST_ID='reemplazar-por-el-uuid-retornado'
curl "http://localhost:8082/api/applications/$REQUEST_ID"
curl -i -X POST "http://localhost:8082/api/applications/$REQUEST_ID/approve"

# Rechazo asíncrono de las solicitudes pendientes
curl -i -X PATCH http://localhost:8081/api/products/AHORRO_COP/status \
  -H 'Content-Type: application/json' -d '{"status":"INACTIVE"}'

# Reactivar antes de modificar o permitir nuevas solicitudes
curl -i -X PATCH http://localhost:8081/api/products/AHORRO_COP/status \
  -H 'Content-Type: application/json' -d '{"status":"ACTIVE"}'
```

Paginación desde cero, tamaño entre 1 y 100. Filtros combinables e inclusivos. Respuestas paginadas: `content`, `totalElements`, `totalPages`, `number`, `size`. Errores `application/problem+json` con `status`, `detail` y correlación.

## 7. Puntos adicionales implementados

- Consumidor idempotente, versiones y protección ante eventos antiguos.
- Outbox, publisher confirms, DLQ y reintentos de consumo.
- Timeouts REST y circuit breaker Resilience4j, con estado y métricas consultables.
- OpenAPI y Swagger UI con esquemas, ejemplos y respuestas documentadas.
- Frontend Angular adaptable a escritorio/móvil, con catálogo, solicitudes y gestión de demostración.
- Correlación por `X-Correlation-ID` en REST, evento y logs.
- Testcontainers, JaCoCo, GitHub Actions y aceptación ejecutable.
- Pruebas de concurrencia y restricción única parcial.

No se implementaron caché, Spring Cloud Gateway ni JWT. El Nginx del frontend sirve archivos y enruta `/api/products` y `/api/applications` al backend dentro de Docker para usar un mismo origen, sin abrir CORS globalmente; no se presenta como una implementación de Spring Cloud Gateway. La consulta por código usa el índice primario; una caché exigiría resolver su invalidación y el riesgo de validar estados desactualizados.

## 8. Supuestos y mejoras

- Código `[A-Z0-9_-]`, máximo 40 caracteres. Documento como cadena alfanumérica con guiones de 3 a 30 caracteres.
- Monto inicial no negativo. Montos con hasta dos decimales y tasa con hasta cuatro, entre 0 y 100 inclusivos. `BigDecimal` y `NUMERIC` para preservar precisión.
- El listado por defecto muestra activos. `status=INACTIVE` muestra inactivos. La consulta por código devuelve ambos, necesaria para la integración interna.
- `PATCH /status` es la única operación de cambio de estado. Un inactivo puede reactivarse y después actualizarse. Repetir estado es idempotente.
- Se permite volver a solicitar cuando la anterior ya no está pendiente. Las rechazadas se conservan. Una pendiente existente devuelve 409 sin crear otra.
- Condiciones financieras validadas al crear. Al aprobar se revalida existencia/estado y última desactivación conocida; cambios posteriores de tasa/monto no reescriben solicitudes históricas.
- No hay rechazo manual: el enunciado pide aprobación del asesor y rechazos automáticos.
- Desactivación eventualmente consistente. Ante caída de productos, 503 sin persistir una solicitud no validada. Aceptar solicitudes durante caídas requeriría un estado adicional `VALIDATION_PENDING` y procesamiento posterior.
- El bloqueo por producto prioriza simplicidad y consistencia; limita concurrencia para un producto popular. Para mayor escala separaríamos control de duplicados y coordinación de eventos.
- No hay exactamente una vez ni transacciones distribuidas. Si se pierde la respuesta de una creación confirmada, debe consultarse por cliente; una mejora son claves de idempotencia HTTP.
- Con más tiempo: autenticación y roles, métricas históricas y alertas del circuito, límites de peticiones, archivo del outbox, alertas de DLQ, pruebas de carga y más escenarios de desconexión.
- Entorno de evaluación local. Antes de una exposición pública se necesitan autenticación, TLS, gestión de secretos y controles operativos.

## Diagramas

### Arquitectura

```mermaid
flowchart LR
    C[Cliente / asesor] --> F[Angular + Nginx :4200]
    F --> P[products-service :8081]
    F --> A[applications-service :8082]
    A -->|REST: consultar producto| P
    P --> PD[(PostgreSQL productos + outbox)]
    A --> AD[(PostgreSQL solicitudes + lifecycle)]
    P -->|relay: product.deactivated.v1| R[RabbitMQ]
    R -->|rechazo de pendientes| A
    R --> DLQ[Cola de mensajes fallidos]
```

### Modelo de datos

Las bases son independientes. `product_code` es una referencia lógica al catálogo, sin FK entre servicios. El outbox contiene un sobre JSON con código y versión. Las líneas del diagrama representan relaciones lógicas, no restricciones SQL.

```mermaid
erDiagram
    PRODUCTS {
        varchar code PK
        varchar name
        varchar type
        varchar description
        numeric annual_rate
        numeric minimum_amount
        varchar currency
        varchar status
        timestamptz created_at
        timestamptz updated_at
        bigint version
    }
    OUTBOX_EVENTS {
        uuid id PK
        text payload
        timestamptz created_at
        timestamptz sent_at
    }
    APPLICATIONS {
        uuid id PK
        varchar customer_document
        varchar product_code
        numeric initial_amount
        varchar currency
        bigint product_version
        varchar status
        varchar rejection_reason
        timestamptz created_at
        timestamptz updated_at
        bigint version
    }
    PRODUCT_LIFECYCLE {
        varchar product_code PK
        bigint last_deactivated_version
    }
    PRODUCTS ||..o{ OUTBOX_EVENTS : "referencia dentro de payload"
    PRODUCT_LIFECYCLE ||..o{ APPLICATIONS : "coordinacion por codigo"
```

### Secuencia de creación

```mermaid
sequenceDiagram
    actor C as Cliente
    participant A as Solicitudes
    participant P as Productos
    participant PD as DB Productos
    participant AD as DB Solicitudes
    C->>A: POST /api/applications
    A->>A: Validar formato
    A->>P: GET /api/products/{code}
    P->>PD: Consultar por codigo
    PD-->>P: Producto o inexistente
    alt Fallo tecnico o timeout
        P--xA: Sin respuesta valida
        A-->>C: 503 y Retry-After (sin crear)
    else Respuesta valida o 404
        P-->>A: Producto con version o 404
        A->>AD: Bloquear lifecycle y comprobar duplicado
        alt Ya existe pendiente
            A-->>C: 409
        else Sin duplicado
            A->>A: Validar estado, moneda, monto y desactivacion
            A->>AD: INSERT PENDING o REJECTED con motivo; COMMIT
            A-->>C: 201 con id, estado y motivo si aplica
        end
    end
```

## Estructura y referencias

```text
products-service/          Catalogo, persistencia y outbox
applications-service/      Solicitudes, REST, circuit breaker y consumidor
frontend/                  Angular, Nginx y pruebas Playwright
scripts/smoke.py            Aceptacion con infraestructura real
docs/examples.http         Ejemplos de API
.github/workflows/         Pipeline de validacion
compose.yaml               Entorno completo y pruebas
compose.integration.yaml   Testcontainers desde Docker
```

## Desarrollo del frontend

```bash
cd frontend
npm ci
npm start
```

Con ambos backends levantados, `http://localhost:4200` usa el proxy de desarrollo definido en `proxy.conf.json`. Si el contenedor frontend ya usa 4200, se puede iniciar desarrollo con `npm start -- --port 4300`. Para generar la versión optimizada: `npm run build`. Dependencias fijadas en `package-lock.json`; Docker y CI usan `npm ci`.

Se emplean componentes standalone, signals para estado de pantalla, formularios reactivos y un servicio HTTP tipado. El servidor conserva la autoridad sobre las validaciones. El formulario conserva los datos al recibir un error y muestra el motivo del rechazo; el listado de solicitudes se actualiza con **Consultar** o **Actualizar**, sin simular notificaciones en tiempo real.

Referencias: [springdoc](https://springdoc.org/), [Resilience4j](https://resilience4j.readme.io/docs/circuitbreaker), [compatibilidad Angular](https://angular.dev/reference/versions), [Spring Boot 3.5](https://docs.spring.io/spring-boot/3.5/system-requirements.html), [RestClient](https://docs.spring.io/spring-framework/reference/6.2/integration/rest-clients.html).
