# Entrenamiento — recorrido crítico del alumno (parte 10, RF-01)

Alcance: Hoy → Entrenar → Sesión → Registrar serie → Cronómetro de descanso → Resumen, más el indicador de sincronización, el rechazo definitivo de una serie, "Deshacer" y el cierre de sesión con registros sin enviar. El mecanismo del cronómetro en segundo plano se cerró en la 10c (D-82 a D-85, cierra D-06). El reemplazo y el agregado de ejercicios en la sesión (D-37, parte 10d) están en la **sección 13**, que ajusta Sesión, Registrar serie, Cronómetro, Resumen y Hoy; si algo de 13 contradice a 3 a 8, manda 13. **No cubre** Nutrición, Progreso ni Perfil.

Referencias: `docs/producto.md` §2, §6, §7, RF-01, RNF-02, RNF-05 a RNF-08, RNF-15 a RNF-19; `docs/arquitectura.md` §3 (outbox); `docs/decisiones.md` D-06, D-34, D-37, D-38, D-40, D-44; `docs/diseno/sistema-de-diseno.md` ("el sistema"); `docs/diseno/rutinas.md` (formato de parámetros, `GlassDialog`); `docs/diseno/alumnos.md` (consentimiento, `GlassDestructiveButton`); `docs/diseno/auth.md` (Login). Contrato real: `GET /api/alumno/rutina` (`RutinaResponse`, `EjercicioRutinaResponse`: `series`, `repeticionesMin/Max`, `descansoSegundos`, `cargaSugeridaKg`, `pideRir`, `nota`) y `POST /api/alumno/entrenamientos`, `.../series`, `.../finalizar` (D-44: peso 0 a 999,99; repeticiones 1 a 100; RIR 0 a 5 o `null`; hasta 200 series por sesión).

Visual: el Figma de color manda (Hoy 3:222, Entrenar 3:499, Registro de serie 8:158, cronómetro 13:83 y 17:2, resumen 10:193), con los ajustes de accesibilidad del sistema (48 dp, texto >= 12 sp, contraste AA). **Esta spec se armó sin abrir el Figma** (este agente no tiene acceso): la estructura sale de producto, las decisiones y el sistema. `android-ui` tiene que cotejar cada pantalla con su nodo y avisar si el Figma muestra algo que acá falta o sobra.

---

## 0. Notas transversales

### 0.1 Contexto del alumno en el gimnasio
De pie, una mano, pulgar, 60 a 180 s entre series, pantalla transpirada, música fuerte, señal pobre o nula (§2). Consecuencias para todas las pantallas:
- **Las acciones primarias van abajo**, a ancho completo y en la mitad inferior (alcance del pulgar): `GlassPrimaryButton` de 56 dp en el pie. Lo secundario o irreversible va arriba o al final del scroll, lejos del pulgar.
- **Nada espera a la red.** Todo se lee de Room y todo lo que registra el alumno se escribe en Room + outbox en la misma transacción (reglas 1 y 2). Registrar una serie responde en < 100 ms (RNF-02).
- **Pantalla siempre encendida** en Sesión, Registrar serie y Cronómetro (`keepScreenOn`); se libera al finalizar o al salir de esas pantallas.
- **Degradé `Training`** (el sistema lo define para "entrenamiento en curso") en Sesión, Registrar serie y Cronómetro. Hoy, Entrenar y Resumen usan `Default`.
- **Sin sonido ni vibración** salvo lo indicado en cada pantalla: el audio no sirve como interfaz (§2) y la háptica confirma, no informa por sí sola.
- Orientación vertical (RNF-21), 320 a 600 dp, fuente hasta 200 %.

### 0.2 Convención para contar toques (a confirmar, ver 11)
Un toque es una pulsación sobre un control (botón, chip, paso de un stepper, campo). **Escribir un número en el teclado no suma toques**: cuenta el toque que abre el campo. Mantener presionado un stepper cuenta como un toque. El ícono de la app cuenta como el primer toque; el login queda afuera (necesita red, `auth.md`).

Criterios del producto, tal como se verifican:
- **El diálogo del sistema de notificaciones no está en este recorrido** (D-90): se pide la primera vez que se abre el Cronómetro, después de guardar la primera serie, no al abrir Registrar serie. No suma toques a la primera serie y no cuenta como toque de Glasser.
- **Registrar una serie lleva ≤ 3 toques.** Medido desde el cronómetro o la lista: abrir el registro (1) + cambiar un valor (1, opcional) + "Guardar serie" (1). Los valores llegan **precargados** (ver 6.3), así que el caso típico son **2 toques**.
- **Del ícono a la primera serie en menos de 4 toques y sin red:** ícono (1) → "Empezá" (2) → "Guardar serie" (3) = **3 toques**. Requiere la rutina ya descargada (ver 0.3).
- "Comí lo asignado" = 1 toque no aplica acá (Nutrición, parte 12).

### 0.3 Qué es offline y qué no
- **Hoy y Entrenar** leen la rutina vigente **de Room**. La red solo la refresca (al abrir la app, al recuperar conexión y cada 24 h, `arquitectura.md` §3). Se pinta al instante con lo que haya.
- **Único caso que espera a la red:** el alumno todavía no bajó nunca su rutina (primera vez después del login). Ahí hay un estado propio con tope de 10 s y "Reintentar" (ver 3.6). Para que no pase en el gimnasio, la rutina se descarga apenas se inicia sesión (ver 10).
- **Todo lo demás** (empezar, registrar, descansar, finalizar, ver el resumen) funciona en modo avión.
- **Versión:** la sesión queda atada a la versión de la rutina con la que empezó (regla 4). Si el coach guarda una versión nueva durante el entrenamiento, el alumno sigue con la suya; la nueva aparece en Hoy y Entrenar cuando termine.

### 0.4 Terminología
"Rutina", "día", "ejercicio", "serie", "repeticiones", "peso", "carga", "descanso", "RIR", "entrenamiento", "coach" (§6). Se usa "carga sugerida" y "Última vez" (nunca "obligatoria" ni "prescrita"). "Día" es un día de entrenamiento de la rutina ("Día 2 · Espalda"), no un día de la semana. Prohibido "dieta", "tratamiento" y "prescripción". El nombre del día es el que manda el servidor: si es exactamente "Día {n}" se muestra solo "Día {n}"; si no, "Día {n} · {nombre}".

### 0.5 Indicador de sincronización (transversal)
Discreto: texto corto + ícono, **sin color como único portador**, sin modal y sin bloquear nada. Estados:

| Estado | Condición | Texto | Ícono |
|---|---|---|---|
| Sincronizado | outbox sin operaciones pendientes y ninguna serie rechazada | "Todo sincronizado" | `ic_check` |
| Sin conexión | sin red y outbox vacía | "Sin conexión. Todo se guarda en tu celular." | — |
| Pendiente | outbox con operaciones del alumno | "{n} registros sin enviar" / "1 registro sin enviar" | — |
| Pendiente sin conexión | ambas | "Sin conexión. {n} registros sin enviar." | — |
| Pendiente sin serie | solo hay operaciones de la sesión (iniciar o finalizar) o el consentimiento | "Hay datos sin enviar." | — |
| Error | >= 1 serie rechazada de forma definitiva (4xx) | `GlassErrorBanner` "{n} series no se pudieron enviar. Quedaron guardadas en tu celular, pero tu coach no las va a ver." / "1 serie no se pudo enviar. Quedó guardada en tu celular, pero tu coach no la va a ver." Sin botones | `ic_alert` (del banner) |

- **En 10a (D-67) la fila no cuenta.** Mientras la cola de salida no distinga el tipo de cada operación, "Pendiente" y "Pendiente sin conexión" usan siempre la variante genérica: "Hay datos sin enviar." y "Sin conexión. Hay datos sin enviar.". El "{n} registros sin enviar" de la tabla vuelve en 10b, cuando la capa de datos exponga cuántas series hay. El banner de error de 10a (D-61) cuenta filas de la cola ("{n} registros no se pudieron enviar…") y no tiene botones; desde 10b cuenta **series** y sigue sin botones (0.6).
- **Unidad de `n` (desde 10b): la serie.** Las operaciones de la sesión (iniciar, finalizar) y el consentimiento no suman a `n`: si solo quedan esas, se usa "Hay datos sin enviar." (así el alumno nunca ve "3 registros" para una sesión con una serie). El conteo del banner de error también es por serie: si un 4xx rechaza una **sesión entera**, suma las series de esa sesión.
- **Banner y fila de texto:** con series rechazadas el banner ocupa el lugar de la fila (no se muestra "Todo sincronizado" al lado de "no se pudieron enviar"). Si además hay series pendientes, la fila de pendiente va debajo del banner.
- **Dónde vive:** fila completa en **Hoy** (3.4); una línea sobre ese entrenamiento en **Resumen** (8.6); en **Sesión**, una marca por serie solo si algo no está sincronizado (5.5); en **Entrenar, Registrar serie y Cronómetro** no aparece (no hay nada que el alumno deba decidir ahí).
- **Texto, no chip, sobre el degradé:** `GlassStatusChip` Neutral (`#C9C7E6` sobre blanco 9 %) no está verificado sobre el degradé pelado y daría ~3,9:1. La fila usa `bodySmall` en `textSecondary` (4,59:1 sobre el tope de `Default`, ~5,5:1 sobre `Training`; calculado a mano, el `ContrastTest` manda).
- **Antirrebote:** la marca "sin enviar" de una serie (y la fila de pendiente de Hoy) aparece recién si pasaron 5 s sin sincronizar, para que con señal no parpadee. Los 5 s se cuentan desde que la serie sale de la ventana de deshacer (5.7): una serie guardada con señal no muestra "Sin enviar" durante los ~11 s que la cola la retiene. El diálogo de cierre de sesión (0.7) sí cuenta todo lo pendiente, también lo retenido.
- **Pendiente no es error.** Un 5xx o la falta de red se reintentan solos con backoff: se ve "Pendiente". Solo un 4xx definitivo pasa a "Error" (`arquitectura.md` §3).

### 0.6 Serie que el servidor rechazó de forma definitiva (decisión del usuario, D-79)
Pasa con un 4xx que no se reintenta (D-44): `409 ORDEN_REPETIDO`, `409 ENTRENAMIENTO_FINALIZADO`, `409 LIMITE_DE_ENTRENAMIENTOS`, `404` (día o sesión inexistente) o `400`. Es raro (el cliente valida los mismos rangos y la cola respeta el orden), pero tiene que estar resuelto.

**Qué ve el alumno: solo dos cosas.**
1. **El conteo.** En **Hoy**, el `GlassErrorBanner` del 0.5 con el conteo **por serie**: "{n} series no se pudieron enviar. Quedaron guardadas en tu celular, pero tu coach no las va a ver." / "1 serie no se pudo enviar. Quedó guardada en tu celular, pero tu coach no la va a ver." En **Resumen**, el banner de 8.6 con los mismos criterios, con las series de ese entrenamiento. Si un 4xx rechaza una **sesión entera** (por ejemplo `LIMITE_DE_ENTRENAMIENTOS`), el conteo suma las series de esa sesión.
2. **La marca por serie.** En **Sesión**, la fila de cada serie rechazada termina en " · No se pudo enviar", con `ic_alert` (5.5).

**Qué puede hacer: nada, a propósito.** No hay "Ver detalle", "Entendido", "Reintentar" ni "Descartar", ni diálogo de detalle, ni motivo por causa. Un 4xx no cambia por reintentar, el alumno no pierde nada (la serie sigue en su celular) y no hay una explicación en lenguaje llano que le sirva de algo en el gimnasio. Tampoco hay un estado "revisado" guardado en Room: el banner y la marca se quedan mientras la serie siga en el celular como rechazada. **Consecuencia aceptada:** el banner de Hoy no se puede cerrar; vive hasta que exista una acción de descartar (D-76, otra parte). El banner no tiene botones para que no parezca que hay algo que hacer.

**Qué se le dice, con honestidad:** la serie quedó guardada solo en su celular y **su coach no la va a ver**. Es el texto del banner. No se muestra el código, el campo ni el HTTP.

Un `401` lo resuelve la capa de sesión (renovar o volver al ingreso) y no es un rechazo del registro: la cola sigue pendiente y no suma al conteo.

### 0.7 Cierre de sesión con registros sin enviar (decisión del usuario sobre D-34)
**Regla:** al cerrar sesión **no se descartan registros**. Los registros pendientes y el entrenamiento en curso del alumno quedan guardados en el dispositivo y se envían cuando **ese mismo alumno** vuelva a iniciar sesión. El resto de los datos locales (alumnos, rutinas, cachés, catálogo) sí se borra. **No hay opción de descartar.**

**Dónde está el cierre de sesión en esta parte:** la barra inferior solo tiene Hoy y Entrenar y Perfil llega en su parte, así que el alumno cierra sesión desde la **barra superior de Hoy** con `GlassTextButton` "Cerrar sesión", lejos del pulgar a propósito (mismo criterio que la pantalla de consentimiento). Es **provisorio**: cuando exista Perfil se mueve ahí (propuesta, ver 11). No aparece en Sesión, Registrar serie ni Cronómetro: no se cierra sesión a mitad de un entrenamiento por un toque accidental.

**Siempre hay confirmación** (`GlassDialog`), incluso sin pendientes. Motivo: iniciar sesión necesita red. Un cierre accidental en el gimnasio, sin señal, deja al alumno sin rutina hasta que tenga conexión.

Diálogo: título "¿Cerrar sesión?". El cuerpo se arma con los párrafos que apliquen, en este orden:

| Si… | Párrafo |
|---|---|
| siempre | "Vas a tener que volver a ingresar con tu email y tu contraseña." |
| sin conexión | "Estás sin conexión. Para volver a entrar vas a necesitar conexión y, hasta entonces, no vas a poder entrenar." |
| hay un entrenamiento en curso | "Tenés un entrenamiento sin terminar. Lo vas a poder continuar cuando vuelvas a entrar." |
| `n` >= 2 series pendientes | "Tenés {n} registros sin enviar. No se pierden: quedan guardados en este celular y se envían cuando vuelvas a entrar con tu cuenta. Si entra otra persona, no los ve ni se le envían." |
| `n` = 1 | "Tenés 1 registro sin enviar. No se pierde: queda guardado en este celular y se envía cuando vuelvas a entrar con tu cuenta. Si entra otra persona, no lo ve ni se le envía." |
| solo operaciones de la sesión | "Tenés datos de tu entrenamiento sin enviar. No se pierden: quedan guardados en este celular y se envían cuando vuelvas a entrar con tu cuenta. Si entra otra persona, no los ve ni se le envían." |

**En 10a (D-67)** los párrafos de pendientes (`n` >= 2, `n` = 1 y solo operaciones de la sesión) y el de entrenamiento en curso no existían: se usaba uno solo, sin número: "Tenés datos sin enviar. No se pierden: quedan guardados en este celular y se envían cuando vuelvas a entrar con tu cuenta. Si entra otra persona, no los ve ni se le envían." **Desde 10b** (el conteo vuelve junto con la fila de 0.5, `estadoDeEnvio` de D-79) se usan las variantes de la tabla: "entrenamiento en curso", `n` >= 2, `n` = 1 y solo operaciones de la sesión. `n` cuenta series, también las que están en la ventana de deshacer (5.7). El aviso del Login (más abajo) no entró en la 10c y todavía no tiene parte asignada. El párrafo "Estás sin conexión..." sale de una consulta de conectividad hecha **al abrir el diálogo**, no del estado de la fila de sincronización (D-64).

**Si el cierre de sesión falla** (error al borrar la sesión local, raro), el botón "Cerrar sesión" vuelve a quedar disponible y un `Snackbar` dice "No pudimos cerrar tu sesión. Probá de nuevo." (D-70).

Botones: **"Cancelar"** (`GlassTextButton` `Accent`, foco inicial, es la salida segura) y **"Cerrar sesión"** (`GlassTextButton` `Default`). No se usa `GlassDestructiveButton`: no se destruye nada.

**Qué ve el alumno al volver a entrar:**
- *El mismo alumno:* entra a Hoy y el indicador muestra "{n} registros sin enviar" y pasa a "Todo sincronizado". Si dejó un entrenamiento en curso, Hoy ofrece "Continuar" (la sesión conserva su copia del día, ver 10). No hay aviso extra.
- *Otra cuenta (otro alumno o un coach):* **no ve nada de los registros del anterior**: ni en los conteos, ni en el indicador, ni en "Continuar". Los registros siguen guardados y se envían solo cuando vuelva el dueño. Nunca se envían con el token de otra cuenta (ver 10).

**Qué ve cualquiera en el Login si hay pendientes de un alumno anterior** (la app no sabe quién va a ingresar, así que el aviso es neutro y no nombra a nadie): una `GlassCard` `Normal` entre el subtítulo y el campo de email, texto `bodySmall` en `textSecondary`: **"Este celular tiene registros sin enviar de una cuenta. Se envían cuando esa cuenta vuelva a ingresar."** No bloquea el login ni lleva botón. Se lee en TalkBack después del subtítulo. Sobre `GlassCard Normal` el contraste es 7,2:1 (`Small` sobre el degradé no se usa: ~4,1:1).

Lo que no resuelve esta spec (ver 11): los registros de una cuenta que nunca vuelve quedan en el celular indefinidamente.

---

## 1. Componentes e íconos

Se reutiliza todo lo que existe en `core/designsystem/components/`: `GlassScreen` (`Default` y `Training`), `GlassTopBar`, `GlassCard` (`Normal`, `Active`, `Completed`, `Pending`), `GlassPrimaryButton`, `GlassCompactButton`, `GlassTextButton` (`Default`, `Accent`), `GlassStepper` (`Box`), `GlassNumericField`, `GlassSelectionChip`, `GlassStatusChip`, `GlassErrorBanner`, `GlassProgressBar`, `GlassNumeralDisplay`, `GlassDialog` y el `Snackbar` de M3 (ya usado en el proyecto).

