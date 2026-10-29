# Nutrición del alumno (parte 12, RF-03)

Alcance: **Nutrición** (plan del día + comparativa de macros), **Registrar comida** (las 4 modalidades), **Búsqueda de alimentos**, **Escáner de código de barras** y **Carga manual de un alimento**. **No cubre** el constructor de plan del coach (parte 14), Progreso ni Perfil, ni ver o corregir días anteriores (ver 11).

Referencias: `docs/producto.md` §2, §6, §7, RF-03, RNF-02, RNF-05, RNF-06, RNF-15 a RNF-19, RNF-27, RNF-28; `docs/arquitectura.md` §3 (outbox); `docs/decisiones.md` D-52, D-53, D-71, D-72, D-73 (y D-77, D-79 por el patrón "Deshacer"); `docs/diseno/sistema-de-diseno.md` ("el sistema"); `docs/diseno/entrenamiento.md` (patrones de Hoy/Sesión: sincronización 0.5, rechazo 0.6, "Deshacer" 5.7, `GlassBottomNav` 5.14). Contrato disponible: `GET /api/alumno/plan-alimentacion` (D-71: días de la semana, comidas, alimentos planificados con `cantidad` y porción; totales por día precalculados, D-73; 204 sin plan), `GET /api/alimentos?q=&pagina=` (50 por página, D-52), `GET /api/alimentos/codigo-barras/{codigo}` (404 si no se conoce; espera hasta 3 s a Open Food Facts, D-53) y `POST /api/alimentos` (carga manual, privada de quien la crea, D-52).

Visual: el Figma de color manda, con los ajustes de accesibilidad del sistema (48 dp, texto >= 12 sp, contraste AA). **Esta spec se armó sin abrir el Figma** (este agente no tiene acceso): `android-ui` tiene que cotejar cada pantalla con su nodo y avisar si el Figma muestra algo que acá falta o sobra.

---

## 0. Notas transversales

### 0.1 Contexto del alumno
Misma persona que en Entrenar (de pie, una mano, a veces sin señal), pero con otro ritmo: registra una comida en la mesa, en la cocina o en la calle, con 5 a 30 s y la pantalla a veces sucia de comida. Consecuencias:
- **"Comí lo asignado" es 1 toque** y está en la tarjeta de la próxima comida, a ancho completo (sección 3).
- **Nada espera a la red.** El plan se lee de Room (se descarga al iniciar sesión, igual que la rutina). Registrar una comida escribe en Room + outbox en la misma transacción (reglas 1 y 2) y responde en < 100 ms. La búsqueda y el escaneo de un código **nuevo** son la excepción honesta: necesitan red, y cada uno tiene su salida sin red (secciones 5 y 6).
- **Degradé `Default`** en todas las pantallas (el `Training` es solo del entrenamiento en curso). Orientación vertical, 320 a 600 dp, fuente hasta 200 %.
- **Sin sonido.** Háptica corta de confirmación al registrar y al leer un código (la confirma, no informa sola: siempre hay un cambio visual y un texto).

### 0.2 Convención para contar toques
La de `entrenamiento.md` 0.2: un toque es una pulsación sobre un control; escribir en el teclado no suma. El ícono de la app cuenta como el primero.

| Tarea | Toques | Camino |
|---|---|---|
| **Comí lo asignado** (criterio del producto: 1) | **1** | "Comí lo asignado" en la tarjeta, desde Nutrición |
| Del ícono a "comí lo asignado" | 3 | ícono → pestaña Nutrición → "Comí lo asignado" |
| Plan editado (cambiar una cantidad) | 3 | "Cambiar" → un paso del stepper (o escribir) → "Guardar comida" |
| Reemplazado por búsqueda | 4 a 5 | "Cambiar" → "Cambiar" en el alimento → tocar el resultado (con la búsqueda escrita) → "Guardar comida" |
| Reemplazado por escaneo | 4 | "Cambiar" → "Cambiar" en el alimento → "Escanear código" (apunta y lee solo) → "Guardar comida" |
| Libre | 4 | "Cambiar" → chip "Libre" → escribir → "Guardar comida" |

Solo "comí lo asignado" tiene tope duro (1). Las demás modalidades no tienen tope en el producto; la tabla es el piso de esta spec.

### 0.3 Qué es offline y qué no
- **Funciona sin red:** ver el plan del día, la comparativa, registrar las 4 modalidades con los alimentos que ya están en el celular (los del plan, los registrados antes y los buscados antes), deshacer, escribir una comida libre.
- **Necesita red:** buscar un alimento que el celular nunca vio, resolver un código de barras que el celular nunca vio y guardar un alimento manual (ver 11, pregunta 3). Cada una avisa **al instante** (sin esperar un timeout) cuando no hay conexión y ofrece lo que sí se puede.
- **Único estado de espera:** el alumno nunca bajó su plan (primera vez después del login). Mismo tratamiento que Hoy (`entrenamiento.md` 3.6): "Buscando tu plan…", tope de 10 s, "Reintentar".

### 0.4 Terminología
"Plan de alimentación", "comida", "alimento", "porción", "macros", "calorías" (kcal), "proteínas", "carbohidratos", "grasas", "registrar", "comida libre", "coach" (§6). Prohibido "dieta", "tratamiento" y "prescripción" (y derivados). El plan es lo **asignado**: nunca "obligatorio", "indicado" ni "recetado". Los nombres de las comidas ("Desayuno", "Almuerzo") los carga el coach y se muestran tal cual.

### 0.5 Regla de las comidas libres (regla 5)
Una comida LIBRE **cuenta como registrada pero no suma macros** y sus macros son `null`, no `0`. En toda la UI:
- En su tarjeta, donde irían los macros se lee el texto **"Sin macros"** (nunca "0 kcal", nunca "P 0").
- En la comparativa no se suma nada y se aclara con una línea ("1 comida libre no suma macros").
- En TalkBack se lee "comida libre, sin macros".

### 0.6 El día y la versión
- "Hoy" es la **fecha local del celular**. Se recalcula al volver a primer plano: si cambió el día con la pantalla abierta, se reconstruye. El plan se elige por día de la semana (D-71).
- Hay **una sola** registración por comida y fecha (RF-03). Una vez registrada, la tarjeta no ofrece volver a registrar (ver 11, pregunta 2, sobre corregir).
- Los registros apuntan a la **versión del plan** con la que se registraron (regla 4). Si el coach publica una versión nueva durante el día, lo ya registrado conserva la suya y las comidas pendientes pasan a mostrar la nueva; los **asignados** de la comparativa son los de la versión vigente.

### 0.7 Disclaimer permanente (RNF-28)
Línea fija, sin cerrar ni "no volver a mostrar": **"Los valores son orientativos y no reemplazan la consulta profesional."**
- Va en **Nutrición** (debajo del título, siempre visible, no scrollea con la lista) y en **Registrar comida** (pie del contenido, encima del botón). En Búsqueda, Escáner y Carga manual no hace falta: son pasos dentro del registro y al volver se ve de nuevo.
- Estilo: `bodySmall` en `textSecondary` con `ic_info` decorativo; sin tarjeta. Contraste `textSecondary` sobre el degradé pelado 4,59:1 (permitido en cualquier zona, sistema sección 2).

### 0.8 Sincronización
Mismo criterio que `entrenamiento.md` 0.5 y 0.6, aplicado a la comida:
- **Pendiente:** la tarjeta de la comida registrada termina en " · Sin enviar" (texto, sin color como único portador), con el antirrebote de 5 s desde que sale de la ventana de deshacer.
- **Rechazo definitivo (4xx):** la tarjeta dice " · No se pudo enviar" con `ic_alert`, y arriba de la lista un `GlassErrorBanner` sin botones: "{n} comidas no se pudieron enviar. Quedaron guardadas en tu celular, pero tu coach no las va a ver." / "1 comida no se pudo enviar. Quedó guardada en tu celular, pero tu coach no la va a ver." No hay reintentar ni descartar (misma lógica que 0.6 de entrenamiento).
- **Dependencia fuera de esta spec:** la fila de sincronización de Hoy y el diálogo de cierre de sesión hoy cuentan **series** (`entrenamiento.md` 0.5 y 0.7). Al entrar las comidas a la misma cola, la unidad pasa a ser "registros" y hay que ajustar esos textos (ver 11, pregunta 5).

---

## 1. Navegación: dónde vive Nutrición (DECIDIDO por el usuario)

**Decisión del usuario: Nutrición es la tercera pestaña de `GlassBottomNav` (Hoy, Entrenar, Nutrición) y además Hoy tiene un acceso directo a Nutrición.** Las dos entradas llevan a la misma pantalla.

