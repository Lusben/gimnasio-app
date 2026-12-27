# Gimnasio App

Aplicación web para crear y administrar rutinas de gimnasio con ejercicios reutilizables, construida por etapas con Java 21, Spring Boot, PostgreSQL y React.

## Camino rápido

Antes de usar cualquiera de las dos opciones, generá una clave local en la terminal donde vas a ejecutar Compose o Maven:

```bash
export JWT_SECRET="$(openssl rand -hex 32)"
```

Usá [la plantilla local](docs/entorno-local.example) desde la raíz del repositorio. **No copies `.env.example`**: la plantilla anterior no representa los valores recomendados. Los comandos de abajo pasan la nueva plantilla directamente, sin crear ni sobrescribir tu `.env`. Las variables exportadas en la terminal tienen prioridad: para una sesión normal ejecutá `unset APP_DEV_SEED_ENABLED`.

Compose exige la clave incluso para iniciar solo PostgreSQL. No la subas a Git; si la cambiás, los JWT anteriores dejan de funcionar. Las pruebas Maven generan su propia clave.

Compose publica PostgreSQL, la API y el frontend (incluido el proxy de `/api/`) solo en `127.0.0.1`. Por defecto, el seeder está desactivado: la base inicial contiene el usuario `demo@gimnasio.local`, pero no permite ingresar con las credenciales de desarrollo ni crea el administrador. Usá `POST /api/auth/register` para crear un usuario. Si ya tenías un volumen con cuentas demo, desactivar el seeder no las elimina ni cambia sus contraseñas.

### Opción A: Stack completo con Docker Compose

1. Levantar PostgreSQL 16, backend (Spring Boot) y frontend (React + Nginx):
   ```bash
   docker compose --env-file docs/entorno-local.example up -d --build
   ```
2. Abrir la aplicación y la documentación:
   - Frontend: `http://localhost:5173` (Nginx redirige `/api/` al backend dentro de la red de Docker)
   - Swagger UI: `http://localhost:8080/swagger-ui.html`
   - OpenAPI JSON: `http://localhost:8080/v3/api-docs`
3. Detener los servicios (los datos de PostgreSQL se conservan en el volumen):
   ```bash
   docker compose --env-file docs/entorno-local.example down
   ```

### Opción B: Desarrollo local (con hot reload)

1. Levantar solo PostgreSQL 16:
   ```bash
   docker compose --env-file docs/entorno-local.example up -d postgres
   ```
2. Ejecutar las pruebas del backend (PostgreSQL real vía Testcontainers):
   ```bash
   mvn -f backend/pom.xml test
   ```
3. Iniciar la API en local (`http://localhost:8080`):
   ```bash
   SERVER_ADDRESS=127.0.0.1 mvn -f backend/pom.xml spring-boot:run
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
HTTP Request -> SecurityFilterChain -> JwtAuthenticationFilter -> SecurityContextHolder -> Controller (@Valid DTO) -> Service (@Transactional) -> Repository (JPA) -> PostgreSQL (Flyway)
```

| Capa | Responsabilidad | Ejemplos |
|---|---|---|
| **Security** | Valida el JWT `Authorization: Bearer`, carga el usuario en `SecurityContextHolder`, aplica roles (`USER`/`ADMIN`) y devuelve `401`/`403` en JSON (`ProblemDetail`) | `SecurityConfig`, `JwtAuthenticationFilter`, `JwtService` |
| **Controller** | Expone endpoints REST, valida entrada (`@Valid`) y devuelve códigos HTTP | `AuthController`, `AdminController`, `RutinaController`, `EjercicioController` |
| **Service** | Aplica reglas de negocio, controla propiedad por usuario (`CurrentUserProvider`) y abre transacciones | `AuthService`, `RutinaService`, `EjercicioService` |
| **Repository** | Ejecuta consultas SQL/JPQL (incluyendo `JOIN FETCH` para evitar N+1) | `UsuarioRepository`, `RutinaRepository`, `RutinaEjercicioRepository` |
| **Flyway + PostgreSQL** | Versiona el esquema (`V1` a `V4`) y garantiza integridad (`CHECK`, `UNIQUE`, `FK`) | `V1__create_initial_schema.sql`, `V3__add_auth_columns_to_usuarios.sql`, `V4__create_refresh_tokens_table.sql` |

## Variables de entorno de seguridad