**Nuevo en 10a: `GlassBottomNav`.** Está especificado en el sistema (5.14, "parte 5") pero **no existe en el código**. Hace falta ahora: Hoy y Entrenar son los dos primeros destinos de la barra del alumno.
- Anatomía y tamaños: los del sistema (relleno `navFill`, borde superior `navBorder`, alto 78 dp + inset, destino con `weight(1f)`, ícono de 24 dp, etiqueta `labelSmall`, raya lima de 3 dp en el activo).
- **Dos destinos por ahora** (Hoy, Entrenar). Al sumarse Nutrición, Progreso y Perfil en sus partes, el componente no cambia: recibe la lista de destinos y calcula "pestaña {i} de {n}".
- **Se oculta en Sesión, Registrar serie, Cronómetro y Resumen** (propuesta, ver 11): en el entrenamiento la mitad inferior es del botón primario y un toque al lado cambiaría de pestaña sin querer. Hoy y Entrenar la muestran.
- **Íconos nuevos** (mismo estilo, Lucide, trazo 2): `ic_house` (Hoy) y `ic_dumbbell` (Entrenar).

**Ningún otro componente nuevo.** Decisiones de reutilización:
- Registrar serie usa `GlassNumericField` **más** `GlassStepper` por valor: escribir (campo) y ajustar de a un paso (stepper, mantener presionado repite) son dos formas de entrada para el mismo dato; no se agrega un control combinado.
- El cronómetro es `GlassNumeralDisplay` (72 sp, tope 1,3x) + `GlassProgressBar`; no se pide un anillo circular.
- RIR usa `GlassSelectionChip` de selección única (seis chips, 0 a 5).
- "Sin enviar" y "No se pudo enviar" por serie son texto en la fila, no chips (ver 0.5).

---

## 2. Mapa del flujo y alcance por sub-parte

```
Login ─► (Consentimiento, ya existe) ─► HOY ◄──────────────► ENTRENAR      (barra inferior: solo Hoy y Entrenar)
                                         │ [Empezá] / [Continuar]   │ [Empezá] en un día (10b)
                                         ▼                          ▼
                       ┌─────────► SESIÓN (lista de ejercicios del día) ◄───────────────┐
                       │                │ tocar ejercicio o [Registrar serie N]         │
                       │                ▼                                               │
                       │          REGISTRAR SERIE ──[Guardar serie]──► CRONÓMETRO ──────┘   (10c)
                       │                ▲                               │ [Registrar serie N]
                       │                └───────────────────────────────┘ (salta el resto del descanso)
                       │ [Finalizar entrenamiento]
                       └────────────► RESUMEN ──[Listo]──► HOY

10b: REGISTRAR SERIE ──[Guardar serie]──► SESIÓN (siempre, con "Serie guardada · Deshacer")
```

- **"Empezá" no pasa por Sesión:** crea la sesión y abre **directamente Registrar serie** del primer ejercicio, con Sesión detrás (atrás o la X de Registrar la muestra). Así "ícono → primera serie" son 3 toques. "Continuar" abre Sesión (el alumno vuelve de una pausa y quiere ver dónde estaba).
- **En 10b "Guardar serie" vuelve siempre a Sesión** (el cronómetro entero queda para la 10c, decisión del usuario) y ahí aparece el `Snackbar` "Serie guardada" con "Deshacer" (5.7). Desde la 10c, "Guardar serie" abre el Cronómetro salvo con la última serie del día o un descanso de 0 s, donde **no hay cronómetro** y vuelve a Sesión.
- Atrás del sistema: Hoy sale de la app; Entrenar vuelve a Hoy; Sesión vuelve a Hoy y **no finaliza** (el entrenamiento queda en curso y Hoy ofrece "Continuar"); Registrar serie vuelve a donde estaba (Sesión o Cronómetro) sin guardar; Cronómetro vuelve a Sesión con el descanso **corriendo** (ver 7.7); Resumen vuelve a Hoy.

| Sub-parte | Qué entra |
|---|---|
| **10a** | **Hoy** y **Entrenar**, sin botón para empezar (no hay a dónde llevarlo: un botón sin destino sería un stub), con `GlassBottomNav` de dos destinos. Lectura de la rutina desde Room con su descarga y todos sus estados. Cierre de sesión desde Hoy con confirmación y limpieza de cachés (sin las variantes de pendientes de entrenamiento, que todavía no existen). |
| **10b** | Sesión, Registrar serie, Resumen, "Empezá" y "Continuar" (Hoy) y "Empezá" por día (Entrenar), registro en Room + outbox, indicador de sincronización con datos reales. "Guardar serie" vuelve siempre a Sesión, con "Deshacer" 10 s (5.7). Rechazo definitivo como banner con conteo por serie y marca por serie (0.6). Variantes del diálogo de cierre de sesión con conteos y con entrenamiento en curso (0.7). **Del cronómetro, nada.** |
| **10c** | Cronómetro entero: pantalla, estados y mecanismo (D-82 a D-85, cierra D-06), con "Guardar serie" abriéndolo y la tarjeta de descanso en Sesión. La cola y el `SyncWorker` (WorkManager) ya envían desde la 10b. El aviso del Login (0.7) **no** entra en la 10c: queda sin parte asignada. |
| **10d** | Reemplazar o agregar ejercicios (D-37): selector del catálogo para el alumno y ajustes a Sesión, Registrar serie, Cronómetro, Resumen y Hoy. Especificado en la sección 13. En 10b y 10c la pantalla Sesión solo deja el lugar (ver 5.3). |

---

## 3. Pantalla A — Hoy

### 3.1 Objetivo
Responder "¿qué entreno hoy?" y llevar a la sesión en un toque. Muestra el **día sugerido** (el siguiente al último entrenado, en ciclo), "Empezá" o "Continuar" y el estado de sincronización. RF-01 paso 1; RNF-01 y RNF-05.

### 3.2 Usuario y contexto
Alumno de pie en el gimnasio o camino a él, con 30 s o menos, a veces sin señal. Es la primera pantalla después del login y del consentimiento.

### 3.3 Jerarquía
- **Primario:** el día que toca y el botón "Empezá" / "Continuar" (pie, zona del pulgar, a ancho completo).
- **Secundario:** saludo, vista previa de los ejercicios, indicador de sincronización y, si hay series rechazadas, el banner de error con el conteo (sin acciones, 0.6).
- **Lejos del pulgar:** "Cerrar sesión" (arriba a la derecha, texto chico a propósito).
- **Regla del día sugerido:** si hay una sesión en curso, se muestra esa **aunque su `versionRutina` difiera de la vigente**: Hoy se arma con la copia del día que guardó la sesión (manda la copia del día, 10.2). Si no, el día con posición siguiente al del último entrenamiento **finalizado**, volviendo al Día 1 después del último. Sin historial: Día 1. Si el último entrenamiento fue de una versión anterior de la rutina, se toma la posición del día; si esa posición ya no existe en la versión vigente, Día 1.

### 3.4 Layout

Con día sugerido (10b agrega el botón; en 10a la pantalla termina en la tarjeta):

```
┌──────────────────────────────────────────┐
│ Hoy                        [Cerrar sesión]│  GlassTopBar; acción GlassTextButton
├──────────────────────────────────────────┤
│ Hola, Tomás.                              │  headlineLarge, textPrimary
│ ✓ Todo sincronizado                       │  fila de sincronización (0.5)
│                                            │
│ ┌──────────────────────────────────────┐ │
│ │ Te toca                               │ │  GlassCard Normal; label labelSmall
│ │ Día 2 · Espalda                       │ │  headlineSmall
│ │ 5 ejercicios                          │ │  bodyMedium, textSecondary
│ │ Dominadas · 4 x 6-8                   │ │  titleSmall + bodySmall
│ │ Remo con barra · 4 x 8-10             │ │
│ │ Jalón al pecho · 3 x 10-12            │ │
│ │ y 2 más                               │ │  bodySmall
│ └──────────────────────────────────────┘ │
│                                            │
│ [              Empezá                 ]  │  GlassPrimaryButton (pie, 10b)
├──────────────────────────────────────────┤
│        (● Hoy)          Entrenar          │  GlassBottomNav
└──────────────────────────────────────────┘
```

Con un entrenamiento en curso (10b): la tarjeta pasa a `Active`, con "Entrenamiento en curso" arriba, el nombre del día, "Hiciste 3 de 12 series" y "Empezaste a las 18:32" en lugar de la lista de ejercicios; el botón dice "Continuar". `{a}` son las series registradas en la sesión (también las pendientes o rechazadas, no las deshechas), `{b}` el total de series de la copia del día y `{HH:mm}` la hora local de inicio, en 24 h. Si la sesión es de una versión anterior de la rutina, Hoy muestra igual esta tarjeta (ver 3.3 y 3.6).

Con series rechazadas (10b): el `GlassErrorBanner` de 0.5 entra entre la fila de sincronización y la tarjeta, sin botones. Ocupa el lugar de la fila de sincronización (0.5).

### 3.5 Componentes
Reutilizados: `GlassScreen`, `GlassTopBar` (acción `GlassTextButton`), `GlassCard` (`Normal` / `Active`), `GlassPrimaryButton`, `GlassErrorBanner`, `GlassTextButton`, `GlassDialog` (solo el cierre de sesión: los rechazos no abren ningún diálogo). Nuevo: `GlassBottomNav` (sección 1).

### 3.6 Estados

| Estado | Qué se ve |
|---|---|
| **Contenido** | Como en el layout. |
| **Inicializando** (hasta la primera respuesta de Room, milisegundos) | **No se dibuja nada** del contenido: ni spinner, ni saludo, ni la fila de sincronización (que diría "Todo sincronizado" sin saberlo). Quedan la barra superior y la inferior. El arranque en frío (Splash, ruteo, Consentimiento, Hoy) no encadena destellos: las pantallas previas también quedan vacías, con el mismo fondo, mientras Room responde (D-66). |
| **Cargando** (solo si nunca bajó la rutina) | Spinner centrado con "Buscando tu rutina…", anunciado a TalkBack (`liveRegion` Polite). Tope de 10 s: pasa a error. Con rutina en Room **no hay spinner**: se pinta al instante y se refresca en silencio. |
| **Sin rutina** (204, D-40) | La tarjeta se reemplaza por título **"Tu coach todavía no te asignó una rutina"**, cuerpo "Cuando la arme, la vas a ver acá." y `GlassPrimaryButton` "Volver a revisar" a ancho completo. El bloque (título, cuerpo y botón) ocupa el resto de la pantalla y va **centrado verticalmente** (D-68). Sin botón de empezar. No es un error. |
| **Sin conexión, rutina en Room** | Contenido normal. La fila de sincronización dice "Sin conexión. Todo se guarda en tu celular." No hay banner de error: sin señal es lo esperado en el gimnasio. |
| **Sin conexión, nunca bajó la rutina** | Título "Todavía no bajamos tu rutina", cuerpo "Conectate una vez para descargarla. Después la vas a poder usar sin conexión." y `GlassPrimaryButton` "Reintentar", igual que el caso anterior. |
| **Error al descargar** (5xx, timeout, 404) sin rutina en Room | Título "No pudimos bajar tu rutina", cuerpo "Probá de nuevo en un rato." y `GlassPrimaryButton` "Reintentar". Con rutina en Room, el error de refresco **no se muestra**. |
| **Revisando** (después de tocar "Volver a revisar" o "Reintentar") | Es una acción de red (sistema 5.1): el botón pasa a `GlassPrimaryButton(loading = true)`, con spinner en vez de texto, y no se puede tocar. Lo que se ve alrededor no cambia. |
| **Sesión en curso al reabrir la app** | Tarjeta `Active` con "Hiciste {a} de {b} series" y "Empezaste a las {HH:mm}", y botón **"Continuar"** (10b). La app abre en Hoy, no salta sola a la sesión. Con el cronómetro corriendo, "Continuar" abre igual Sesión, que muestra arriba la tarjeta "Descanso" para volver al Cronómetro (5.4 y 7.7). |
| **Sesión en curso de una versión anterior de la rutina** | Si `versionRutina` de la sesión difiere de la vigente (el coach publicó una versión nueva), Hoy **igual** muestra la sesión en curso con "Continuar": manda la copia del día de la sesión, no la rutina vigente (regla 4 y 0.3). La rutina nueva se ve en Entrenar, con todos los "Empezá" deshabilitados (4.6). |
| **Sincronización** | Fila de 0.5: sincronizado, sin conexión, pendiente, pendiente sin conexión, pendiente sin serie. |
| **Rechazo definitivo** | `GlassErrorBanner` con el conteo de series, sin acciones, sobre la tarjeta (0.6). |
| **Cierre de sesión** | Diálogo de 0.7. |

Los tres estados sin rutina son la **única salida** de la pantalla, por eso el botón es primario y no de texto (un `GlassTextButton` sin relleno, a media altura, se pierde). En Entrenar (4.6) valen las mismas reglas.

Un alumno en BAJA no llega acá: su sesión se revoca y vuelve al Login (alumnos.md, baja).

### 3.7 Interacciones
- Empezar (10b): "Empezá" = 1 toque; crea la sesión y abre Registrar serie del primer ejercicio. "Continuar" = 1 toque.
- Cambiar de pestaña a Entrenar: 1 toque en la barra.
- "Volver a revisar" y "Reintentar": 1 toque; sin red responde al instante con el `Snackbar` "Sin conexión. No pudimos revisar tu rutina." (no espera un timeout).
- "Cerrar sesión": 1 toque abre la confirmación (0.7). El banner de series rechazadas no se toca: no tiene acciones.
- Sin gestos ocultos. Sin pull-to-refresh (es un gesto sin alternativa visible; el refresco es automático).
- Háptica y sonido: ninguno.

### 3.8 Textos
- Título de la barra: "Hoy". Acción: "Cerrar sesión".
- Saludo: "Hola, {nombre}." (primer nombre).
- Etiqueta de la tarjeta: "Te toca". En curso: "Entrenamiento en curso".
- Día: "Día {n}" o "Día {n} · {nombre}". "{k} ejercicios" / "1 ejercicio".
- Fila de ejercicio: "{ejercicio} · {series} x {reps}" (`{reps}` es "8" si mínimo y máximo coinciden y "8-12" si no). Resto: "y {k} más" (se muestran hasta 3).
- En curso: "Hiciste {a} de {b} series" / "Hiciste 1 de {b} series" / "Todavía no registraste ninguna serie"; "Empezaste a las {HH:mm}".
- Botones: "Empezá", "Continuar".
- Sin rutina, cargando, sin conexión y errores: los de 3.6. Botones "Volver a revisar", "Reintentar".
- Sincronización, rechazos y cierre de sesión: 0.5, 0.6, 0.7.

### 3.9 Accesibilidad
- **Orden de TalkBack:** título "Hoy" (heading) → "Cerrar sesión" → saludo → estado de sincronización → (banner de series rechazadas, si hay; un solo foco de lectura, sin acciones) → tarjeta del día → "Empezá" / "Continuar" → barra inferior (Hoy, Entrenar).
- Tarjeta (un solo foco, hijos fusionados): "Te toca. Día 2, Espalda. 5 ejercicios: Dominadas, Remo con barra, Jalón al pecho y 2 más." En curso: "Día 1, Pecho y tríceps. Hiciste 3 de 12 series. Empezaste a las 18:32." La tarjeta `Active` ya aporta el estado ("En curso") con su `stateDescription`, así que la descripción no lo repite.
- Botón: `contentDescription` "Empezá el Día 2, Espalda" / "Continuar el Día 1, Pecho y tríceps" (el texto visible va primero).
- Estado de sincronización: se lee como texto ("Todo sincronizado"); `liveRegion` Polite solo cuando cambia a "Error". El banner se anuncia como en `GlassErrorBanner`.
- Barra inferior: "Hoy, pestaña 1 de 2, seleccionada" y "Entrenar, pestaña 2 de 2".
- Estado de espera: el spinner y el texto se anuncian juntos, "Buscando tu rutina" (`liveRegion` Polite, solo en Hoy y Entrenar; el mismo componente en las pantallas del coach no cambia). "Inicializando" no se anuncia: no hay nada en pantalla.
- Mientras `revisando`, el botón conserva su nombre ("Volver a revisar" / "Reintentar") y agrega el estado "cargando", como cualquier `GlassPrimaryButton(loading = true)`.
- **Fuente al 200 % a 320 dp:** saludo y tarjeta se apilan y crecen sin altura fija; con `fontScale >= 1.5` el botón primario pasa **dentro del scroll**, debajo de la tarjeta, para que barra y botón no se coman la pantalla. Las etiquetas de la barra inferior usan `maxLines = 1` (sistema 6.4). **Decidido en la revisión de 10a (D-69):** con `fontScale >= 1,5`, "Cerrar sesión" sale de la barra superior y pasa al final del scroll, como `GlassTextButton`, lejos del pulgar (sin rutina, debajo del botón de "Volver a revisar" / "Reintentar", dentro de la zona que scrollea). Con fuente normal sigue en la barra. A 200 % y 320 dp el botón mide ~230 dp, deja ~44 dp al título "Hoy" (necesita ~77 dp) y la palabra se parte letra por letra; la spec original no cubría la acción de la barra.
- Contraste: texto sobre la tarjeta `Normal` 7,2:1; saludo y fila de sincronización sobre el degradé pelado en `textPrimary` y `textSecondary` (permitidos en cualquier zona, sistema sección 2). Nada depende solo del color: "Te toca" y "Entrenamiento en curso" son texto.