Justificación:
1. **Ya está decidido en el producto.** `producto.md` §7 fija la barra del alumno con "Hoy, Entrenar, Nutrición, Progreso y Perfil" y el sistema (5.14) ya prevé "utensils" para Nutrición. Esta propuesta no cambia la navegación de 5 destinos de la preentrega: **suma el destino que le toca a esta parte** y deja Progreso y Perfil para las suyas.
2. **Es una tarea recurrente y de pulgar.** El alumno registra 3 a 6 comidas por día, no solo cuando entrena. Una pestaña la deja a 2 toques desde el ícono (1 más hasta "Comí lo asignado" = 3, tabla 0.2). Como único acceso, una tarjeta en Hoy la escondería detrás de una pantalla cuyo propósito es "qué entreno hoy"; por eso la pestaña es la entrada principal y la tarjeta de Hoy es un atajo.
3. **La barra no compite con el botón de la pantalla.** Nutrición no tiene botón de pie fijo (las acciones están en cada tarjeta, 3.4), así que no se pelea la mitad inferior como en Sesión.

Alternativas descartadas:
- *Tarjeta en Hoy como único acceso:* suma un toque y mezcla dos tareas en Hoy. Se resuelve con la pestaña más la tarjeta como atajo (abajo).
- *Entrada desde Perfil o menú:* a más toques y fuera del alcance del pulgar; descartada.

**Acceso directo en Hoy (decidido por el usuario; el diseño de la tarjeta es propuesta a revisar por `ux-ui` al implementar):**
- Una tarjeta compacta "Tus comidas de hoy" en Hoy, con el dato del momento ("Te faltan {n} kcal" y la próxima comida pendiente, o "Registraste todas las comidas de hoy."). Toda la tarjeta es un solo destino táctil (>= 48 dp) que abre Nutrición.
- Es un atajo de lectura: **no registra** desde Hoy. "Comí lo asignado" sigue viviendo solo en la tarjeta de la comida dentro de Nutrición (así el registro no se duplica ni hay dos lugares que mantener). Desde la tarjeta de Hoy son 1 toque hasta Nutrición y 1 más hasta "Comí lo asignado" (2 en total).
- Sin plan o sin comidas ese día: la tarjeta no se muestra. Sin conexión funciona igual, porque lee de Room.
- Hoy y Entrenar ya están integrados en `main` (la 10d está mergeada), así que se agrega la tarjeta sobre su versión actual sin conflicto con otra parte en curso.

**Cambio de navegación, acotado:**
- **Solo se toca** la lista de destinos del scaffold del alumno y su grafo: se agrega un destino (`ic_utensils`, etiqueta "Nutrición") y las rutas de Nutrición. `GlassBottomNav` **no cambia** (recibe la lista y calcula "pestaña {i} de {n}").
- **Hoy cambia solo para sumar la tarjeta de acceso directo**; no se toca Entrenar ni los ViewModels y textos existentes de Hoy. Cambian además automáticamente las descripciones de TalkBack de la barra ("pestaña 1 de 3"): los tests de 10a que afirman "de 2" se actualizan.
- **La barra se oculta** en Registrar comida, Búsqueda, Escáner y Carga manual (pantallas de flujo con botón de pie; propuesta, igual que en el entrenamiento). Nutrición la muestra.
- **Atrás:** Nutrición → Hoy (igual que Entrenar). Registrar comida → Nutrición (con confirmación si hay cambios sin guardar, 4.7). Búsqueda → Registrar comida. Escáner → Búsqueda. Carga manual → desde donde se abrió.

Mapa del flujo:

```
HOY ◄──► ENTRENAR ◄──► NUTRICIÓN (plan del día + comparativa)              (barra inferior: Hoy, Entrenar, Nutrición)
                          │ [Comí lo asignado] = registra la comida (1 toque, con "Deshacer")
                          │ [Cambiar] en una comida pendiente
                          ▼
                  REGISTRAR COMIDA ──[Guardar comida]──► NUTRICIÓN
                   │ chips: Con alimentos / Libre
                   │ [Cambiar] o [Agregar alimento]
                   ▼
                BÚSQUEDA ──[Escanear código]──► ESCÁNER ──(código desconocido o a mano)──► CARGA MANUAL
                   └──[Cargalo a mano]───────────────────────────────────────────────────► CARGA MANUAL
```

---

## 2. Componentes e íconos

Se reutiliza: `GlassScreen` (`Default`), `GlassTopBar`, `GlassCard` (`Normal`, `Active`, `Completed`, `Pending`, `Small`), `GlassPrimaryButton`, `GlassCompactButton`, `GlassTextButton` (`Default`, `Accent`), `GlassIconButton`, `GlassStepper` (`Box`), `GlassNumericField`, `GlassTextField` (variante búsqueda y multilínea), `GlassSelectionChip`, `GlassStatusChip`, `GlassErrorBanner`, `GlassProgressBar`, `GlassDialog`, `GlassBottomNav` y el `Snackbar` de M3.

**Nuevo (justificado):**
- **`color` opcional en `GlassProgressBar`** (default lima = sin cambios para sus usos actuales). Hace falta para las barras de macros con los tokens que el sistema ya definió (`macroProtein` lima, `macroCarbs` violeta, `macroFat` blanco 80 %). Es un parámetro, no un componente. La barra de tres segmentos que menciona el sistema (5.11) **no se usa**: tres barras separadas, una por macro, se leen mejor con TalkBack y a 200 % de fuente, y no obligan a descifrar tres colores en una sola pastilla.
- **Íconos nuevos** (Lucide, trazo 2, `VectorDrawable`): `ic_utensils` (pestaña Nutrición), `ic_scan_barcode` (escanear), `ic_flashlight` (linterna del escáner), `ic_info` (disclaimer y avisos neutros). Se reutilizan `ic_search`, `ic_plus`, `ic_minus`, `ic_check`, `ic_alert`, `ic_trash`, `ic_close`, `ic_arrow_left`, `ic_chevron_right`.

**Ningún otro componente nuevo.** Decisiones de reutilización:
- Los macros de una comida o de un alimento son **texto** en una línea ("520 kcal · P 38 · C 55 · G 14"), no un componente. Solo la comparativa del día usa barras.
- La cantidad de un alimento usa `GlassStepper` + `GlassNumericField`, igual que peso y repeticiones en Registrar serie: dos formas de entrada para el mismo dato.
- El selector "Con alimentos / Libre" es un grupo de dos `GlassSelectionChip` de selección única, no un componente de pestañas nuevo.
- "Sin enviar" y "No se pudo enviar" son texto en la fila, no chips (0.5 de entrenamiento).

---

## 3. Pantalla A — Nutrición (plan del día y comparativa)

### 3.1 Objetivo
Responder "¿qué me toca comer hoy y cómo voy?" y registrar la comida en 1 toque. Es la tarea más frecuente del alumno fuera del gimnasio. RF-03 (modalidad a y comparativo).

### 3.2 Usuario y contexto
Alumno en cualquier lado, con la mano ocupada o sucia, 5 a 30 s. Puede estar sin señal.

### 3.3 Jerarquía
- **Primario:** "Comí lo asignado" de la **próxima comida pendiente** (botón de 56 dp a ancho completo dentro de su tarjeta) y, arriba, el dato del momento: **cuántas kcal te faltan**.
- **Secundario:** comparativa de los 4 macros, el detalle de cada comida (alimentos y macros asignados), el estado de cada comida.
- **Menos prominente / lejos del pulgar:** el disclaimer (fijo arriba, pero chico) y los alimentos de las comidas ya registradas (colapsados en una fila).
- **Oculto:** el detalle de alimentos de una comida registrada se ve al tocar su tarjeta (3.4); el de una pendiente está siempre a la vista, porque es lo que el alumno decide comer.
- **Orden:** las comidas van en el orden del plan (cronológico). Las registradas se **compactan a una fila**, así las pendientes suben solas y la próxima queda en la mitad visible sin scroll en la mayoría de los casos.

### 3.4 Layout

