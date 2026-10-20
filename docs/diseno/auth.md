# Auth — Login y pantalla post-login transitoria

Parte 5. Dos pantallas: `LoginScreen` y `SessionPlaceholderScreen` (nombre propuesto; el agente `android-ui` puede ajustarlo al convenio de navegación del proyecto). Consumen el backend de la parte 4: `POST /api/auth/login` y, si hace falta, `GET /api/me`.

No hay un RF de auth numerado en `docs/producto.md` §4 (los RF-01 a RF-04 son de entrenamiento, rutina, nutrición y tablero). Esta spec se ancla en:
- RNF-09 (JWT + refresh cifrados), RNF-13 (errores de autenticación genéricos), RNF-11 (rol verificado en servidor).
- RNF-15 a RNF-19 (usabilidad y accesibilidad).
- §7: el recorrido crítico empieza en Login y tiene que llegar a la primera serie en menos de 4 toques sin red — el login en sí **no** entra en ese conteo porque requiere red por definición, pero no debe agregar fricción innecesaria.
- §6: terminología y voseo.

Por ahora el único rol que puede loguearse de verdad es COACH (el alumno llega en la parte 6, vía invitación). La spec de `SessionPlaceholderScreen` contempla los dos roles en el copy porque el backend ya modela ambos, pero no hay forma de probar ALUMNO hasta entonces.

Tokens de color/tipografía/espaciado/forma: todos por nombre, definidos en `docs/diseno/sistema-de-diseno.md`. No se repiten valores acá.

---

## Pantalla 1 — Login (`LoginScreen`)

### 1. Objetivo
Autenticar al coach (o, a futuro, al alumno) contra `POST /api/auth/login` y guardar la sesión (JWT + refresh cifrados) para poder navegar al resto de la app. Responde la pregunta "¿quién sos?" una sola vez por sesión.

### 2. Usuario y contexto
El coach: sentado, con conexión, teclado completo o táctil sin apuro, una sola vez por instalación (o tras un logout). No es el contexto adverso del gimnasio, pero las reglas de accesibilidad y contraste son las mismas para toda la app. A futuro, un alumno también puede llegar acá (por ejemplo tras un logout accidental), de pie y con el pulgar — por eso el botón primario y los campos respetan las mismas áreas táctiles mínimas igual que si fuera el alumno en el gimnasio.

### 3. Jerarquía
- **Principal:** el botón "ingresar" (acción que resuelve la tarea). Va al final del formulario, en la mitad inferior de la pantalla.
- **Secundario:** los dos campos (email, contraseña) y su validación.
- **Oculto por defecto:** la contraseña en texto plano (se revela con el ojo, patrón ya resuelto por `GlassTextField`). No hay "olvidé mi contraseña" ni "crear cuenta": no existen todavía (ver `docs/decisiones.md`, D-20); no se agregan como placeholders rotos.

### 4. Layout (wireframe ASCII, de arriba hacia abajo)

```
┌─────────────────────────────────────┐
│  (GlassScreen, degradé Default,      │
│   sin GlassTopBar: no hay adónde     │
│   volver ni qué cerrar)              │
│                                       │
│   Glasser                             │  headlineLarge, textPrimary
│   Entrená y planificá en un lugar.    │  bodyMedium, textSecondary
│                                       │
│   ┌─────────────────────────────┐    │
│   │ Email                      │    │  GlassTextField (email)
│   │ tu@mail.com                │    │
│   └─────────────────────────────┘    │
│                                       │
│   ┌─────────────────────────────┐    │
│   │ Contraseña              👁  │    │  GlassTextField (isPassword)
│   │ ••••••••                    │    │
│   └─────────────────────────────┘    │
│                                       │
│   [ ⚠ Revisá el email y la          │  GlassErrorBanner, solo si hay
│      contraseña. ]                  │  error (credenciales o red)
│                                       │
│   ┌─────────────────────────────┐    │
│   │        ingresar             │    │  GlassPrimaryButton (zona del pulgar)
│   └─────────────────────────────┘    │
│                                       │
└─────────────────────────────────────┘
```

