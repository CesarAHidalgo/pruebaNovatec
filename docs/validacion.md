# Validación de la entrega

Ejecutada el 28 de diciembre de 2026 sobre el código del commit `742e521`.

| Grupo | Resultado |
| --- | --- |
| Productos: unitarias y validación | 22 pruebas, 0 fallos, 0 omitidas |
| Productos: integración PostgreSQL | 5 pruebas, 0 fallos, 0 omitidas |
| Solicitudes: unitarias y cliente HTTP | 18 pruebas, 0 fallos, 0 omitidas |
| Solicitudes: integración PostgreSQL | 6 pruebas, 0 fallos, 0 omitidas |
| Aceptación con ambos servicios y RabbitMQ | 17 verificaciones correctas |
| Clon nuevo, volúmenes nuevos y construcción Docker | Inicio saludable y 17 verificaciones de aceptación correctas |

Las 51 pruebas Java se reproducen con:

```bash
docker compose -f compose.yaml -f compose.integration.yaml --profile test run --rm integration-tests
```

La aceptación se reproduce después de iniciar la plataforma:

```bash
docker compose --profile test run --rm smoke
```

La instalación limpia se verificó desde un clon de GitHub en otra carpeta, con un proyecto Compose separado y puertos 18081, 18082 y 25672 para coexistir con el entorno principal. No se reutilizaron bases de datos. Se reutilizó la caché local de imágenes y dependencias.

También se comprobaron tres escenarios reales de fallo y recuperación, deteniendo únicamente contenedores de esta prueba:

1. **Productos detenido:** crear y aprobar devolvieron 503. No se insertó una solicitud nueva y la existente permaneció pendiente.
2. **RabbitMQ detenido:** la desactivación se confirmó en productos y su evento quedó pendiente en el outbox. La solicitud continuó pendiente mientras no había entrega.
3. **RabbitMQ reiniciado:** el publicador entregó el evento almacenado y la solicitud pasó a rechazada con motivo `producto desactivado`. Los servicios volvieron a estado saludable.

Los escenarios de desconexión se ejecutaron como comprobación local adicional; el script de aceptación del repositorio no detiene servicios. Las pruebas de outbox y cliente HTTP sí automatizan casos de fallo aislados.

CI del código validado: [GitHub Actions](https://github.com/CesarAHidalgo/pruebaNovatec/actions/runs/52322323381). Los reportes JUnit y JaCoCo se publican como artefactos del workflow. La evidencia no constituye una prueba de carga ni una garantía de disponibilidad en producción.