### 3.10 Criterios de aceptación de UX
1. Con la rutina en Room, Hoy se pinta sin red y sin spinner en menos de 2 s desde el arranque en frío (RNF-01).
2. **Del ícono a la primera serie en menos de 4 toques y sin red** (ícono, "Empezá", "Guardar serie": 3). El diálogo de permiso de notificaciones no entra en esa cuenta: lo pide el Cronómetro después de la primera serie (D-90).
3. "Sin rutina" muestra exactamente "Tu coach todavía no te asignó una rutina" y no se trata como error.
4. Reabrir la app con una sesión en curso muestra "Continuar" sin pasos extra y sin perder series.
5. El indicador cubre sincronizado, pendiente, sin conexión y error con **texto**, no solo color.
6. "Empezá" / "Continuar" miden >= 56 dp de alto, ocupan el ancho y están en la mitad inferior.
7. Cerrar sesión siempre pide confirmación y, con pendientes, dice cuántos son y que se envían al volver a entrar.
8. Con una sesión en curso de una versión anterior de la rutina, Hoy muestra igual "Continuar" con los datos de la sesión.
9. Con series rechazadas, Hoy muestra el banner con el conteo por serie y ningún botón.

---

## 4. Pantalla B — Entrenar (elegir el día)

### 4.1 Objetivo
Ver los días de la rutina con sus ejercicios y elegir cuál entrenar. RF-01 paso 1. **10a:** solo la lista, sin botón para empezar. **10b:** "Empezá" en cada día.

### 4.2 Usuario y contexto
Alumno que no quiere el día sugerido (cambió el plan, falta una máquina) o que quiere ver qué trae cada día. Mira y elige en menos de 20 s.

### 4.3 Jerarquía
- **Primario:** la lista de días, con el sugerido marcado.
- **Secundario:** los ejercicios de cada día (series x repeticiones, descanso) y, en 10b, "Empezá".
- **Oculto:** nada. No se colapsa nada tras un gesto: la lista de ejercicios de cada día está siempre a la vista.

### 4.4 Layout

```
┌──────────────────────────────────────────┐
│ Entrenar                                  │  GlassTopBar (destino raíz, sin volver)
├──────────────────────────────────────────┤
│ Tu rutina tiene 3 días.                   │  bodyMedium, textPrimary
│                                            │
│ ┌──────────────────────────────────────┐ │
│ │ Día 1 · Pecho y tríceps               │ │  GlassCard Normal (no clickeable)
│ │ 5 ejercicios                          │ │
│ │ Press de banca plano con barra        │ │  titleSmall
│ │ 4 x 8-12 · descanso 1 min 30 s        │ │  bodySmall, textSecondary
│ │ Aperturas con mancuernas              │ │
│ │ 3 x 12 · descanso 1 min               │ │
│ │ ⋮                                     │ │
│ │ [         Empezá / Continuar         ]│ │  GlassPrimaryButton, día que toca o en curso (10b)
│ │                          [Empezá]     │ │  GlassCompactButton, demás días (10b)
│ └──────────────────────────────────────┘ │
│ ┌──────────────────────────────────────┐ │
│ │ Día 2 · Espalda        [Te toca]      │ │  GlassStatusChip Positive
│ │ ...                                   │ │
│ └──────────────────────────────────────┘ │
├──────────────────────────────────────────┤
│         Hoy          (● Entrenar)         │  GlassBottomNav
└──────────────────────────────────────────┘
```

### 4.5 Componentes
Reutilizados: `GlassScreen` (`scrollable = false` con `LazyColumn`: hay hasta 7 días de hasta 20 ejercicios), `GlassTopBar`, `GlassCard` (`Normal`; `Active` para el día en curso), `GlassStatusChip` (`Positive` "Te toca", `Info` "En curso"), `GlassPrimaryButton` ("Empezá" del día que toca y "Continuar" del día en curso, 10b), `GlassCompactButton` ("Empezá" de los demás días, 10b), `GlassErrorBanner`, `GlassTextButton`, `GlassBottomNav`. Nuevos: ninguno.

**Botón por día (10b):** en la tarjeta del día que toca ("Te toca") y en la del día en curso el botón es un `GlassPrimaryButton` de 56 dp a ancho completo, dentro de la tarjeta, debajo de los ejercicios. En los demás días queda el `GlassCompactButton`, alineado a la derecha. Si hay una sesión en curso y el día que toca es otro, ese día tiene su "Empezá" compacto y deshabilitado (el principal es el "Continuar" del día en curso): nunca hay dos botones principales a la vez, ni uno principal bloqueado por otra sesión.

La tarjeta de día **no es clickeable**: empezar es un botón explícito (10b). Así un toque en la lista nunca crea una sesión sin querer: una sesión creada no se puede borrar (D-44) y cuenta para el tope de 20 por día.

### 4.6 Estados
- **Cargando, sin rutina, sin conexión (sin rutina en Room) y error de descarga:** los mismos textos, acciones y reglas que Hoy (3.6). Con la rutina en Room se pinta al instante.
- **Contenido:** lista de días como en el layout. El día sugerido lleva el chip "Te toca".
- **Sin conexión con rutina en Room:** contenido normal, sin banner.
- **Sesión en curso (10b):** el día en curso usa `Active` con el chip "En curso" y su botón dice "Continuar". En los demás días **"Empezá" queda deshabilitado** y arriba de la lista se lee "Terminá o finalizá tu entrenamiento en curso para empezar otro." (hay una sola sesión en curso por vez). **Un día se marca "En curso" solo si `versionRutina` de la sesión es igual a `version` de la rutina vigente y coincide la posición del día (`diaOrden`).** Si la versión difiere (el coach publicó una nueva), **ningún día se marca** y todos los "Empezá" quedan deshabilitados con el mismo aviso: la sesión se retoma desde Hoy ("Continuar"), que sigue mostrándola (3.6).
- **Sincronización:** no se muestra acá (0.5). Las series rechazadas se ven en Hoy (banner) y en Sesión (marca por serie).
- **Pendiente de sincronizar:** no aplica (es lectura).

### 4.7 Interacciones
- Elegir un día (10b): "Empezá" = 1 toque → Registrar serie del primer ejercicio. Desde la app abierta en Hoy son 2 toques (pestaña + "Empezá").
- Sin gestos ocultos; sin ordenar ni reordenar días (los define el coach).
- Háptica y sonido: ninguno.

### 4.8 Textos
- Título: "Entrenar". Subtítulo: "Tu rutina tiene {n} días." / "Tu rutina tiene 1 día."
- Día: "Día {n}" o "Día {n} · {nombre}"; "{k} ejercicios" / "1 ejercicio".
- Ejercicio: nombre; debajo "{series} x {reps} · descanso {descanso}". `{descanso}` con el formato de `rutinas.md` 6.8: "1 min 30 s", "2 min", "45 s" y, para 0, "sin descanso" ("4 x 10 · sin descanso").
- Chips: "Te toca", "En curso". Botones (10b): "Empezá", "Continuar".
- Aviso con sesión en curso: "Terminá o finalizá tu entrenamiento en curso para empezar otro."
- Sin rutina y errores: los de 3.6.

### 4.9 Accesibilidad
- **Orden de TalkBack:** título "Entrenar" (heading) → subtítulo → cada día (tarjeta) → barra inferior. Dentro de la tarjeta: nombre del día → ejercicios → "Empezá" (10b).
- Tarjeta de día (grupo, hijos fusionados salvo el botón): "Día 2, Espalda, te toca. 5 ejercicios. Dominadas, 4 series de 6 a 8 repeticiones, descanso 1 minuto 30 segundos. Remo con barra, …". Con repeticiones fijas: "4 series de 8 repeticiones". El día en curso no dice "en curso" en la descripción: lo aporta el `stateDescription` "En curso" de la tarjeta `Active`, para que no se lea dos veces.
- Botón (10b): `contentDescription` "Empezá el Día 2, Espalda" / "Continuar el Día 1, Pecho y tríceps"; deshabilitado: `stateDescription` "No disponible: tenés un entrenamiento en curso". El del día que toca y el del día en curso son `GlassPrimaryButton` (56 dp, ancho completo); los demás, compactos (36 dp visuales, 48 dp de área).
- Barra inferior: "Entrenar, pestaña 2 de 2, seleccionada".
- **Fuente al 200 % a 320 dp:** nombre y chip se apilan (`FlowRow`); nombres de ejercicio sin `maxLines`; sin alturas fijas; el botón va en su propia fila (el principal, a ancho completo).
- Contraste: texto sobre `GlassCard Normal` en `textPrimary`/`textSecondary` (7,2:1); chips según el sistema.

### 4.10 Criterios de aceptación de UX
1. Entrenar muestra todos los días de la rutina vigente con todos sus ejercicios, sin gesto para abrirlos.
2. El día sugerido es el mismo que muestra Hoy y se distingue por **texto** ("Te toca").
3. En 10a no hay ningún botón de empezar; en 10b "Empezá" crea la sesión en 1 toque.
4. Tocar el cuerpo de una tarjeta no inicia nada.
5. Con una sesión en curso solo se puede "Continuar" esa; el resto está deshabilitado y lo explica. Si la sesión es de otra versión de la rutina, ningún día queda marcado "En curso", ningún "Empezá" está habilitado y se lee el mismo aviso.
6. Funciona sin red con la rutina en Room; "sin rutina" usa el texto de D-40.
7. Todo botón >= 48 dp; nada se corta con fuente 200 % a 320 dp.
8. (10b) El día que toca y el día en curso tienen un botón principal de >= 56 dp a ancho completo dentro de la tarjeta; los demás días, uno compacto.

---

## 5. Pantalla C — Sesión (ejercicios del día)

### 5.1 Objetivo
Mostrar qué toca hacer en el día, qué falta y qué se hizo, y abrir el registro de la próxima serie. RF-01 pasos 2 y 3. **Parte 10b.**

### 5.2 Usuario y contexto
Alumno de pie, entre series o parado frente a la máquina. Mira de reojo, a veces con la mano mojada. Entra y sale de esta pantalla muchas veces por entrenamiento.

### 5.3 Jerarquía
- **Primario:** el ejercicio actual (la tarjeta `Active`) y el botón "Registrar serie {k}" al pie, en la zona del pulgar.
- **Secundario:** el resto de los ejercicios (completos y pendientes), la carga de la última vez y la carga sugerida, las series ya hechas.
- **Al final del scroll, lejos del pulgar:** "Finalizar entrenamiento" (rara vez se usa y no se debe tocar sin querer).
- **Lugar reservado para 10d (D-37):** cada tarjeta de ejercicio deja libre una **fila de acciones al pie** (hoy vacía) donde irá "Cambiar ejercicio", y al final de la lista queda libre el lugar de "Agregar un ejercicio". **No se dibuja nada ni se deja un botón sin acción.** (La 10d, sección 13, ocupa esos dos lugares.)
- **Ejercicio actual:** el primero, en orden de rutina, que todavía tiene series sin completar. El alumno puede tocar **cualquier** tarjeta para registrar ahí (equipo ocupado) sin reordenar nada.

### 5.4 Layout

```
┌──────────────────────────────────────────┐
│ ←   Día 1 · Pecho y tríceps               │  GlassTopBar, gradiente Training
├──────────────────────────────────────────┤
│ ┌──────────────────────────────────────┐ │
│ │ Descanso  01:12                      ›│ │  GlassCard Small clickeable, FIJA sobre la lista, mientras exista el descanso (7.7)
│ └──────────────────────────────────────┘ │
│ Sin conexión. Todo se guarda en tu celular│  bodySmall (solo sin red, 0.5)
│ ┌─ Active ─────────────────────────────┐ │
│ │ 1. Press de banca plano con barra     │ │  titleSmall
│ │ [En curso]            2 de 4 series   │ │  GlassStatusChip Info + texto
│ │ 8-12 repeticiones · descanso 1 min 30 s│ │  bodyMedium
│ │ Última vez: 60 kg × 10                │ │  bodyMedium (o "Todavía no lo hiciste")
│ │ Carga sugerida: 60 kg                 │ │  bodySmall, solo si el coach la cargó
│ │ Nota: Pausa de un segundo abajo       │ │  bodySmall, solo si hay nota
│ │ Serie 1 · 60 kg × 10 · RIR 2          │ │  filas de lo registrado
│ │ Serie 2 · 60 kg × 9 · Sin enviar      │ │
│ │ (fila de acciones, vacía hasta 10d)   │ │
│ └──────────────────────────────────────┘ │
│ ┌─ Pending ────────────────────────────┐ │
│ │ 2. Aperturas con mancuernas           │ │
│ │ [Pendiente]           0 de 3 series   │ │  GlassStatusChip Neutral
│ │ 12 repeticiones · descanso 1 min      │ │
│ │ Última vez: 14 kg × 12                │ │
│ └──────────────────────────────────────┘ │
│ ┌─ Completed ──────────────────────────┐ │
│ │ 3. Fondos en banco                    │ │
│ │ [✓ Completo]          3 de 3 series   │ │  GlassStatusChip Positive + ic_check
│ └──────────────────────────────────────┘ │
│        ⋮                                  │
│ [Finalizar entrenamiento]                 │  GlassTextButton (final del scroll)
├──────────────────────────────────────────┤
│ [       Registrar serie 3        ]       │  GlassPrimaryButton (pie, fijo)
└──────────────────────────────────────────┘
```

**Tarjeta de descanso (10c, D-95):** `GlassCard` `Small` (48 dp de alto mínimo) **fija sobre la lista**, fuera del `LazyColumn` (no se va con el scroll), antes del aviso de sin conexión. "Descanso" a la izquierda, "{mm:ss}" en lima y un chevron decorativo a la derecha; un toque abre el Cronómetro. Se actualiza una vez por segundo. **Al llegar a 00:00 no desaparece:** pasa a "Listo, seguí con la serie {k}" (el mismo {k} que el "Siguiente" del Cronómetro, 7.8) y se queda ahí, con el mismo alto (sin saltos de layout), hasta que se registre esa serie o se omita el descanso. TalkBack la lee como "Descanso, quedan unos 1 minuto 20 segundos. Volver al cronómetro, botón.": el tiempo cambia solo por decenas de segundos, con 10 s o menos dice "10 segundos o menos" y el valor exacto se pide con la acción "Escuchar el tiempo exacto" (7.9). Terminada: "Descanso terminado, seguí con la serie 3. Volver al cronómetro, botón." Sin región viva.

Cuando no queda ninguna serie por hacer, el botón del pie pasa a **"Finalizar entrenamiento"** y el "Finalizar entrenamiento" del final del scroll desaparece (queda una sola vía).

Después de guardar una serie, el `Snackbar` "Serie guardada · Deshacer" se apoya **encima del botón del pie, sin taparlo** (5.7):

```
│ ┌─ Completed ──────────────────────────┐ │
│ │ ...                                   │ │
│ └──────────────────────────────────────┘ │
│ ┌──────────────────────────────────────┐ │
│ │ Serie guardada            [Deshacer] │ │  Snackbar (M3), 10 s
│ └──────────────────────────────────────┘ │
├──────────────────────────────────────────┤
│ [       Registrar serie 4        ]       │  GlassPrimaryButton (pie, fijo)
└──────────────────────────────────────────┘
```

### 5.5 Componentes
Reutilizados: `GlassScreen` (`Training`; `scrollable = false` + `LazyColumn`, con el botón del pie como `bottomBar`), `GlassTopBar`, `GlassCard` (`Active`, `Pending`, `Completed`: el sistema ya los pensó para esto), `GlassStatusChip`, `GlassPrimaryButton`, `GlassTextButton`, `GlassDialog` y el `Snackbar` de M3 (ya usado en Hoy) para "Deshacer". Nuevos: ninguno. El `Snackbar` toma sus colores del `colorScheme` y su acción mide >= 48 dp; `android-ui` verifica el contraste de texto y acción con el `ContrastTest` (>= 4,5:1).

Cada serie registrada es una línea de texto: "Serie {k} · {peso} kg × {reps}" + " · RIR {r}" si lo cargó + marca de sincronización: " · Sin enviar" (pendiente más de 5 s) o " · No se pudo enviar" (con `ic_alert`, rechazo definitivo). Una serie sincronizada no lleva marca.

### 5.6 Estados
- **Cargando:** se lee de Room, es instantáneo. Si tarda, spinner "Abriendo tu entrenamiento…".
- **Contenido:** como en el layout. Tarjeta `Active` en el actual, `Completed` en los completos (todas sus series hechas), `Pending` en el resto. Una tarjeta con series hechas pero incompletas es `Active` si es la actual y `Pending` si no, **siempre con las series registradas visibles**.
- **Vacío:** no aplica; un día siempre tiene al menos un ejercicio (RF-02).
- **Error:** si faltara la copia del día de la sesión (no debería pasar, ver 10), título "No pudimos abrir este entrenamiento" y `GlassTextButton` "Volver a Hoy".
- **Sin conexión:** una línea `bodySmall` "Sin conexión. Todo se guarda en tu celular." arriba de la lista. No bloquea, no es banner de error.
- **Pendiente de sincronizar:** marca por serie (arriba). La fila completa vive solo en Hoy.
- **Descanso corriendo (10c):** tarjeta chica clickeable arriba, ver 5.4 y 7.7. En 10b no existe.
- **Serie recién guardada (10b):** `Snackbar` "Serie guardada" con "Deshacer" durante 10 s (5.7). La serie ya aparece en su tarjeta, con el progreso actualizado y sin marca de sincronización mientras dure la ventana (0.5).
- **Series extra:** si un ejercicio ya cumplió su objetivo y el alumno toca la tarjeta, Registrar serie abre con "Serie 5 (extra)".
- **Finalizar:** con series sin hacer, `GlassDialog` "¿Finalizar el entrenamiento?"; sin ninguna serie registrada, el cuerpo cambia (5.8). Con todo hecho, no pregunta.

