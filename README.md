# Gimnasio App

Aplicación web para crear y administrar rutinas de gimnasio con ejercicios reutilizables, construida por etapas con Java 21, Spring Boot, PostgreSQL y React.

## Camino rápido

### Opción A: Stack completo con Docker Compose

1. Levantar PostgreSQL 16, backend (Spring Boot) y frontend (React + Nginx):
   ```bash
   docker compose up -d --build
   ```
2. Abrir la aplicación y la documentación:
   - Frontend: `http://localhost:5173` (Nginx redirige `/api/` al backend dentro de la red de Docker)
   - Swagger UI: `http://localhost:8080/swagger-ui.html`
   - OpenAPI JSON: `http://localhost:8080/v3/api-docs`
3. Detener los servicios (los datos de PostgreSQL se conservan en el volumen):
   ```bash
   docker compose down
   ```

### Opción B: Desarrollo local (con hot reload)

1. Levantar solo PostgreSQL 16:
   ```bash
   docker compose up -d postgres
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

Las etapas 1 (backend local) y 2 (frontend responsive + creación de ejercicios personalizados + stack Docker Compose) están completas. Revisar [PLAN_APP_GIMNASIO.md](PLAN_APP_GIMNASIO.md) para avanzar con la **Etapa 3 (Autenticación y cuentas con Spring Security + JWT)**.
