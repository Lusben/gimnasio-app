// Gimnasio App — Registro de decisiones de ingeniería (Etapas 1 a 3)
// Documento vivo orientado a lectura clara: qué se decidió y por qué.

#let primary = rgb("#1d4ed8")
#let primary-soft = rgb("#eef2ff")
#let primary-border = rgb("#c7d2fe")
#let ink = rgb("#162033")
#let muted = rgb("#5a6780")
#let surface = rgb("#f5f7fb")
#let border = rgb("#dce2ee")
#let ok-text = rgb("#166534")
#let ok-bg = rgb("#f0fdf4")
#let ok-border = rgb("#bbf7d0")
#let warn-text = rgb("#92400e")
#let warn-bg = rgb("#fffbeb")
#let warn-border = rgb("#fde68a")

#set document(
  title: "Gimnasio App — Decisiones de Ingeniería",
  author: "Gimnasio App",
)

#set page(
  paper: "a4",
  margin: (top: 1.95cm, bottom: 1.9cm, left: 2cm, right: 2cm),
  header: context {
    if counter(page).get().first() > 1 {
      set text(size: 8.5pt, fill: muted)
      grid(
        columns: (1fr, auto),
        align: (left, right),
        [Gimnasio App · Decisiones de ingeniería],
        [Etapas 1 a 3],
      )
      v(-4pt)
      line(length: 100%, stroke: 0.6pt + border)
    }
  },
  footer: context {
    if counter(page).get().first() > 1 {
      set text(size: 8.5pt, fill: muted)
      line(length: 100%, stroke: 0.6pt + border)
      v(4pt)
      grid(
        columns: (1fr, auto),
        align: (left, right),
        [Documento vivo · Actualizado el 27 de diciembre de 2026],
        [Página #counter(page).display("1 de 1", both: true)],
      )
    }
  },
)

#set text(
  font: "DejaVu Sans",
  size: 9.7pt,
  fill: ink,
  lang: "es",
)

#set par(
  justify: false,
  leading: 0.62em,
  spacing: 0.9em,
)

#show raw.where(block: false): it => box(
  fill: surface,
  stroke: 0.5pt + border,
  inset: (x: 3.5pt, y: 1.5pt),
  radius: 2.5pt,
  baseline: 15%,
  text(font: "Noto Sans Mono", size: 8.5pt, fill: ink, it),
)

#show heading.where(level: 1): it => {
  v(14pt, weak: true)
  block(breakable: false, below: 8pt)[
    #text(size: 14.5pt, weight: "bold", fill: primary, it.body)
    #v(-4pt)
    #line(length: 100%, stroke: 1.4pt + primary-border)
  ]
}

#show heading.where(level: 2): it => {
  v(10pt, weak: true)
  block(breakable: false, below: 5pt)[
    #text(size: 11pt, weight: "bold", fill: ink, it.body)
  ]
}

#let badge(label, bg: primary-soft, fg: primary, bd: primary-border) = box(
  fill: bg,
  stroke: 0.6pt + bd,
  inset: (x: 6pt, y: 2.5pt),
  radius: 99pt,
  text(size: 8pt, weight: "bold", fill: fg, label),
)

#let decision(title, body, why) = block(
  breakable: false,
  width: 100%,
  fill: surface,
  stroke: (left: 3pt + primary, rest: 0.6pt + border),
  inset: (x: 11pt, y: 9pt),
  radius: (right: 4pt),
  above: 7pt,
  below: 9pt,
)[
  #text(weight: "bold", size: 9.8pt, fill: ink, title)
  #v(3pt)
  #body
  #v(4pt)
  #text(size: 9pt, fill: muted)[*Por qué:* #why]
]

#let nota(title, body, bg: primary-soft, accent: primary, bd: primary-border) = block(
  breakable: false,
  width: 100%,
  fill: bg,
  stroke: (left: 3pt + accent, rest: 0.6pt + bd),
  inset: (x: 11pt, y: 8pt),
  radius: (right: 4pt),
  above: 7pt,
  below: 9pt,
)[
  #text(weight: "bold", size: 9.4pt, fill: accent, title)
  #v(2pt)
  #body
]

