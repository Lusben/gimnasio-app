# App de rutinas de gimnasio

Aplicación web responsive para crear y administrar rutinas de gimnasio desde computadora y celular con una misma cuenta. El proyecto combina un producto útil con la ruta de aprendizaje Java Full Stack orientada al mercado junior: cada etapa construye una unidad verificable y documenta sus decisiones técnicas.

## Camino rápido (etapas y ruta de estudio)

| Etapa | Objetivo | Tecnologías de la ruta cubiertas | Entregable verificable |
|---|---|---|---|
| **1. Primer flujo local** | Crear rutina, agregar ejercicio, guardar series/reps y consultar | Java 21, Spring Boot, PostgreSQL, JPA, Flyway, OpenAPI/Swagger, JUnit 5/Mockito, Git, CI (GitHub Actions) | API REST funcional + migraciones + Swagger + tests verdes en local y CI |
| **2. Frontend responsive** | Pantalla de rutina usable en celular y escritorio, con medios y estados de error | React, TypeScript/JS, HTML, CSS responsive | Interfaz conectada a la API sin desplazamiento horizontal en móvil |
| **3. Cuenta y permisos** | Autenticación real y aislamiento de datos por propietario | Spring Security, JWT/sesión, variables de entorno | Login y verificación de propiedad en backend antes de exponer la app |
| **4. Despliegue y operación** | Publicar por HTTPS con base remota segura y respaldo probado | Docker Compose, HTTPS, PostgreSQL administrado (ej. AWS RDS), backups, logs | App desplegada, secretos fuera de Git y prueba de restauración documentada |
| **5. Iteración opcional** | Explorar capacidades avanzadas sobre base estable | PWA, extracción de un módulo a microservicio | Medición de impacto en despliegue, latencia y tolerancia a fallos |

> **Regla de avance:** cerrar una etapa con pruebas y documentación antes de abrir la siguiente. No adelantar microservicios ni Kubernetes antes de completar la etapa 4.

## Alcance de la primera versión

- Crear, renombrar y eliminar rutinas.
- Agregar ejercicios desde un catálogo inicial y crear ejercicios personalizados con nombre y demostración visual opcional.
- Mostrar cada ejercicio con su medio, nombre y configuración (en escritorio al lado del medio; en pantallas angostas apilado y sin desplazamiento horizontal).
- Configurar `series` y `repeticiones` por ejercicio dentro de cada rutina; permitir `peso` (kg), `descanso` (segundos) y `notas` como opcionales.
- Editar y quitar ejercicios de una rutina manteniendo cada rutina independiente aunque reutilice el mismo ejercicio.
- Demostración visual inicial con GIF o video corto propio/con licencia, pausa en videos, alternativa estática cuando el dispositivo prefiera movimiento reducido y marcador visual cuando falte el medio. Subida de archivos diferida a una iteración posterior.

## Arquitectura y decisiones iniciales

| Capa | Elección | Qué se practica |
|---|---|---|
| Frontend | React + CSS responsive | Formularios, consumo de API, estados de carga/error, accesibilidad móvil |
| Backend | Java 21 + Spring Boot (monolito modular) | API REST, validaciones, reglas de negocio, manejo de errores, OpenAPI/Swagger |
| Persistencia | PostgreSQL + Spring Data JPA + Flyway | Relaciones, integridad referencial, transacciones y migraciones versionadas |
| Calidad | JUnit 5 + Mockito + pruebas de integración | Dominio, persistencia, contratos HTTP y control de acceso por usuario |
| Entornos y CI | Git + Docker Compose + GitHub Actions | Entorno reproducible, tests automáticos por push y documentación clara |
| Producción | HTTPS + PostgreSQL administrado (ej. AWS RDS) | Separación de entornos, secretos, red privada, backups y restauración |

El navegador consume la API de Spring Boot; el backend valida reglas y persiste en PostgreSQL. La base guarda únicamente la referencia al medio (servido como archivo estático autorizado o almacenamiento de objetos en iteraciones futuras). Revisar costos antes de habilitar cualquier servicio pago.

## Modelo de datos y API inicial

### Entidades e integridad

- **Usuario (`usuarios`):** propietario de rutinas y ejercicios personalizados. En la Etapa 1 se crea la tabla con un usuario semilla fijo para evitar rehacer migraciones y consultas al incorporar Spring Security en la Etapa 3.
- **Ejercicio (`ejercicios`):** nombre, referencia de medio opcional, tipo de medio y propietario opcional (`null` para catálogo inicial). Definir desde la primera migración la política ante borrado si está en uso (`ON DELETE RESTRICT` o baja lógica).
- **Rutina (`rutinas`):** nombre y `usuario_id`.
- **Ítem de rutina (`rutina_ejercicios`):** `rutina_id`, `ejercicio_id`, `posicion` (única por rutina), `series`, `repeticiones`, `peso` opcional, `descanso` opcional y `notas`. Almacena la configuración para reutilizar ejercicios con valores distintos.

