# Alumnos — alta, invitación, detalle y consentimiento (parte 6)

Alcance: las 4 pantallas nuevas de la parte 6 (`docs/ESTADO.md`): listado de alumnos del coach, alta e invitación (con su confirmación), detalle/edición del alumno, y consentimiento de salud del lado del alumno. No cubre el tablero del coach (parte 15) ni ninguna pantalla del alumno fuera del consentimiento (partes 10, 12, 13).

Referencias: `docs/producto.md` §2 (contexto crítico del alumno), §3 (alcance: "Gestión de alumnos: alta, invitación, edición, pausa, baja, restricciones de salud y consentimiento"), §6 (terminología), §7 (diseño); RNF-11, RNF-14, RNF-15 a RNF-19, RNF-26 a RNF-29. Sistema de diseño base: `docs/diseno/sistema-de-diseno.md` (en adelante "el sistema"). Componentes en `core/designsystem/components/` (`GlassButtons`, `GlassCard`, `GlassChips`, `GlassFeedback`, `GlassIconButton`, `GlassNumericField`, `GlassStepper`, `GlassTextField`, `GlassScaffold`).

No hay un RF numerado en §4 para gestión de alumnos (RF-01 a RF-04 cubren sesión, rutina, comidas y tablero). Cada pantalla, abajo, cita el punto de §3 y los RNF que le aplican en vez de un RF.

---

## 0. Notas transversales

### 0.1 Mecanismo de invitación (ver D-24)

Sin envío de email: el backend genera una contraseña provisoria al crear el alumno y la devuelve una única vez en la respuesta del alta. La pantalla de confirmación (2B) la muestra para que el coach la copie o se la pase a su alumno por el medio que quiera (de palabra, WhatsApp, un papelito). El detalle técnico y el motivo de esta decisión están en D-24 (`docs/decisiones.md`); acá solo se documenta cómo se ve y se usa.

Dependencia abierta para otra parte: si el primer login del alumno fuerza el cambio de esa contraseña provisoria es una decisión de la parte 5 (auth Android) o del alta en backend, no de esta spec. Esta spec no promete ese comportamiento en el copy; lo deja como nota en la pantalla 2B.

### 0.2 Estados del alumno y transiciones

Los cuatro estados de la preentrega: `INVITADO`, `ACTIVO`, `PAUSADO`, `BAJA`.

```
INVITADO ──(el alumno inicia sesión por primera vez)──► ACTIVO
ACTIVO   ──(coach pausa)────────────────────────────────► PAUSADO
PAUSADO  ──(coach reactiva)──────────────────────────────► ACTIVO
{INVITADO, ACTIVO, PAUSADO} ──(coach da de baja)─────────► BAJA   (terminal)
```

`BAJA` es terminal en esta spec: no hay botón "reactivar" para un alumno dado de baja. Si el negocio necesita reingresarlo, es una decisión de producto fuera de este alcance (abrir una decisión nueva si hace falta).

Se distinguen siempre con `GlassStatusChip` (texto, nunca solo color):

| Estado | Tono | Texto del chip |
|---|---|---|
| `INVITADO` | `Info` (violeta) | "Invitado" |
| `ACTIVO` | `Positive` (lima) | "Activo" |
| `PAUSADO` | `Neutral` | "Pausado" |
| `BAJA` | `Neutral` | "De baja" |

`PAUSADO` y `BAJA` comparten el tono `Neutral` porque solo hay tres tonos en `GlassStatusChip`. Se distinguen por el texto (siempre distinto) y, cuando estén los íconos nuevos (ver 0.4), por ícono.

### 0.3 Conectividad: estas pantallas no son el recorrido crítico offline

La regla 2 de `CLAUDE.md` ("todo lo que registra el alumno funciona sin conexión") es para lo que el alumno registra en su entrenamiento y su nutrición (partes 10 y 12). Crear, editar, pausar, reactivar o dar de baja a un alumno son acciones del **coach** que necesitan que el backend genere o valide algo (la contraseña provisoria, la unicidad del email, el cambio de estado): se definen como **acciones online**. Sin conexión quedan deshabilitadas con un aviso, y no se encolan en el outbox. El listado (pantalla 1), en cambio, es de solo lectura: lee de Room (regla 1) y funciona sin red mostrando la última copia sincronizada.

La única pantalla de esta parte que sí sigue la regla 2 es el **consentimiento del alumno** (pantalla 4): ese "acepto" es algo que el alumno registra, así que se guarda local primero y se sincroniza después.

Consecuencia para §7 ("Jerarquía: ... en la zona del pulgar"): esa exigencia nace del contexto del alumno en el gimnasio (§2: de pie, una mano, apurado). El coach de estas pantallas está sentado y con las dos manos libres (§1), así que sus pantallas (1, 2A, 2B, 3) priorizan densidad de información y no fuerzan todas las acciones primarias al tercio inferior; sí mantienen el área táctil de 48 dp y el contraste AA, que no son negociables. La pantalla 4 es del alumno, así que ahí sí la acción principal va al pie, en la zona del pulgar.

### 0.4 Assets nuevos necesarios (íconos)

El set de íconos de la parte 3 (`ic_alert`, `ic_arrow_left`, `ic_check`, `ic_chevron_right`, `ic_close`, `ic_eye`, `ic_eye_off`, `ic_minus`, `ic_plus`) no alcanza para estas pantallas. Nuevos, mismo estilo (trazo 2, extremos redondeados, Lucide):

- `ic_search` — campo de búsqueda (pantalla 1).
- `ic_edit` (lápiz) — acceso a edición (pantalla 3).
- `ic_pause` — chip "Pausado" y botón "pausar alumno" (opcional, ver 0.2).
- `ic_copy` — botón "copiar contraseña" (pantalla 2B).
- `ic_share` — botón "compartir" (pantalla 2B).
- `ic_trash` o `ic_user_x` — botón "dar de baja" (pantalla 3); a definir cuando exista el set completo.

`ic_close` ya existe y se reutiliza para el chip "De baja" si se decide ponerle ícono (ver 0.2). Mientras no existan estos assets, las pantallas se implementan sin ícono en esos puntos: el texto ya cumple la regla de no depender solo del color.