#let tabla(headers, rows, widths: none) = {
  let col-spec = if widths == none { headers.map(_ => 1fr) } else { widths }
  block(breakable: true, above: 6pt, below: 9pt)[
    #table(
      columns: col-spec,
      inset: (x: 7pt, y: 6pt),
      stroke: (x: none, y: 0.5pt + border),
      fill: (col, row) => if row == 0 { primary-soft } else if calc.odd(row) { rgb("#fbfcfe") } else { white },
      align: left,
      table.header(
        ..headers.map(h => text(weight: "bold", size: 8.8pt, fill: primary, h))
      ),
      ..rows.flatten().map(c => text(size: 8.9pt, fill: ink, c)),
    )
  ]
}

// ======================= PORTADA =======================

#v(2.4cm)
#badge("CUADERNO DE INGENIERÍA · DOCUMENTO VIVO")
#v(0.6cm)
#text(size: 27pt, weight: "bold", fill: ink)[Gimnasio App]
#v(0.1cm)
#text(size: 16pt, weight: "regular", fill: primary)[Decisiones de arquitectura e ingeniería]
#v(0.5cm)
#text(size: 10.5pt, fill: muted)[
  Explicación clara y directa de qué se decidió en cada etapa del proyecto, qué problema
  resolvía cada elección y qué ventajas o límites aceptamos al tomarla.
]

#v(1.2cm)
#line(length: 100%, stroke: 1.5pt + primary-border)
#v(0.8cm)

#tabla(
  ("Etapa", "Objetivo", "Estado actual"),
  (
    (
      [*Etapa 1*\ Primer flujo local],
      [Guardar rutinas y ejercicios en una base de datos real, con pruebas automáticas y documentación interactiva.],
      badge("Completada · PR #1", bg: ok-bg, fg: ok-text, bd: ok-border),
    ),
    (
      [*Etapa 2*\ Interfaz responsive],
      [Crear la pantalla web usable en celular y computadora, con imágenes o videos, tolerancia a errores de red y entorno completo en Docker.],
      badge("Completada · PR #2", bg: ok-bg, fg: ok-text, bd: ok-border),
    ),
    (
      [*Etapa 3*\ Cuenta y permisos],
      [Proteger la aplicación con inicio de sesión, roles y separación estricta entre los datos de cada usuario.],
      badge("Completada · PR #3", bg: ok-bg, fg: ok-text, bd: ok-border),
    ),
    (
      [*Etapa 4*\ Despliegue y operación],
      [Publicar la aplicación con HTTPS, base de datos administrada, secretos fuera del código y respaldos probados.],
      badge("Pendiente", bg: surface, fg: muted, bd: border),
    ),
  ),
  widths: (1.2fr, 2.3fr, 1.3fr),
)

#v(1.6cm)

#nota(
  "Cómo leer este documento",
  [
    No es un manual de programación ni una lista de comandos. Cada bloque resume una decisión
    concreta en tres ideas: *qué se hizo*, *qué problema evita* y *por qué tuvo sentido para
    esta aplicación*. Cuando aparece un término técnico nuevo, se explica en una oración simple.
  ],
)

#v(1fr)
#grid(
  columns: (1fr, auto),
  text(size: 8.5pt, fill: muted)[Repositorio: `gimnasio-app` · Rama actual: `feat/etapa-3-cuenta-y-permisos`],
  text(size: 8.5pt, fill: muted)[27 de diciembre de 2026],
)

#pagebreak()

// ======================= SECCIÓN 1 =======================

= 1. Principios de trabajo del proyecto

Antes de escribir la primera línea de código se acordaron cuatro reglas simples que guiaron
todas las etapas siguientes. La meta es construir un producto útil y, al mismo tiempo,
aprender cómo funcionan las piezas reales de una aplicación web moderna.