### 5.7 Interacciones
- **Registrar la próxima serie:** "Registrar serie {k}" = 1 toque → Registrar serie. Tocar una tarjeta = 1 toque → Registrar serie de ese ejercicio.
- **Deshacer la última serie (decisión del usuario, D-77 y D-79).** Al tocar "Guardar serie" en Registrar serie se vuelve a Sesión y aparece un `Snackbar` "Serie guardada" con la acción "Deshacer", visible **10 s**.
  - **Con un toque en "Deshacer"** la serie desaparece de la lista (se borra del celular y de la cola en una sola transacción), el progreso baja ("2 de 4 series" pasa a "1 de 4 series"), la tarjeta vuelve al estado que le corresponde y el `Snackbar` se cierra. La **precarga** de la próxima serie vuelve al valor anterior: como si la serie nunca se hubiera guardado (6.3: la serie anterior de la sesión o, si era la primera, la de la última vez, la carga sugerida o vacío). El número de serie también se reutiliza ("Serie 2" otra vez).
  - **Varias series seguidas:** cada "Guardar serie" **reemplaza** el `Snackbar` por uno nuevo y **solo se puede deshacer la última**. Deshacer una anterior desordenaría las series (el orden de cada una es el siguiente al máximo) y la próxima chocaría con un orden repetido. La anterior queda guardada; ya no ofrece "Deshacer".
  - **Si ya no se puede** (se tocó cuando la serie ya estaba saliendo, o el sistema alargó el `Snackbar` más de la ventana, o el reloj del celular se corrió): no se borra nada y un `Snackbar` corto, sin acción, dice "Ya no se puede deshacer esta serie."
  - **Con cronómetro (10c, decisión del usuario, D-86):** si "Guardar serie" abre el Cronómetro, **el aviso lo ofrece el Cronómetro** (7.7) y Sesión **no** lo vuelve a mostrar al volver, aunque falten segundos: una oferta que vencería a la mitad no sirve. Esta pantalla ofrece "Deshacer" solo cuando se llega desde Registrar serie **sin** cronómetro (descanso de 0 s o última serie del día).
  - **Si se sale de Sesión** (abrir Registrar serie, atrás a Hoy) el `Snackbar` se descarta y la serie ya no se puede deshacer desde la pantalla, aunque falten segundos: el "Deshacer" siempre es de la serie que se acaba de guardar y de la pantalla donde se la ve.
  - **Costo aceptado:** la cola retiene la serie 10 s y suma 1 s de margen, así que **una serie puede tardar hasta 11 s más en llegar al backend** (D-77). Finalizar el entrenamiento espera detrás de ella (la cola respeta el orden), así que "Guardado y enviado." en Resumen puede tardar esos segundos más.
  - **Toques:** "Deshacer" es **opcional y posterior** a la tarea: no cuenta en el "Registrar serie ≤ 3 toques" (Sesión → Registrar serie (1) + cambio (0 o 1) + "Guardar serie" (1)) ni en los 3 del ícono a la primera serie.
- **Finalizar:** 1 toque (y 1 más en el diálogo si faltan series) → Resumen.
- Atrás o la flecha: vuelve a Hoy sin finalizar.
- Sin gestos ocultos (el `Snackbar` no se descarta deslizando: se va solo o con "Deshacer"). Háptica: una vibración leve al deshacer (la de "+30 s", 7.7); la de "Guardar serie" ya sonó en Registrar serie. Sonido: ninguno. Pantalla siempre encendida.
- Una sesión finalizada no admite series nuevas (D-44): después de "Finalizar" no hay forma de sumar más.

### 5.8 Textos
- Título: "Día {n}" o "Día {n} · {nombre}".
- Tarjeta: "{i}. {ejercicio}". Progreso: "{a} de {b} series" (con a = 1: "1 de {b} series").
- Línea de parámetros: "{reps} repeticiones · descanso {descanso}" (`{reps}` es "8" o "8-12").
- Última vez: "Última vez: {peso} kg × {reps}" (la primera serie de la última sesión en que hizo ese ejercicio; peso con coma decimal, "62,5"). Sin historial: "Todavía no lo hiciste". Carga sugerida: "Carga sugerida: {peso} kg" (solo si el coach la cargó). Nota: "Nota: {texto}".
- Chips: "En curso", "Pendiente", "Completo".
- Filas de series: "Serie {k} · {peso} kg × {reps}" + " · RIR {r}" + " · Sin enviar" / " · No se pudo enviar".
- Botones: "Registrar serie {k}", "Finalizar entrenamiento".
- `Snackbar` de deshacer: "Serie guardada", acción "Deshacer". Si ya no se puede: "Ya no se puede deshacer esta serie." (sin acción).
- Sin conexión: "Sin conexión. Todo se guarda en tu celular."
- Diálogo de finalizar — título: "¿Finalizar el entrenamiento?". Cuerpo con series hechas: "Te faltan {n} series de las que planificó tu coach. Si finalizás ahora, no vas a poder sumar más series a este entrenamiento." Sin ninguna: "Todavía no registraste ninguna serie. Si finalizás ahora, no vas a poder sumar series a este entrenamiento." Botones: "Seguir entrenando" (`GlassTextButton` `Accent`, foco inicial) y "Finalizar" (`GlassTextButton` `Default`).
- Error: "No pudimos abrir este entrenamiento". Botón: "Volver a Hoy".

### 5.9 Accesibilidad
- **Orden de TalkBack:** título (heading) → volver → (descanso, si corre) → (aviso sin conexión) → cada ejercicio en orden de rutina → "Finalizar entrenamiento" → botón del pie. Al abrir la pantalla por primera vez la lista va al ejercicio actual y el foco va ahí; al volver de Registrar serie la lista no se mueve, salvo que haya una serie para deshacer (ver "Deshacer, foco y TalkBack").
- Tarjeta (hijos fusionados, rol botón): "Press de banca plano con barra, ejercicio 1, en curso. 2 de 4 series. 8 a 12 repeticiones, descanso 1 minuto 30 segundos. Última vez: 60 kilos por 10. Carga sugerida 60 kilos. Con nota: Pausa de un segundo abajo. Serie 1, 60 kilos por 10, RIR 2. Serie 2, 60 kilos por 9, sin enviar. Botón." El estado lo aporta `GlassCard` (`stateDescription`: "En curso", "Completada", "Pendiente") más el chip.
- Botón del pie: `contentDescription` "Registrar serie 3 de Press de banca plano con barra".
- "No se pudo enviar" se lee con su ícono de aviso fusionado al texto.
- **Deshacer, foco y TalkBack:** al volver de Registrar serie la lista hace scroll a la tarjeta del ejercicio donde se guardó la serie y el foco queda en ella (no salta al `Snackbar`, para no sacar al alumno de donde estaba); se hace una sola vez por serie guardada, también si la pantalla se recrea. El `Snackbar` se anuncia con `liveRegion` Polite: "Serie guardada". La acción se llama **"Deshacer serie {k} de {ejercicio}"** (por ejemplo "Deshacer serie 3 de Press de banca plano con barra"): el texto visible va primero. Mientras dura la ventana, esa misma acción se ofrece también como acción personalizada de TalkBack en la tarjeta del ejercicio, para no tener que recorrer toda la lista hasta el `Snackbar` (el sistema alarga el tiempo del `Snackbar` con TalkBack; si pasó la ventana, vale "Ya no se puede deshacer esta serie."). Al deshacer se anuncia Polite "Serie {k} deshecha". Al reemplazarse el `Snackbar` por el de la serie siguiente, la acción anterior desaparece.
- **Fuente al 200 % a 320 dp:** estado y progreso se apilan (`FlowRow`); filas de series con varias líneas; el botón del pie queda fijo (no hay barra inferior en esta pantalla) y el contenido scrollea encima. Sin alturas fijas ni `maxLines`.
- Contraste: `Training` es más oscuro que `Default`, así que `textSecondary` y lima lo cumplen (~5,5:1 y ~6,5:1, a mano); `textTertiary` no se usa fuera de tarjetas.

### 5.10 Criterios de aceptación de UX
1. Cada ejercicio muestra de un vistazo las series objetivo, el rango de repeticiones, el descanso y la **carga de la última vez** (o "Todavía no lo hiciste").
2. El ejercicio actual se distingue por texto ("En curso") y por la tarjeta `Active`, no solo por color.
3. Desde Sesión, registrar la próxima serie lleva 2 toques ("Registrar serie {k}" + "Guardar serie").
4. Se puede registrar en cualquier ejercicio sin respetar el orden.
5. "Finalizar entrenamiento" está lejos del pulgar y pide confirmación si faltan series.
6. Una serie sin sincronizar o rechazada lo dice por texto en su fila.
7. Atrás no finaliza ni pierde series; reabrir la app deja la sesión en curso.
8. La pantalla deja una fila libre al pie de cada ejercicio y al final de la lista para 10d, sin elementos huérfanos.
9. Con fuente 200 % a 320 dp, nada se corta ni se superpone; el botón del pie nunca queda tapado.
10. Al guardar una serie se vuelve a Sesión con "Serie guardada" y "Deshacer" durante 10 s; un toque en "Deshacer" borra la serie de la lista y devuelve la precarga al valor anterior; con varias series seguidas solo se puede deshacer la última; fuera de la ventana dice "Ya no se puede deshacer esta serie." y no borra nada.
11. El `Snackbar` no tapa el botón del pie ni queda bajo el teclado, y su acción mide >= 48 dp.

---

## 6. Pantalla D — Registrar serie

### 6.1 Objetivo
Cargar peso, repeticiones y, si el ejercicio lo pide, RIR de una serie, y guardarla al instante, sin red. RF-01 pasos 4 y 5. **Parte 10b.**

### 6.2 Usuario y contexto
De pie, con una mano, con el pulgar y la pantalla transpirada, acaba de terminar la serie. Tiene unos segundos y no quiere tipear. Tiene que poder guardar sin mirar demasiado.

### 6.3 Jerarquía
- **Primario:** "Guardar serie" (pie, 56 dp, a ancho completo) y los valores de peso y repeticiones (grandes, en la mitad inferior).
- **Secundario:** RIR (solo si el ejercicio lo pide), la nota del coach, la última vez.
- **Contexto arriba:** qué ejercicio y qué serie es.
- **Valores precargados** (la clave de los 2 toques), por orden de prioridad:
  - **Peso:** el de la serie anterior de este ejercicio en esta sesión → el de la serie del mismo número la última vez (si no, la última de esa sesión) → la carga sugerida del coach → **vacío**.
  - **Repeticiones:** las de la serie anterior de este ejercicio en esta sesión → las de la misma serie la última vez → el mínimo del rango (nunca el máximo: no se registra de más sin querer).
  - **RIR:** el de la serie anterior de esta sesión si existe; si no, sin elegir.
- **El peso nunca arranca en 0 por defecto.** Vacío no es 0: 0 es válido (peso corporal) pero tiene que ser una decisión del alumno. Sin valor previo, el campo de peso **toma el foco con el teclado numérico abierto** y "Guardar serie" queda deshabilitado hasta cargarlo.

### 6.4 Layout

```
┌──────────────────────────────────────────┐
│ ✕   Press de banca plano con barra        │  GlassTopBar (cerrar, ic_close; hasta 2 líneas)
├──────────────────────────────────────────┤
│ Serie 3 de 4                              │  headlineSmall
│ Objetivo: 8-12 repeticiones               │  bodyMedium
│ Última vez: 60 kg × 10                    │  bodyMedium, textSecondary
│ Nota: Pausa de un segundo abajo           │  bodySmall (si hay)
│                                            │
│ ┌──────────────────────────────────────┐ │  GlassCard Normal
│ │ Peso (kg)                             │ │
│ │ [            60          kg ]         │ │  GlassNumericField (NumeralLarge)
│ │ [ − ]        60 kg        [ + ]       │ │  GlassStepper, paso 2,5
│ │ Repeticiones                          │ │
│ │ [             9              ]        │ │  GlassNumericField (Number)
│ │ [ − ]         9           [ + ]       │ │  GlassStepper, paso 1
│ │ RIR                                   │ │  solo si pideRir
│ │ (0)(1)(2)(3)(4)(5)                    │ │  GlassSelectionChip, selección única
│ └──────────────────────────────────────┘ │
│ [         Guardar serie          ]       │  GlassPrimaryButton (pie, fijo, sobre el teclado)
└──────────────────────────────────────────┘
```

### 6.5 Componentes
Reutilizados: `GlassScreen` (`Training`), `GlassTopBar`, `GlassCard`, `GlassNumericField` (peso `KeyboardType.Decimal`, repeticiones `Number`, `onCard = true`), `GlassStepper` (`Box`; peso paso 2,5, 0 a 999,99; repeticiones paso 1, 1 a 100), `GlassSelectionChip` (`multiple = false`, `selectableGroup`), `GlassPrimaryButton`, `GlassErrorBanner`. Nuevos: ninguno.

Es una **pantalla completa** y no una hoja: no hay un componente de hoja en el sistema, tiene su propio destino y su propio atrás, y el teclado numérico no pelea con un contenedor flotante. Para el pulgar, lo que se toca (steppers, RIR, "Guardar serie") está en la mitad inferior; arriba solo hay contexto de lectura.

### 6.6 Estados
- **Cargando:** no aplica; todo viene de Room.
- **Contenido:** valores precargados (6.3).
- **Sin valor previo:** peso vacío con foco y teclado; "Guardar serie" deshabilitado con la ayuda "Cargá el peso para guardar. Si entrenás con tu propio peso, poné 0."
- **Error de validación** (solo al tipear; los steppers no dejan salir de rango): peso fuera de 0 a 999,99 o con más de 2 decimales → `errorMessage` del campo "Ingresá un peso de 0 a 999,99 kg, con hasta 2 decimales."; repeticiones fuera de 1 a 100 o vacías → "Ingresá entre 1 y 100 repeticiones." "Guardar serie" queda deshabilitado mientras haya error y el mensaje lo explica.
- **RIR:** visible solo si `pideRir`. Es **no bloqueante**: se puede guardar sin elegirlo (queda `null`, "sin RIR"). Bloquear al alumno en el gimnasio por un dato opcional es peor que perderlo.
- **Sin conexión / pendiente de sincronizar:** no cambian esta pantalla; al guardar se escribe en Room y en la outbox en una sola transacción y se sigue, haya o no red.
- **Guardando:** no hay spinner (la escritura local tarda < 100 ms, RNF-02); el botón ignora un segundo toque mientras la transacción corre, para no duplicar la serie. Al terminar vuelve a Sesión (6.7).
- **Error al escribir en Room** (disco lleno, caso raro): `GlassErrorBanner` "No pudimos guardar la serie en tu celular. Probá de nuevo." Los valores no se pierden.
- **Descartar:** la X o atrás con valores cambiados no pide confirmación (se perdieron unos toques, no un trabajo); vuelve sin guardar.

### 6.7 Interacciones
- **Caso típico, 2 toques:** abrir Registrar serie (desde Cronómetro o Sesión) + "Guardar serie". Con un cambio (un paso del stepper, o tocar el campo y tipear, o un RIR): **3 toques**.
- **"Registrar una serie lleva ≤ 3 toques."** Con valores precargados y un cambio, siempre. Si cambian peso **y** RIR a la vez, son 4: es el único caso fuera del criterio; el RIR de la serie anterior se precarga justamente para que casi nunca ocurra (ver 11).
- Steppers: 1 toque = 1 paso; mantener presionado repite (a los 500 ms, unas 8 por segundo) con háptica en cada paso, como en el sistema. Peso: de a 2,5 kg.
- Campo: al tomar el foco selecciona todo el valor; el botón del pie queda **sobre el teclado** (`imePadding`). `ImeAction.Next` pasa del peso a las repeticiones y `Done` cierra el teclado.
- **"Guardar serie":** escribe en Room + outbox en la misma transacción con un UUID v4 generado en el dispositivo, **háptica de confirmación**, y **en 10b vuelve siempre a Sesión**, donde aparece el `Snackbar` "Serie guardada" con "Deshacer" (5.7). Desde la 10c abre el Cronómetro (o vuelve a Sesión si no hay descanso o era la última serie).
- **Deshacer no suma toques:** es posterior y opcional (5.7). Registrar una serie sigue en ≤ 3 toques.
- Sonido: ninguno.

### 6.8 Textos
- Título: nombre del ejercicio. Cerrar: `contentDescription` "Cerrar sin guardar".
- "Serie {k} de {n}" / "Serie {k} (extra)".
- "Objetivo: {reps} repeticiones" (`{reps}` "8" o "8-12"). "Última vez: {peso} kg × {reps}" o "Todavía no lo hiciste". "Nota: {texto}".
- Etiquetas: "Peso (kg)", "Repeticiones", "RIR". Ayuda del RIR: "Repeticiones que te quedaron antes de llegar al fallo."
- Steppers: peso "Restar 2,5 kilos" / "Sumar 2,5 kilos"; repeticiones "Restar 1 repetición" / "Sumar 1 repetición".
- Botón: "Guardar serie".
- Ayuda con peso vacío: "Cargá el peso para guardar. Si entrenás con tu propio peso, poné 0."
- Errores: "Ingresá un peso de 0 a 999,99 kg, con hasta 2 decimales." / "Ingresá entre 1 y 100 repeticiones." / "No pudimos guardar la serie en tu celular. Probá de nuevo."