### 0.5 Nota de cumplimiento — restricciones de salud antes del consentimiento (RNF-27)

RNF-27 exige consentimiento inmutable **antes** de recolectar datos de salud. La pantalla de alta (2A) le pide al coach restricciones de salud del alumno antes de que ese alumno haya aceptado nada (todavía ni tiene cuenta activa). Esta spec no resuelve la persistencia de ese dato en el backend —es una decisión de `backend-spring`—, pero fija el tratamiento en la UI:

- El campo se muestra y se puede completar en el alta (lo pide el enunciado de esta parte), pero el detalle del alumno (pantalla 3) siempre muestra el estado del consentimiento al lado de las restricciones, con el texto "Pendiente de que tu alumno acepte compartir datos de salud" mientras el consentimiento no esté aceptado.
- Coordinar con `backend-spring` si ese dato se guarda ya mismo (marcado como no confirmado) o se retiene hasta la aceptación. Dejar esa decisión en `docs/decisiones.md` si no está cubierta por D-24.

### 0.6 Terminología usada en esta parte

Se usa "alumno", "restricciones de salud", "consentimiento", "invitación", "dar de baja", "pausar/reactivar". No se usa "dieta", "tratamiento" ni "prescripción" (regla 7 de `CLAUDE.md`, §6 de `producto.md`) en ningún copy de esta spec.

---

## 1. Componentes nuevos propuestos

Antes de especificar: se reutiliza todo lo que se pueda. Dos gaps concretos del sistema no alcanzan para esta parte y se proponen acá (quien implemente los suma a `core/designsystem/components/` y, si corresponde, a la sección 5 de `sistema-de-diseno.md`).

### 1.1 `GlassDestructiveButton` (nuevo)

**Por qué hace falta:** la §5.3 del sistema documenta una variante `Danger` de `GlassTextButton` en color `error`, pero el código actual (`GlassButtons.kt`) solo implementa `Default` y `Accent` — no existe hoy. Aunque existiera, no alcanzaría: la sección 2 del sistema prohíbe escribir texto en el color `error` ("nunca se escribe texto en `error`"), así que un botón de texto rojo para "dar de baja" rompería la propia regla de contraste del sistema. Hace falta un botón que comunique "esto es irreversible" sin depender de texto rojo.

- **Anatomía:** pastilla con relleno `errorContainer`, texto `labelLarge` en `onErrorContainer` (blanco), ícono de aviso opcional a la izquierda (20 dp). Misma estructura que `GlassPrimaryButton`, con el relleno y el texto del `GlassErrorBanner` (ambos ya verificados en AA por la sección 2 del sistema: `#FFFFFF` / `#C4161C` = 6.04:1).
- **Tamaño:** alto mín. 56 dp, ancho completo por defecto, padding horizontal 24. Igual que `GlassPrimaryButton`.
- **Estados:** normal; presionado (ripple); deshabilitado (relleno blanco 8%, texto `textDisabled`, igual que el resto de los botones); foco.
- **Sin estado `loading` propio:** las acciones destructivas de esta parte (dar de baja) van dentro de un diálogo que ya resuelve su propio estado de envío con `GlassPrimaryButton`-style spinner si hiciera falta; no se lo agrega acá para no duplicar.
- **Ejemplos:** "dar de baja".

### 1.2 `GlassDialog` (nuevo, contenedor de diálogo/bottom sheet)

**Por qué hace falta:** la sección 4 del sistema fija la forma `extraLarge` (28 dp) para "bottom sheets y diálogos", pero no hay un composable que la use: no existe ningún contenedor de diálogo en `core/designsystem/components/`. Esta parte necesita uno para la confirmación de "dar de baja" (pantalla 3) y para el texto extendido del consentimiento (pantalla 4).

- **Anatomía:** `androidx.compose.ui.window.Dialog` (o `ModalBottomSheet` de M3, a elección de quien lo implemente) con un contenedor interno de forma `extraLarge`, relleno `surface`, borde `outlineVariant` 1 dp, padding 24. Título `titleMedium` como `heading()`, cuerpo `bodyMedium` en `onSurface`, slot de acciones al pie (uno o dos botones).
- **Tamaño:** ancho máx. 560 dp (igual que `GlassScreen`), alto según contenido, con scroll si no entra.
- **Estados:** abierto/cerrado. El foco de TalkBack entra al título al abrirse; al cerrarse vuelve al elemento que lo abrió.
- **Semántica:** `Role` de diálogo (`DialogProperties` por defecto de Compose ya anuncia esto), `liveRegion = Polite` en el título para que TalkBack lo anuncie al aparecer.
- **Ejemplos:** confirmación de "dar de baja" (pantalla 3), texto completo del consentimiento (pantalla 4).

---

## 2. Pantalla 1 — Listado de alumnos del coach

### 2.1 Objetivo
Encontrar un alumno, distinguir su estado de un vistazo y entrar a su detalle, o arrancar el alta de uno nuevo. Cubre §3 ("gestión de alumnos") y es la puerta de entrada al resto de esta spec. Se accede desde "Alumnos" en la navegación del coach (§7: "Desde el Dashboard se accede a Alumnos, Rutinas, Planes y Tablero").

### 2.2 Usuario y contexto
El coach (§1), sentado, con conexión la mayor parte del tiempo, de 5 a 30 alumnos. La consulta dura desde unos segundos (buscar uno puntual) hasta un minuto (revisar el panorama completo). Ver 0.3: sin red funciona en modo lectura con la última copia local.

### 2.3 Jerarquía
Primario: encontrar y entrar a un alumno (buscador + lista). Secundario: filtrar por estado, agregar un alumno nuevo. No hay nada oculto: la edición vive en el detalle (pantalla 3), no acá.

### 2.4 Layout