#tabla(
  ("Principio", "Qué significa en la práctica", "Qué evita"),
  (
    (
      [*Empezar simple*],
      [Un solo backend bien organizado por módulos (usuarios, ejercicios, rutinas, seguridad).],
      [Agregar microservicios o herramientas complejas antes de tener una necesidad real.],
    ),
    (
      [*Probar contra lo real*],
      [Las pruebas automáticas levantan un PostgreSQL verdadero dentro de Docker en cada ejecución.],
      [Confiar en bases simuladas que luego fallan al pasar al entorno real.],
    ),
    (
      [*Entregar por bloques*],
      [Cada cambio pequeño incluye su código, sus pruebas y su documentación juntos.],
      [Cambios gigantes imposibles de revisar o código sin pruebas que lo respalden.],
    ),
    (
      [*Revisar con otros ojos*],
      [En cambios delicados (seguridad, datos, contratos) se hace una doble revisión independiente (*Judgment Day*).],
      [Pasar por alto fallos sutiles que quien escribió el código no suele ver.],
    ),
  ),
  widths: (1.2fr, 2.2fr, 1.8fr),
)

== Docker: dos usos distintos en esta computadora

Una duda frecuente al empezar es si ejecutar algo en Docker significa "publicarlo en internet".
No: en este proyecto Docker siempre corre dentro de la propia computadora (hasta la Etapa 4),
pero cumple dos papeles diferentes:

#tabla(
  ("Uso", "Qué hace", "Por qué lo usamos"),
  (
    (
      [*Testcontainers*\ (al correr pruebas)],
      [Crea una base PostgreSQL nueva y vacía, carga todas las tablas desde cero, ejecuta las pruebas y la borra al terminar.],
      [Cada prueba parte de un terreno limpio y confirma que las reglas reales de la base de datos funcionan.],
    ),
    (
      [*Docker Compose*\ (al ejecutar la app)],
      [Levanta la base de datos, el servidor y la página web en contenedores aislados que se comunican por una red interna privada.],
      [Replica cómo funciona la aplicación en un servidor real, evitando el problema de "en mi computadora sí anda".],
    ),
  ),
  widths: (1.3fr, 2.3fr, 1.8fr),
)

== Qué significa la etiqueta de riesgo (`Risk`)

Al cerrar cada cambio evaluamos si toca alguna zona sensible: datos que no se pueden recuperar,
seguridad, contratos públicos que otros consumen, tareas simultáneas, despliegue o falta de
pruebas.

- *Sin riesgo alto (`Risk: none`):* por ejemplo, ajustar el diseño visual en CSS. Alcanza con
  sus propias comprobaciones.
- *Riesgo alto:* por ejemplo, cambiar contraseñas, permisos o migraciones de base de datos.
  Además de las pruebas automáticas, exige una revisión independiente y cuidadosa.

#pagebreak()

// ======================= SECCIÓN 2 =======================

= 2. Etapa 1 — Los cimientos (Base de datos y API)

La primera etapa resolvió el recorrido básico de punta a punta: crear una rutina, agregarle
un ejercicio con series y repeticiones, modificar esos valores y volver a consultarlos.

#decision(
  "Crear la tabla de usuarios desde el primer día",
  [Aunque en la Etapa 1 todavía no existía el inicio de sesión, se creó la tabla `usuarios` con un usuario de prueba fijo y todas las consultas ya filtraban por ese identificador.],
  [Agregar usuarios recién en la Etapa 3 habría obligado a reescribir migraciones, relaciones y consultas enteras. Dejar el espacio preparado redujo el trabajo posterior al mínimo.],
)

#decision(
  "Separar el ejercicio de su uso dentro de una rutina",
  [La tabla `ejercicios` describe qué es un ejercicio (nombre y foto o video opcional). La tabla `rutina_ejercicios` guarda cómo se usa en una rutina concreta: posición, series, repeticiones, peso, descanso y notas.],
  [Permite reutilizar el mismo ejercicio (por ejemplo, "Press de banca") en dos rutinas distintas con configuraciones independientes. Cambiar una rutina nunca altera la otra.],
)