### 6.9 Accesibilidad
- **Orden de TalkBack:** título (heading) → cerrar → serie → objetivo → última vez → nota → peso (campo, stepper) → repeticiones (campo, stepper) → RIR (grupo) → "Guardar serie". Con peso vacío, el foco inicial va al campo de peso.
- Campos: "Peso en kilos" y "Repeticiones", con el valor; errores con `error()`. Steppers: "Restar 2,5 kilos / Sumar 2,5 kilos", valor "60 kilos"; "Restar 1 repetición / Sumar 1 repetición", valor "9 repeticiones"; acciones `increment` y `decrement` expuestas. El campo de peso se nombra con `contentDescription` "Peso en kilos" (la etiqueta visible "Peso (kg)" no se lee aparte) y el valor se sigue leyendo. **Desde vacío:** el stepper de repeticiones dice "Sin repeticiones" y su "+" carga el mínimo del rango (1 si el rango empieza en 1), con el "−" deshabilitado; el de peso dice "Sin peso", con el "−" deshabilitado y el "+" carga 2,5.
- RIR: cada chip "RIR 2, seleccionado, 3 de 6" (selección única), con `collectionInfo` en el grupo (6 elementos) y `collectionItemInfo` en cada chip.
- Botón: "Guardar serie {k} de {ejercicio}" cuando el nombre desambigua; deshabilitado explica el motivo con `stateDescription`.
- Al guardar la pantalla se cierra, así que el anuncio lo hace Sesión con el `Snackbar` "Serie guardada" (Polite, 5.9).
- **Fuente al 200 % a 320 dp:** el contexto de arriba se apila y el contenido scrollea; cada bloque (etiqueta + campo + stepper) se apila; los seis chips de RIR pasan a dos filas (`FlowRow`: 6 x 48 + 5 x 8 = 328 dp no entra en 280 dp útiles); el botón del pie es fijo. El stepper `Box` (52 + valor + 52 dp) entra a 320 dp. **Nombre del ejercicio:** la barra superior admite dos renglones y a 200 % lo corta, así que con fuente >= 150 % el nombre completo se repite como `titleMedium`, sin `maxLines`, arriba de "Serie k de n" (la copia es `invisibleToUser`: TalkBack lo lee una sola vez, en el título). **Cifras largas:** el número del campo y el del stepper no crecen más que 1,3x ("142,5" y "999,99" entran en una línea) y, con fuente >= 150 %, el stepper de peso no lleva "kg": la etiqueta del campo ya lo dice.
- Contraste: etiquetas `textSecondary` sobre `GlassCard Normal` (7,2:1); el borde del campo, del sistema.

### 6.10 Criterios de aceptación de UX
1. **Registrar una serie lleva ≤ 3 toques** (precargado + un cambio) y 2 sin cambios.
2. Del ícono a la primera serie guardada: 3 toques, sin red.
3. El peso jamás se guarda en 0 por defecto; vacío exige cargarlo.
4. El RIR aparece solo si el ejercicio lo pide y no bloquea el guardado.
5. "Guardar serie" funciona sin red, no espera nada y no duplica la serie con un doble toque.
6. Los controles que se tocan están en la mitad inferior; todo mide >= 48 dp y el botón >= 56 dp.
7. Con fuente 200 % a 320 dp nada se corta; el botón sigue visible sobre el teclado.

---

## 7. Pantalla E — Cronómetro de descanso (parte 10c)

**Entera en la 10c** (decisión del usuario): la pantalla, sus estados y el mecanismo (D-82 a D-85, cierra D-06) se construyen juntos. **En 10b no existe**: "Guardar serie" vuelve siempre a Sesión (6.7), y tampoco está la tarjeta de descanso de Sesión (5.4). Todo lo que sigue describe la 10c.

### 7.1 Objetivo
Decirle al alumno cuánto le queda de descanso y qué viene después, sin que tenga que pensar. RF-01 paso 5. Lo visual y los estados están acá; cómo corre con la pantalla bloqueada y cómo avisa en segundo plano lo resuelve el instante absoluto de fin en Room más una alarma del sistema y una notificación (D-82 a D-85).

### 7.2 Usuario y contexto
Entre series, con 60 a 180 s, de pie, mirando de reojo a un metro de distancia, con ruido. El número tiene que leerse sin acercarse.

### 7.3 Jerarquía
- **Primario:** el tiempo restante, en el tamaño más grande del sistema (`NumeralDisplay`, 72 sp).
- **Secundario:** qué sigue, "+30 s" y "Omitir descanso".
- **Pie (pulgar):** "Registrar serie {k}", siempre disponible: el alumno que está listo antes no espera.
- **Oculto:** nada.

### 7.4 Layout

```
┌──────────────────────────────────────────┐
│ Descanso                                  │  GlassTopBar (sin flecha; atrás del sistema, ver 7.7)
├──────────────────────────────────────────┤
│ Serie 2 registrada                        │  titleMedium
│ Press de banca · 60 kg × 9 · RIR 2        │  bodyMedium, textSecondary
│                                            │
│                Descansá                   │  titleLarge
│                 01:12                     │  GlassNumeralDisplay (72 sp)
│  ▬▬▬▬▬▬▬▬▬▬▬▬░░░░░░░░                    │  GlassProgressBar
│       Descanso total: 1 min 30 s          │  bodySmall
│                                            │
│ Activá los avisos en Ajustes para...      │  bodySmall, solo si rechazó las notificaciones (7.7)
│ Con la pantalla bloqueada, el aviso puede  │  bodySmall + acción "Activar aviso puntual",
│ demorarse.  [Activar aviso puntual]        │  solo sin alarma exacta (7.7)
│ Siguiente: Serie 3 de 4                   │  bodyMedium
│ Press de banca plano con barra            │
│                                            │
│ [   + 30 s   ]  [ Omitir descanso ]      │  GlassCompactButton x2 (fila de 48+, 12 dp entre áreas)
│ [       Registrar serie 3        ]       │  GlassPrimaryButton (pie)
└──────────────────────────────────────────┘
```
**Fuente grande (D-93):** con `fontScale >= 1,5` "+30 s" y "Omitir descanso" pasan al **final del scroll del cuerpo** (después de "Siguiente" y de los avisos) y el pie queda solo con "Registrar serie {k}" y, mientras dure, el aviso "Serie guardada · Deshacer". Precedente: D-69 y §3.9. Hay un preview a 320 × 568 dp con 200 % y el aviso a la vista.

### 7.5 Componentes
Reutilizados: `GlassScreen` (`Training`), `GlassTopBar`, `GlassNumeralDisplay`, `GlassProgressBar`, `GlassCompactButton`, `GlassPrimaryButton`. Nuevos: ninguno. Los botones compactos tienen 36 dp visuales y 48 dp de área, con 12 dp entre áreas; en la fila se reparten el ancho (`weight(1f)`) para que el área real sea grande.

### 7.6 Estados
Es una máquina de estados; la pantalla no usa red.

| Estado | Condición | Número | Texto de estado | Controles |
|---|---|---|---|---|
| **Corriendo** | queda más de 10 s | `textPrimary` | "Descansá" | "+30 s", "Omitir descanso", "Registrar serie {k}" |
| **Por terminar** | quedan 10 s o menos | lima (`primary`) | "Ya casi" | igual que corriendo |
| **Terminado** | llegó a 00:00 | "00:00", lima | "Listo, seguí con la serie {k}" | "+30 s" y "Registrar serie {k}" (desaparece "Omitir descanso") |
| **Omitido** | tocó "Omitir descanso" | — | — | la pantalla se cierra y vuelve a Sesión |
| **+30 s** | tocó "+30 s" en cualquier estado | suma 30 s al restante y al total de la barra; si estaba terminado, vuelve a "Corriendo" | — | — |

- **No depende del color:** "Por terminar" y "Terminado" cambian además el texto de estado; la barra de progreso se acerca al final.
- **Tope:** el restante no pasa de 10:00 (el máximo de descanso que carga el coach, 600 s); con 9:30 o más "+30 s" queda deshabilitado.
- **Cuándo no hay cronómetro:** descanso de 0 s o última serie del día. Se vuelve a Sesión directo.
- **Terminó mientras la app no estaba a la vista o se reabrió después:** al volver aparece en "Terminado", sin repetir el aviso ni la háptica (ya avisó la notificación, D-85, o `reabrir` lo marca avisado).
- **Cargando, vacío, error, sin conexión, pendiente de sincronizar:** no aplican. El cronómetro no usa red y la serie ya quedó guardada. No muestra el indicador de sincronización.
- **Aviso al terminar:** vibración y sonido cortos de la notificación (D-85). En pantalla: el cambio a "Terminado" y, solo si se lo ve pasar de "Ya casi" a 00:00 con la pantalla a la vista, háptica de confirmación. Si se abre ya en "Terminado", no hay háptica.

### 7.7 Interacciones
- **Se abre solo** al guardar una serie (no hay que tocar nada para que arranque, RF-01) y ocupa el lugar de Registrar serie en la pila.
- **"Deshacer" en el Cronómetro (decisión del usuario, D-86).** Mientras dura la ventana real de 10 s de la serie recién guardada, contada desde que se registró (no desde que se abrió la pantalla), el Cronómetro muestra arriba del botón del pie "Serie guardada · Deshacer" (el mismo aviso de 5.7, con su acción de 48 dp y "Deshacer serie {k} de {ejercicio}" para TalkBack, anunciado una vez con región Polite). Un toque en "Deshacer" borra la serie, **corta el descanso** y vuelve a Sesión **sin cronómetro**, con "Serie {k} deshecha" para TalkBack y una vibración leve. Al vencer la ventana el aviso desaparece solo; si ya no se puede deshacer, un `Snackbar` corto dice "Ya no se puede deshacer esta serie." y el descanso sigue. Es una oferta propia del Cronómetro: **no se vuelve a ofrecer en Sesión**, y el aviso se acaba aunque el descanso siga o ya haya terminado. Al desaparecer el aviso la pantalla se reacomoda una vez (el botón del pie baja); se aceptó por consistencia con Sesión.
- "+30 s": 1 toque. "Omitir descanso": 1 toque. "Registrar serie {k}": 1 toque; detiene el descanso y abre Registrar serie.
- **Atrás del sistema:** vuelve a Sesión **sin detener** el descanso. Sesión muestra arriba una tarjeta chica "Descanso {mm:ss}" (5.4; 1 toque la devuelve al Cronómetro). No se corta un descanso por un gesto accidental. La barra superior **no** tiene flecha: la salida es Atrás, "Omitir descanso" o "Registrar serie {k}".
- **"Omitir descanso":** corta el descanso y vuelve a Sesión. **"Registrar serie {k}":** corta lo que quede y abre Registrar serie del ejercicio que sigue, en 1 toque; Sesión queda debajo.
- **Si el descanso deja de existir** mientras se mira la pantalla (se omitió, se finalizó la sesión), la pantalla vuelve a Sesión sola.
- **Permiso de notificaciones (Android 13 o más, D-90, cambia D-88):** el sistema lo pide **la primera vez que se abre el Cronómetro**, una sola vez y sin insistir; ya no se pide en Registrar serie, para no sumar un diálogo al recorrido de la primera serie. Si el alumno lo rechaza, el cronómetro funciona igual y al volver figura "Terminado"; no se vuelve a pedir ni se bloquea nada, y el Cronómetro muestra una línea `bodySmall` debajo de "Siguiente": "Activá los avisos en Ajustes para enterarte cuando termine el descanso." Desaparece sola si lo activa.
- **Aviso puntual (Android 12 o más, D-91):** si `canScheduleExactAlarms()` es falso, otra línea `bodySmall` ("Con la pantalla bloqueada, el aviso puede demorarse.") con la acción "Activar aviso puntual" (48 dp) que abre los Ajustes de alarmas y recordatorios de la app. Sin diálogos ni bloqueos; desaparece al concederlo.
- Cuenta atrás **fiel al reloj absoluto**, no a un contador en pantalla: la pantalla recalcula desde el fin guardado cada vez que el número cambia de segundo.
- Háptica: tic leve en "+30 s" y en "Deshacer"; confirmación al pasar a "Terminado" en vivo; vibración y sonido de fin de la notificación (D-85). Sin sonido en el resto.
- Pantalla siempre encendida mientras el descanso corre (no una vez "Terminado").

### 7.8 Textos
- Título de la barra: "Descanso".
- Serie registrada: "Serie {k} registrada" y "{ejercicio} · {peso} kg × {reps}" (+ " · RIR {r}").
- Estados: "Descansá", "Ya casi", "Listo, seguí con la serie {k}".
- Total: "Descanso total: {descanso}" (formato de `rutinas.md` 6.8).
- Siguiente: "Siguiente: Serie {k} de {n}" y el ejercicio. Si cambia de ejercicio: "Siguiente: {ejercicio}" y "Serie 1 de {n}". **Qué es "siguiente" (D-94):** si el ejercicio de la serie que abrió el descanso sigue incompleto, es la próxima serie de ese ejercicio, aunque haya otro anterior sin terminar; si no, el primer ejercicio con series sin hacer. La tarjeta de Sesión usa la misma regla.
- Botones: "+30 s", "Omitir descanso", "Registrar serie {k}".
- Tarjeta en Sesión: "Descanso" y "{mm:ss}"; al llegar a 00:00, "Listo, seguí con la serie {k}".
- Avisos del sistema (7.7): "Activá los avisos en Ajustes para enterarte cuando termine el descanso.", "Con la pantalla bloqueada, el aviso puede demorarse." y "Activar aviso puntual".

### 7.9 Accesibilidad
- **Orden de TalkBack:** título (heading) → serie registrada → estado ("Descansá") → tiempo → siguiente → "+30 s" → "Omitir descanso" → "Registrar serie {k}".
- El tiempo **no es `liveRegion`** (leería cada segundo). La región viva Polite anuncia "Descansá" y "Descanso terminado, seguí con la serie 3". "Quedan 10 segundos" sale **una sola vez, como anuncio puntual** al ver pasar de "Descansá" a "Ya casi" (no al abrir ya en esa fase); el texto visible "Ya casi" conserva su descripción natural, sin región viva ni descripción fija (D-92). El valor exacto se pide con la acción de accesibilidad "Escuchar el tiempo exacto" del número (y de la tarjeta de Sesión), que anuncia "Quedan 1 minuto 12 segundos".
- `contentDescription` (D-92): el tiempo cambia solo **cada 10 s**: "Tiempo de descanso restante: unos 1 minuto 20 segundos" (decena hacia arriba); con 10 s o menos, fija: "Tiempo de descanso restante: 10 segundos o menos"; en 00:00, "0 segundos". "+30 s" → "+30 s, sumar 30 segundos al descanso" (el texto visible primero) y, con el tope, `stateDescription` "Llegaste al máximo de 10 minutos"; "Omitir descanso" tal cual. **La barra de progreso es decorativa y sale del árbol de accesibilidad.** La tarjeta de Sesión: "Descanso, quedan unos 1 minuto 20 segundos. Volver al cronómetro, botón."
- **Deshacer para TalkBack (D-92):** mientras dura la ventana, el bloque "Serie {k} registrada" (un solo foco) ofrece la acción "Deshacer serie {k} de {ejercicio}", como la tarjeta de ejercicio en Sesión.
- **Fuente al 200 % a 320 dp:** el número se limita a 1,3x (sistema 3: `maxLines = 1`, sin cortar; "10:00" en 72 sp a 1,3x queda ~258 dp, entra en 280 dp: verificar en 320 dp). El resto se apila. Con `fontScale >= 1,5`, "+30 s" y "Omitir descanso" van al final del scroll y el pie queda con "Registrar serie {k}" y el aviso de Deshacer (D-93); los dos botones compactos pasan a una columna si no entran.
- Contraste: número blanco sobre `Training` (> 7:1); lima sobre `Training` ~6,5:1 (a mano).

### 7.10 Criterios de aceptación de UX
1. Se abre solo después de guardar una serie y no requiere ningún toque para arrancar.
2. El tiempo restante se lee a un brazo de distancia (72 sp, sin competir con otros textos grandes).
3. Los estados (corriendo, por terminar, terminado, omitido) y "+30 s" se distinguen por texto y comportamiento, no solo por color.
4. "Registrar serie {k}" está en la mitad inferior y salta el descanso restante en 1 toque.
5. Atrás no corta el descanso.
6. Sin descanso configurado (0 s) o con la última serie del día no aparece.
7. TalkBack no anuncia cada segundo: el tiempo cambia de descripción cada 10 s, la barra no se lee y "Quedan 10 segundos" suena una sola vez.
8. Con fuente al 200 % a 320 × 568 dp el pie no tapa el contenido: lleva solo "Registrar serie {k}" y el aviso de Deshacer.

---

## 8. Pantalla F — Resumen

### 8.1 Objetivo
Cerrar el entrenamiento mostrando lo que se hizo: **volumen total** (suma de peso × repeticiones), **cantidad de series** y **duración**. RF-01 paso 6. **Parte 10b.**

### 8.2 Usuario y contexto
Recién terminó. De pie o camino al vestuario, con un momento tranquilo. Quiere ver el número y salir.

### 8.3 Jerarquía
- **Primario:** el volumen total (el número más grande), después series y duración.
- **Pie (pulgar):** "Listo".
- **Secundario:** la línea de sincronización de este entrenamiento.
- **Oculto:** el detalle por ejercicio (no está en RF-01; vive en Progreso, parte 13).

### 8.4 Layout

```
┌──────────────────────────────────────────┐
│ Entrenamiento terminado                   │  GlassTopBar (sin volver)
├──────────────────────────────────────────┤
│ ¡Muy bien, Tomás!                         │  headlineLarge
│ Día 1 · Pecho y tríceps                   │  bodyMedium, textSecondary
│                                            │
│ ┌──────────────────────────────────────┐ │  GlassCard Normal
│ │ Volumen total                         │ │  labelSmall
│ │ 4.320 kg                              │ │  NumeralLarge
│ │                                       │ │
│ │ Series                  Duración      │ │
│ │ 12                      52 min        │ │  NumeralMedium
│ └──────────────────────────────────────┘ │
│ Guardado en tu celular. Se envía cuando   │  bodySmall (0.5)
│ haya conexión.                            │
│                                            │
│ [              Listo                 ]   │  GlassPrimaryButton (pie)
└──────────────────────────────────────────┘
```

### 8.5 Componentes
Reutilizados: `GlassScreen` (`Default`), `GlassTopBar`, `GlassCard`, `GlassPrimaryButton`, `GlassErrorBanner`. Nuevos: ninguno. Las cifras usan los estilos `NumeralLarge` y `NumeralMedium` del sistema (tabulares).