```
┌──────────────────────────────────────────┐
│ Nutrición                                 │  GlassTopBar (destino raíz, sin volver)
├──────────────────────────────────────────┤
│ ⓘ Los valores son orientativos y no       │  Disclaimer fijo, bodySmall (RNF-28)
│   reemplazan la consulta profesional.     │
│ ┌─ Comparativa ────────────────────────┐ │  GlassCard Normal
│ │ Hoy · jueves                          │ │  labelSmall, textSecondary
│ │ Te faltan 860 kcal                    │ │  headlineSmall (o "Te pasaste 120 kcal")
│ │ 1.240 de 2.100 kcal                   │ │  bodyMedium
│ │ ▓▓▓▓▓▓░░░░░░                          │ │  GlassProgressBar (alto 7 dp)
│ │ Proteínas        82 de 150 g         │ │  labelMedium + bodyMedium
│ │ ▓▓▓▓▓▓░░░░░░                          │ │  barra violeta/lima/blanca según macro
│ │ Carbohidratos   140 de 230 g         │ │
│ │ ▓▓▓▓▓▓░░░░░░                          │ │
│ │ Grasas           31 de 70 g          │ │
│ │ ▓▓▓▓░░░░░░░░                          │ │
│ │ 1 comida libre no suma macros.        │ │  bodySmall, solo si hay libres
│ └──────────────────────────────────────┘ │
│ ┌─ Completed (compacta) ───────────────┐ │
│ │ Desayuno   [✓ Registrada]  420 kcal ›│ │  tocar abre el detalle (3.6)
│ └──────────────────────────────────────┘ │
│ ┌─ Active (próxima) ───────────────────┐ │
│ │ Almuerzo                [Pendiente]   │ │  titleSmall + GlassStatusChip Neutral
│ │ 640 kcal · P 48 · C 70 · G 18         │ │  bodyMedium
│ │ Pechuga de pollo · 150 g              │ │  filas de alimentos (bodySmall)
│ │ Arroz integral · 120 g                │ │
│ │ Ensalada mixta · 1 porción            │ │
│ │ [        Comí lo asignado          ]  │ │  GlassPrimaryButton (56 dp, ancho completo)
│ │ [Cambiar]                             │ │  GlassTextButton
│ └──────────────────────────────────────┘ │
│ ┌─ Pending ────────────────────────────┐ │
│ │ Merienda                [Pendiente]   │ │
│ │ 280 kcal · P 20 · C 30 · G 8          │ │
│ │ Yogur con granola · 1 porción         │ │
│ │ [Comí lo asignado]       [Cambiar]    │ │  GlassCompactButton + GlassTextButton
│ └──────────────────────────────────────┘ │
├──────────────────────────────────────────┤
│     Hoy      Entrenar    (● Nutrición)    │  GlassBottomNav
└──────────────────────────────────────────┘
```

Reglas de la tarjeta de comida:
- **Próxima pendiente** (la primera pendiente en orden del plan): `GlassCard` `Active`, botón primario "Comí lo asignado" a ancho completo de 56 dp y "Cambiar" debajo como `GlassTextButton` (`Accent`). Las demás pendientes: `Pending`, con "Comí lo asignado" como `GlassCompactButton` (área táctil 48 dp) a la izquierda y "Cambiar" como `GlassTextButton`, en una `FlowRow` (a 320 dp o con fuente grande el segundo pasa abajo antes de truncar). Nunca hay dos botones principales a la vez, igual que en Entrenar (4.5).
- **Registrada** (`Completed`, una fila): nombre, chip `Positive` con `ic_check` "Registrada", kcal consumidas y chevron. Si es libre: chip `Neutral` "Libre" y el texto "Sin macros" en lugar de las kcal. Tocarla abre el detalle de solo lectura (3.6).
- **La tarjeta no es clickeable en las pendientes**: registrar es un botón explícito. Evita registrar una comida con un toque en el cuerpo de la tarjeta.
- Una comida **planificada con 0 alimentos** no existe (el backend lo valida); no hay caso.

### 3.5 Componentes
Reutilizados: `GlassScreen`, `GlassTopBar`, `GlassCard`, `GlassStatusChip`, `GlassPrimaryButton`, `GlassCompactButton`, `GlassTextButton`, `GlassProgressBar` (con `color` opcional, sección 2), `GlassErrorBanner`, `GlassBottomNav`, `Snackbar`. Nuevos: solo el parámetro `color` y los íconos de la sección 2.

### 3.6 Estados

| Estado | Qué se ve |
|---|---|
| **Inicializando** (hasta la primera respuesta de Room) | No se dibuja nada del contenido (ni spinner ni "0 de 2.100"). Quedan barra superior e inferior. Mismo criterio que Hoy (D-66). |
| **Contenido** | Como en el layout. |
| **Cargando** (solo si nunca bajó el plan) | Spinner centrado con "Buscando tu plan…" (`liveRegion` Polite). Tope de 10 s: pasa a error. Con plan en Room no hay spinner. |
| **Sin plan** (204) | Título "Tu coach todavía no te asignó un plan de alimentación", cuerpo "Cuando lo arme, lo vas a ver acá." y `GlassPrimaryButton` "Volver a revisar", bloque centrado verticalmente. No es un error. El disclaimer sigue arriba. |
| **Día sin comidas** (descanso o día no incluido en el plan) | Título "Hoy no tenés comidas asignadas", cuerpo "Tu plan no incluye comidas para este día." Sin botón (no hay nada que hacer; no se pueden registrar comidas fuera del plan, ver 11). La comparativa no se muestra. |
| **Vacío del día** (hay plan y comidas, ninguna registrada) | Contenido normal; la comparativa muestra "Te faltan 2.100 kcal" y "0 de 2.100 kcal": acá el 0 es un **consumo real**, no una comida libre. |
| **Todo registrado** | Todas las tarjetas `Completed` en una fila; arriba de la lista "Registraste todas las comidas de hoy." (`bodyMedium`, con `ic_check`). |
| **Solo libres registradas** | Consumido en la comparativa no se muestra como 0: "Todavía no sumaste macros." en lugar de "Te faltan…", y la línea de las libres (0.5). |
| **Superó lo asignado** | Barra llena (100 %) y "Te pasaste 120 kcal" (texto neutro, sin rojo ni alarma: es información, no un error; la barra lleva el texto de cuánto). Por macro: "Proteínas 160 de 150 g". |
| **Sin conexión, plan en Room** | Contenido normal. No hay banner de error: sin señal es esperable. Registrar funciona y la tarjeta puede decir "Sin enviar" (0.8). |
| **Sin conexión, nunca bajó el plan** | Título "Todavía no bajamos tu plan", cuerpo "Conectate una vez para descargarlo. Después lo vas a poder usar sin conexión." y `GlassPrimaryButton` "Reintentar". |
| **Error al descargar** sin plan en Room | Título "No pudimos bajar tu plan", cuerpo "Probá de nuevo en un rato." y "Reintentar". Con plan en Room el error de refresco no se muestra. |
| **Revisando** (tras "Volver a revisar" / "Reintentar") | `GlassPrimaryButton(loading = true)`; lo demás no cambia. Sin red: `Snackbar` inmediato "Sin conexión. No pudimos revisar tu plan." |
| **Pendiente de sincronizar** | Tarjeta de la comida: " · Sin enviar" (0.8). |
| **Rechazo definitivo** | Marca " · No se pudo enviar" en la tarjeta y `GlassErrorBanner` sin botones arriba (0.8). |
| **Comida recién registrada** | La tarjeta pasa a `Completed` al instante y aparece el `Snackbar` "Registraste el {nombre de la comida}" con "Deshacer" durante 10 s, apoyado encima de la barra inferior (no la tapa). Mismo mecanismo y ventana que las series (D-77, D-79). Deshacer devuelve la tarjeta a pendiente y la comparativa a su valor anterior. |

**Detalle de una comida registrada (solo lectura):** `GlassDialog` con título "{nombre de la comida}", lista de lo que se registró ("Pechuga de pollo · 150 g · 248 kcal"), total, el modo ("Como lo asignado", "Con cambios", "Con otros alimentos", "Comida libre" + el texto escrito) y botón "Cerrar". Si es libre: "Sin macros". Es un diálogo y no una pantalla para que no sume una ruta; si hay más de 8 alimentos scrollea dentro.

### 3.7 Interacciones
- **"Comí lo asignado": 1 toque.** Registra la comida con la modalidad "plan completo", sin diálogo de confirmación (la reversibilidad la da "Deshacer" 10 s). Háptica corta de confirmación y el cambio visual (la tarjeta se compacta, la comparativa se actualiza).
- "Cambiar": abre Registrar comida con esa comida cargada (sección 4).
- Tocar una comida registrada: abre el detalle (3.6).
- Cambio de pestaña: 1 toque en la barra.
- Sin gestos ocultos ni pull-to-refresh (el refresco del plan es automático, igual que Hoy).
- **Antidoble toque:** el botón se deshabilita en cuanto se toca (la tarjeta se está compactando); además la restricción única comida+fecha del backend evita duplicados si igual se enviaran dos.

### 3.8 Textos
- Barra: "Nutrición". Disclaimer: "Los valores son orientativos y no reemplazan la consulta profesional."
- Comparativa: etiqueta "Hoy · {día de la semana}" (ej. "Hoy · jueves"). Faltan: "Te faltan {n} kcal". Pasado: "Te pasaste {n} kcal". Justo: "Llegaste a tus {n} kcal". Total: "{c} de {a} kcal". Macros: "Proteínas", "Carbohidratos", "Grasas"; valor "{c} de {a} g". Libres: "1 comida libre no suma macros." / "{n} comidas libres no suman macros." Solo libres: "Todavía no sumaste macros."
- Comida: nombre del coach; chips "Pendiente", "Registrada", "Libre"; macros "{kcal} kcal · P {p} · C {c} · G {g}"; alimento "{nombre} · {cantidad}" donde la cantidad es "150 g" o "1 porción" / "2 porciones". Libre: "Sin macros".
- Botones: "Comí lo asignado", "Cambiar", "Cerrar", "Volver a revisar", "Reintentar".
- Snackbar: "Registraste el {comida en minúscula}" (ej. "Registraste el almuerzo") con acción "Deshacer". Si el nombre es raro o largo, "Registraste la comida" (sin nombre). Deshacer no disponible: "Ya no se puede deshacer esta comida."
- Estados: los de 3.6 (textos exactos ahí). Todo-registrado: "Registraste todas las comidas de hoy."
- Sincronización: " · Sin enviar", " · No se pudo enviar", banner de 0.8.
- Los números en formato local (separador de miles con punto, decimal con coma): "1.240", "36,5 g". Los gramos de macros se muestran **redondeados al entero** en tarjetas y comparativa; el detalle puede mostrar un decimal.