#decision(
  "Modelo híbrido para el catálogo de ejercicios",
  [En `ejercicios`, el dueño (`usuario_id`) puede quedar vacío. Cuando está vacío, el ejercicio pertenece al catálogo inicial visible para todos. Cuando tiene un número, pertenece solo a quien lo creó.],
  [Así una cuenta nueva no se encuentra con una pantalla vacía al registrarse, pero cada persona puede sumar sus propios ejercicios sin mezclarlos con los de otros usuarios.],
)

#decision(
  "Cambios de base de datos versionados y validados",
  [Se usa *Flyway* (un sistema que numera cada cambio de tabla como `V1`, `V2`, `V3` y recuerda cuáles ya se aplicaron) junto con la opción `ddl-auto: validate` (el servidor verifica que su código coincida con la base, pero no modifica tablas por su cuenta).],
  [Evita cambios silenciosos o accidentales en la estructura de los datos. Además, `ON DELETE RESTRICT` impide borrar un ejercicio que todavía está siendo usado en una rutina.],
)

#nota(
  "Por qué documentamos la API desde el principio",
  [
    *Swagger UI* genera automáticamente una página web donde se ven todas las rutas y se pueden
    probar sin escribir programas extra. Combinarlo con *GitHub Actions* (pruebas automáticas
    cada vez que se sube un cambio) permitió detectar errores temprano y mostrar el proyecto
    de forma clara en el repositorio.
  ],
)

#pagebreak()

// ======================= SECCIÓN 3 =======================

= 3. Etapa 2 — La experiencia de usuario (Frontend y Docker)

Con la API funcionando, la Etapa 2 construyó la interfaz web pensada tanto para computadora
como para celular, y empaquetó toda la aplicación en un solo comando de Docker Compose.

#decision(
  "Diseño pensado primero para celular y saltos de pantalla escalonados",
  [En pantallas angostas la imagen y los campos se apilan uno debajo del otro para evitar el desplazamiento horizontal. Al revisar el diseño en pantallas medianas (tablets de 768 a 900 píxeles) se descubrió que activar barra lateral, imagen al costado y 4 columnas de campos al mismo tiempo dejaba cada casillero demasiado angosto.],
  [Se escalonaron los puntos de cambio: *768 px* coloca imagen y formulario lado a lado; *960 px* agrega la barra lateral fija; *1080 px* pasa los campos a 4 columnas. Así la pantalla se lee cómoda en celular, tablet y escritorio.],
)

#decision(
  "Conservar los cambios si se corta internet",
  [Cuando el usuario edita un ejercicio y falla el guardado por falta de conexión, la pantalla muestra el error pero mantiene los valores escritos y ofrece un botón para reintentar.],
  [Perder lo que uno escribió en el gimnasio por una señal débil es sumamente frustrante. También se corrigió un caso de edición rápida: si alguien sigue escribiendo mientras se guarda un borrador anterior, no se le pisa el texto nuevo.],
)

#decision(
  "Demostraciones visuales accesibles",
  [Los videos incluyen pausa, si el dispositivo pide "movimiento reducido" se muestra una alternativa estática en lugar de un GIF en bucle, y cuando un ejercicio aún no tiene imagen o video aparece un marcador claro.],
  [No todas las personas toleran animaciones continuas ni tienen la misma conexión. La interfaz sigue siendo clara y usable incluso sin archivos multimedia.],
)

#decision(
  "Diferenciar un campo omitido de un campo borrado a propósito",
  [Al actualizar parcialmente un ejercicio (`PATCH`), no enviar `peso` significa "no tocar el peso". Enviar `peso: null` de forma explícita significa "dejar el peso vacío".],
  [Antes el servidor ignoraba cualquier valor nulo y devolvía el número anterior, mientras la pantalla decía "Cambios guardados". Distinguir ambos casos permitió borrar peso, descanso y notas de verdad.],
)