### 8.6 Estados
- **Cargando:** no aplica; se calcula de Room. Resumen se muestra con la sesión **ya finalizada** y se lee **por id** (el de la sesión que se acaba de finalizar), no buscando "la sesión en curso": esa ya no existe.
- **Contenido:** los tres valores. Volumen = suma de `peso × repeticiones` de **todas** las series registradas en el celular (también las pendientes o rechazadas), redondeado al kg. Una serie con peso 0 no suma. Duración = `finalizadoEn - iniciadoEn`; "Menos de 1 min" si no llega al minuto.
- **Sin series** (finalizó sin registrar): "0 kg", "0" y la duración. No es un error.
- **Sincronización de este entrenamiento:** sincronizado → "Guardado y enviado."; pendiente → "Guardado en tu celular. Se envía cuando haya conexión." (con conexión: "Guardado en tu celular. Enviando…" hasta que sale); con series rechazadas → `GlassErrorBanner` "{n} series no se pudieron enviar. Tu coach no las va a ver." (0.6), **sin acciones** y con `{n}` = las series rechazadas de este entrenamiento (si un 4xx rechazó la sesión entera, todas sus series). Si además quedan series pendientes, la línea de pendiente va debajo del banner. Un envío que tarda hasta 11 s por la ventana de deshacer (5.7) se ve como "Guardado en tu celular. Enviando…", no como error.
- **Sin conexión:** es lo esperado; se muestra el estado pendiente, sin banner de error.
- **Vacío / error:** no aplican.

### 8.7 Interacciones
- "Listo": 1 toque → Hoy, que ya sugiere el día siguiente. Atrás del sistema hace lo mismo.
- **Finalizar** (desde Sesión o desde su diálogo) escribe `finalizadoEn` y la operación de finalizar en la outbox (una sola transacción, idempotente) **antes** de navegar: Resumen se abre con el id de esa sesión, ya finalizada, y libera la pantalla encendida. Si la app se cierra en Resumen, la sesión ya está finalizada y Hoy sugiere el día siguiente.
- El banner de series rechazadas no tiene acciones: "Listo" es el único control.
- Háptica de confirmación una vez al abrir. Sin sonido. Sin compartir ni exportar (fuera de alcance).
- El resumen no se vuelve a ver después de salir (no hay historial en esta parte).

### 8.8 Textos
- Título de la barra: "Entrenamiento terminado". Titular: "¡Muy bien, {nombre}!". Subtítulo: "Día {n}" o "Día {n} · {nombre}".
- Etiquetas: "Volumen total", "Series", "Duración".
- Volumen: "{n} kg" con punto de miles ("4.320 kg"). Series: "{n}". Duración: "{m} min", "{h} h {m} min" (desde 60 min), "Menos de 1 min".
- Sincronización: "Guardado y enviado." / "Guardado en tu celular. Se envía cuando haya conexión." / "Guardado en tu celular. Enviando…" / "{n} series no se pudieron enviar. Tu coach no las va a ver." / "1 serie no se pudo enviar. Tu coach no la va a ver."
- Botón: "Listo".

### 8.9 Accesibilidad
- **Orden de TalkBack:** título (heading) → titular → día → volumen total → series → duración → sincronización → "Listo".
- Lecturas: "Volumen total: 4320 kilos", "Series: 12", "Duración: 52 minutos". Las tres métricas se leen como elementos propios (no una sola frase), para poder repetirlas.
- La línea de sincronización se lee como texto; el banner de rechazo como en `GlassErrorBanner`.
- **Fuente al 200 % a 320 dp:** Series y Duración se apilan en vertical; las cifras (`NumeralLarge` 32 sp, `NumeralMedium` 24 sp) crecen sin cortarse; el botón queda dentro del scroll con `fontScale >= 1.5`.
- Contraste: `textPrimary` y `textSecondary` sobre `GlassCard Normal` (7,2:1).

### 8.10 Criterios de aceptación de UX
1. Muestra volumen total, series y duración, calculados desde Room, sin red.
2. El volumen es la suma de peso × repeticiones de las series registradas; una sesión sin series muestra ceros y no falla.
3. Dice por texto si el entrenamiento está enviado, pendiente o con series rechazadas.
4. "Listo" está en el pie, mide >= 56 dp y lleva a Hoy en 1 toque; Hoy sugiere el día siguiente.
5. Con fuente 200 % a 320 dp, ninguna cifra ni texto se corta.

---

## 9. Resumen de componentes

| Componente | Pantallas | Estado |
|---|---|---|
| `GlassScreen` (`Default` / `Training`), `GlassTopBar` | todas | Reutilizado |
| `GlassBottomNav` | Hoy, Entrenar | **Nuevo** (especificado en el sistema 5.14, no implementado; 2 destinos, + `ic_house`, `ic_dumbbell`) |
| `GlassCard` (`Normal`, `Active`, `Completed`, `Pending`) | Hoy, Entrenar, Sesión, Registrar serie, Resumen, Login (aviso) | Reutilizado |
| `GlassPrimaryButton` | Hoy, Sesión, Registrar serie, Cronómetro, Resumen | Reutilizado |
| `GlassCompactButton` | Entrenar, Cronómetro | Reutilizado |
| `GlassTextButton` | Hoy, Entrenar, Sesión, diálogos | Reutilizado |
| `GlassStatusChip` | Entrenar, Sesión | Reutilizado |
| `GlassNumericField`, `GlassStepper` | Registrar serie | Reutilizado |
| `GlassSelectionChip` | Registrar serie (RIR) | Reutilizado |
| `GlassNumeralDisplay`, `GlassProgressBar` | Cronómetro | Reutilizado |
| `GlassErrorBanner` | Hoy y Resumen (series rechazadas, sin acciones), Registrar serie (error al escribir) | Reutilizado |
| `GlassDialog` | Hoy (cierre de sesión), Sesión (finalizar). Ya no se usa para rechazos | Reutilizado |
| `Snackbar` (M3) | Hoy (sin conexión al revisar), Sesión ("Serie guardada" con "Deshacer") | Reutilizado |
| `ic_house`, `ic_dumbbell` | Barra inferior | Assets nuevos |

### 9.1 Textos que no se usan (regla 7)
Ningún texto de esta spec usa "dieta", "tratamiento" ni "prescripción". Se usa "carga sugerida" y "Última vez".

### 9.2 Diálogos
Todos con `GlassDialog`: el foco entra al título; la salida segura ("Cancelar", "Seguir entrenando") es un `GlassTextButton` `Accent` y recibe el foco inicial; al cerrarse, el foco vuelve al elemento que lo abrió.

---

## 10. Lo que esta spec le exige a datos y dominio

Para `android-data-sync` y `android-ui` (la spec no escribe código):
1. **Rutina del alumno en Room.** `GET /api/alumno/rutina` se guarda completa y se reemplaza entera con cada descarga exitosa (los ids cambian por versión, D-38). **Se descarga apenas se inicia sesión**, antes de llegar a Hoy, para cumplir "sin red desde el ícono".
2. **Copia del día en la sesión.** Al empezar, la sesión guarda **su propia copia** del día (ejercicios, parámetros, ids de ejercicio de rutina). Así puede continuar aunque el coach publique una versión nueva o se borre la caché de rutina al cerrar sesión (0.7).
3. **La outbox tiene dueño.** Cada fila lleva el `alumnoId` de quien la generó. **Solo se envían las filas del alumno con sesión activa**, nunca con el token de otra cuenta: el backend crearía la sesión a nombre de quien envía (D-44). Los conteos, el indicador y "Continuar" filtran por el mismo dueño.
4. **Conteos:** series pendientes (`n`, también las retenidas para deshacer), si hay operaciones pendientes sin series, y **series rechazadas** (las que están en error y, si se rechazó una sesión entera, todas sus series). **No hay estado "revisado"** ni columna para guardarlo: el rechazo definitivo es solo ese conteo y la marca por serie (0.6).
5. **Día sugerido:** función pura de dominio (3.3).
6. **Limpieza al cerrar sesión (cierra D-34):** se borran alumnos, rutinas (incluida la caché de rutina del coach, D-47), catálogo y demás cachés. **No se borran** las filas de la outbox, ni las series y la sesión en curso del alumno, ni la copia del día de esa sesión.
7. **Cronómetro:** el instante absoluto de fin se persiste (10c).
8. **Deshacer:** la serie nueva queda retenida en la cola 11 s (10 s de ventana y 1 s de margen) y `deshacerSerie` borra la serie y su fila en una sola transacción; si ya no se puede, devuelve un error tipado que la pantalla traduce a "Ya no se puede deshacer esta serie." (D-77, D-79).

---

## 11. Pendientes, propuestas y decisiones a registrar

**A confirmar con el usuario**
1. **Conteo de toques (0.2):** hoy "escribir el número no suma toques" y el ícono de la app suma uno. Si el criterio se verifica distinto (por ejemplo sin contar el ícono, o contando cada dígito), cambia la cuenta de 3.10 y 6.10.
2. **"Registrar una serie lleva ≤ 3 toques": con peso y RIR cambiados a la vez son 4.** Se acepta como excepción porque el RIR se precarga. Si no se acepta, hay que precargar siempre el RIR (con el riesgo de guardar uno que el alumno no pensó) o sacar el RIR del caso.
3. **RIR no bloqueante** aunque el coach lo pida. Es una decisión de diseño, no de producto: si el coach necesita el dato siempre, se vuelve obligatorio y el caso con RIR pasa a 3 toques.
4. **DECIDIDO (2026-10-24, D-77 y D-79): "Deshacer" una serie durante 10 s.** Ya no es propuesta ni se confirma. Al guardar, Sesión muestra el `Snackbar` "Serie guardada" con "Deshacer" 10 s, solo para la última serie; la cola retiene la fila 11 s y por eso una serie puede tardar hasta 11 s más en llegar al backend (interacción completa en 5.7, 5.8 y 5.9). Lo que **sigue sin existir** es corregir o borrar una serie después de esa ventana: el backend no permite editar ni borrar series (D-44, "fuera de esta parte") y los valores precargados facilitan guardar una equivocada. Queda para una parte aparte.
4b. **DECIDIDO (2026-10-27, D-86): "Deshacer" con cronómetro.** Lo ofrece el propio Cronómetro durante la ventana real de 10 s, y deshacer corta el descanso y vuelve a Sesión sin cronómetro; Sesión no lo re-ofrece (5.7 y 7.7).
5. **Entrenamiento abandonado:** si el alumno finaliza horas después de su última serie, `finalizadoEn - iniciadoEn` da una duración absurda. Propuesta (decidida en D-79): si pasaron más de 3 h desde la última serie, "Finalizar" cierra la sesión en la hora de esa serie.
6. **Datos de otra persona en un celular compartido o vendido:** sin opción de descartar (decisión del usuario), los registros de una cuenta que no vuelve quedan en el celular. Para `security-reviewer`; una limpieza explícita desde el Login sería una parte aparte.
7. **DECIDIDO: mayúscula inicial en todos los botones** ("Empezá", "Guardar serie", "Seguir editando", "Descartar"), como Material 3 (sentence case). Los botones de `rutinas_*` en `strings.xml` ya se pasaron; los de `alumnos_*`, `auth_*` y la galería siguen en minúscula y se alinean aparte. "Continuar" (infinitivo, como se pidió) convive con "Empezá" (voseo), igual que "Guardar rutina" y "Armá la rutina" en `rutinas.md`.

**Propuestas que cambian algo ya decidido o ya especificado**
- `GlassBottomNav` oculta en Sesión, Registrar serie, Cronómetro y Resumen (la preentrega fija la barra en la app, pero no dice si en todas las pantallas).
- "Cerrar sesión" del alumno, provisoriamente, en la barra superior de Hoy; cuando exista Perfil se mueve ahí. La pantalla de consentimiento ya tiene su propio "cerrar sesión".
- "Empezá" abre directamente Registrar serie (no Sesión).

**Para `docs/decisiones.md`**
- Cierre de **D-34** con la decisión del usuario (0.7 y 10.6): los pendientes y la sesión en curso se conservan para el mismo alumno; el resto se borra; sin opción de descartar; la outbox tiene dueño.
- Decisiones de la spec 10.0: Registrar serie como pantalla completa; "Empezá" abre Registrar serie; el peso nunca arranca en 0; RIR no bloqueante; cierre de sesión siempre con confirmación (el login necesita red); unidad de conteo "serie"; rechazo definitivo solo como banner con el conteo por serie y marca por serie, sin "Ver detalle", "Entendido", reintento ni estado "revisado" (D-79); "Deshacer" 10 s sobre la última serie (D-77); en 10b "Guardar serie" vuelve siempre a Sesión.

**Para `docs/ESTADO.md` al cerrar cada sub-parte:** 10a deja Hoy, Entrenar y `GlassBottomNav` (y la cola con WorkManager); 10b, Sesión, Registrar serie y Resumen, con "Deshacer", el rechazo como banner y marca por serie, y las variantes del cierre de sesión con conteos; 10c, el Cronómetro entero (pantalla y mecanismo) y la tarjeta de descanso de Sesión. El aviso del Login (0.7) no entró en la 10c.

**Nutrición:** no hay pantallas de Nutrición en esta parte, así que el disclaimer permanente de RNF-28 no aplica acá.

---

## 12. Criterios de aceptación globales

1. **Registrar una serie lleva ≤ 3 toques.** Con valores precargados son 2; con un cambio, 3.
2. **Del ícono a la primera serie en menos de 4 toques y sin red** (3, con la rutina ya descargada).
3. **Áreas táctiles ≥ 48 dp y contraste WCAG AA** en todos los controles (botones del pie de 56 dp).
4. **Una sola mano, controles al alcance del pulgar:** la acción primaria de Hoy, Sesión, Registrar serie, Cronómetro y Resumen está en el pie; lo secundario y lo irreversible, arriba o al final del scroll.
5. **Textos en español rioplatense con voseo; prohibido "dieta", "tratamiento" y "prescripción".**
6. **Nada bloquea esperando la red:** Hoy, Entrenar, Sesión, Registrar serie, Cronómetro y Resumen se pintan y funcionan desde Room; el único estado de espera (rutina nunca descargada) tiene tope de 10 s y "Reintentar".
7. **Todos los estados cubiertos:** sin rutina (D-40), sin conexión, cargando, sesión en curso al reabrir ("Continuar"), indicador de sincronización (sincronizado, pendiente, error) y rechazo definitivo (banner con el conteo por serie y marca por serie, sin acciones).
8. **Cierre de sesión:** siempre con confirmación; con pendientes dice cuántos son y que se envían cuando el mismo alumno vuelva a entrar; no hay opción de descartar; los registros no se mezclan con otra cuenta y el Login avisa de forma neutra.
9. **Nada depende solo del color:** estados de tarjeta, cronómetro y sincronización llevan texto o ícono.
10. **Fuente al 200 % a 320 dp:** nada se corta ni se superpone; sin alturas fijas; el número del cronómetro se limita a 1,3x.
11. **TalkBack:** cada pantalla tiene su orden de lectura y sus `contentDescription` definidos; el cronómetro no anuncia cada segundo.
12. **Sin código muerto:** en 10a no hay botón de empezar; el lugar de 10d en Sesión queda libre, sin stubs.
13. **Deshacer:** la última serie guardada se puede deshacer con 1 toque durante 10 s; no suma toques a "Registrar serie ≤ 3"; fuera de la ventana avisa y no borra nada.
14. **Reemplazar y agregar (10d):** los criterios de 13.14; en particular, la rutina del coach no cambia y el alumno lo lee en pantalla.

---

## 13. Parte 10d — Reemplazar o agregar ejercicios (D-37)

### 13.0 Reglas aprobadas y alcance
Decisiones del usuario, en las que se apoya todo lo que sigue:
1. **Reemplazar solo con 0 series.** Con una o más series hechas en el ejercicio no se ofrece "Cambiar ejercicio"; si el alumno quiere hacer otra cosa, **agrega un extra**.
2. **El reemplazo hereda** las series objetivo, el descanso y el rango de repeticiones del planificado. "Última vez" y la precarga usan el **ejercicio nuevo**.
3. **El extra no tiene objetivo de series** (se suman de a una, como las "series extra" de 5.6), **descanso de 90 s** y **sin carga sugerida**.
4. **La rutina del coach no se modifica nunca** (D-37, regla 4). Todo vale solo para esta sesión.

Decisiones de diseño que completan lo anterior (a registrar, ver 13.15):
- El reemplazo **no hereda la nota ni la carga sugerida** del planificado: son del ejercicio original y en otro ejercicio engañan. Sí hereda `pideRir`. El extra **no pide RIR**.
- Un extra **existe recién cuando tiene su primera serie**: elegirlo abre Registrar serie y, si el alumno sale sin guardar, no queda nada. Así no hay tarjetas vacías ni estado huérfano. Si se deshace su única serie, la tarjeta desaparece.
- Un reemplazo con 0 series **sí queda guardado en la sesión** (sobrevive a cerrar la app y a "Continuar") pero **no se envía al backend**: el backend se entera con la primera serie (13.13).

Referencias: D-37 (qué guarda cada serie), D-44 (límites), D-46 (catálogo en Room), D-86 a D-95 (Deshacer y Cronómetro); selector del coach en `rutinas.md` sección 4.

### 13.1 Los dos flujos

```
FLUJO 1 — REEMPLAZAR (ejercicio planificado con 0 series)
SESIÓN ──[Cambiar ejercicio]──► SELECTOR (grupo del original preseleccionado)
   ▲                                │ [tocar un ejercicio]
   └────────────────────────────────┘  vuelve a Sesión: la tarjeta ya muestra el nuevo
                                       (foco ahí, anuncio "Cambiaste X por Y")
   luego, como siempre: [Registrar serie 1] ► REGISTRAR SERIE ► [Guardar serie]

FLUJO 2 — AGREGAR UN EXTRA
SESIÓN ──[Agregar un ejercicio]──► SELECTOR (Todos) ──[tocar un ejercicio]──► REGISTRAR SERIE "Serie 1 (extra)"
   ▲                                  ▲                                          │ [Guardar serie]
   │                                  └──────── atrás (no se creó nada) ─────────┤
   └───── CRONÓMETRO (90 s) ◄────────────────────────────────────────────────────┘
```