### 3.9 Accesibilidad
- **Orden de TalkBack:** título "Nutrición" (heading) → disclaimer → (banner de rechazadas, si hay) → comparativa (un foco) → cada comida, de arriba hacia abajo → barra inferior.
- **Comparativa (un solo foco, hijos fusionados):** "Hoy, jueves. Te faltan 860 kcal: 1.240 de 2.100. Proteínas, 82 de 150 gramos. Carbohidratos, 140 de 230 gramos. Grasas, 31 de 70 gramos. Una comida libre no suma macros." Las barras son decorativas para TalkBack (`progressBarRangeInfo` con `stateDescription` por si se navega dentro: "82 de 150 gramos"); el texto ya lo dice, así que la tarjeta fusiona y las barras no son foco aparte.
- **Tarjeta de comida pendiente (hijos fusionados salvo botones):** "Almuerzo, pendiente. 640 kilocalorías, 48 de proteínas, 70 de carbohidratos, 18 de grasas. Pechuga de pollo, 150 gramos. Arroz integral, 120 gramos. Ensalada mixta, una porción." `Active`/`Pending` aportan su `stateDescription`; la descripción no lo repite.
- **Botones:** `contentDescription` "Comí lo asignado en el almuerzo" / "Cambiar el almuerzo" (el texto visible va primero). Comida libre registrada: "Merienda, libre, sin macros."
- Chip "Registrada" lleva `ic_check` (no depende del color). "Te pasaste" lleva texto; no hay estado solo-color.
- Snackbar: se anuncia solo (M3); la acción "Deshacer" es alcanzable por TalkBack.
- **Fuente al 200 % a 320 dp:** la comparativa apila cada macro en dos líneas (etiqueta arriba, "82 de 150 g" abajo); los botones de las pendientes pasan a filas separadas (`FlowRow`); nombres de alimentos sin `maxLines`; sin alturas fijas; el botón primario crece en alto. Las etiquetas de la barra inferior usan `maxLines = 1` (sistema 6.4): "Nutrición" es larga, con ellipsis a 200 % y descripción completa para TalkBack.
- **Contraste:** textos sobre tarjetas en `textPrimary`/`textSecondary` (7,2:1 sobre `Normal`; sobre `Active` mayor; sobre `Pending` 7,3:1). Barras: pista `progressTrack`; relleno lima 8,5:1 / violeta `#9E70FF` 3,48:1 / blanco 80 % sobre tarjeta, todas >= 3:1 como componente gráfico (sistema sección 2); el valor siempre está en texto al lado. Disclaimer sobre el degradé pelado: `textSecondary` 4,59:1. `android-ui` suma estos pares al `ContrastTest`: lima/violeta/blanco 80 % sobre `GlassCard Normal` y `textSecondary` sobre el degradé en la zona del disclaimer.

### 3.10 Criterios de aceptación de UX
1. "Comí lo asignado" registra la comida en **1 toque**, sin diálogo, y la tarjeta y la comparativa se actualizan al instante, también sin red.
2. Del ícono a "comí lo asignado": **3 toques** (ícono, pestaña, botón), sin red y con el plan ya en Room.
3. La próxima comida pendiente muestra su botón primario de >= 56 dp, a ancho completo, y las registradas ocupan una fila.
4. Una comida libre registrada nunca muestra "0 kcal" ni "P 0": muestra "Sin macros" (en pantalla y en TalkBack) y no cambia los consumidos.
5. La comparativa muestra kcal, proteínas, carbohidratos y grasas, asignados contra consumidos, con **texto** además de la barra.
6. El disclaimer está siempre visible en Nutrición y en Registrar comida, sin poder cerrarse.
7. Se cubren sin plan, día sin comidas, cargando, sin conexión, error, pendiente de sincronizar y rechazo, con los textos de 3.6 y sin "dieta", "tratamiento" ni "prescripción".
8. "Deshacer" está disponible 10 s y no suma toques a "comí lo asignado".
9. Todo botón >= 48 dp; nada se corta a 200 % de fuente y 320 dp.

---

## 4. Pantalla B — Registrar comida (editado, reemplazado y libre)

### 4.1 Objetivo
Registrar una comida que **no** fue exactamente lo asignado: ajustando cantidades (editado), cambiando o agregando alimentos (reemplazado) o describiéndola en texto (libre). RF-03 modalidades b, c y d. Pantalla completa (la barra inferior se oculta).

### 4.2 Usuario y contexto
Alumno que ya comió, con una mano. Quiere decir "comí esto" en pocos toques. Puede estar sin señal.

### 4.3 Jerarquía
- **Primario:** los alimentos con su cantidad editable y el botón "Guardar comida" en el pie, que lleva los macros resultantes ("640 kcal").
- **Secundario:** el comparativo de esta comida contra lo asignado, el selector "Con alimentos / Libre".
- **Al final del scroll, lejos del pulgar:** "Volver a lo asignado" (restaura el plan original de esa comida).
- **Las modalidades no se piden como una elección**: el alumno hace lo que hizo y la app **deduce** la modalidad. Sin cambios = plan completo; solo cantidades distintas = editado; algún alimento cambiado, agregado o quitado = reemplazado. Solo "Libre" es una elección explícita, porque cambia por completo qué se registra.

### 4.4 Layout

```
┌──────────────────────────────────────────┐
│ ←   Almuerzo                              │  GlassTopBar (volver)
├──────────────────────────────────────────┤
│ [✓ Con alimentos]  [ Libre ]              │  GlassSelectionChip x2 (selección única)
│ Asignado: 640 kcal · P 48 · C 70 · G 18   │  bodySmall, textSecondary
│                                            │
│ ┌──────────────────────────────────────┐ │
│ │ Pechuga de pollo                      │ │  GlassCard Normal, titleSmall
│ │ 165 kcal por 100 g                    │ │  bodySmall, textSecondary
│ │ [−]   150 g   [+]                     │ │  GlassStepper (paso de 10 g; toque en el valor: teclado)
│ │ [Cambiar]               [Quitar]      │ │  GlassTextButton x2
│ └──────────────────────────────────────┘ │
│ ┌──────────────────────────────────────┐ │
│ │ Arroz integral ... (igual)            │ │
│ └──────────────────────────────────────┘ │
│ [+ Agregar un alimento]                   │  GlassTextButton Accent con ic_plus
│                                            │
│ [Volver a lo asignado]                    │  GlassTextButton (solo si hay cambios)
│ ⓘ Los valores son orientativos y no ...   │  disclaimer (0.7)
├──────────────────────────────────────────┤
│ Esta comida: 590 kcal · P 44 · C 66 · G 15│  bodyMedium, fija sobre el botón
│ [          Guardar comida            ]   │  GlassPrimaryButton (pie, fijo, 56 dp)
└──────────────────────────────────────────┘
```

Modo **Libre** (el chip cambia el cuerpo; los alimentos editados no se pierden, quedan guardados en memoria mientras la pantalla esté abierta):

```
│ [ Con alimentos ]  [✓ Libre ]             │
│ ┌──────────────────────────────────────┐ │
│ │ ¿Qué comiste?                         │ │  GlassTextField multilínea, hasta 200 caracteres
│ │ _                                     │ │
│ │                              0 / 200  │ │
│ └──────────────────────────────────────┘ │
│ ⓘ Una comida libre queda registrada,      │  bodySmall
│   pero no suma macros.                    │
├──────────────────────────────────────────┤
│ [          Guardar comida            ]   │
```

### 4.5 Componentes
Reutilizados: `GlassScreen`, `GlassTopBar`, `GlassSelectionChip`, `GlassCard`, `GlassStepper`, `GlassNumericField`, `GlassTextField`, `GlassTextButton`, `GlassPrimaryButton`, `GlassDialog`, `GlassErrorBanner`. Nuevos: ninguno.