#decision(
  "Conservar el puerto en el proxy interno (Nginx)",
  [*Nginx* actúa como puerta de entrada web en Docker Compose: entrega la página React y reenvía las llamadas `/api/` al servidor Java. Al principio, Nginx quitaba el número de puerto del encabezado `Host`, haciendo que el servidor Java creyera que las peticiones venían de un sitio externo y las bloqueara por *CORS* (regla de seguridad del navegador que restringe qué orígenes pueden llamar a la API).],
  [Preservar el encabezado `Host` completo con su puerto resolvió el falso bloqueo `403` al usar direcciones locales distintas o acceder por un puerto alternativo.],
)

#pagebreak()

// ======================= SECCIÓN 4 =======================

= 4. Etapa 3 — Seguridad, cuentas y permisos

La Etapa 3 agrega cuentas reales, contraseñas protegidas y aislamiento total entre usuarios.
Se dividió en incrementos pequeños para aprender cómo funciona cada capa antes de conectar
la interfaz React.

== Orden elegido: primero entender el flujo, después automatizarlo en la web

Se decidió implementar primero la autenticación usando un *token JWT* enviado manualmente en
el encabezado `Authorization: Bearer` y probarlo desde Swagger UI. Luego se integraron
React y las cookies. Un *JWT* (*JSON Web Token*) es un pase digital
firmado por el servidor que contiene la identidad básica del usuario (identificador, correo,
rol y fecha de vencimiento).

#nota(
  "Un detalle clave sobre los JWT",
  [
    El contenido de un JWT *no está cifrado*: solo está codificado en un formato legible
    llamado Base64. Cualquiera que lo intercepte puede leer el correo o el rol que lleva
    adentro. Su seguridad está en la *firma*: si alguien cambia un solo carácter, el servidor
    lo rechaza. Por eso nunca se guardan contraseñas ni datos privados dentro de un token.
  ],
  bg: warn-bg,
  accent: warn-text,
  bd: warn-border,
)

== Tres respuestas HTTP distintas para tres situaciones distintas

#tabla(
  ("Código", "Qué significa en lenguaje simple", "Ejemplo en nuestra app"),
  (
    (
      [*`401`*\ No autenticado],
      ["No sé quién eres": falta el token, está vencido o fue alterado.],
      [Llamar a `GET /api/auth/me` sin token, o escribir mal la contraseña actual.],
    ),
    (
      [*`403`*\ Sin permiso],
      ["Sé quién eres, pero tu rol no alcanza para esta acción."],
      [Un usuario normal (`USER`) intenta abrir el resumen de administración (`ADMIN`).],
    ),
    (
      [*`404`*\ No encontrado],
      ["No existe un recurso tuyo con ese identificador."],
      [Pedir `GET /api/rutinas/3` cuando la rutina `3` pertenece a otra persona. Responder `404` en lugar de `403` evita confirmar si ese número existe.],
    ),
  ),
  widths: (1fr, 2.2fr, 2.2fr),
)

== Decisiones de seguridad por defecto (*Fail-Closed*)

Tras una doble revisión independiente (*Judgment Day*) y una auditoría estática, se
aplicaron reglas estrictas para que la aplicación sea segura incluso ante un descuido:

#[
#set text(size: 8.95pt)
#set par(leading: 0.52em)
#set list(spacing: 0.52em)
- *Sin clave secreta predeterminada:* el servidor se niega a arrancar si no existe una variable
  `JWT_SECRET` propia de al menos 32 bytes. Tener un secreto escrito en el código público
  permitiría a cualquiera fabricar tokens falsos de administrador.
- *Cuentas de prueba desactivadas por defecto:* el usuario `demo` y el `admin` locales solo
  se habilitan si se enciende explícitamente `APP_DEV_SEED_ENABLED=true`. En la migración
  `V3` se colocó un hash *BCrypt* inválido de 60 caracteres para no guardar ninguna contraseña
  real en el historial de Git.
- *Puertos cerrados al exterior en desarrollo:* Docker Compose publica los puertos solo en
  `127.0.0.1` (la propia computadora), evitando exponer la base de datos o la API a toda la
  red Wi-Fi local.
- *Regla de cierre por defecto:* en la configuración de seguridad, cualquier ruta no declarada
  de forma explícita queda bloqueada (`denyAll()`).