A 320 dp el layout no cambia de estructura (es una columna simple); los campos y el banner crecen en alto con `fontScale`, nunca se recortan.

### 5. Componentes
Reutilizados, sin cambios:
- `GlassScreen` (gradiente `Default`, sin `topBar` — no hay navegación previa ni acción de cierre).
- `GlassTextField` — variante email (`keyboardType = KeyboardType.Email`, `imeAction = Next`) y variante contraseña (`isPassword = true`, `imeAction = Done`, sin autocorrección: `GlassTextField` usa `BasicTextField` con `KeyboardOptions` propio, no hereda autocorrect del sistema para `Password`, así que no hace falta nada extra).
- `GlassErrorBanner` (no compacto) para el error de login (credenciales o red/servidor).
- `GlassPrimaryButton` con `loading = true` durante la llamada de red.

Nuevos: **ninguno.** Si hiciera falta un logo de Glasser, se usa texto (`headlineLarge`) hasta que exista un asset de marca — no se bloquea la pantalla por eso.

### 6. Estados
- **Carga (inicial):** no aplica — la pantalla aparece directa con el formulario vacío. No hay lectura remota antes de mostrar el form.
- **Contenido (formulario):** campos vacíos o completados, botón habilitado si ambos campos no están vacíos y el email tiene formato válido.
- **Enviando (loading del botón):** `GlassPrimaryButton` con `loading = true`; ambos `GlassTextField` quedan `enabled = false` para que el coach no edite mientras espera (se evita una segunda request con datos cambiados a mitad de camino).
- **Error — formato de email inválido (validación local, antes de llamar a la red):** `errorMessage` **en el propio campo de email** (no en el banner general, porque es un error de ese campo puntual y no compromete RNF-13: nunca llegó a pedirle nada al servidor).
- **Error — credenciales inválidas (401 `CREDENCIALES_INVALIDAS`):** `GlassErrorBanner` general, debajo de los dos campos y arriba del botón. Mensaje genérico, nunca distingue cuál dato está mal (RNF-13).
- **Error — red o servidor caído:** mismo `GlassErrorBanner`, mensaje distinto (ver Textos). Se diferencia de "credenciales inválidas" porque dispara una acción distinta en la cabeza del coach (reintentar vs. revisar lo que tipeó), aunque visualmente es el mismo componente.
- **Sin conexión:** el login *requiere* red (no hay sesión guardada todavía la primera vez), así que "sin conexión" se resuelve como el caso de error de red de arriba, apenas se intenta enviar. No hay un estado "sin conexión" distinto previo al envío: no tiene sentido deshabilitar el formulario preventivamente porque la conectividad puede volver en el momento de tocar "ingresar".
- **Pendiente de sincronizar:** no aplica — el login no escribe nada en el outbox, es una llamada síncrona de una sola vez.

### 7. Interacciones
- **Toques de la tarea principal:** tocar email (1) + escribir, tocar contraseña (1) + escribir, tocar "ingresar" (1) = 3 toques de navegación/foco, igual al límite que la app usa para "registrar una serie". Con autocompletado del teclado (Android) puede bajar a 1 toque (confirmar) si el sistema ya completó ambos campos.
- **Gestos:** ninguno más allá de tocar y tipear. El ojo de mostrar/ocultar contraseña es un toque adicional opcional, no obligatorio.
- **Háptica:** ninguna especial. Se usa el feedback estándar de teclado y el ripple de los componentes. No es contexto de gimnasio: no hace falta vibración de aviso.
- **Sonido:** ninguno custom. El login no compite con música fuerte ni necesita alertas sonoras.
- **Orden de IME:** `Next` de email a contraseña, `Done` en contraseña dispara el mismo `onClick` que "ingresar" (si el formulario es válido).