### Endpoints iniciales

| Recurso | Rutas | Validaciones mínimas |
|---|---|---|
| Ejercicios | `GET /api/ejercicios`, `POST /api/ejercicios` | Nombre obligatorio; tipo de medio válido si hay referencia |
| Rutinas | `GET /api/rutinas`, `POST /api/rutinas`, `GET /api/rutinas/{id}`, `PATCH /api/rutinas/{id}`, `DELETE /api/rutinas/{id}` | Nombre obligatorio; pertenece al usuario activo |
| Ítems de rutina | `POST /api/rutinas/{id}/ejercicios`, `PATCH /api/rutinas/{id}/ejercicios/{itemId}`, `DELETE /api/rutinas/{id}/ejercicios/{itemId}` | `series > 0`, `repeticiones > 0`; `peso >= 0` y `descanso >= 0` cuando se informan |
| Documentación | `/swagger-ui.html` y `/v3/api-docs` | Generada desde contratos reales con `springdoc-openapi` |

## Forma de trabajo y aprendizaje (Gentle AI)

| Práctica / Skill | Cómo se aplica en este proyecto |
|---|---|
| **ODD (Organic Driven Development)** | Avanzar por incrementos pequeños y verificables (test que falla -> implementación -> verificación). Cerrar cada cambio indicando su nivel de riesgo (`Risk`). |
| **Work-unit commits** | Cada commit entrega una unidad de comportamiento completa (código + tests + docs juntos, nunca commits separados por tipo de archivo) usando Conventional Commits y slices revisables (~400 líneas máx.). |
| **Branch & PR workflow** | Trabajar cada etapa o sub-unidad en rama propia (`feat/...`). Cuando una entrega crezca, dividir en PRs encadenados y describir qué revisar primero y qué queda fuera de alcance. |
| **Cognitive doc design** | Mantener `README.md`, decisiones y guías breves, escaneables y con tablas/checklists para facilitar estudio y revisión de portfolio. |
| **Revisión adversarial (`judgment-day`)** | Aplicar doble revisión independiente en cambios de alto riesgo: migraciones destructivas, autenticación/autorización, cambios de contrato API o configuración de despliegue. |
| **Memoria persistente (Engram)** | Registrar decisiones de arquitectura, tradeoffs, errores resueltos y pendientes entre sesiones para no perder contexto. |
| **Práctica activa** | Al terminar cada unidad guiada, implementar por cuenta propia un ejercicio corto relacionado y someterlo a revisión técnica. |

## Criterios de aceptación

- [ ] Abrir una rutina en celular y escritorio; cada ejercicio muestra su nombre y demostración cuando está disponible.
- [ ] Guardar `3 series x 10 reps`, modificar a `4 series x 8 reps` y ver el último valor tras recargar o iniciar sesión desde otro dispositivo.
- [ ] Dos rutinas reutilizan el mismo ejercicio con valores distintos sin afectarse entre sí.
- [ ] Ante pérdida de conexión al guardar, la interfaz informa el error y conserva los cambios para reintentar.
- [ ] La API rechaza valores inválidos con códigos HTTP coherentes y bloquea el acceso de un usuario a rutinas privadas de otro.
- [ ] La suite de pruebas corre en local y en CI, y la API está documentada en OpenAPI/Swagger.

## Prompt de trabajo

> Usá este documento como especificación de producto y guía de estudio. Ya sé Java y SQL; quiero aprender integración, arquitectura y despliegue mientras construimos la app aplicando las prácticas de Gentle AI (ODD, commits por unidad de trabajo con tests y docs juntos, documentación clara y memoria en Engram). Revisá el repositorio primero y empezá únicamente por la Etapa 1 (primer flujo local). Mostrame el recorrido completo de una solicitud (controlador -> servicio -> repositorio -> PostgreSQL), los archivos modificados y dónde se valida, guarda y recupera cada dato. Ejecutá las pruebas aplicables e indicá qué quedó verificado y el riesgo del cambio. Al terminar cada unidad, proponeme un ejercicio corto para implementar yo y revisá mi solución cuando te la muestre. Consultame antes de habilitar servicios pagos o publicar la aplicación.