### 4.6 Estados
- **Contenido:** con los alimentos del plan precargados en sus cantidades asignadas. "Guardar comida" está habilitado desde el comienzo (equivale a "Comí lo asignado"); no exige cambios.
- **Con cambios sin guardar:** aparece "Volver a lo asignado" y el atrás pide confirmación (4.7).
- **Comida sin alimentos** (se quitaron todos): "Guardar comida" deshabilitado con el texto de ayuda "Agregá al menos un alimento o registrá una comida libre." (`bodySmall`, no error rojo: es un paso, no una falla).
- **Cantidad inválida** (vacía, 0 o fuera de rango 0,01 a 9.999,99): `GlassErrorBanner` compacto debajo del campo "Ingresá una cantidad mayor a 0." y botón deshabilitado.
- **Libre vacío:** botón deshabilitado, ayuda "Contanos qué comiste para registrarla." Máximo 200 caracteres (contador visible; el campo corta ahí). No admite solo espacios.
- **Guardando:** no hay espera: se escribe en Room y vuelve a Nutrición. No hay estado de carga (regla 2).
- **Sin conexión:** no se muestra nada especial para guardar (funciona igual). Buscar un alimento tiene su estado (sección 5).
- **Error al guardar** (error local de Room, raro): `GlassErrorBanner` "No pudimos guardar la comida. Probá de nuevo." y el botón vuelve a quedar habilitado; no se pierden los cambios.
- **Alimento que ya no está disponible** (el catálogo cambió y el plan referencia un alimento que el celular no tiene): no puede pasar, porque el plan descarga los datos del alimento planificado completos; no se contempla.
- **Pendiente de sincronizar / rechazo:** se ven en Nutrición (0.8), no acá.

### 4.7 Interacciones
- **Cantidad:** `GlassStepper` con paso de **10 g** (mantener presionado repite, sistema 5.9) si la porción del alimento está en gramos; para alimentos en porciones o unidades (paso de **0,5**). Tocar el valor abre el teclado numérico (`GlassNumericField`, selecciona todo al enfocar). Detalle del cálculo: la cantidad que se guarda es siempre `cantidad × macros de la porción` (regla 5); el gramaje se convierte en la capa de dominio, no en la UI.
- **"Cambiar"** abre la Búsqueda (sección 5) en modo "reemplazar este alimento". Al elegir uno, **hereda la cantidad del alimento reemplazado** (así el alumno no tiene que reingresarla) y vuelve acá con un aviso `Snackbar` "Cambiaste {A} por {B}".
- **"Agregar un alimento"** abre la Búsqueda en modo agregar; el alimento nuevo arranca en 100 g (o 1 porción).
- **"Quitar"** saca el alimento al instante (`ic_trash` + texto) y muestra `Snackbar` "Quitaste {A}" con "Deshacer". Sin diálogo.
- **Chips "Con alimentos / Libre":** cambiar entre ellos no pierde lo escrito.
- **"Guardar comida":** 1 toque; escribe en Room + outbox y vuelve a Nutrición, donde aparece el `Snackbar` "Registraste el almuerzo" con "Deshacer" (3.6). Háptica de confirmación.
- **Atrás con cambios:** `GlassDialog` título "¿Descartar los cambios?", cuerpo "Todavía no guardaste esta comida.", botones **"Seguir editando"** (`GlassTextButton` `Accent`, foco inicial) y **"Descartar"** (`GlassTextButton` `Default`). Sin cambios, atrás vuelve directo.
- Teclado: `imePadding()`; el botón de pie sube con el teclado. Acción `Done`.

### 4.8 Textos
- Barra: nombre de la comida. Chips: "Con alimentos", "Libre".
- "Asignado: {kcal} kcal · P {p} · C {c} · G {g}". Pie: "Esta comida: {kcal} kcal · P {p} · C {c} · G {g}". En modo Libre el pie no muestra macros.
- Alimento: nombre; "{kcal} kcal por 100 g" (o "por porción"); valor "150 g" / "1,5 porciones"; botones "Cambiar", "Quitar", "Agregar un alimento", "Volver a lo asignado", "Guardar comida".
- Libre: etiqueta "¿Qué comiste?", ayuda "Una comida libre queda registrada, pero no suma macros.", contador "{n} / 200".
- Ayudas y errores: los de 4.6. Diálogo: los de 4.7. Snackbars: "Cambiaste {A} por {B}", "Quitaste {A}" con "Deshacer", "Ya no se puede deshacer esta comida.".
- Disclaimer: el de 0.7.

### 4.9 Accesibilidad
- **Orden de TalkBack:** "Volver" → título (heading) → chips (grupo "Tipo de registro": "Con alimentos, seleccionado, 1 de 2") → "Asignado…" → cada alimento (tarjeta; adentro: nombre → stepper → Cambiar → Quitar) → "Agregar un alimento" → "Volver a lo asignado" → disclaimer → total de la comida → "Guardar comida".
- Stepper: "Restar 10 gramos", "Sumar 10 gramos"; valor "150 gramos"; acciones `increment`/`decrement` (sistema 6.1). Campo: "Cantidad de pechuga de pollo en gramos".
- Botones con contexto: "Cambiar pechuga de pollo", "Quitar pechuga de pollo".
- El total de la comida es una región `liveRegion` Polite que se actualiza al cambiar cantidades, **con antirrebote de ~1 s** para no leer cada paso de un stepper mantenido ("Esta comida, 590 kilocalorías").
- Fuente 200 % a 320 dp: el stepper ocupa una fila propia; "Cambiar"/"Quitar" van en `FlowRow`; el total y el botón apilan sin alturas fijas; el campo libre crece en alto.
- Contraste: texto sobre `GlassCard Normal` 7,2:1; campo libre usa `GlassTextField` (14,6:1); ayuda en `textSecondary`.

### 4.10 Criterios de aceptación de UX
1. Editar una cantidad y guardar lleva **3 toques** desde Nutrición ("Cambiar", un paso del stepper, "Guardar comida") y funciona sin red.
2. El alumno nunca elige entre "editado" y "reemplazado": la app lo deduce.
3. "Guardar comida" nunca exige conexión; no hay spinner de guardado.
4. Atrás con cambios pregunta antes de descartar; sin cambios vuelve directo.
5. Libre: no muestra ni calcula macros, y guarda el texto (máx. 200 caracteres).
6. El cambio y la quita de un alimento se pueden revertir (Deshacer / "Volver a lo asignado").
7. El botón de pie mide >= 56 dp, ocupa el ancho y no queda tapado por el teclado.

---

## 5. Pantalla C — Búsqueda de alimentos

### 5.1 Objetivo
Encontrar un alimento para reemplazar o agregar. RF-03 modalidad c.

### 5.2 Usuario y contexto
Alumno que quiere cambiar "pollo" por "milanesa" o agregar "una banana". Escribe pocas letras, con una mano. Puede no tener señal.

### 5.3 Jerarquía
- **Primario:** los resultados (tocar uno lo elige) y el campo de búsqueda.
- **Secundario:** "Escanear código" en el pie (la alternativa más rápida si tiene el envase en la mano) y los macros por 100 g en cada resultado.
- **Al final de la lista, lejos del pulgar:** "Ver más resultados" y "¿No lo encontrás? Cargalo a mano".
- **Antes de escribir** no se muestra una pantalla vacía: se ofrecen **"Los de tu plan" y "Los últimos que usaste"**, que funcionan sin red y resuelven la mayoría de los reemplazos.

### 5.4 Layout

```
┌──────────────────────────────────────────┐
│ ←   Buscar alimento                       │  GlassTopBar
├──────────────────────────────────────────┤
│ ┌──────────────────────────────────────┐ │
│ │ 🔍 Buscá un alimento              ✕  │ │  GlassTextField (variante búsqueda)
│ └──────────────────────────────────────┘ │
│ Sin conexión. Solo buscamos entre los...  │  bodySmall (solo sin red)
│                                            │
│ Resultados                                 │  titleMedium
│ ┌──────────────────────────────────────┐ │
│ │ Milanesa de pollo                     │ │  fila de 64 dp mín., clickeable
│ │ Granja del Sol · por 100 g            │ │  bodySmall, textSecondary
│ │ 220 kcal · P 18 · C 14 · G 11         │ │  bodyMedium
│ └──────────────────────────────────────┘ │
│ ...                                        │
│ [Ver más resultados]                      │  GlassTextButton
│ ¿No lo encontrás? [Cargalo a mano]        │  GlassTextButton Accent
├──────────────────────────────────────────┤
│ [ ▮▯ Escanear código ]                    │  GlassPrimaryButton con ic_scan_barcode (pie, 56 dp)
└──────────────────────────────────────────┘
```

Sin texto escrito, secciones "De tu plan" y "Usados antes" (hasta 10 cada una).

### 5.5 Componentes
Reutilizados: `GlassScreen` (`scrollable = false`, `LazyColumn`), `GlassTopBar`, `GlassTextField` (búsqueda), `GlassCard` (`Normal` clickeable por resultado), `GlassPrimaryButton`, `GlassTextButton`, `GlassErrorBanner`. Nuevos: ninguno.

### 5.6 Estados