| Variable | Uso | Nota |
|---|---|---|
| `JWT_SECRET` | Clave HMAC (mínimo 32 bytes UTF-8) para firmar/verificar JWT | Obligatoria, sin valor predeterminado. Usá una clave aleatoria distinta por entorno |
| `JWT_EXPIRATION_MINUTES` | Duración del Access Token JWT en minutos (default `15`) | Corto por diseño; se renueva vía `/api/auth/refresh` |
| `REFRESH_TOKEN_EXPIRATION_DAYS` | Duración del Refresh Token en días (default `14`) | Se guarda hasheado (SHA-256) en `refresh_tokens` |
| `REFRESH_COOKIE_NAME` | Nombre de la cookie `HttpOnly` del Refresh Token (default `refresh_token`) | Restringida a `Path=/api/auth` |
| `REFRESH_COOKIE_SECURE` | Marca `Secure` en cookies de refresh y CSRF (default `false` en local) | Activar en `true` en producción (HTTPS) |
| `REFRESH_COOKIE_SAME_SITE` | Atributo `SameSite` de cookies (`Lax` por defecto) | |
| `APP_DEV_SEED_ENABLED` | Habilita `DevUserSeeder` (`false` por defecto en Spring y Compose) | Solo para bases descartables: al reiniciar con el seeder activo se restablecen las credenciales y roles de prueba |

## Cómo probar Spring Security + JWT en Swagger UI

1. Con `JWT_SECRET` exportada y una base local descartable, levantá PostgreSQL y el backend con el seeder habilitado:
   ```bash
   docker compose --env-file docs/entorno-local.example up -d postgres
   SERVER_ADDRESS=127.0.0.1 APP_DEV_SEED_ENABLED=true mvn -f backend/pom.xml spring-boot:run
   ```
   Credenciales locales habilitadas por `DevUserSeeder`:
   - Usuario estándar (`USER`): `demo@gimnasio.local` / `demo1234`
   - Administrador (`ADMIN`): `admin@gimnasio.local` / `admin1234`
2. Abrí `http://localhost:8080/swagger-ui.html`.
3. **Sin token:** probá `GET /api/auth/me` o `GET /api/rutinas` -> responde `401 Unauthorized` (`ProblemDetail`).
4. **Obtener token:** ejecutá `POST /api/auth/login` (con `demo@gimnasio.local` / `demo1234`) o `POST /api/auth/register` y copiá el valor de `accessToken` (sin la palabra `Bearer`).
5. **Autorizar en Swagger:** hacé clic en el botón **Authorize**, pegá el token y confirmá.
6. **Con token `USER`:** repetí `GET /api/auth/me` (`200 OK` con tu `id`, `email` y `rol: "USER"`) y `GET /api/rutinas` (`200 OK`).
7. **Ruta restringida (`ROLE_ADMIN`):** probá `GET /api/admin/resumen` con el token `USER` -> responde `403 Forbidden`. Luego iniciá sesión con `admin@gimnasio.local` / `admin1234`, reemplazá el token en **Authorize** y repetí -> responde `200 OK`.

## Endpoints disponibles

| Método y ruta | Acceso | Acción |
|---|---|---|
| `GET /api/auth/csrf` | Público | Emite la cookie `XSRF-TOKEN` para protección CSRF |
| `POST /api/auth/register` | Público | Registra un usuario nuevo (`USER`), emite Access JWT (15 min por defecto) y cookie `HttpOnly` de refresh |
| `POST /api/auth/login` | Público | Autentica con email y contraseña, emite Access JWT (15 min por defecto) y cookie `HttpOnly` de refresh |
| `POST /api/auth/refresh` | Cookie + CSRF | Rota el Refresh Token `HttpOnly`, detecta reuso revocando la familia y devuelve un nuevo Access JWT |
| `POST /api/auth/logout` | Cookie + CSRF | Con `sessionId`, revoca la familia y limpia la cookie solo si coinciden. Sin cuerpo, cierra la sesión de la cookie recibida. |
| `GET /api/auth/me` | Autenticado | Devuelve el usuario reconocido desde el JWT |
| `PATCH /api/auth/me/password` | Autenticado | Cambia la contraseña actual y revoca todos los Refresh Tokens del usuario |
| `GET /api/admin/resumen` | `ADMIN` | Devuelve conteos globales de usuarios, rutinas y ejercicios |
| `GET /api/ejercicios` | Autenticado | Lista catálogo inicial + ejercicios propios del usuario |
| `POST /api/ejercicios` | Autenticado | Crea un ejercicio personalizado |
| `GET /api/rutinas` | Autenticado | Lista rutinas del usuario activo |
| `POST /api/rutinas` | Autenticado | Crea una rutina nueva |
| `GET /api/rutinas/{id}` | Autenticado | Devuelve el detalle de una rutina propia con sus ejercicios ordenados |
| `PATCH /api/rutinas/{id}` | Autenticado | Renombra una rutina propia existente |
| `DELETE /api/rutinas/{id}` | Autenticado | Elimina una rutina propia y sus ítems asociados |
| `POST /api/rutinas/{id}/ejercicios` | Autenticado | Agrega un ejercicio con posición, series, reps, peso, descanso y notas |
| `PATCH /api/rutinas/{id}/ejercicios/{itemId}` | Autenticado | Modifica configuración de un ítem sin afectar otras rutinas |
| `DELETE /api/rutinas/{id}/ejercicios/{itemId}` | Autenticado | Quita un ejercicio de la rutina |
| `GET /actuator/health` | Público | Estado del servicio (usado por healthcheck de Docker) |