- **Reemplazar** es una acción de la tarjeta (al pie, 13.3). Elegir el ejercicio **no abre** Registrar serie: vuelve a Sesión, para que el alumno vea el cambio antes de entrenar y para poder reemplazar un ejercicio que viene más adelante sin empezar a entrenarlo.
- **Agregar** es una acción de la lista (al final, 13.3). Elegir el ejercicio **abre directo** Registrar serie del extra: agregar un extra solo tiene sentido para hacerlo ahora. Atrás de Registrar serie vuelve al selector con su filtro intacto (por si tocó el equivocado); al guardar, la pila se limpia hasta Sesión (o Cronómetro, como en 6.7).
- **Volver al original:** un ejercicio reemplazado con 0 series se puede cambiar de nuevo. El original no está en el día mientras esté reemplazado, así que aparece en el selector como cualquier otro: elegirlo lo deja como estaba (sin la línea "Reemplaza a…").
- **Atrás del sistema** en el selector vuelve a Sesión sin cambios.

### 13.2 Pantalla G — Selector de ejercicios del alumno

**Objetivo.** Encontrar un ejercicio del catálogo para reemplazar uno planificado o para sumar uno extra, en pocos segundos y sin red. D-37.

**Usuario y contexto.** Alumno de pie, a mitad del entrenamiento, con una mano y a veces con el equipo ocupado: busca "algo parecido" rápido. Es la inversa del coach (sentado, con red y tiempo): acá prima **menos toques y cero espera**.

**Jerarquía.** Primario: la lista de ejercicios. Secundario: el chip de grupo y el buscador. Contexto arriba: qué se está cambiando y que la rutina no cambia (fijo con la lista; con sin conexión o error y con fuente grande va dentro del scroll para no quitar lugar). Oculto: nada.

**Decisión de diseño:** en "Cambiar ejercicio" el chip de grupo viene **preseleccionado con el grupo del ejercicio original** (equipo ocupado: lo normal es buscar otro del mismo músculo); "Todos" lo amplía con 1 toque. En "Agregar un ejercicio" viene en "Todos".

```
┌──────────────────────────────────────────┐
│ ←   Cambiar ejercicio                     │  GlassTopBar, degradé Training (sin barra inferior)
├──────────────────────────────────────────┤
│ Vas a cambiar: Press de banca plano       │  bodyMedium (solo al cambiar); nombre en titleSmall
│ con barra                                  │
│ Tu rutina no cambia. Esto vale solo para   │  bodySmall, textSecondary (siempre)
│ este entrenamiento.                        │
│ [ 🔍  Buscar ejercicio              ✕ ]  │  GlassTextField búsqueda
│ (Todos) (●Pecho) (Espalda) (Hombros)      │  GlassSelectionChip, FlowRow, selección única
│ (Bíceps) (Tríceps) (Piernas) (Glúteos)    │
│ (Core)                                    │
├──────────────────────────────────────────┤
│ ┌──────────────────────────────────────┐ │
│ │ Aperturas con mancuernas              │ │  GlassCard Normal, clickeable
│ │ Pecho                              ›  │ │
│ └──────────────────────────────────────┘ │
│ ┌──────────────────────────────────────┐ │
│ │ Press de banca plano con barra        │ │  el original: no clickeable
│ │ Pecho   [Ya está en tu entrenamiento] │ │  GlassStatusChip Neutral
│ └──────────────────────────────────────┘ │
│        ⋮                                  │  lista completa filtrada, alfabética, sin paginar
└──────────────────────────────────────────┘
```

**Componentes.** Todo reutilizado del selector del coach (`rutinas.md` 4.5): `GlassScreen`, `GlassTopBar`, `GlassTextField` de búsqueda, `GlassSelectionChip`, `GlassCard`, `GlassStatusChip`, `GlassPrimaryButton`, `GlassErrorBanner`, `GlassTextButton`. **Nuevos: ninguno.** Se reutiliza también la lógica: búsqueda sin mayúsculas ni acentos contra Room (D-46), debounce de 300 ms, filtro y texto combinados, anuncio de resultados. Diferencias con el del coach, todas de contenido: título, la fila de contexto, el chip preseleccionado, el texto del chip "Ya está en tu entrenamiento" y los estados sin conexión (abajo). Como el flujo del alumno es otro destino con otros textos, tiene sus propios strings `entrenamiento_selector_*` (no se reusan los `rutinas_selector_*`, que dicen "día").

**Qué es "ya está en tu entrenamiento".** Todo ejercicio del catálogo que ya figura en la sesión: planificado, reemplazo o extra (por id de catálogo); un extra sin series no existe, así que no cuenta en ningún modo. No es clickeable y lo dice por texto. Incluye al ejercicio que se está cambiando. Evita dos tarjetas del mismo ejercicio, que confundirían "Última vez" y el progreso.

**Estados.**

| Estado | Qué se ve |
|---|---|
| **Cargando** | Solo si la copia local está vacía y se está sincronizando: spinner centrado con "Buscando ejercicios…" (`liveRegion` Polite), tope de 10 s. Con copia local, no hay spinner: la lista se pinta al instante. |
| **Contenido** | Como el layout. Lista alfabética completa del filtro vigente. |
| **Sin resultados** | Título "No encontramos ejercicios", cuerpo "Probá con otra palabra o con otro grupo muscular." y `GlassTextButton` "Limpiar filtros". |
| **Catálogo vacío, sin conexión** (nunca bajó el catálogo; el caso crítico) | Bloque centrado verticalmente, igual que Hoy sin rutina (3.6): título **"Todavía no bajamos los ejercicios"**, cuerpo **"Conectate una vez para verlos. Después los vas a poder usar sin conexión."** y `GlassPrimaryButton` **"Reintentar"** a ancho completo. Sin buscador ni chips (no hay nada que filtrar). "Reintentar" es una acción de red: pasa a `loading = true`; sin red responde al instante con el `Snackbar` "Sin conexión. No pudimos revisar los ejercicios." (no espera un timeout). El alumno sigue pudiendo salir con atrás y entrenar lo planificado: **nada del resto de la sesión depende del catálogo**. |
| **Error al bajar el catálogo** (5xx, timeout), sin copia local | Título "No pudimos bajar los ejercicios", cuerpo "Probá de nuevo en un rato." y `GlassPrimaryButton` "Reintentar". |
| **Catálogo vacío en el servidor** (raro) | Título "El catálogo está vacío", cuerpo "Todavía no hay ejercicios para elegir." |
| **Con copia local y sin conexión, o falló el refresco** | Contenido normal, **sin banner**: sin señal es lo esperado en el gimnasio (a diferencia del coach, 4.6 de `rutinas.md`). |
| **Pendiente de sincronizar** | No aplica (lectura). |

El catálogo se conserva al cerrar sesión (es público; lo dice la decisión de limpieza de logout en `decisiones.md`, línea del logout, y D-46) y se descarga junto con la rutina al iniciar sesión (13.13), para que el estado "sin conexión" casi no se vea.

**Interacciones.**
- Elegir un ejercicio: 1 toque. Al cambiar: se escribe el reemplazo en Room y se vuelve a Sesión con **háptica de confirmación**. Al agregar: abre Registrar serie. Sin diálogo de confirmación (es reversible: se vuelve a cambiar con 0 series, o se deshace la serie).
- Chip de grupo: 1 toque, uno a la vez, "Todos" lo deselecciona. Buscar: `ImeAction.Done`, borrar de 48 dp, máximo 100 caracteres.
- Al cambiar filtro o texto, anuncio Polite con la cantidad ("{n} ejercicios").
- Filtro y texto se recuerdan mientras dure la visita a la sesión (en memoria): "Agregar un ejercicio" vuelve a abrirse como se dejó. Cada apertura de "Cambiar ejercicio" parte de nuevo desde el grupo del original.
- Sin gestos ocultos. Sonido: ninguno.

**Accesibilidad.**
- Orden de TalkBack: título (heading) → volver → "Vas a cambiar: …" → "Tu rutina no cambia…" → búsqueda → grupo de chips ("Pecho, seleccionado, 2 de 9") → ejercicios. El foco inicial va al título.
- Tarjeta: "Aperturas con mancuernas, Pecho" (el rol "botón" lo agrega TalkBack, no el texto). La no disponible: "Press de banca plano con barra, Pecho, ya está en tu entrenamiento" y el estado "no disponible" lo dice TalkBack por estar deshabilitada.
- Estado sin conexión: título y cuerpo se leen juntos; "Reintentar" conserva su nombre y agrega "cargando" mientras espera.
- **Fuente al 200 % a 320 dp:** las dos líneas de contexto, el buscador y los chips **scrollean con la lista** (con `fontScale >= 1,5`, como en el coach); nombres de ejercicio sin `maxLines`; chips en `FlowRow`; "Ya está en tu entrenamiento" baja de línea (`FlowRow` nombre/grupo y chip).
- Contraste: `textPrimary`/`textSecondary` sobre `Training` (~5,5:1, a mano) y sobre `GlassCard Normal` (7,2:1); el `ContrastTest` manda. Nada depende solo del color: lo no disponible lo dice el chip de texto.

### 13.3 Ajustes a Sesión (5)

**Fila de acciones al pie de la tarjeta (el lugar reservado en 5.3).** Un `GlassTextButton` `Accent` **"Cambiar ejercicio"** de 48 dp de alto mínimo, alineado a la izquierda, solo si el ejercicio planificado (o su reemplazo) tiene **0 series registradas**. Con la primera serie guardada la fila desaparece; si se deshace esa serie (5.7) y vuelve a 0, reaparece. Las tarjetas con series o `Completed` no llevan fila. Una tarjeta sin acciones no deja hueco.

**Al final de la lista (el otro lugar reservado):** después de las tarjetas (planificadas y extras) y antes de "Finalizar entrenamiento", un `GlassTextButton` `Accent` con `ic_plus` y **"Agregar un ejercicio"**, a ancho completo y 48 dp de alto mínimo. Queda lejos del pulgar a propósito, como "Finalizar entrenamiento": es una acción poco frecuente. Siempre visible, también cuando el pie dice "Finalizar entrenamiento".

**Ejercicio reemplazado** (misma posición `{i}` que el planificado):

```
┌─ Pending ────────────────────────────────┐
│ 1. Fondos en banco                        │  titleSmall: el ejercicio NUEVO
│ [Pendiente]           0 de 4 series       │  chip y progreso heredados
│ 8-12 repeticiones · descanso 1 min 30 s   │  heredados del planificado
│ Reemplaza a Press de banca plano con barra│  bodySmall, textSecondary
│ solo en este entrenamiento.               │
│ Última vez: 40 kg × 10                    │  del ejercicio NUEVO (o "Todavía no lo hiciste")
│ [Cambiar ejercicio]                       │  GlassTextButton Accent (0 series)
└──────────────────────────────────────────┘
```
- **No** muestra "Carga sugerida" ni "Nota" (13.0). El estado de la tarjeta (`Active`/`Pending`/`Completed`), el chip y el progreso se calculan como en un planificado, con las series objetivo heredadas. El reemplazo puede ser el "ejercicio actual" de 5.3.
- Cuando tiene series, la línea "Reemplaza a…" **se queda** (el alumno sigue viendo que no es el de su rutina) y desaparece la fila de acciones.
- Si se vuelve al original (13.1), la tarjeta es la de siempre.

**Ejercicio extra** (después del último planificado, numerado `{i}` siguiente; en el orden en que se hizo la primera serie de cada uno):

```
┌─ Normal ─────────────────────────────────┐
│ 6. Face pull                              │  titleSmall
│ [Extra]                       3 series    │  GlassStatusChip Neutral + conteo
│ Descanso 1 min 30 s                       │  bodyMedium
│ Extra de este entrenamiento. No cambia    │  bodySmall, textSecondary
│ tu rutina.                                │
│ Última vez: 15 kg × 12                    │
│ Serie 1 · 15 kg × 12                      │
│ Serie 2 · 15 kg × 12                      │
│ Serie 3 · 15 kg × 10                      │
│ [Registrar otra serie]                    │  GlassTextButton Accent
└──────────────────────────────────────────┘
```
- `GlassCard` `Normal`: ni `Active` ni `Pending` ni `Completed`, porque esos estados dependen de un objetivo que el extra no tiene. Se distingue por el chip de texto "Extra". Sin progreso "x de y": solo "{n} series" / "1 serie".
- Tocar la tarjeta o "Registrar otra serie" (1 toque) abre Registrar serie "Serie {k} (extra)" del extra. No tiene "Cambiar ejercicio" (siempre tiene series).
- Un extra **nunca es el "ejercicio actual"** ni el destino del botón del pie: el pie sigue apuntando al primer planificado incompleto o, si no queda ninguno, pasa a "Finalizar entrenamiento". Para sumar otra serie del extra está su botón.

**Reglas que no cambian:** el diálogo de finalizar sigue contando "Te faltan {n} series de las que planificó tu coach" solo con series objetivo (un reemplazo sin series cuenta las heredadas; un extra no cuenta). Un planificado sin series no lleva marca de "salteado" (D-37).

### 13.4 Ajustes a Registrar serie (6)

**Reemplazo** (cabecera):
```
✕   Fondos en banco
Serie 1 de 4
Objetivo: 8-12 repeticiones
Reemplaza a Press de banca plano con barra
Última vez: 40 kg × 10
```
**Extra** (cabecera):
```
✕   Face pull
Serie 1 (extra)
Ejercicio extra. No cambia tu rutina.
Última vez: 15 kg × 12
```
- Sin "Objetivo" en el extra. Sin "Nota" ni carga sugerida en ninguno de los dos. RIR: el reemplazo lo muestra si el planificado lo pedía; el extra no.
- **Precarga (13.7).** En un extra sin historial el peso y las repeticiones arrancan **vacíos**: el peso toma el foco con el teclado numérico (6.3) y `ImeAction.Next` pasa a las repeticiones; "Guardar serie" queda deshabilitado hasta cargar ambos. Ayudas: la del peso es la de 6.6; la de repeticiones, "Cargá las repeticiones para guardar." (aparece cuando el peso ya está cargado y las repeticiones no). Desde vacío, el "+" de repeticiones carga 1.
- El resto (steppers, validaciones, "Guardar serie", háptica, sin spinner) no cambia. Con la serie guardada de un extra se aplica 13.5.
- Atrás en la **primera** serie de un extra vuelve al selector; en las siguientes, a Sesión o Cronómetro.

### 13.5 Ajustes al Cronómetro (7)

**Cuándo hay cronómetro.** La regla de 7.6 se precisa: no hay cronómetro con descanso de 0 s o cuando la serie guardada **cumple el último objetivo pendiente del día**. Toda serie de un **extra** abre el Cronómetro con su descanso de 90 s, aunque no quede nada pendiente (no hay forma de saber si va a hacer otra). `android-ui` verifica que las series por encima del objetivo de un planificado se comporten igual que estas; si hoy no abren cronómetro, se alinean.

**Descanso.** Un reemplazo descansa lo del planificado (hereda); un extra, 90 s ("Descanso total: 1 min 30 s"). "+30 s" y el tope de 10:00 no cambian.

**"Siguiente" (D-94 extendida).** Regla única: si el ejercicio de la serie que abrió el descanso sigue **incompleto** (solo los planificados o reemplazos tienen objetivo), "Siguiente" es su próxima serie; si no, el primer ejercicio planificado con series sin hacer; si no queda ninguno, no hay "siguiente" y se ofrece sumar otra serie o finalizar. Casos:

| Serie guardada | Hay planificados incompletos | Cronómetro dice |
|---|---|---|
| Reemplazo, le faltan series | — | "Siguiente: Serie 2 de 4" + nombre del **reemplazo** |
| Extra | sí | "Siguiente: {primer incompleto}" y "Serie {k} de {n}" (el reemplazo se nombra por su nombre nuevo, sin "Reemplaza a…") |
| Extra | no | "Siguiente: Serie {k} (extra)" + nombre del extra, y debajo "Si no querés sumar más, omití el descanso y finalizá." |

**Pie y estado terminado en el último caso (extra, nada pendiente):**
- El botón del pie dice **"Registrar serie {k} (extra)"** y abre Registrar serie del extra; "Omitir descanso" vuelve a Sesión, donde el pie ya dice "Finalizar entrenamiento".
- En "Terminado" el texto es **"Listo, sumá otra serie o finalizá."** (en lugar de "Listo, seguí con la serie {k}"), y es el mismo que usa la tarjeta de descanso de Sesión (5.4). TalkBack: "Descanso terminado, podés sumar otra serie o finalizar."

Lo demás (estados, "Deshacer", permisos, fuente grande, TalkBack) no cambia. La cabecera "Serie {k} registrada · {ejercicio} · {peso} kg × {reps}" usa el nombre del ejercicio realmente hecho.

### 13.6 Ajustes a Resumen (8), Hoy (3) y el diálogo de finalizar (5.8)

**Resumen.** Volumen, series y duración suman **todas** las series registradas, también las de reemplazos y extras (no hay distinción en los números). Si hubo al menos un reemplazo **con series** o un extra, aparece una línea `bodySmall` en `textSecondary` entre la tarjeta y la línea de sincronización, que además deja claro que la rutina no cambió:
- Solo cambios: "Hiciste {n} ejercicio(s) cambiado(s). Tu rutina sigue igual."
- Solo extras: "Hiciste {n} ejercicio(s) extra. Tu rutina sigue igual."
- Ambos: "Hiciste {a} y {b}. Tu rutina sigue igual." (por ejemplo "Hiciste 1 ejercicio cambiado y 2 ejercicios extra. Tu rutina sigue igual.")
- Un reemplazo sin series no cuenta: no quedó registrado nada.
Sin ninguno de los dos, la línea no existe. No hay detalle por ejercicio (sigue viviendo en Progreso, 8.3). TalkBack la lee como texto, entre "Duración" y la sincronización.