### 8. Textos (rioplatense, voseo, para `strings.xml`)
- Título: `Glasser`
- Subtítulo: `Entrená y planificá en un solo lugar.`
- Etiqueta campo 1: `Email`
- Hint campo 1: `tu@mail.com`
- Etiqueta campo 2: `Contraseña`
- Hint campo 2: *(vacío; no hace falta, el campo ya dice "Contraseña")*
- Error de formato (en el campo, no en banner): `Revisá el formato del email`
- Botón mostrar/ocultar: ya resuelto por el sistema de diseño (`password_show` = "Mostrar contraseña", `password_hide` = "Ocultar contraseña").
- Botón primario: `ingresar` (minúscula, como el resto de los botones del sistema).
- Error de credenciales (401, RNF-13 — nunca dice cuál dato está mal): `Revisá el email y la contraseña.`
- Error de red: `No pudimos conectar. Revisá tu conexión y probá de nuevo.`
- Error de servidor (5xx): `Tuvimos un problema de nuestro lado. Probá de nuevo en un rato.`
- `stateDescription` del botón en `loading` (ya lo resuelve `GlassPrimaryButton` con `R.string.state_loading` = "Cargando"): no hace falta un string nuevo.

Nada de "dieta", "tratamiento" ni "prescripción" (no aplicaba, pero se deja asentado).

### 9. Accesibilidad
- **Orden de lectura en TalkBack:** título → subtítulo → campo email (anuncia "Email", valor actual, error si lo tiene) → campo contraseña (anuncia "Contraseña", botón de ojo como elemento separado con su propio `contentDescription`) → banner de error, si está presente, se anuncia automáticamente al aparecer (`liveRegion = Polite`, ya resuelto por `GlassErrorBanner`) sin que haga falta navegar hasta ahí → botón "ingresar" (anuncia `stateDescription` "Cargando" mientras `loading = true`).
- **`contentDescription`:** ambos campos usan su `label` como nombre accesible (ya resuelto por `GlassTextField`); el ojo de contraseña usa `password_show`/`password_hide`. No hace falta agregar nada manual.
- **Fuente al 200 %:** título y subtítulo pueden pasar a dos o más líneas (no llevan `maxLines`). Los campos crecen en alto (`heightIn(min = 48.dp)`, ya resuelto). El botón "ingresar" puede pasar a dos líneas si "ingresar" más el padding no entra a 320 dp con fuente grande (`GlassPrimaryButton` ya soporta texto multilínea porque no fija `maxLines`).
- **Contraste:** todos los pares ya están validados en `sistema-de-diseno.md` §2 (campo de formulario claro con texto oscuro, banner de error con texto blanco sobre `errorContainer`, botón primario lima con texto `onPrimary`). No se introduce ningún par nuevo.
- **Foco visible:** anillo de foco ya resuelto por `GlassTextField` (lima o `errorContainer` según el estado) y por `GlassPrimaryButton` (`glassFocusRing`). Relevante para navegación con teclado físico o D-pad en emuladores de accesibilidad.

### 10. Criterios de aceptación de UX
1. El botón "ingresar" queda deshabilitado (no solo `loading`) si el email no tiene formato válido o si falta algún campo; no se dispara ninguna llamada de red en ese caso.
2. El mensaje de error de credenciales es idéntico sea cual sea el campo incorrecto (texto fijo, sin interpolación del email ni de ningún dato ingresado).
3. El mensaje de error de red/servidor es visualmente indistinguible del de credenciales en color y componente (mismo `GlassErrorBanner`), pero el texto es distinto.
4. Con `fontScale = 2.0` en 320 dp de ancho, ningún texto del formulario se corta ni se superpone.
5. El área táctil de los tres elementos interactivos (email, contraseña, botón) mide ≥ 48 × 48 dp, verificable con `assertTouchHeightIsAtLeast(48.dp)`.
6. Mientras `loading = true`, los dos campos están deshabilitados y no se puede disparar una segunda request tocando "ingresar" de nuevo.
7. Tocar `Done` en el teclado del campo contraseña dispara la misma acción que tocar "ingresar" cuando el formulario es válido.