## Decisiones clave

- **`CurrentUserProvider` conectado a `SecurityContextHolder`:** lee el `AuthenticatedUser` cargado por `JwtAuthenticationFilter`; todas las consultas de rutinas y ejercicios filtran por ese `usuario_id`.
- **`401` vs `403`:** `AuthenticationEntryPoint` responde `401` cuando falta el token o es inválido; `AccessDeniedHandler` responde `403` cuando el usuario está autenticado pero no tiene el rol requerido.
- **`ddl-auto: validate`:** Hibernate valida las entidades contra Flyway en lugar de modificar tablas silenciosamente.
- **Integridad referencial:** `rutina_ejercicios.ejercicio_id` usa `ON DELETE RESTRICT` y `(rutina_id, posicion)` tiene restricción `UNIQUE`.

## Cómo probar la autenticación desde React

1. Con PostgreSQL y el backend corriendo en `http://localhost:8080`, iniciá el frontend en otra terminal:
   ```bash
   npm --prefix frontend run dev
   ```
   También podés levantar todo el stack con `docker compose --env-file docs/entorno-local.example up -d --build`.
2. Abrí `http://localhost:5173`.
   - En desarrollo, Vite redirige `/api` a `http://localhost:8080`.
   - En Docker Compose, Nginx redirige `/api/` al servicio `backend:8080`.
3. Creá una cuenta desde **Crear cuenta** o ingresá con un usuario existente en **Iniciar sesión**.
4. Verificá en DevTools:
   - **Application → Local Storage / Session Storage:** no se guarda ningún token (`accessToken` vive solo en memoria).
   - **Application → Cookies:** `refresh_token` (`HttpOnly`, `Path=/api/auth`) y `XSRF-TOKEN` (`Path=/`).
   - Al recargar con `F5`, React pide `GET /api/auth/csrf` (si falta la cookie) y `POST /api/auth/refresh` con `X-XSRF-TOKEN` para restaurar la sesión automáticamente.
   - Desde la barra superior podés probar **Cambiar contraseña** (cierra la sesión y revoca refresh tokens) y **Cerrar sesión**. No se pueden iniciar ambas operaciones a la vez en la misma pestaña.
   - Mientras se muestra **Cerrando sesión...**, quedan ocultos los datos y el acceso. Si falla el cierre o pasan 8 segundos sin confirmación, la sesión del servidor podría seguir activa. Elegí **Reintentar** si sigue disponible.
   - Con Web Locks, las pestañas del mismo origen se turnan para cada petición que modifica la cookie. Sin esa API, la cola solo ordena las operaciones de una misma pestaña. El cambio de contraseña libera el bloqueo antes de renovar y volver a intentar el PATCH. Si la renovación devuelve otra cuenta, React no reenvía la operación.

### Cierre de sesión y varias pestañas

El registro, el login y la renovación devuelven `sessionId`: un UUID que identifica la familia de renovación. No es una credencial. Se conserva al rotar el refresh token y cambia con cada nuevo inicio de sesión, incluso para la misma cuenta.

React rechaza respuestas de acceso o renovación sin un `sessionId` válido: actualizá primero el backend. El navegador podría conservar la cookie si el servidor ya la emitió. React guarda el identificador en memoria y lo envía al cerrar sesión, también al reintentar. El cuerpo es JSON (`{"sessionId":"<UUID de la sesión original>"}`). La cookie `HttpOnly` y la protección CSRF siguen siendo necesarias. Si la cookie ya corresponde a otra sesión, el servidor responde `204` sin revocar esa familia ni borrar su cookie. Los clientes anteriores que llaman sin cuerpo no tienen esta comprobación.

`BroadcastChannel` comunica solo `{ type: 'session-replaced' }`: permite retirar un reintento obsoleto, pero no cancela el primer cierre. Si un login de la misma pestaña se procesa antes del primer cierre en la cola, se cierra esa sesión recién iniciada. Un reintento nunca cambia de familia. El servidor comprueba la cookie recibida en cada solicitud. Al cambiar la contraseña conserva una cookie activa de otra cuenta y revoca las sesiones de renovación de la cuenta autenticada. El servidor no controla el orden en que un navegador sin Web Locks recibe respuestas de distintas pestañas.

## Pendientes de Etapa 3

- Revisar [docs/DECISIONES_INGENIERIA.pdf](docs/DECISIONES_INGENIERIA.pdf) y [PLAN_APP_GIMNASIO.md](PLAN_APP_GIMNASIO.md) para el roadmap completo.