```
┌──────────────────────────────────────────┐
│ ←            Alumnos               [+]   │  GlassTopBar (volver al Dashboard, acción "Agregar alumno")
├──────────────────────────────────────────┤
│ [ 🔍  Buscar alumno por nombre o email ] │  GlassTextField, variante búsqueda
│                                            │
│ (Todos) (Activos) (Invitados)            │  GlassSelectionChip, selección única,
│ (Pausados) (De baja)                     │  en FlowRow (pasan de línea a 320 dp)
├──────────────────────────────────────────┤
│ ┌──────────────────────────────────────┐ │
│ │ (TM)  Tomás Medina      [Activo]   ›│ │  GlassCard Normal, clickable
│ └──────────────────────────────────────┘ │
│ ┌──────────────────────────────────────┐ │
│ │ (JP)  Julia Pérez     [Invitado]   ›│ │
│ └──────────────────────────────────────┘ │
│ ┌──────────────────────────────────────┐ │
│ │ (RL)  Rodrigo Luna     [Pausado]   ›│ │
│ └──────────────────────────────────────┘ │
│                   ⋮                       │
└──────────────────────────────────────────┘
```

### 2.5 Componentes
Reutilizados: `GlassScreen`, `GlassTopBar`, `GlassTextField` (variante búsqueda), `GlassSelectionChip` (filtro por estado, única selección, `selectableGroup`), `GlassCard` (`Normal`, clickable, una por alumno), `GlassStatusChip`, `GlassErrorBanner`, `GlassIconButton` (acción "+" del `GlassTopBar`).

Nuevos: ninguno propio de esta pantalla.

**Avatar con iniciales:** no se usa `GlassIconButton` variante `Avatar` dentro de la tarjeta, porque `GlassIconButton` siempre es clickeable (requiere `onClick`) y anidaría un botón dentro de otro botón (la tarjeta ya es clickeable). Se arma con los mismos tokens visuales (relleno `controlFill`, texto `labelMedium` Bold, forma `Pill`, 40 dp) pero sin interacción propia: es decorativo y se funde a la semántica de la tarjeta (`mergeDescendants`).

### 2.6 Estados
- **Cargando:** spinner centrado con texto "Cargando a tus alumnos…" (no hay componente de skeleton en el sistema; se usa `CircularProgressIndicator` de M3 con el color `primary`).
- **Contenido:** lista de tarjetas como en el layout.
- **Vacío:** sin alumnos todavía. Título "Todavía no tenés alumnos", cuerpo "Agregá a tu primer alumno para armarle la rutina y el plan.", `GlassPrimaryButton` "agregar alumno".
- **Error:** `GlassErrorBanner` "No pudimos cargar tus alumnos. Probá de nuevo." con `GlassTextButton` "reintentar" debajo. La lista local (si existe) se sigue mostrando arriba del banner: un error de red no tapa datos que ya están en Room.
- **Sin conexión:** `GlassErrorBanner` (o una variante informativa, no de error — ver nota) "Estás sin conexión. Mostrando los últimos datos." arriba de la lista, que sigue funcionando con lo que haya en Room. Nota: este caso no es técnicamente un "error", así que si se agrega un tono informativo al banner en el futuro, usarlo acá; mientras tanto, el compacto de `GlassErrorBanner` alcanza porque ya se lee con el ícono de aviso y el texto aclara que no es un error, es falta de señal.
- **Pendiente de sincronizar:** no aplica. Esta pantalla es de solo lectura (ver 0.3); no genera registros locales propios.

### 2.7 Interacciones
Tocar una tarjeta → entra al detalle (pantalla 3): 1 toque. Escribir en el buscador filtra la lista en el cliente, sin ida a red (contra Room). Tocar un chip de filtro: 1 toque, alterna el estado seleccionado del grupo. Tocar "+" → abre el alta (pantalla 2A): 1 toque. Sin gestos ocultos (nada de swipe-to-delete: la baja es una acción deliberada que vive en el detalle, con doble confirmación). Sin háptica ni sonido particular más allá del ripple estándar.

### 2.8 Textos
- Título: "Alumnos".
- `contentDescription` de la acción "+": "Agregar alumno".
- Hint del buscador: "Buscar alumno por nombre o email".
- Chips de filtro: "Todos", "Activos", "Invitados", "Pausados", "De baja".
- Vacío — título: "Todavía no tenés alumnos". Cuerpo: "Agregá a tu primer alumno para armarle la rutina y el plan." Botón: "agregar alumno".
- Error: "No pudimos cargar tus alumnos. Probá de nuevo." Botón: "reintentar".
- Sin conexión: "Estás sin conexión. Mostrando los últimos datos."
- Sin resultados de búsqueda (caso particular del vacío): "No encontramos a nadie con ese nombre o email."

### 2.9 Accesibilidad
Orden de TalkBack: título (heading) → acción "Agregar alumno" → campo de búsqueda → grupo de chips de filtro ("Activos, seleccionado, 2 de 5") → tarjetas, una por una ("Tomás Medina, Activo, botón"). El avatar decorativo no se anuncia aparte (se funde con el nombre). `contentDescription` de la tarjeta se arma concatenando nombre y estado, ya cubierto por `stateDescription` de `GlassCard` más el texto visible del chip. A 320 dp con fuente al 200%: la fila nombre + chip usa `FlowRow` (igual que el patrón de "comida: Pendiente + cargar" del sistema), el chip pasa debajo del nombre antes de truncar. Contraste: todo tomado del `colorScheme`/`GlasserTheme.colors`, ya verificado en la sección 2 del sistema.

### 2.10 Criterios de aceptación de UX
1. Entrar al detalle de un alumno desde la lista toma 1 toque.
2. La búsqueda filtra sin ida a red (verificable: funciona en modo avión sobre datos ya sincronizados).
3. Los cuatro estados se distinguen por texto, no solo por color (verificable leyendo el chip con TalkBack apagado el color, ej. en modo de alto contraste del sistema).
4. Con 30 alumnos, la lista se pinta con los datos de Room antes de 2 segundos, independientemente de la red (RNF-03).
5. Sin conexión, la pantalla muestra la última copia local y no bloquea ni muestra una pantalla en blanco.

---

## 3. Pantalla 2A — Alta e invitación de un alumno