---

## Pantalla 2 — Post-login transitorio (`SessionPlaceholderScreen`)

**Nota de alcance, no es copy de la app:** esta pantalla es real (se implementa y se navega a ella después de un login exitoso) pero **temporal**. Se reemplaza en la parte 6 por el Dashboard del coach y en la parte 10 por la pantalla Hoy del alumno. No es un stub vacío: muestra datos reales de la sesión y permite cerrar sesión, que es la única acción posible por ahora.

### 1. Objetivo
Confirmar que el login funcionó (mostrando quién está logueado y con qué rol) y ofrecer una salida (logout) mientras no existen las pantallas reales de destino. Responde "¿funcionó el login y a quién le hablo?". No resuelve ningún RF de producto; es un punto de apoyo de la parte 5 para poder verificar el flujo de auth de punta a punta.

### 2. Usuario y contexto
Coach recién logueado (único rol real hoy), sentado, con la sesión ya guardada localmente. Tiempo de uso: segundos, de paso. A futuro también la ve un alumno en el mismo contexto (recién logueado), de pie — el botón de logout respeta igual las reglas de área táctil.

### 3. Jerarquía
- **Principal:** el botón "cerrar sesión" — es la única acción de la pantalla, así que va prominente y en la mitad inferior.
- **Secundario:** nombre y rol del usuario, arriba.
- **Oculto:** nada; no hay menú ni configuración todavía.

### 4. Layout

```
┌─────────────────────────────────────┐
│  (GlassScreen, degradé Default,      │
│   GlassTopBar con título, sin        │
│   navegación hacia atrás: es el      │
│   único destino disponible)          │
│                                       │
│   Sesión iniciada                    │  titleLarge (GlassTopBar)
│                                       │
│   ┌─────────────────────────────┐    │
│   │ Hola, Tomás Molina           │    │  GlassCard (Normal)
│   │                              │    │  titleMedium, textPrimary
│   │  [ Coach ]                   │    │  GlassStatusChip (Info)
│   └─────────────────────────────┘    │
│                                       │
│   Esta pantalla es provisoria.       │  bodySmall, textSecondary
│   En la próxima parte vas a ver      │
│   tu panel de alumnos.              │
│                                       │
│   ┌─────────────────────────────┐    │
│   │       cerrar sesión          │    │  GlassPrimaryButton
│   └─────────────────────────────┘    │
│                                       │
└─────────────────────────────────────┘
```

El texto "Esta pantalla es provisoria..." **sí es copy real en pantalla** (a diferencia de la nota de arriba, que es para quien lee la spec): le avisa al coach que todavía no es el panel final, para que no piense que la app está rota o incompleta. Se saca cuando esta pantalla se reemplaza en la parte 6.

### 5. Componentes
Reutilizados: `GlassScreen`, `GlassTopBar` (sin `navigation`, porque no hay adónde volver; sin `action`), `GlassCard` (variante `Normal`), `GlassStatusChip` (variante `Info`, porque no es ni positivo ni neutro-informativo de error: es un dato de clasificación), `GlassPrimaryButton`.

Nuevos: **ninguno.**