| Estado | Qué se ve |
|---|---|
| **Inicial** (sin texto) | "De tu plan" y "Usados antes" (desde Room), instantáneo y sin red. Si el celular no tiene ninguno: solo el texto "Escribí el nombre de un alimento o escaneá su código." |
| **Escribiendo** | Resultados **locales al instante** (Room, desde 2 letras) y, si hay red, se suman los del servidor tras ~300 ms sin teclear. Nunca se borra lo que ya se ve mientras llega la red. |
| **Buscando en línea** | Una línea de progreso fina (`GlassProgressBar` indeterminada o texto "Buscando…") arriba de los resultados, **sin tapar ni bloquear** los locales. Tope de 5 s. |
| **Con resultados** | Lista como en el layout; 50 por página; al final "Ver más resultados" (botón, no scroll infinito). |
| **Sin resultados** | Título "No encontramos «{texto}»", cuerpo "Revisá cómo lo escribiste o escaneá el código del envase.", y "Cargalo a mano". |
| **Sin conexión** | Línea "Sin conexión. Solo buscamos entre tus alimentos recientes y los de tu plan." Los resultados locales funcionan; "Escanear código" sigue habilitado (la cámara lee igual; resolver el código nuevo tiene su estado, 6.6). |
| **Error del servidor / timeout** | `GlassErrorBanner` "No pudimos buscar en línea. Probá de nuevo." con los resultados locales debajo. Sin botón de reintentar: se vuelve a intentar al seguir escribiendo; si hace falta, "Ver más resultados" reintenta. |
| **Cargando más** | El botón "Ver más resultados" pasa a `loading`. |
| **Pendiente de sincronizar** | No aplica: es lectura. |

### 5.7 Interacciones
- **Elegir un resultado: 1 toque.** Vuelve a Registrar comida con el alimento ya puesto (ver 4.7).
- El campo toma foco al abrir y abre el teclado; `ImeAction.Search`. La "✕" (48 dp) borra el texto.
- "Escanear código" y "Cargalo a mano": 1 toque cada uno.
- Los alimentos MANUAL de otros no aparecen (D-52); los del propio alumno sí.
- Sin gestos ocultos. Háptica y sonido: ninguno.

### 5.8 Textos
- Barra: "Buscar alimento". Campo: hint "Buscá un alimento", etiqueta de campo "Buscar alimento".
- Secciones: "De tu plan", "Usados antes", "Resultados".
- Fila: "{nombre}", "{marca} · por 100 g" (sin marca: "Por 100 g"), "{kcal} kcal · P {p} · C {c} · G {g}".
- Botones: "Ver más resultados", "Escanear código", "Cargalo a mano". Cartel: "¿No lo encontrás?".
- Estados: los de 5.6. Sin red: "Sin conexión. Solo buscamos entre tus alimentos recientes y los de tu plan."
- Hint inicial: "Escribí el nombre de un alimento o escaneá su código."

### 5.9 Accesibilidad
- **Orden de TalkBack:** "Volver" → título → campo de búsqueda → aviso de conexión → resultados (cada fila = un foco: "Milanesa de pollo, Granja del Sol, por 100 gramos, 220 kilocalorías, 18 de proteínas, 14 de carbohidratos, 11 de grasas. Botón.") → "Ver más resultados" → "Cargalo a mano" → "Escanear código".
- La cantidad de resultados se anuncia cuando cambia ("12 resultados", `liveRegion` Polite, con antirrebote de 1 s). "Buscando…" no se anuncia.
- Fuente 200 % a 320 dp: filas crecen sin tope; los macros pasan a una segunda línea; el botón de pie crece en alto.
- Contraste: texto en `GlassCard Normal` 7,2:1; el campo es `GlassTextField` (14,6:1); el aviso sin conexión en `textSecondary` sobre el degradé.

### 5.10 Criterios de aceptación de UX
1. Abre con "De tu plan" y "Usados antes" visibles sin escribir y sin red.
2. Los resultados locales aparecen al escribir sin esperar a la red; la red solo suma.
3. Elegir un resultado es 1 toque y conserva la cantidad del alimento reemplazado.
4. Sin conexión, la pantalla lo dice al instante y sigue siendo útil.
5. "Escanear código" está en el pie, >= 56 dp, a ancho completo.
6. Cada fila mide >= 48 dp (mín. 64) y se lee como un solo elemento.

---

## 6. Pantalla D — Escáner de código de barras

### 6.1 Objetivo
Leer el código de un envase y precargar el alimento; si no se conoce, ofrecer la carga manual. RF-03: "un código de barras conocido precarga el alimento; uno desconocido ofrece la carga manual".

### 6.2 Usuario y contexto
Alumno con el envase en una mano y el celular en la otra, en la cocina o el súper, luz variable.

### 6.3 Jerarquía
- **Primario:** la imagen de la cámara con el marco de lectura. La lectura es **automática** (sin botón de captura): apuntar es toda la tarea.
- **Secundario:** linterna y "Escribir el código" (para cuando el código está gastado o la cámara no ayuda).
- **Al pie, en el pulgar:** "Escribir el código" y "Cargar a mano". La cámara ocupa el resto.

### 6.4 Layout

```
┌──────────────────────────────────────────┐
│ ✕   Escanear código            [🔦]       │  GlassTopBar (cerrar) + GlassIconButton linterna
├──────────────────────────────────────────┤
│                                            │
│       ┌────────────────────┐               │
│       │                    │               │  vista de cámara (CameraX), marco de lectura
│       │   (vista previa)   │               │  borde lima 3 dp, esquinas redondeadas
│       │                    │               │
│       └────────────────────┘               │
│   Apuntá al código de barras del envase    │  bodyMedium, textPrimary, sobre el fondo oscuro
│                                            │
├──────────────────────────────────────────┤
│ [        Escribir el código            ]  │  GlassPrimaryButton (pie)
│ [Cargar el alimento a mano]               │  GlassTextButton
└──────────────────────────────────────────┘
```

### 6.5 Componentes
Reutilizados: `GlassScreen`, `GlassTopBar`, `GlassIconButton` (linterna), `GlassPrimaryButton`, `GlassTextButton`, `GlassTextField` (código), `GlassDialog`, `GlassErrorBanner`. Nuevo: ninguno de diseño; la vista previa es CameraX y el marco es una forma dibujada, no un componente del sistema. Detrás del texto de ayuda se usa una banda `scrim` (60 %) para asegurar contraste sobre la imagen de la cámara.

### 6.6 Estados

| Estado | Qué se ve |
|---|---|
| **Pidiendo permiso** (primera vez) | Antes del diálogo del sistema, una pantalla propia: título "Necesitamos la cámara", cuerpo "La usamos solo para leer el código de barras de un envase. No guardamos fotos.", `GlassPrimaryButton` "Permitir la cámara" y `GlassTextButton` "Escribir el código". |
| **Permiso denegado** | Título "La cámara está desactivada", cuerpo "Podés escribir el código a mano, o activarla desde los ajustes del celular.", botones "Escribir el código" (primario) y "Abrir ajustes" (texto). Si lo marcó "no volver a preguntar", sin diálogo del sistema: va directo a esta pantalla. |
| **Apuntando** | Cámara en vivo con el marco y el texto "Apuntá al código de barras del envase". |
| **Poca luz** | Después de ~4 s sin lectura, la ayuda cambia a "Si no lee, prendé la linterna." y el botón de linterna se resalta con texto (no solo color). |
| **Leyendo / buscando** | Al detectar, háptica corta, la imagen se congela y se muestra "Buscando el alimento…" con spinner. Tope de 5 s. **No bloquea**: hay "Cancelar" (`GlassTextButton`) que vuelve a apuntar. |
| **Código conocido** | Vuelve a Registrar comida con el alimento puesto (ver 4.7: agregar o reemplazar según de dónde vino) y el `Snackbar` "Agregamos {nombre}". El alimento conocido se guarda para "Usados antes". |
| **Código desconocido** (404) | Pantalla/hoja: título "No conocemos este código", cuerpo "No está en nuestra base. Podés cargar el alimento a mano y queda guardado para vos.", `GlassPrimaryButton` "Cargar a mano" (lleva el código precargado) y `GlassTextButton` "Escanear otro". |
| **Sin conexión, código nunca visto** | Título "Sin conexión", cuerpo "No podemos buscar este código ahora. Podés cargar el alimento a mano o probar más tarde.", `GlassPrimaryButton` "Cargar a mano" (con el código) y "Escanear otro". Responde al instante (no espera un timeout). |
| **Error del servidor / timeout** | Igual que el desconocido, con título "No pudimos buscar el código" y cuerpo "Probá de nuevo en un rato o cargalo a mano." — sin afirmar que no existe. |
| **Código ya cargado a mano por el alumno** | Se trata como conocido (D-52: el MANUAL propio se devuelve). |
| **Código ilegible / lectura dudosa** | No se hace nada: la cámara sigue buscando. No hay mensaje de error por una lectura fallida. |
| **Pendiente de sincronizar** | No aplica. |