### 3.1 Objetivo
El coach carga nombre, email y, opcionalmente, restricciones de salud, y dispara la invitación (ver 0.1 y D-24). Cubre §3 ("alta, invitación... restricciones de salud") y RNF-14 (datos de salud segregados — ver 0.5), RNF-11 (el alumno queda ligado a este coach, no a otro).

### 3.2 Usuario y contexto
Coach, sentado, con conexión (acción online, ver 0.3: el backend tiene que generar la contraseña provisoria y validar que el email no esté usado). Formulario corto, se completa en menos de un minuto.

### 3.3 Jerarquía
Primario: completar nombre y email, y confirmar la invitación. Secundario: restricciones de salud (opcional). No hay nada oculto.

### 3.4 Layout

```
┌──────────────────────────────────────────┐
│ ←          Agregar alumno                 │  GlassTopBar
├──────────────────────────────────────────┤
│ Nombre                                    │
│ [ Nombre y apellido                   ]  │  GlassTextField
│                                            │
│ Email                                     │
│ [ nombre@mail.com                     ]  │  GlassTextField (Email)
│                                            │
│ Restricciones de salud (opcional)         │
│ [ Ej.: molestia de hombro derecho...  ]  │  GlassTextField (multiline)
│  Lo vas a poder editar cuando quieras.    │  helperText
│  Es información sensible: la vemos vos    │
│  y tu alumno, nadie más.                  │
│                                            │
│                                            │
│ [         invitar alumno          ]      │  GlassPrimaryButton
└──────────────────────────────────────────┘
```

### 3.5 Componentes
Reutilizados: `GlassScreen`, `GlassTopBar`, `GlassTextField` (texto, email, multiline), `GlassErrorBanner`, `GlassPrimaryButton` (con `loading` mientras espera al backend).

Nuevos: ninguno.

### 3.6 Estados
- **Cargando:** `GlassPrimaryButton` con `loading = true` mientras se envía el alta; el resto de los campos queda deshabilitado para no editar mientras se procesa.
- **Contenido:** formulario vacío o con lo tipeado.
- **Vacío:** no aplica (es un formulario, siempre tiene campos).
- **Error:** validación por campo con `errorMessage` de `GlassTextField` (ver textos); error de email duplicado (409 del backend) con `GlassErrorBanner` debajo del campo email; error genérico de servidor con `GlassErrorBanner` general arriba del botón. Nada de lo tipeado se pierde.
- **Sin conexión:** `GlassPrimaryButton` deshabilitado y `GlassErrorBanner` "Necesitás conexión para invitar a un alumno." arriba del botón. Los campos siguen editables (no se pierde lo tipeado si vuelve la señal).
- **Pendiente de sincronizar:** no aplica (ver 0.3: esta acción no se encola).

### 3.7 Interacciones
Completar nombre (toque + tipeo), email (toque + tipeo), restricciones (opcional, toque + tipeo). Tocar "invitar alumno": 1 toque → valida en el cliente antes de llamar al backend (evita una llamada con el email vacío, por ejemplo) → si está todo bien, pasa a la pantalla 2B automáticamente. `ImeAction.Next` entre campos, `Done` en el último (restricciones, si está vacío el foco ya pasó por nombre y email). Sin gestos ni háptica particular.

### 3.8 Textos
- Título: "Agregar alumno".
- Campo nombre — etiqueta: "Nombre". Hint: "Nombre y apellido".
- Campo email — etiqueta: "Email". Hint: "nombre@mail.com".
- Campo restricciones — etiqueta: "Restricciones de salud (opcional)". Hint: "Ej.: molestia de hombro derecho, hipertensión controlada." Ayuda: "Lo vas a poder editar cuando quieras. Es información sensible: la vemos vos y tu alumno, nadie más."
- Botón: "invitar alumno".
- Error — nombre vacío: "Ingresá el nombre de tu alumno."
- Error — email vacío: "Ingresá un email."
- Error — email con formato inválido: "Revisá el formato del email."
- Error — email ya registrado (409): "Ese email ya tiene una cuenta en Glasser."
- Error — genérico de servidor: "No pudimos crear la invitación. Probá de nuevo."
- Sin conexión: "Necesitás conexión para invitar a un alumno."

### 3.9 Accesibilidad
Orden de TalkBack: título (heading) → volver → nombre → email → restricciones (anuncia la ayuda) → botón. Los errores usan `semantics { error(mensaje) }` ya incorporado en `GlassTextField`, y se anuncian con `liveRegion = Polite` vía `GlassErrorBanner`. Con fuente al 200 %, el campo de restricciones (multiline) crece en alto sin cortar texto; el botón no tiene texto largo, no debería pasar a dos líneas, pero si pasa, el sistema ya lo contempla (sección 6.4).

### 3.10 Criterios de aceptación de UX
1. De abrir la pantalla a disparar la invitación: nombre (1 toque + tipeo), email (1 toque + tipeo), restricciones opcional, "invitar alumno" (1 toque). La única acción de confirmación es 1 toque.
2. Ningún error de validación del cliente le pega al backend (nombre o email vacíos se detectan antes de enviar).
3. Sin conexión, el botón está deshabilitado y lo dice un banner, nunca un spinner infinito.
4. El campo de restricciones de salud dice explícitamente quién lo ve (coach y alumno, nadie más) antes de que el coach lo complete.

---

## 4. Pantalla 2B — Confirmación de alta (contraseña provisoria)

### 4.1 Objetivo
Mostrar, una única vez, el email y la contraseña provisoria que generó el backend, para que el coach la copie o se la comparta a su alumno (ver 0.1 y D-24).

### 4.2 Usuario y contexto
Coach, inmediatamente después de confirmar el alta (pantalla 2A), todavía sentado y con señal. Dura unos segundos: copiar o compartir, y seguir.

### 4.3 Jerarquía
Primario: la contraseña provisoria (visible, copiable) y la acción de copiarla. Secundario: compartirla por el medio que elija el coach, y el botón para continuar. No hay nada oculto: la pantalla entera es efímera y se usa una sola vez por alumno.

### 4.4 Layout