### 6. Estados
- **Carga:** no aplica. El nombre y el rol se leen de la sesión ya guardada localmente (DataStore) en el momento del login; no hace falta una llamada de red para mostrarlos. Al abrirse, la pantalla valida la sesión con `GET /api/me` en segundo plano, sin indicador ni bloqueo: si cambiaron los datos se actualizan solos, y si el backend revocó la sesión se vuelve a Login (D-23).
- **Contenido:** nombre y rol visibles (caso normal).
- **Vacío / defensivo:** si por algún motivo no hay sesión local legible (dato corrupto, variable nula), la pantalla no debe crashear ni mostrar "null": muestra la tarjeta con "No pudimos leer tu usuario." (bodyMedium) en vez del nombre, y el botón sigue siendo "cerrar sesión" (que igual limpia la sesión y manda a Login). No hace falta un segundo botón para este caso.
- **Error:** no se muestra ninguno. Si la validación en segundo plano o la revocación del logout fallan por red o por el servidor, no cambia nada en pantalla. El único "error" visible es el caso vacío/defensivo de arriba.
- **Sin conexión:** el logout **funciona igual sin conexión**: primero borra la sesión local y navega a Login, y después pide al backend que revoque el refresh token como mejor esfuerzo. Si no hay red, esa llamada falla en silencio y el token vence solo. No se muestra ningún indicador de conectividad en esta pantalla.
- **Pendiente de sincronizar:** no aplica, no hay outbox involucrado.

### 7. Interacciones
- **Toques de la tarea principal (logout):** 1 toque sobre "cerrar sesión". No hay confirmación intermedia ("¿seguro que querés salir?") porque cerrar sesión no destruye datos — y agregar un diálogo de confirmación para una acción reversible en una pantalla transitoria de una sola acción sería fricción injustificada.
- **Gestos:** ninguno.
- **Háptica/sonido:** ninguno especial.

### 8. Textos
- Título de la barra superior: `Sesión iniciada`
- Saludo en la tarjeta: `Hola, {nombre}` (interpolado con el nombre real del usuario logueado; ejemplo en el wireframe: "Hola, Tomás Molina")
- Chip de rol: `Coach` (a futuro, cuando exista el rol alumno real: `Alumno`)
- Caso defensivo (sin datos legibles): `No pudimos leer tu usuario.`
- Nota de scope (texto real en pantalla): `Esta pantalla es provisoria. En la próxima parte vas a ver tu panel de alumnos.` (ajustar a "tu pantalla Hoy" si en algún momento se prueba con un alumno antes de la parte 10)
- Botón: `cerrar sesión`

### 9. Accesibilidad
- **Orden de lectura en TalkBack:** título (barra superior, `heading()`) → tarjeta con nombre y rol, agrupada (`Hola, Tomás Molina, Coach`, el chip se funde con la tarjeta porque no es interactivo) → texto de nota provisoria → botón "cerrar sesión".
- **`contentDescription`:** la tarjeta no necesita uno manual porque su contenido es texto plano (se lee tal cual); no es clickeable, así que no tiene `Role.Button` ni `stateDescription` de `GlassCard`.
- **Fuente al 200 %:** el nombre puede ser largo (nombre y apellido): la tarjeta no fija `maxLines`, así que el texto baja de línea en vez de truncarse. El botón y el chip crecen en alto igual que en cualquier otra pantalla.
- **Contraste:** `titleMedium` blanco sobre `glassNormal` y el chip `Info` (texto `#DED2FF` sobre violeta 15 %) ya están validados en `sistema-de-diseno.md` §2.

### 10. Criterios de aceptación de UX
1. Tocar "cerrar sesión" borra la sesión local y navega a Login en un solo toque, sin diálogo de confirmación.
2. El logout funciona en modo avión: el borrado local y la vuelta a Login no esperan a la red.
3. Si la sesión local no es legible, la pantalla muestra el texto defensivo en vez de crashear o mostrar un nombre vacío/null.
4. El texto "Esta pantalla es provisoria..." está en `strings.xml` como cualquier otro copy (no hardcodeado), para poder borrarlo en un solo lugar cuando se reemplace la pantalla.
5. No aparece ningún control de navegación hacia atrás (ni barra, ni gesto interceptado): es el único destino posible después del login exitoso y antes del logout.