- *Validación estricta del token:* el servidor exige que la firma use exactamente el algoritmo
  `HS256` y que el token tenga fecha de vencimiento (`exp`). Sin ese chequeo podrían aceptarse
  tokens sin expiración o firmados con otro algoritmo.
- *Cambio de contraseña seguro (`PATCH /api/auth/me/password`):* el identificador del usuario
  siempre se toma del token validado (nunca del formulario) para impedir que alguien cambie
  la clave de otra cuenta. Además, se pide la contraseña actual y se limita el tamaño a 72
  caracteres, porque *BCrypt* ignora silenciosamente todo lo que supere ese límite.
]

#pagebreak()

#nota(
  "Por qué importan las pruebas negativas",
  [
    Comprobar que algo funciona cuando se usa bien (el "camino feliz") no alcanza en seguridad.
    En `PATCH /api/auth/me/password` agregamos pruebas que verifican explícitamente los
    rechazos: sin token (`401`), con contraseña actual incorrecta (`401`) y con contraseña
    nueva demasiado corta (`400`). Si alguien rompe una validación en el futuro, la prueba
    falla de inmediato.
  ],
  bg: ok-bg,
  accent: ok-text,
  bd: ok-border,
)

// ======================= DECISIÓN T4 =======================

== Decisión clave para el cierre de Etapa 3: manejo de sesiones con JWT

Al cambiar la contraseña en un sistema JWT sin estado, descubrimos una limitación natural:
el token viejo sigue sirviendo hasta que vence porque el servidor no consulta la base de datos
en cada petición. Se evaluaron dos formas de resolverlo usando el estándar moderno de
*Access Token* (pase corto para el uso diario) más *Refresh Token* (llave más larga guardada
en base de datos y protegida en una cookie `HttpOnly` que JavaScript no puede leer):

#tabla(
  ("Criterio", "Variante A: Access corto + Refresh en BD", "Variante B: A + token_version por petición"),
  (
    (
      [*Experiencia del usuario*],
      [Continua. Cuando vence el pase corto (10–15 min), la app pide uno nuevo en silencio sin cerrar la sesión ni interrumpir.],
      [Idéntica para el usuario.],
    ),
    (
      [*Tiempo de respuesta*],
      [Cero consultas extra de autenticación por clic. Solo se consulta la base al renovar el pase cada 15 minutos.],
      [Agrega una consulta a la base en cada petición (~0.5–1 ms en red local; más si la base está en otra región).],
    ),
    (
      [*Carga en la base de datos*],
      [Mantiene el filtro limpio y no ocupa conexiones del pool *HikariCP* (el conjunto limitado de conexiones abiertas a PostgreSQL) antes de entrar a la lógica de negocio.],
      [Cada petición autenticada abre primero una conexión para leer `token_version`. Bajo mucho tráfico puede saturar la base antes que el servidor Java.],
    ),
    (
      [*Protección frente a XSS*],
      [Muy alta: el Refresh Token vive en cookie `HttpOnly` (con protección CSRF) y el Access Token vive solo en memoria de React, no en `localStorage`.],
      [Idéntica.],
    ),
    (
      [*Revocación al cambiar clave o salir*],
      [El Refresh Token muere al instante; el pase corto viejo expira como máximo en 10–15 minutos. Incluye rotación y detección de reuso si se filtra.],
      [Instantánea (0 segundos) tanto para el pase corto como para el Refresh Token.],
    ),
  ),
  widths: (1.25fr, 2.05fr, 2.05fr),
)

#decision(
  "Decisión tomada: Variante A (Access Token corto + Refresh Token en cookie HttpOnly)",
  [*T4* incorporó la tabla `refresh_tokens` en `V4`. PostgreSQL guarda el hash del token de renovación. El navegador envía el original en una cookie `HttpOnly`. Al renovar, el servidor exige protección *CSRF* y reemplaza el token usado.],
  [*T3* mantiene el JWT en memoria. Tras una recarga, React intenta recuperar la sesión. Si la renovación devuelve otra cuenta, no repite la operación. Al salir se ocultan los datos; si el servidor no confirma el cierre, la interfaz advierte que la cuenta puede seguir activa y permite reintentar.],
)