```
┌──────────────────────────────────────────┐
│           Guardá esta contraseña          │  GlassTopBar (sin volver)
├──────────────────────────────────────────┤
│ Esta es la única vez que te la mostramos. │
│ Copiala o compartísela a Julia ahora.     │
│                                            │
│ ┌──────────────────────────────────────┐ │
│ │ Email                                │ │  GlassCard Normal
│ │ julia@mail.com                       │ │
│ │                                       │ │
│ │ Contraseña provisoria                │ │
│ │ 7k2-Lm9-Pz4                           │ │  (monoespaciada, ver 4.5)
│ └──────────────────────────────────────┘ │
│ [ copiar contraseña ]  [ compartir ]     │  GlassCompactButton x2
│                                            │
│ Cuando Julia inicie sesión le vamos a     │  bodySmall (ver nota en 4.8)
│ pedir que use esta contraseña.            │
│                                            │
│ [              listo              ]      │  GlassPrimaryButton
└──────────────────────────────────────────┘
```

### 4.5 Componentes
Reutilizados: `GlassScreen`, `GlassTopBar` (sin acción de volver), `GlassCard` (`Normal`), `GlassCompactButton` ("copiar contraseña", "compartir"), `GlassPrimaryButton` ("listo").

Nuevo, puntual de esta pantalla (no es un componente nuevo del sistema, es una excepción tipográfica): la contraseña se muestra en `FontFamily.Monospace`, no en `NumeralLarge`. `NumeralLarge` es para dígitos tabulares (cargas, repeticiones); una contraseña alfanumérica con mayúsculas, minúsculas y símbolos se lee letra por letra, y el monoespaciado separa visualmente caracteres ambiguos (`0`/`O`, `1`/`l`/`I`). Tamaño 20 sp, el mismo peso Bold que el resto de los valores destacados.

### 4.6 Estados
- **Cargando:** no aplica; solo se llega acá después de un alta exitosa.
- **Contenido:** el único estado real de esta pantalla.
- **Vacío:** no aplica.
- **Error:** no aplica a la carga (el alta ya se confirmó antes de navegar acá). Si falla la copia al portapapeles (caso raro en Android), no se bloquea nada: el texto sigue visible en pantalla para copiarlo a mano.
- **Sin conexión:** no aplica; los datos ya llegaron en la respuesta del alta, esta pantalla no vuelve a pedir nada a la red.
- **Pendiente de sincronizar:** no aplica.

### 4.7 Interacciones
"copiar contraseña": 1 toque, copia la contraseña al portapapeles y muestra una confirmación nativa (`Snackbar`/`Toast` de plataforma, no hay componente propio para esto en el sistema — ver nota) con el texto "Contraseña copiada."; un tic háptico leve (`HapticFeedbackType.TextHandleMove`, el mismo que usa `GlassStepper`) marca el éxito. "compartir": 1 toque, abre la hoja de compartir del sistema (`Intent.ACTION_SEND`) con el texto precargado (ver 4.8). "listo": 1 toque, navega al detalle del alumno recién creado (pantalla 3) y saca esta pantalla y el formulario de alta de la pila de navegación, para que el botón atrás del sistema no vuelva al alta (evitaría un alta duplicada) ni a esta pantalla (ya cumplió su función, no se puede volver a ver la contraseña).

Nota de componente: no hay un "banner de éxito" en el sistema (solo `GlassErrorBanner`, para error). Para "Contraseña copiada" se usa el mecanismo nativo de Android (`SnackbarHost` de M3 o `Toast`), que ya es accesible por TalkBack sin necesitar un componente propio.

Nota de seguridad (para `security-reviewer` / `android-ui`, no se resuelve acá): copiar una contraseña en texto plano al portapapeles la expone a otras apps en versiones de Android anteriores a la 13. Marcar el `ClipData` como sensible (`ClipDescription.EXTRA_IS_SENSITIVE`) cuando se implemente.

### 4.8 Textos
- Título: "Guardá esta contraseña".
- Cuerpo: "Esta es la única vez que te la mostramos. Copiala o compartísela a {nombre} ahora."
- Etiquetas de la tarjeta: "Email", "Contraseña provisoria".
- Botones: "copiar contraseña", "compartir", "listo".
- Confirmación de copiado: "Contraseña copiada."
- Texto precargado al compartir: "Hola, {nombre}. Te invito a usar Glasser. Entrá con tu email ({email}) y esta contraseña: {contraseña}."
- Nota al pie: "Cuando {nombre} inicie sesión le vamos a pedir que use esta contraseña." (Nota: este copy describe el primer login con la contraseña provisoria, no promete un cambio forzado — ver la dependencia abierta en 0.1. Si la parte 5 o el alta en backend deciden forzar un cambio de contraseña en el primer login, este texto se actualiza a algo como "le vamos a pedir que la cambie".)

### 4.9 Accesibilidad
Orden de TalkBack: título (heading) → cuerpo → tarjeta (email, luego contraseña) → "copiar contraseña" → "compartir" → nota al pie → "listo". La contraseña se anuncia letra por letra: se le agrega un `contentDescription` propio que separa cada carácter con un espacio (ej. "7 k 2 guion L m 9 guion P z 4"), porque TalkBack por default puede leer una cadena alfanumérica como una palabra y confundir caracteres ambiguos. Con fuente al 200 %, la tarjeta crece en alto (sin `heightIn` fijo) y los dos `GlassCompactButton` pasan a una `FlowRow` si no entran en una fila a 320 dp.

### 4.10 Criterios de aceptación de UX
1. La contraseña se muestra exactamente una vez por alta: no existe ningún botón ni pantalla para volver a pedirla.
2. Copiar toma 1 toque; compartir, 1 toque más la hoja del sistema.
3. TalkBack deletrea la contraseña carácter por carácter, verificable con el `contentDescription` de ese texto.
4. "listo" saca esta pantalla y el formulario de alta de la pila: el botón atrás del sistema no permite re-enviar el alta ni re-ver la contraseña.
5. La pantalla no depende de la red para pintarse: los datos vienen en la respuesta del alta anterior.

---

## 5. Pantalla 3 — Detalle y edición de un alumno

