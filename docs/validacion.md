# Validación de la entrega

Validación ampliada el 28 de diciembre de 2026: OpenAPI, circuit breaker y frontend Angular. Los resultados siguientes corresponden a ejecuciones reales; los reportes se publican en GitHub Actions.

| Grupo | Resultado |
| --- | --- |
| Productos: unitarias y validación | 22 pruebas, 0 fallos, 0 omitidas |
| Productos: integración PostgreSQL | 6 pruebas, 0 fallos, 0 omitidas |
| Solicitudes: unitarias y cliente HTTP | 24 pruebas, 0 fallos, 0 omitidas |
| Solicitudes: integración PostgreSQL | 7 pruebas, 0 fallos, 0 omitidas |
| Aceptación con ambos servicios y RabbitMQ | 17 verificaciones correctas |
| Navegador Chromium: flujos, móvil y Swagger | 8 escenarios correctos |
| Circuit breaker con caída real | Apertura, aprobación bloqueada y recuperación correctas |
| Construcción Angular para producción | Correcta, dentro de Docker |

Las 59 pruebas Java se reproducen con:

```bash
docker compose -f compose.yaml -f compose.integration.yaml --profile test run --rm integration-tests
```

La aceptación se reproduce después de iniciar la plataforma:

```bash
docker compose --profile test run --rm smoke
```

Los ocho escenarios de navegador se ejecutan contra los servicios reales y PostgreSQL/RabbitMQ. Cubren creación y edición, rechazo por monto, duplicado pendiente, aprobación, desactivación/reactivación con evento, validación de campos, manejo de 503, carga de demo, vista móvil, escritorio y Swagger. Solo los escenarios específicos de 503 y catálogo vacío interceptan una respuesta HTTP; sus reintentos/carga usan la API real.

```bash
docker compose --profile test run --rm frontend-tests
python3 scripts/circuit-breaker-check.py
```

El segundo comando requiere Python 3 y detiene temporalmente productos; no debe ejecutarse simultáneamente con otras pruebas. Comprueba OPEN, 503 sin aprobar la solicitud existente y recuperación hasta CLOSED. El servicio se reinicia en `finally`.

La entrega inicial del backend también se verificó desde un clon de GitHub con proyecto Compose y volúmenes separados, sin reutilizar bases de datos. La validación ampliada incluye la construcción del frontend y su conexión a las APIs a través de Nginx.

También se comprobaron tres escenarios reales de fallo y recuperación, deteniendo únicamente contenedores de esta prueba:

1. **Productos detenido:** crear y aprobar devolvieron 503. No se insertó una solicitud nueva y la existente permaneció pendiente.
2. **RabbitMQ detenido:** la desactivación se confirmó en productos y su evento quedó pendiente en el outbox. La solicitud continuó pendiente mientras no había entrega.
3. **RabbitMQ reiniciado:** el publicador entregó el evento almacenado y la solicitud pasó a rechazada con motivo `producto desactivado`. Los servicios volvieron a estado saludable.

La desconexión de RabbitMQ se comprobó localmente en la entrega inicial. La caída de productos y recuperación del circuit breaker están automatizadas en el nuevo script y en CI. Las pruebas unitarias verifican también que 404 no abra el circuito y que OPEN no envíe tráfico HTTP.

CI y reportes de cada revisión: [GitHub Actions](https://github.com/CesarAHidalgo/pruebaNovatec/actions/workflows/ci.yml). El workflow publica JUnit, JaCoCo y reportes de Playwright. La evidencia no constituye una prueba de carga ni una garantía de disponibilidad en producción.