#decision(
  "Cierre multi-pestaña y concurrencia (sessionId, Web Locks y bloqueos en PostgreSQL)",
  [Cada registro, login y renovación devuelve un `sessionId` (un identificador UUID no secreto de la familia de renovación) que React envía al cerrar sesión. Las pestañas coordinan los cambios de cookie mediante *Web Locks* (o una cola local si el navegador no los ofrece) y avisan reemplazos con *BroadcastChannel*. En PostgreSQL, las operaciones de renovación, cierre, login y cambio de contraseña bloquean la fila del usuario, ejecutando *BCrypt* fuera del bloqueo, y el cambio de contraseña conserva la cookie si pertenece a otra cuenta activa.],
  [Evita que un cierre lento o reintentado revoque una sesión nueva abierta en otra pestaña, impide que un login o rotación simultáneos sobrevivan a un cambio de contraseña y evita mantener bloqueada la fila del usuario mientras se calcula el hash de la clave.],
)

#nota(
  "¿Cuándo habría cambiado esta decisión a Variante B?",
  [
    Si el producto manejara dinero, historial médico o un panel administrativo crítico donde
    retirar un permiso no puede esperar ni 10 minutos. En ese escenario se justificaría pagar
    la consulta extra por petición (o agregar una caché en memoria como *Redis* delante de la
    base de datos).
  ],
)

// ======================= SECCIÓN 5 =======================

= 5. Estado de las etapas y próximos pasos

Este registro se irá actualizando a medida que se cierren las próximas unidades de trabajo.

#tabla(
  ("Unidad", "Alcance", "Estado"),
  (
    (
      [*T1 · Base JWT Bearer*],
      [Spring Security, migración `V3`, registro, login, `/api/auth/me` y Swagger con botón *Authorize*.],
      badge("Hecho", bg: ok-bg, fg: ok-text, bd: ok-border),
    ),
    (
      [*T2 · Roles y aislamiento*],
      [Ruta `GET /api/admin/resumen` solo para `ADMIN`, pruebas entre dos usuarios y guía en `README.md`.],
      badge("Hecho", bg: ok-bg, fg: ok-text, bd: ok-border),
    ),
    (
      [*Endurecimiento*],
      [Clave `JWT_SECRET` obligatoria, cuentas demo apagadas por defecto y puertos locales en `127.0.0.1`.],
      badge("Hecho", bg: ok-bg, fg: ok-text, bd: ok-border),
    ),
    (
      [*T5 · Ejercicio práctico*],
      [`PATCH /api/auth/me/password` con validación de clave actual y pruebas positivas y negativas (20/20 en verde).],
      badge("Hecho", bg: ok-bg, fg: ok-text, bd: ok-border),
    ),
    (
      [*T4 · Refresh y cookie HttpOnly*],
      [Migración `V4`, rotación, cookie `HttpOnly`, CSRF y revocación al salir o cambiar contraseña.],
      badge("Hecho", bg: ok-bg, fg: ok-text, bd: ok-border),
    ),
    (
      [*T3 · Integración en React*],
      [Pantallas de acceso, cambio de clave y renovación silenciosa del Access Token en memoria.],
      badge("Hecho", bg: ok-bg, fg: ok-text, bd: ok-border),
    ),
    (
      [*Etapa 4 · Despliegue real*],
      [HTTPS, PostgreSQL administrado, secretos fuera del repositorio y prueba real de restauración de respaldos.],
      badge("Futuro", bg: surface, fg: muted, bd: border),
    ),
  ),
  widths: (1.5fr, 3fr, 0.9fr),
)

#v(10pt)
#text(size: 8.8pt, fill: muted)[
  *Nota final:* Este documento forma parte del repositorio en `docs/DECISIONES_INGENIERIA.pdf`
  y su fuente editable está en `docs/DECISIONES_INGENIERIA.typ`. La etapa 4 incorporará
  las decisiones de despliegue y operación.
]