### 5.1 Objetivo
Ver y editar nombre y restricciones de salud, y cambiar el estado del alumno (pausar, reactivar, dar de baja). Cubre §3 ("edición, pausa, baja") y RNF-11 (aislamiento: el backend devuelve 404 si el alumno no es de este coach — la pantalla trata ese caso como el estado "error", no como "vacío").

### 5.2 Usuario y contexto
Coach, con conexión (acción online, ver 0.3). Puede ser una consulta rápida (revisar restricciones antes de armar una rutina) o una gestión puntual (pausar por vacaciones, dar de baja).

### 5.3 Jerarquía
Primario: ver el estado y las restricciones de salud (lo que más se consulta antes de entrenar a alguien), arriba de todo. Secundario: editar nombre/restricciones, pausar/reactivar. Con más fricción deliberada (requiere confirmación extra, ver 5.7): dar de baja, al final de la pantalla, en una zona visualmente separada ("zona de baja"), para que no se toque por accidente.

### 5.4 Layout

Alumno `ACTIVO` o `PAUSADO` (editable):

```
┌──────────────────────────────────────────┐
│ ←        Tomás Medina                     │  GlassTopBar
├──────────────────────────────────────────┤
│ [Activo]   Alumno desde el 12/03/2026     │  GlassStatusChip + texto
│                                            │
│ Nombre                                    │
│ [ Tomás Medina                        ]  │  GlassTextField
│                                            │
│ Restricciones de salud                    │
│ [ Molestia de hombro derecho...       ]  │  GlassTextField (multiline)
│  Consentimiento: aceptado el 10/03/2026  │  texto o GlassStatusChip
│                                            │
│ [        guardar cambios          ]      │  GlassPrimaryButton (solo si hay cambios sin guardar)
│                                            │
│ ── Estado de la cuenta ──────────────────│
│ [       pausar alumno        ]           │  GlassCompactButton
│                                            │
│ ── Zona de baja ─────────────────────────│
│ Dar de baja es definitivo: Tomás deja de  │  bodySmall
│ ver su rutina y su plan.                  │
│ [        dar de baja         ]           │  GlassDestructiveButton (nuevo, ver 1.1)
└──────────────────────────────────────────┘
```

Diálogo de confirmación al tocar "dar de baja" (`GlassDialog`, ver 1.2):

```
┌──────────────────────────────────────────┐
│  ⚠  ¿Dar de baja a Tomás?                 │
│                                            │
│  Va a dejar de ver su rutina y su plan.   │
│  Esta acción no se puede deshacer.        │
│                                            │
│  ☐ Entiendo que no se puede deshacer      │  GlassSelectionChip (multiple = true)
│                                            │
│  [ cancelar ]      [ dar de baja ]       │  GlassTextButton + GlassDestructiveButton
│                      (deshabilitado hasta │  (deshabilitado hasta tildar el check)
│                       tildar el check)    │
└──────────────────────────────────────────┘
```

Alumno `BAJA` (solo lectura):

```
┌──────────────────────────────────────────┐
│ ←        Tomás Medina                     │
├──────────────────────────────────────────┤
│ [De baja]                                 │
│ Este alumno está dado de baja. No se      │
│ puede editar.                             │
│                                            │
│ Nombre: Tomás Medina                      │
│ Restricciones de salud: Molestia de       │
│ hombro derecho...                         │
└──────────────────────────────────────────┘
```

### 5.5 Componentes
Reutilizados: `GlassScreen`, `GlassTopBar`, `GlassStatusChip`, `GlassCard` (`Normal`, para agrupar si hace falta), `GlassTextField` (nombre, restricciones multiline), `GlassPrimaryButton` ("guardar cambios"), `GlassCompactButton` ("pausar alumno" / "reactivar alumno"), `GlassErrorBanner`, `GlassSelectionChip` (`multiple = true`, reutilizado como el check "Entiendo que no se puede deshacer" dentro del diálogo — ya tiene semántica de `Checkbox`).

Nuevos: `GlassDestructiveButton` y `GlassDialog` (ver sección 1).

### 5.6 Estados
- **Cargando:** spinner centrado, "Cargando datos de tu alumno…".
- **Contenido:** formulario como en el layout, según el estado del alumno (editable si `ACTIVO`/`PAUSADO`/`INVITADO`, solo lectura si `BAJA`).
- **Vacío:** no aplica (si el alumno no existe o es de otro coach, es el estado de error, no vacío — RNF-11).
- **Error:** al cargar — "No encontramos a este alumno." con `GlassTextButton` "volver" (cubre tanto el 404 de un alumno ajeno como un id inválido, sin distinguir el motivo, igual que RNF-13 para auth). Al guardar — `GlassErrorBanner` "No pudimos guardar los cambios. Probá de nuevo.", sin perder lo tipeado.
- **Sin conexión:** "guardar cambios", "pausar alumno", "reactivar alumno" y "dar de baja" deshabilitados, con `GlassErrorBanner` "Estás sin conexión. Vas a poder guardar los cambios cuando tengas señal." Los campos se pueden seguir editando (no se pierde lo tipeado), solo no se puede confirmar.
- **Pendiente de sincronizar:** no aplica (ver 0.3).

### 5.7 Interacciones
Editar nombre o restricciones: toque + tipeo, aparece "guardar cambios" solo cuando hay diferencias respecto a lo cargado (estado "dirty"). Guardar: 1 toque (con `loading` en el botón mientras espera al backend). Pausar o reactivar: 1 toque, sin diálogo — son reversibles entre sí y de bajo riesgo; se confirma con un `Snackbar` "Alumno pausado." / "Alumno reactivado." con una acción "deshacer" disponible 5 segundos. Dar de baja: requiere dos confirmaciones explícitas además del toque inicial, es decir, el "doble check" pedido: (1) tocar "dar de baja" abre el diálogo, (2) tildar el check "Entiendo que no se puede deshacer" habilita el botón del diálogo, (3) tocar "dar de baja" dentro del diálogo lo confirma. Sin el paso 2, el botón del diálogo queda deshabilitado. Háptica: tic leve al tildar el check (mismo patrón que cualquier `GlassSelectionChip`).

