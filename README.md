# Gimnasio App

Aplicación web para crear y administrar rutinas de gimnasio con ejercicios reutilizables, construida por etapas con Java 21, Spring Boot, PostgreSQL y React.

## Camino rápido (Backend + Frontend local)

1. Levantar PostgreSQL 16 con Docker Compose:
   ```bash
   docker compose up -d
   ```
2. Ejecutar las pruebas del backend (PostgreSQL real vía Testcontainers):
   ```bash
   mvn -f backend/pom.xml test
   ```
3. Iniciar la API en local (`http://localhost:8080`):
   ```bash
   mvn -f backend/pom.xml spring-boot:run
   ```
4. En otra terminal, instalar dependencias e iniciar el frontend responsive (`http://localhost:5173`):
   ```bash
   npm --prefix frontend install
   npm --prefix frontend run dev
   ```
5. Ejecutar tests y build del frontend:
   ```bash
   npm --prefix frontend test
   npm --prefix frontend run build
   ```
6. Documentación interactiva OpenAPI / Swagger:
   - `http://localhost:8080/swagger-ui.html`
   - `http://localhost:8080/v3/api-docs`

## Recorrido de una solicitud

```text
HTTP Request -> Controller (@Valid DTO) -> Service (@Transactional) -> Repository (JPA) -> PostgreSQL (Flyway)
```

| Capa | Responsabilidad | Ejemplos |
|---|---|---|
| **Controller** | Expone endpoints REST, valida entrada (`@Valid`) y devuelve códigos HTTP | `RutinaController`, `EjercicioController` |
| **Service** | Aplica reglas de negocio, controla propiedad por usuario y abre transacciones | `RutinaService`, `EjercicioService` |
| **Repository** | Ejecuta consultas SQL/JPQL (incluyendo `JOIN FETCH` para evitar N+1) | `RutinaRepository`, `RutinaEjercicioRepository` |
| **Flyway + PostgreSQL** | Versiona el esquema (`V1`, `V2`) y garantiza integridad (`CHECK`, `UNIQUE`, `FK`) | `V1__create_initial_schema.sql` |

## Endpoints disponibles (Etapa 1)

| Método y ruta | Acción |
|---|---|
| `GET /api/ejercicios` | Lista catálogo inicial + ejercicios del usuario |
| `POST /api/ejercicios` | Crea un ejercicio personalizado |
| `GET /api/rutinas` | Lista rutinas del usuario activo |
| `POST /api/rutinas` | Crea una rutina nueva |
| `GET /api/rutinas/{id}` | Devuelve el detalle de una rutina con sus ejercicios ordenados |
| `PATCH /api/rutinas/{id}` | Renombra una rutina existente |
| `DELETE /api/rutinas/{id}` | Elimina una rutina y sus ítems asociados |
| `POST /api/rutinas/{id}/ejercicios` | Agrega un ejercicio con posición, series, reps, peso, descanso y notas |
| `PATCH /api/rutinas/{id}/ejercicios/{itemId}` | Modifica configuración de un ítem sin afectar otras rutinas |
| `DELETE /api/rutinas/{id}/ejercicios/{itemId}` | Quita un ejercicio de la rutina |

## Decisiones clave

- **Usuario semilla en Etapa 1 (`CurrentUserProvider`):** todas las consultas ya filtran por `usuario_id = 1` para conectar Spring Security en Etapa 3 sin rehacer migraciones ni repositorios.
- **`ddl-auto: validate`:** Hibernate valida las entidades contra Flyway en lugar de modificar tablas silenciosamente.
- **Integridad referencial:** `rutina_ejercicios.ejercicio_id` usa `ON DELETE RESTRICT` y `(rutina_id, posicion)` tiene restricción `UNIQUE`.

## Siguiente paso

Revisar [PLAN_APP_GIMNASIO.md](PLAN_APP_GIMNASIO.md) para completar el ejercicio práctico de Etapa 1 (`PATCH` y `DELETE /api/rutinas/{id}`) y pasar a la **Etapa 2 (Frontend responsive)**.