### 6.7 Interacciones
- **Lectura automática:** sin toque. Se acepta EAN-13, EAN-8, UPC-A y UPC-E. Se ignoran códigos QR y otros formatos (no son de alimentos).
- **Evita lecturas repetidas:** tras una lectura no se procesa otra hasta volver al estado "Apuntando".
- **Linterna:** `GlassIconButton` de 48 dp, alterna; el estado se dice con texto accesible ("Linterna prendida"/"apagada"). Se apaga sola al salir.
- **Escribir el código:** abre `GlassDialog` con `GlassTextField` numérico (solo dígitos, 8 a 14), botón "Buscar" y "Cancelar". Valida formato antes de consultar.
- **Cerrar (✕) / atrás:** vuelve a Búsqueda. La cámara se libera al salir de la pantalla.
- **Pantalla siempre encendida** mientras está abierta.
- Háptica corta al leer. Sin sonido (el obturador de un escáner es ruido en un gimnasio o una oficina).

### 6.8 Textos
- Barra: "Escanear código". Ayuda: "Apuntá al código de barras del envase". Poca luz: "Si no lee, prendé la linterna."
- Permiso: los de 6.6; botones "Permitir la cámara", "Abrir ajustes", "Escribir el código", "Cargar a mano", "Cargar el alimento a mano", "Escanear otro", "Cancelar".
- Diálogo del código: título "Escribí el código", etiqueta "Código de barras", hint "Entre 8 y 14 números", error "Ingresá entre 8 y 14 números.", botones "Buscar", "Cancelar".
- Buscando: "Buscando el alimento…". Resultado: "Agregamos {nombre}".
- Linterna: "Prender la linterna" / "Apagar la linterna".

### 6.9 Accesibilidad
- **Orden de TalkBack:** "Cerrar" → título → "Linterna" → ayuda → "Escribir el código" → "Cargar el alimento a mano". La vista previa de la cámara no es un elemento accesible (decorativa).
- **Alternativa completa para quien no puede apuntar:** "Escribir el código" y "Cargar a mano" cubren todo el flujo sin la cámara; para una persona con TalkBack se anuncia al abrir: "Cámara activa. Si no podés apuntar, usá Escribir el código." (`liveRegion` Polite, una sola vez).
- Cuando se lee un código: "Código leído. Buscando el alimento." y luego el resultado ("Agregamos pechuga de pollo").
- Fuente 200 %: los textos del pie apilan; la vista previa se achica en alto pero no menos de ~200 dp (el pie crece, la cámara cede).
- Contraste: texto de ayuda sobre banda `scrim` 60 % con `textPrimary` (>= 7:1); marco lima sobre imagen: el marco es un refuerzo, no el único indicador (el texto de ayuda dice qué hacer).

### 6.10 Criterios de aceptación de UX
1. Un código conocido se lee solo y precarga el alimento sin ningún toque en la cámara; del tocar "Escanear código" a tener el alimento puesto, 0 toques extra.
2. Un código desconocido ofrece "Cargar a mano" con el código ya completado, sin pedirlo de nuevo.
3. Con permiso denegado o sin cámara, hay un camino completo sin la cámara ("Escribir el código" / "Cargar a mano").
4. Sin conexión, el escáner no espera un timeout: avisa al instante y ofrece la carga manual.
5. No se guardan fotos ni se usa sonido; la cámara y la linterna se liberan al salir.
6. Ningún estado de espera dura más de 5 s sin salida ("Cancelar" o el estado de error).

---

## 7. Pantalla E — Carga manual de un alimento

### 7.1 Objetivo
Crear un alimento que no está en la base, con sus macros por 100 g, y usarlo en la comida. RF-03 ("uno desconocido ofrece la carga manual").

### 7.2 Usuario y contexto
Alumno con el envase o la etiqueta nutricional en la mano, sentado o parado, sin apuro pero con una mano. Es el recorrido más largo y el menos frecuente: se prioriza que **no se pierda lo escrito**.

### 7.3 Jerarquía
- **Primario:** el nombre y los 4 valores nutricionales, y "Guardar alimento" en el pie.
- **Secundario:** marca y código de barras (opcionales).
- **Aclaración visible:** "Queda guardado solo para vos."

### 7.4 Layout

```
┌──────────────────────────────────────────┐
│ ←   Cargar un alimento                    │  GlassTopBar
├──────────────────────────────────────────┤
│ Nombre                                    │  GlassTextField
│ [ Galletitas de avena             ]       │
│ Marca (opcional)                          │
│ [                                  ]       │
│ Código de barras (opcional)               │
│ [ 7790040123456                    ]       │  precargado si vino del escáner
│                                            │
│ Valores por 100 g                          │  titleMedium
│ ┌────────────────┐ ┌──────────────────┐  │
│ │ Calorías (kcal) │ │ Proteínas (g)    │  │  GlassNumericField x4, 2 por fila
│ └────────────────┘ └──────────────────┘  │
│ ┌────────────────┐ ┌──────────────────┐  │
│ │ Carbohidratos(g)│ │ Grasas (g)       │  │
│ └────────────────┘ └──────────────────┘  │
│ ⓘ Queda guardado solo para vos. Tu coach  │  bodySmall
│   no lo ve ni lo puede usar en tu plan.   │
├──────────────────────────────────────────┤
│ [          Guardar alimento          ]   │  GlassPrimaryButton (pie, 56 dp)
└──────────────────────────────────────────┘
```

### 7.5 Componentes
Reutilizados: `GlassScreen`, `GlassTopBar`, `GlassTextField`, `GlassNumericField`, `GlassPrimaryButton`, `GlassErrorBanner`, `GlassDialog`. Nuevos: ninguno.

### 7.6 Estados
- **Contenido:** campos vacíos (con el código precargado si vino del escáner). "Guardar alimento" habilitado solo con nombre y los 4 valores completos.
- **Validación en el campo** (al salir del campo o al intentar guardar), con `GlassErrorBanner` compacto: nombre vacío "Escribí el nombre del alimento."; valor vacío o fuera de 0 a 10.000 "Ingresá un número entre 0 y 10.000."; código con formato inválido "Ingresá entre 8 y 14 números."; **el primer campo con error toma el foco**. Cero es un valor válido (por ejemplo, 0 g de grasas). Un campo **vacío no es 0**: hay que escribirlo.
- **Código ya cargado por el alumno:** error "Ya cargaste un alimento con este código." (400 `VALIDACION`, D-52). Se ofrece "Usar el que ya cargaste" (`GlassTextButton`).
- **Guardando:** botón `loading` mientras se guarda (es una acción de red; ver 0.3 y 11, pregunta 3).
- **Sin conexión:** al intentar guardar, `GlassErrorBanner` "Sin conexión. Conectate para guardar el alimento." y todo lo escrito se **conserva**; el botón vuelve a estar habilitado. (Ver 11, pregunta 3: alternativa para guardar sin red.)
- **Error del servidor:** "No pudimos guardar el alimento. Probá de nuevo." y se conserva todo.
- **Atrás con datos escritos:** `GlassDialog` "¿Descartar el alimento?", cuerpo "Todavía no lo guardaste.", "Seguir editando" (`Accent`, foco inicial) y "Descartar".
- **Guardado:** vuelve a Registrar comida con el alimento puesto (100 g de cantidad inicial) y `Snackbar` "Guardamos {nombre} y lo agregamos."

### 7.7 Interacciones
- Teclado: `Next` entre campos, `Done` en el último; los numéricos con `KeyboardType.Decimal` (coma o punto). Al enfocar un campo numérico se selecciona todo.
- "Guardar alimento": 1 toque. Háptica de confirmación. Sin sonido.
- No hay steppers acá (los valores son datos de una etiqueta, no se ajustan de a un paso).

### 7.8 Textos
- Barra: "Cargar un alimento". Etiquetas: "Nombre", "Marca (opcional)", "Código de barras (opcional)", "Calorías (kcal)", "Proteínas (g)", "Carbohidratos (g)", "Grasas (g)". Título de grupo: "Valores por 100 g".
- Aviso: "Queda guardado solo para vos. Tu coach no lo ve ni lo puede usar en tu plan."
- Botón: "Guardar alimento". Errores y diálogo: los de 7.6.

### 7.9 Accesibilidad
- **Orden de TalkBack:** "Volver" → título → Nombre → Marca → Código → "Valores por 100 gramos" (heading) → Calorías → Proteínas → Carbohidratos → Grasas → aviso → "Guardar alimento".
- Cada campo con etiqueta como nombre ("Proteínas en gramos, por 100 gramos") y error con `error()`; el foco pasa al primer error y el banner se anuncia (`liveRegion` Polite).
- Fuente 200 % a 320 dp: los campos numéricos pasan a una columna (de 2 a 1 por fila); sin alturas fijas.
- Contraste: `GlassTextField` 14,6:1; etiquetas de `GlassNumericField` fuera de tarjeta en `textPrimary` (sistema sección 2, regla 5.8); banners de error 6,04:1.