### 5.8 Textos
- Título: nombre del alumno (ej. "Tomás Medina").
- "Alumno desde el {fecha}."
- Etiquetas: "Nombre", "Restricciones de salud".
- Consentimiento — aceptado: "Consentimiento: aceptado el {fecha}." Pendiente: "Pendiente de que tu alumno acepte compartir datos de salud." (ver 0.5).
- Botón: "guardar cambios".
- Sección: "Estado de la cuenta". Botones: "pausar alumno" / "reactivar alumno".
- Confirmaciones de pausa/reactivación (Snackbar): "Alumno pausado." / "Alumno reactivado.", acción "deshacer".
- Sección destructiva: "Zona de baja". Aviso: "Dar de baja es definitivo: {nombre} deja de ver su rutina y su plan." Botón: "dar de baja".
- Diálogo — título: "¿Dar de baja a {nombre}?" Cuerpo: "Va a dejar de ver su rutina y su plan. Esta acción no se puede deshacer." Check: "Entiendo que no se puede deshacer". Botones: "cancelar", "dar de baja".
- Alumno `BAJA` — aviso: "Este alumno está dado de baja. No se puede editar."
- Error de carga: "No encontramos a este alumno." Botón: "volver".
- Error de guardado: "No pudimos guardar los cambios. Probá de nuevo."
- Sin conexión: "Estás sin conexión. Vas a poder guardar los cambios cuando tengas señal."

### 5.9 Accesibilidad
Orden de TalkBack: título (heading) → volver → chip de estado + fecha → campo nombre → campo restricciones → estado del consentimiento → "guardar cambios" (si aparece) → "pausar"/"reactivar" → aviso de la zona de baja → "dar de baja". Al abrir el diálogo, el foco entra al título ("¿Dar de baja a Tomás?", anunciado como diálogo); al tildar el check, TalkBack anuncia "Entiendo que no se puede deshacer, tildado"; el botón "dar de baja" del diálogo pasa de "deshabilitado" a habilitado y TalkBack lo refleja solo. Al cerrar el diálogo (cancelar o confirmar), el foco vuelve al botón que lo abrió. Con fuente al 200 %, la fila de chip + fecha pasa a `FlowRow`; ningún texto tiene `maxLines` fijo salvo el título de la barra superior.

### 5.10 Criterios de aceptación de UX
1. Dar de baja exige al menos dos confirmaciones explícitas distintas del toque inicial (el check y el botón del diálogo), verificable: el botón de confirmar dentro del diálogo nace deshabilitado.
2. Pausar y reactivar son reversibles entre sí, de 1 toque, con "deshacer" disponible 5 segundos.
3. Un alumno `BAJA` se muestra en modo solo lectura, sin ningún campo editable ni botón de estado.
4. Un alumno de otro coach (u otro id inexistente) devuelve el mismo mensaje de error genérico, sin distinguir el motivo (coherente con RNF-13 y RNF-11).
5. Ningún dato de salud se expone sin contexto: el estado del consentimiento del alumno está siempre visible al lado de las restricciones.

---

## 6. Pantalla 4 — Consentimiento de salud del alumno

### 6.1 Objetivo
El alumno da (o no) su consentimiento explícito para que Glasser recolecte y use sus datos de salud y alimentación, antes de que la app empiece a mostrarle rutina o nutrición. Cubre RNF-27 (consentimiento inmutable antes de recolectar datos de salud) y RNF-26 (Ley 25.326). Es la primera pantalla después del primer login del alumno (dependencia de la parte 5, fuera de este alcance).

### 6.2 Usuario y contexto
El alumno (§1), pero **no** en el contexto crítico del gimnasio (§2): es su primer ingreso a la app, probablemente tranquilo, en su casa, leyendo con atención. Aun así se diseña para uso con una mano y buena legibilidad, como el resto de la app.

### 6.3 Jerarquía
Primario: aceptar y continuar — es la única forma de avanzar, al pie, en la zona del pulgar (acá sí aplica la regla de §7, por ser pantalla del alumno). Secundario, deliberadamente lejos de la zona del pulgar para evitar un toque accidental: cerrar sesión, si el alumno no quiere continuar sin leer o sin aceptar en este momento. No hay botón de "rechazar y continuar": sin consentimiento no se puede usar la rutina ni la nutrición (son datos de salud), así que la única salida de la pantalla sin aceptar es cerrar sesión.

### 6.4 Layout

```
┌──────────────────────────────────────────┐
│       Antes de empezar      [cerrar       │  GlassTopBar (sin volver;
│                               sesión]     │  acción secundaria, texto chico)
├──────────────────────────────────────────┤
│ Para armarte la rutina y el plan de       │
│ alimentación necesitamos guardar algunos  │
│ datos tuyos de salud: lesiones,           │
│ restricciones y lo que vas registrando.   │
│ Los ve únicamente tu coach, {coach}, y    │
│ vos. Nunca reemplazan una consulta        │
│ profesional.                              │
│                                            │
│  leer el texto completo ›                │  GlassTextButton
│                                            │
│                                            │
│                                            │
│ [       acepto y continúo        ]       │  GlassPrimaryButton (zona del pulgar)
└──────────────────────────────────────────┘
```

Diálogo "leer el texto completo" (`GlassDialog`, ver 1.2):

```
┌──────────────────────────────────────────┐
│ Consentimiento de datos de salud          │
│                                            │
│ Usamos tus datos de salud y alimentación  │
│ (restricciones, peso, fotos de progreso   │
│ y lo que registrás en Nutrición) solo     │
│ para que tu coach te arme la rutina y el  │
│ plan de alimentación. No los compartimos  │
│ con nadie más. Podés pedir que te         │
│ exportemos o eliminemos tus datos cuando  │
│ quieras, escribiéndole a tu coach. Esto   │
│ no reemplaza una consulta profesional.    │
│                                            │
│ [             cerrar              ]      │
└──────────────────────────────────────────┘
```