**Hoy, tarjeta de sesión en curso (3.4).** "Hiciste {a} de {b} series" puede quedar con `a` mayor que `b` (extras o series extra). Cuando `a > b` el texto pasa a **"Hiciste {a} series"** (sin "de {b}"), para no mostrar "Hiciste 14 de 12 series". La copia del día de la sesión (`b`) no incluye extras.

**Diálogo "¿Finalizar el entrenamiento?"** No cambia (5.8): el recuento de faltantes es sobre objetivos.

### 13.7 "Última vez" y precarga del ejercicio nuevo

"Última vez" es **por ejercicio del catálogo** (no por posición ni por planificado): la primera serie de la última sesión finalizada en la que el alumno hizo **ese** ejercicio, haya sido planificado, reemplazo o extra. Así un reemplazo o un extra muestra su propio historial y nunca el del original. Sin historial: "Todavía no lo hiciste".

Precarga de Registrar serie (el orden de 6.3, con estas diferencias):

| | Reemplazo | Extra |
|---|---|---|
| **Peso** | serie anterior del ejercicio **nuevo** en esta sesión → misma serie de la última vez del nuevo → vacío (no hereda la carga sugerida) | igual, y sin sugerida |
| **Repeticiones** | serie anterior en esta sesión → misma serie de la última vez del nuevo → **mínimo del rango heredado** | serie anterior en esta sesión → misma serie de la última vez → **vacío** (no hay rango) |
| **RIR** | el de la serie anterior de esta sesión; si no, sin elegir | no se pide |

El peso nunca arranca en 0 (6.3). El historial del ejercicio original **no** se usa para precargar el reemplazo: es otro movimiento y otra carga.

### 13.8 Cómo se le explica al alumno que su rutina no cambia
En cuatro lugares y con las mismas palabras, para que no haya dudas ni hace falta un diálogo:
1. **En el selector**, siempre visible y sin cerrarse: "Tu rutina no cambia. Esto vale solo para este entrenamiento."
2. **En la tarjeta de Sesión**: reemplazo, "Reemplaza a {original} solo en este entrenamiento."; extra, "Extra de este entrenamiento. No cambia tu rutina."
3. **En Registrar serie** (extra: "Ejercicio extra. No cambia tu rutina."; reemplazo: "Reemplaza a {original}").
4. **En Resumen**: "… Tu rutina sigue igual."
La próxima sesión del día vuelve a partir de la rutina del coach (D-37): Hoy y Entrenar no muestran ningún rastro del cambio. No se agrega ningún diálogo de aviso previo: el cambio es reversible y un diálogo en medio del descanso es peor que una línea de texto.

### 13.9 Matriz de estados de la parte

| Situación | Sesión | Selector | Registrar / Cronómetro |
|---|---|---|---|
| Con rutina y catálogo en Room, sin red | Todo funciona; "Sin conexión. Todo se guarda en tu celular." como siempre | Contenido normal, sin banner | Normal |
| Catálogo nunca bajado, sin red | "Cambiar ejercicio" y "Agregar un ejercicio" se ven y abren el selector con su estado sin conexión; el resto de la sesión no se afecta | "Todavía no bajamos los ejercicios" + "Reintentar" | — |
| Reemplazo con 0 series | Sin marca de sincronización (no se envía nada) | — | — |
| Primera serie de un reemplazo o un extra | Marca "Sin enviar" por serie como siempre (0.5) | — | Normal |
| Serie extra rechazada por el servidor (4xx) | Marca por serie y banner de Hoy (0.6), sin acciones | — | — |
| Se deshace la única serie de un extra | La tarjeta desaparece | — | — |
| Se deshace la única serie de un reemplazo | Vuelve a 0 series: reaparece "Cambiar ejercicio"; el reemplazo se conserva | — | — |
| 200 series en la sesión (D-44) | Se aplica la falla ya definida al guardar | — | — |

### 13.10 Accesibilidad de Sesión (agregados a 5.9)
- **Orden:** … cada ejercicio (la tarjeta y, justo después, su "Cambiar ejercicio" si existe) → tarjetas extra (cada una con su "Registrar otra serie") → "Agregar un ejercicio" → "Finalizar entrenamiento" → botón del pie. La tarjeta mantiene sus hijos fusionados y deja los botones como foco propio.
- Tarjeta de reemplazo: "Fondos en banco, ejercicio 1, pendiente. Reemplaza a Press de banca plano con barra solo en este entrenamiento. 0 de 4 series. 8 a 12 repeticiones, descanso 1 minuto 30 segundos. Última vez: 40 kilos por 10. Botón."
- Tarjeta extra: "Face pull, ejercicio 6, extra. 3 series. Descanso 1 minuto 30 segundos. Extra de este entrenamiento, no cambia tu rutina. Última vez: 15 kilos por 12. Serie 1, 15 kilos por 12. … Botón."
- Botones: `contentDescription` "Cambiar ejercicio: Press de banca plano con barra", "Registrar otra serie de Face pull", "Agregar un ejercicio". Los dos primeros deben nombrar el ejercicio porque hay varios iguales en la lista.
- Al volver del selector (reemplazo) el foco va a la tarjeta cambiada y se anuncia Polite **"Cambiaste Press de banca plano con barra por Fondos en banco."**; con un extra, el foco queda en su tarjeta al volver de Registrar serie (regla de 5.9).
- **Fuente al 200 % a 320 dp:** las líneas "Reemplaza a…" y "Extra de este…" pasan a varias líneas, sin `maxLines`; el chip "Extra" y el conteo se apilan (`FlowRow`); los botones de acción tienen alto mínimo de 48 dp y crecen con el texto; "Agregar un ejercicio" no se corta.
- Contraste y color: `GlassCard Normal` 7,2:1; "Extra" y "Reemplaza a" son texto, no color.

### 13.11 Toques (convención de 0.2)
- **Agregar un extra y guardar su primera serie:** "Agregar un ejercicio" (1) → elegir (2) → "Guardar serie" (3) = **3 toques**, más tipear peso y repeticiones si no hay historial (tipear no suma, 0.2). Con historial del ejercicio, la serie queda precargada.
- **Siguientes series de un extra:** "Registrar otra serie" (1) + "Guardar serie" (1) = **2**; con un cambio, 3. Desde el Cronómetro, "Registrar serie {k} (extra)" + "Guardar serie" = 2.
- **Reemplazar:** "Cambiar ejercicio" (1) → elegir (2) = **2 toques**, y vuelve a Sesión. Entrenar la primera serie del reemplazo es la tarea normal: "Registrar serie 1" + "Guardar serie" = 2 (3 con un cambio). **Cambiar y registrar la primera serie son 4 toques en total**, repartidos en dos tareas; "registrar una serie" sigue en ≤ 3.
- Volver al original: 2 toques. "Deshacer" no suma (5.7).
- Nada de esto agrega toques al recorrido "ícono → primera serie" (3) ni a "registrar una serie".

### 13.12 Textos (rioplatense, voseo) y strings a agregar
Convención de `strings.xml`: prefijo `entrenamiento_`, como el resto de la parte.

**Sesión**
| Clave | Texto |
|---|---|
| `entrenamiento_sesion_cambiar` | Cambiar ejercicio |
| `entrenamiento_sesion_cambiar_cd` | Cambiar ejercicio: %1$s |
| `entrenamiento_sesion_agregar` | Agregar un ejercicio |
| `entrenamiento_sesion_reemplaza_a` | Reemplaza a %1$s solo en este entrenamiento. |
| `entrenamiento_sesion_extra_aviso` | Extra de este entrenamiento. No cambia tu rutina. |
| `entrenamiento_chip_extra` | Extra |
| `entrenamiento_sesion_extra_series` (plurals) | one: 1 serie · other: %d series |
| `entrenamiento_sesion_extra_descanso` | Descanso %1$s |
| `entrenamiento_sesion_otra_serie` | Registrar otra serie |
| `entrenamiento_sesion_otra_serie_cd` | Registrar otra serie de %1$s |
| `entrenamiento_sesion_cambiado_anuncio` | Cambiaste %1$s por %2$s. |
| `entrenamiento_sesion_cambiar_error` | No pudimos cambiar el ejercicio. Probá de nuevo. (ver 13.15, punto 4) |

Las descripciones de TalkBack de las tarjetas (13.10) se arman en código con estos mismos textos más los de 5.8; no llevan strings propios salvo los `_cd` de arriba.

**Selector**
| Clave | Texto |
|---|---|
| `entrenamiento_selector_titulo_cambiar` | Cambiar ejercicio |
| `entrenamiento_selector_titulo_agregar` | Agregar un ejercicio |
| `entrenamiento_selector_cambiando` | Vas a cambiar: %1$s |
| `entrenamiento_selector_aviso_rutina` | Tu rutina no cambia. Esto vale solo para este entrenamiento. |
| `entrenamiento_selector_buscar` | Buscar ejercicio |
| `entrenamiento_selector_borrar_cd` | Borrar búsqueda |
| `entrenamiento_selector_todos` | Todos |
| `entrenamiento_selector_ya_esta` | Ya está en tu entrenamiento |
| `entrenamiento_selector_ya_esta_cd` | %1$s, %2$s, ya está en tu entrenamiento |
| `entrenamiento_selector_item_cd` | %1$s, %2$s |
| `entrenamiento_selector_cargando` | Buscando ejercicios… |
| `entrenamiento_selector_resultados` (plurals) | one: 1 ejercicio · other: %d ejercicios |
| `entrenamiento_selector_sin_resultados_titulo` | No encontramos ejercicios |
| `entrenamiento_selector_sin_resultados_cuerpo` | Probá con otra palabra o con otro grupo muscular. |
| `entrenamiento_selector_limpiar` | Limpiar filtros |
| `entrenamiento_selector_sin_conexion_titulo` | Todavía no bajamos los ejercicios |
| `entrenamiento_selector_sin_conexion_cuerpo` | Conectate una vez para verlos. Después los vas a poder usar sin conexión. |
| `entrenamiento_selector_error_titulo` | No pudimos bajar los ejercicios |
| `entrenamiento_selector_error_cuerpo` | Probá de nuevo en un rato. |
| `entrenamiento_selector_vacio_titulo` | El catálogo está vacío |
| `entrenamiento_selector_vacio_cuerpo` | Todavía no hay ejercicios para elegir. |
| `entrenamiento_selector_reintentar` | Reintentar |
| `entrenamiento_selector_snackbar_sin_conexion` | Sin conexión. No pudimos revisar los ejercicios. |

Los nombres de los grupos musculares ("Pecho", "Espalda"…) vienen del catálogo en Room, no de `strings.xml`.

**Registrar serie**
| Clave | Texto |
|---|---|
| `entrenamiento_registrar_reemplaza_a` | Reemplaza a %1$s |
| `entrenamiento_registrar_extra_aviso` | Ejercicio extra. No cambia tu rutina. |
| `entrenamiento_registrar_ayuda_repeticiones` | Cargá las repeticiones para guardar. |

**Cronómetro y tarjeta de descanso**
| Clave | Texto |
|---|---|
| `entrenamiento_cronometro_siguiente_extra` | Siguiente: Serie %1$d (extra) |
| `entrenamiento_cronometro_sin_siguiente_ayuda` | Si no querés sumar más, omití el descanso y finalizá. |
| `entrenamiento_cronometro_registrar_extra` | Registrar serie %1$d (extra) |
| `entrenamiento_cronometro_listo_extra` | Listo, sumá otra serie o finalizá. |
| `entrenamiento_cronometro_listo_extra_cd` | Descanso terminado, podés sumar otra serie o finalizar. |
| `entrenamiento_sesion_descanso_terminado_extra_cd` | Descanso terminado, podés sumar otra serie o finalizar. Volver al cronómetro |

**Resumen y Hoy**
| Clave | Texto |
|---|---|
| `entrenamiento_resumen_cambiados` (plurals) | one: 1 ejercicio cambiado · other: %d ejercicios cambiados |
| `entrenamiento_resumen_extras` (plurals) | one: 1 ejercicio extra · other: %d ejercicios extra |
| `entrenamiento_resumen_variaciones_una` | Hiciste %1$s. Tu rutina sigue igual. |
| `entrenamiento_resumen_variaciones_ambas` | Hiciste %1$s y %2$s. Tu rutina sigue igual. |
| `entrenamiento_hoy_hiciste_mas` (plurals) | one: Hiciste 1 serie · other: Hiciste %d series |

El único error nuevo es `entrenamiento_sesion_cambiar_error` (escribir el reemplazo en Room, raro), que se muestra como `Snackbar` sin acción.

### 13.13 Lo que esto le exige a datos y dominio
Para `android-data-sync` y `android-ui` (la spec no escribe código):
1. **El reemplazo vive en la sesión, no en la copia del día.** `copiaDia` es la foto inmutable del día al empezar (10.2); el reemplazo se guarda aparte (por ejemplo, el ejercicio de catálogo elegido por cada `ejercicioRutinaId`) y se aplica al armar la vista. Nada de esto va a la outbox ni al backend: no hay operación "reemplazar".
2. **Qué se envía.** Cada serie ya lleva `ejercicioId` (el realmente hecho) y `ejercicioRutinaId` (D-37 y D-44): un reemplazo lleva el id del nuevo y el `ejercicioRutinaId` del planificado; un extra lleva `ejercicioRutinaId = null`. Sin cambios de contrato.
3. **Reglas de dominio puras** (testeables): `puedeReemplazar(ejercicio)` = 0 series; los ejercicios "en el entrenamiento" por id de catálogo; `siguienteTras` extendida (13.5); "cumple el último objetivo pendiente" para decidir si hay cronómetro; conteo de reemplazos **con series** y extras para Resumen.
4. **Catálogo del alumno en Room.** Hoy el catálogo lo sincroniza el flujo del coach. Para el alumno, `EjercicioRepository.sincronizar()` se llama junto con la descarga de la rutina al iniciar sesión (10.1), sin bloquear Hoy: si falla, no cambia nada visible hasta que el alumno abra el selector.
5. **Último valor por ejercicio.** `ultimaVezPorEjercicio` ya es por ejercicio del catálogo y alcanza para el nuevo.
6. **Descanso del extra:** 90 s como constante de dominio, no del servidor.

### 13.14 Criterios de aceptación de UX de la parte 10d
1. "Cambiar ejercicio" aparece solo en ejercicios planificados (o reemplazos) con 0 series; con una serie hecha desaparece, y si se la deshace vuelve a aparecer.
2. "Agregar un ejercicio" está siempre al final de la lista, antes de "Finalizar entrenamiento".
3. Agregar un extra y guardar su primera serie lleva 3 toques; las siguientes series del extra, 2; reemplazar, 2.
4. El selector se abre y filtra sin red con el catálogo en Room; sin catálogo y sin red muestra "Todavía no bajamos los ejercicios" con "Reintentar" (con tope de 10 s, sin spinner infinito); nunca bloquea registrar lo planificado.
5. En "Cambiar ejercicio" el grupo del original viene seleccionado y "Todos" lo amplía; un ejercicio que ya está en el entrenamiento lo dice por texto y no se puede elegir.
6. El reemplazo muestra series, descanso y rango heredados, el nombre nuevo y "Reemplaza a {original} solo en este entrenamiento."; no muestra nota ni carga sugerida.
7. "Última vez" y la precarga salen del ejercicio nuevo, nunca del original; en un extra sin historial peso y repeticiones arrancan vacíos y "Guardar serie" se habilita al cargar ambos.
8. El extra no muestra progreso "x de y" ni estado `Active`/`Pending`/`Completed`; lleva el chip de texto "Extra" y el conteo de series.
9. Tras una serie de un extra, el Cronómetro corre 90 s; sin planificados pendientes dice "Listo, sumá otra serie o finalizá." y el pie "Registrar serie {k} (extra)".
10. Elegir un ejercicio al cambiar vuelve a Sesión con foco en la tarjeta y anuncio de TalkBack; elegirlo al agregar abre Registrar serie y, si se sale sin guardar, no queda ningún extra.
11. La rutina no cambia: se lee en el selector, la tarjeta, Registrar serie y Resumen; al día siguiente Hoy y Entrenar muestran la rutina del coach.
12. Resumen suma los números de todas las series y muestra la línea de reemplazos/extras solo si los hubo; Hoy no muestra "{a} de {b}" con `a > b`.
13. Todo botón nuevo mide >= 48 dp; con fuente al 200 % a 320 dp nada se corta ni se superpone y los textos nuevos pasan a varias líneas.
14. Ningún texto nuevo usa "dieta", "tratamiento" ni "prescripción", y todos están en `strings.xml`.

### 13.15 Pendientes y decisiones a registrar
**Propuestas de esta spec (a confirmar o registrar en `docs/decisiones.md`, que esta spec no toca):**
1. El reemplazo no hereda nota ni carga sugerida, pero sí `pideRir`; el extra no pide RIR.
2. Un extra existe solo con su primera serie; un reemplazo con 0 series se guarda en la sesión y no se envía.
3. En "Cambiar ejercicio" el chip de grupo viene preseleccionado con el del original.
4. Fallo al escribir el reemplazo en Room (raro): `Snackbar` "No pudimos cambiar el ejercicio. Probá de nuevo." sin acción; el selector se queda abierto.
5. Regla de cronómetro precisada (13.5): las series de un extra siempre lo abren.
6. "Cambiar y registrar la primera serie" suma 4 toques en dos tareas. Si el usuario lo considera un solo recorrido, la alternativa es que elegir al cambiar abra directo Registrar serie (3 toques); se descartó para poder reemplazar un ejercicio futuro sin empezarlo.
7. Selector sin banner de sin conexión (difiere del coach, a propósito).

**Inconsistencia a corregir fuera de esta spec:** 0.7 y 10.6 dicen que el logout borra el catálogo; la limpieza de logout implementada lo conserva (es público). Manda lo implementado.

**Fuera de alcance:** que el coach vea en su seguimiento qué ejercicios cambió o sumó el alumno (parte de Progreso/seguimiento); el backend ya guarda los datos para hacerlo (D-37).