### 7.10 Criterios de aceptación de UX
1. Un código desconocido llega acá con el código ya completado.
2. Nada de lo escrito se pierde por un error, una falta de conexión o un atrás accidental (hay confirmación).
3. Un campo vacío nunca se interpreta como 0.
4. El primer error toma el foco y se anuncia por TalkBack.
5. Se aclara que el alimento queda privado.

---

## 8. Textos globales y reglas de copy

- Voseo en todos los textos: "Buscá", "Escaneá", "Cargalo", "Probá", "Conectate", "Escribí", "Agregá", "Registrá". Ningún "dieta", "tratamiento" ni "prescripción".
- Mayúscula inicial en todos los botones (decisión de `entrenamiento.md` 11.7).
- Los textos van en `strings.xml` con prefijo `nutricion_*`; los plurales con `plurals` (comida/comidas, porción/porciones).
- Macros siempre en este orden y abreviatura: kcal, P (proteínas), C (carbohidratos), G (grasas). En TalkBack se lee completo.
- Unidades: "kcal" y "g" separadas del número por espacio fino o normal ("150 g").

## 9. Pendientes, propuestas y decisiones a registrar

**Propuestas que el usuario tiene que aprobar**
1. **Nutrición como tercera pestaña de `GlassBottomNav` más una tarjeta de acceso directo en Hoy** (sección 1, decidido por el usuario), con la barra oculta en el flujo de registro.
2. **La modalidad se deduce** en vez de elegirse (4.3): sin cambios = plan completo, cantidades = editado, otros alimentos = reemplazado, y solo "Libre" es una elección.
3. **"Comí lo asignado" sin confirmación y con "Deshacer" 10 s** (3.6): es lo que el criterio de 1 toque exige; la reversibilidad compensa el riesgo de un toque accidental.
4. **Comparativa con tres barras separadas**, no la barra de tres segmentos prevista en el sistema 5.11 (sección 2).
5. **Disclaimer visible en Nutrición y Registrar comida**, no en Búsqueda/Escáner/Carga manual (0.7).

## 10. Lo que esta spec le exige a datos y dominio

Para `android-data-sync` y `android-ui` (la spec no escribe código):
1. **El backend todavía no tiene el endpoint para registrar comidas del alumno** (la 11b dejó el plan y los ids estables de día, comida y alimento planificado "para que el registro de comidas apunte a ellos", D-71; `RegistroComida`, `AlimentoConsumido` y `RegistroLibreComida` están en `arquitectura.md` pero sin API). `ESTADO.md` marca la parte 12 como solo Android. **Antes de la pantalla hace falta ese contrato** (regla del proyecto: el backend va antes). Necesita: UUID generado en el dispositivo como clave de idempotencia, comida planificada, fecha, modalidad, alimentos consumidos (alimento, porción, cantidad) o el texto libre, unicidad por comida y fecha, y respuesta 404 ante ids ajenos.
2. **Plan en Room**, descargado al iniciar sesión junto con la rutina; se reemplaza entero con cada descarga (ids por versión, D-71). Los datos de cada alimento planificado (nombre, porción, macros por porción) viajan con el plan para que la tarjeta, "Comí lo asignado" y la comparativa funcionen sin red.
3. **Macros solo en la porción** (regla 5 y D-52): cada alimento consumido guarda `cantidad` y su porción; el resto se calcula como `cantidad × macros de la porción`. Comida LIBRE: macros `null`. Los totales de la comparativa suman valores ya redondeados a 2 decimales (D-73) y **ignoran las libres**.
4. **Alimentos en Room** para "De tu plan", "Usados antes" y la búsqueda sin red: se guardan los del plan, los consumidos y los devueltos por la búsqueda o el escaneo. Son datos globales o del propio usuario (los MANUAL son privados, D-52): al cerrar sesión se tratan como datos de usuario y se limpian, salvo los de registros pendientes.
5. **Outbox con dueño** (`entrenamiento.md` 10.3): cada registro de comida lleva el `alumnoId` de quien lo generó y solo se envía con su token.
6. **"Deshacer" de comida:** retención en la cola 10 s + 1 s de margen y borrado en una sola transacción, igual que las series (D-77, D-79).
7. **Día local:** la fecha del registro es la fecha local del dispositivo en el momento de registrar (con zona horaria). Define con el backend qué hace si la fecha difiere de la del servidor (mismo riesgo del reloj, D-78).

## 11. A confirmar con el usuario

1. **Ubicación de Nutrición** (sección 1): pestaña propuesta.
2. **Corregir una comida ya registrada:** la spec permite solo ver el detalle y "Deshacer" 10 s. Pasada esa ventana, el alumno que se equivocó no puede cambiarla (el backend exige una sola registración por comida y fecha y no tiene edición). Igual que las series (D-44) queda para una parte aparte, pero es un hueco real para el uso diario. ¿Se agrega edición de un registro?
3. **Alimento manual sin conexión:** hoy "Guardar alimento" necesita red (`POST /api/alimentos` devuelve el id). Alternativa: guardarlo localmente con UUID y subirlo por la outbox, y registrar la comida contra ese alimento local. Es más offline-first pero obliga a un contrato de idempotencia en `POST /api/alimentos` que hoy no existe. ¿Se pide?
4. **Ver o registrar días anteriores y otros días de la semana:** la spec solo cubre **hoy**. Un alumno que se olvidó de ayer no puede registrarlo, y no puede mirar el plan de mañana. Si se quiere, se suma un selector de día (7 `GlassSelectionChip` en `FlowRow`) y se define si se permite registrar hacia atrás.
5. **Textos de sincronización compartidos con Hoy:** al entrar comidas a la cola, la fila de Hoy ("{n} registros sin enviar"), el banner de rechazados ("series") y el diálogo de cierre de sesión (0.7 de entrenamiento) tienen que contar "registros" y decir "series" o "comidas" según corresponda. Es un cambio en una pantalla que toca la 10d, por eso no se hace acá: queda anotado para después de la 10d.
6. **Comida fuera del plan:** el alumno no puede registrar una comida que el plan no tiene (por ejemplo, una colación extra) porque el registro apunta a una comida planificada y es único por comida y fecha. Se resolvió con "Libre" **dentro** de una comida existente. Si se necesita una comida extra, es un cambio de producto.
7. **Cotejar con el Figma:** esta spec se armó sin acceso; `android-ui` coteja y avisa de diferencias.

**Para `docs/decisiones.md`** (las registra quien implemente, con el rango libre que corresponda): Nutrición como tercera pestaña; modalidad deducida; "Comí lo asignado" sin confirmación y con "Deshacer"; comparativa con tres barras y `color` en `GlassProgressBar`; "Libre" como texto de hasta 200 caracteres dentro de una comida del plan; búsqueda local primero y red como suma; escáner sin sonido y con salida manual completa; alimento manual solo con red hasta resolver la pregunta 3.

**Para `docs/ESTADO.md` al cerrar la parte:** pantallas de Nutrición del alumno, nuevo destino de navegación, íconos `ic_utensils`, `ic_scan_barcode`, `ic_flashlight`, `ic_info`, y las preguntas abiertas que sigan sin resolver.

---

## 12. Criterios de aceptación globales

1. **"Comí lo asignado" = 1 toque**, sin red, con "Deshacer" 10 s; del ícono son 3.
2. **Las 4 modalidades** (plan completo, editado, reemplazado por búsqueda o escaneo, libre) se pueden registrar sin red con los alimentos que el celular ya conoce.
3. **Comida libre sin macros:** nunca se muestra 0; aparece "Sin macros" y no suma.
4. **Comparativa** de kcal, proteínas, carbohidratos y grasas, asignados contra consumidos, con texto además de barras.
5. **Código de barras:** conocido, precarga; desconocido, ofrece la carga manual con el código completado; sin cámara o sin red, hay camino alternativo.
6. **Disclaimer (RNF-28)** permanente en Nutrición y Registrar comida.
7. **Áreas táctiles >= 48 dp, contraste WCAG AA**, botones primarios del pie o de tarjeta >= 56 dp, y acciones primarias en la mitad inferior.
8. **Textos en español rioplatense con voseo;** sin "dieta", "tratamiento" ni "prescripción".
9. **Nada bloquea esperando la red:** los únicos estados de espera son el plan nunca descargado (tope de 10 s), la búsqueda en línea (suma, no bloquea; tope de 5 s) y el escaneo de un código nuevo (tope de 5 s, con salida).
10. **Todos los estados cubiertos:** cargando, contenido, vacío, error, sin conexión y pendiente de sincronizar, por pantalla.
11. **Nada depende solo del color:** estados de comida, comparativa y sincronización llevan texto o ícono.
12. **Fuente al 200 % a 320 dp:** nada se corta ni se superpone; sin alturas fijas.
13. **TalkBack:** orden de lectura y `contentDescription` definidos por pantalla; el total de la comida se anuncia con antirrebote y el escáner tiene alternativa completa sin cámara.
14. **Sin código muerto:** ningún botón sin destino; lo que depende de partes futuras (editar un registro, días anteriores) no se dibuja.