### 6.5 Componentes
Reutilizados: `GlassScreen`, `GlassTopBar` (sin navegación de volver; acción = "cerrar sesión"), `GlassTextButton` (variante `Accent` para "leer el texto completo", `Default` para "cerrar"), `GlassPrimaryButton` ("acepto y continúo"), `GlassErrorBanner`.

Nuevos: `GlassDialog` (ver 1.2), reutilizado también acá para el texto extendido.

### 6.6 Estados
- **Cargando:** mientras se consulta si ya aceptó antes (lectura local, debería ser instantánea — ver criterio 4 abajo), spinner breve, "Un segundo…".
- **Contenido:** texto + botón, como en el layout.
- **Vacío:** no aplica.
- **Error:** si falla el guardado de la aceptación, `GlassErrorBanner` "No pudimos guardar tu aceptación. Probá de nuevo.", el botón "acepto y continúo" sigue disponible para reintentar. En la práctica este caso debería ser raro porque la aceptación se guarda localmente primero (ver abajo).
- **Sin conexión:** no bloquea. Tocar "acepto y continúo" escribe el consentimiento en Room y lo encola en el outbox en la misma transacción (regla 2 de `CLAUDE.md`: esto es algo que el alumno registra), y la navegación sigue de inmediato a "Hoy". La sincronización con el backend la resuelve `WorkManager` cuando vuelva la señal, de forma transparente.
- **Pendiente de sincronizar:** no se le muestra ningún indicador al alumno (ya avanzó a la pantalla siguiente). Si cierra la app antes de que el outbox sincronice y la vuelve a abrir, la regla 1 ("la UI siempre lee de Room") hace que esta pantalla no vuelva a aparecer: Room ya dice "aceptado", así que no importa si el backend todavía no lo confirmó.

### 6.7 Interacciones
"acepto y continúo": 1 toque, sin esperar a la red (ver estado "sin conexión"). "leer el texto completo": 1 toque, abre el diálogo; "cerrar" dentro del diálogo: 1 toque, vuelve a esta pantalla. "cerrar sesión": 1 toque, sin confirmación adicional (cerrar sesión es reversible: alcanza con volver a loguearse). Sin háptica obligatoria; opcionalmente un tic de confirmación al aceptar, si la API lo permite (no imprescindible).

### 6.8 Textos
- Título: "Antes de empezar".
- Cuerpo: "Para armarte la rutina y el plan de alimentación necesitamos guardar algunos datos tuyos de salud: lesiones, restricciones y lo que vas registrando. Los ve únicamente tu coach, {coach}, y vos. Nunca reemplazan una consulta profesional."
- Enlace: "leer el texto completo".
- Diálogo — título: "Consentimiento de datos de salud". Cuerpo: "Usamos tus datos de salud y alimentación (restricciones, peso, fotos de progreso y lo que registrás en Nutrición) solo para que tu coach te arme la rutina y el plan de alimentación. No los compartimos con nadie más. Podés pedir que te exportemos o eliminemos tus datos cuando quieras, escribiéndole a tu coach. Esto no reemplaza una consulta profesional." Botón: "cerrar".
- Botón primario: "acepto y continúo".
- Acción secundaria: "cerrar sesión".
- Cargando: "Un segundo…".
- Error: "No pudimos guardar tu aceptación. Probá de nuevo."

### 6.9 Accesibilidad
Orden de TalkBack: título (heading) → "cerrar sesión" → cuerpo → "leer el texto completo" → "acepto y continúo". "cerrar sesión" se anuncia con su texto visible, sin ambigüedad (no hace falta `contentDescription` adicional porque es un `GlassTextButton` con texto propio). Con fuente al 200 %: el cuerpo reduce su longitud o se deja igual (ya está escrito corto a propósito, ver 6.1) y el botón "acepto y continúo" puede pasar a dos líneas dentro de la pastilla, como contempla la sección 6.4 del sistema. El diálogo tiene scroll propio si el texto no entra en pantalla a 320 dp.

### 6.10 Criterios de aceptación de UX
1. Aceptar toma 1 toque y no depende de la red (verificable en modo avión: la navegación avanza igual).
2. Una vez aceptado, esta pantalla nunca vuelve a aparecer y no existe en ningún lugar de la app un control para "des-aceptar" (estado inmutable).
3. El copy no usa "dieta", "tratamiento" ni "prescripción".
4. Esta pantalla **no** reemplaza el disclaimer permanente de Nutrición (RNF-28, parte 12): es un consentimiento de una sola vez, distinto del disclaimer que tiene que estar siempre visible en la sección Nutrición. Nota explícita para quien especifique o implemente Nutrición: no asumir que RNF-28 ya está cubierto por esta pantalla.
5. Si el alumno cierra sesión sin aceptar, vuelve a ver esta misma pantalla en su próximo login (el gate no se saltea hasta que acepte).

---

## 7. Resumen de componentes del sistema reutilizados vs. nuevos

| Componente | Uso |
|---|---|
| `GlassScreen`, `GlassTopBar` | Las 4 pantallas (reutilizados) |
| `GlassTextField` | 2A, 3, búsqueda en 1 (reutilizado) |
| `GlassPrimaryButton` | 2A, 2B, 3, 4 (reutilizado) |
| `GlassCompactButton` | 1 (implícito en filtros, no), 2B, 3 (reutilizado) |
| `GlassTextButton` | 3 (cancelar), 4 (leer más, cerrar sesión) (reutilizado) |
| `GlassCard` | 1, 2B, 3 (reutilizado) |
| `GlassStatusChip` | 1, 3 (reutilizado) |
| `GlassSelectionChip` | 1 (filtro), 3 (check del diálogo de baja) (reutilizado) |
| `GlassErrorBanner` | Las 4 pantallas, en sus estados de error/sin conexión (reutilizado) |
| `GlassIconButton` | Acción "+" en 1, volver en 1/2A/3 (reutilizado) |
| `GlassDestructiveButton` | 3, "dar de baja" (**nuevo**, ver 1.1) |
| `GlassDialog` | 3 (confirmación de baja), 4 (texto completo) (**nuevo**, ver 1.2) |

Assets nuevos (íconos, no componentes): ver 0.4.
