# Engagement: racha, resumen semanal, tablero y alertas (parte 15c)

Alcance: cinco pantallas. Alumno: **tarjeta de racha en Hoy** y **"Tu semana"** (resumen semanal). Coach: **Tablero**, **Alertas de un alumno** y **Resumen semanal del alumno** (misma pantalla que "Tu semana" con otro título y sin acciones), más las dos tarjetas de entrada en el detalle del alumno. **No cubre** notificaciones push ni recordatorios al alumno (decisión de producto: `enRiesgoHoy` solo se ve dentro de la app; el coach ve las alertas al abrir el tablero), ni gráficos históricos, ni comparación entre alumnos.

Referencias: `docs/producto.md` §2, §6, §7, RF-04, RNF-03, RNF-15 a RNF-19; `docs/decisiones.md` D-157 a D-162 (racha, alertas, tablero); `docs/diseno/sistema-de-diseno.md` ("el sistema"); `docs/diseno/entrenamiento.md` (Hoy 3.4, fila de sincronización 0.5, antirrebote de 5 s, `GlassBottomNav`); `docs/diseno/alumnos.md` (listado, detalle del alumno, estados de red del coach 0.3); `docs/diseno/progreso.md` (formato de variación de peso, aviso de datos de salud); `docs/diseno/plan-alimentacion.md` (convenciones del coach).

**Visual: esta spec se armó sin abrir el Figma** (este agente no tiene acceso a Figma). La memoria del proyecto lista nodos coach de color (27:83, 34:2, 35:2, 38:89) y Hoy (3:222), y el sistema de diseño menciona una `GlassCard Small` "racha", así que **es probable que Hoy y alguna pantalla del coach existan**; no se verificó cuáles ni qué muestran. Toda pantalla de esta spec es **propuesta con el sistema de diseño**: racha en Hoy (probable en Figma, a cotejar), Tu semana, Tablero, Alertas y Resumen del alumno (sin confirmar). `android-ui` tiene que cotejar con los nodos y, si el Figma dice otra cosa, manda el Figma (decisión del usuario del 2026-10-19) con los ajustes de accesibilidad del sistema. Ver "A confirmar".

Contratos que consume la UI (ver pedido de la parte): `GET /api/alumno/engagement/racha`, `GET /api/coach/tablero`, `GET /api/alumnos/{id}/alertas`, `POST /api/alumnos/{id}/alertas/{alertaId}/vista`, `GET /api/alumno/engagement/resumen-semanal?semana=` y `GET /api/alumnos/{id}/resumen-semanal?semana=` (204 si no hay).

---

## 0. Notas transversales

### 0.1 Tono: nada alarmista ni culpabilizador
- Al **alumno** nunca se le habla de "perder", "fallar" ni "abandonar". La racha en riesgo es una **invitación** ("Hoy sumás un día si registrás algo"), sin rojo, sin signos de exclamación, sin ícono de alerta (`ic_alert` es del sistema de error). Una racha en 0 no es un fracaso: "Empezá una racha cuando quieras".
- Al **coach** se le informan hechos: "No registra actividad hace 3 días", "Perdió una racha de 5 días". Nada de "abandonó", "dejó", "faltó", "incumplió". El coach decide qué hacer; la app no sugiere un reproche ni un mensaje al alumno.
- La alerta es un **aviso para mirar**, no una falta. Ícono neutro (`ic_alert` en chip `Info` violeta, no rojo). El rojo (`errorContainer`) queda **solo para errores del sistema** (red, servidor).

### 0.2 Qué sale de Room y qué de la red
- **Alumno (racha y Tu semana):** la UI lee de Room (regla 1). La racha y los resúmenes semanales se **cachean** en Room con su marca `actualizadoEn` (cuándo se bajaron). La red solo los actualiza. Se pinta al instante con lo que haya.
- **Refresco de la racha:** al abrir Hoy (cada `ON_RESUME` de Hoy, con antirrebote de 60 s para no martillar al ir y volver de Entrenar) y **cuando la cola de salida se vacía** (el sincronizador avisa; la racha se vuelve a pedir). No hay polling. Hoy sí sigue la red en vivo (D-186): si la racha no pudo actualizarse sin conexión, se vuelve a pedir al volver la red.
- **Coach (Tablero, Alertas, Resumen del alumno):** de solo lectura salvo "Marcar vista". Se muestra la **última copia local** si existe (igual que `alumnos.md` 0.3) y se refresca al abrir. "Marcar vista" es una **llamada directa en línea** (no pasa por Room ni por la outbox: la regla 2 es del alumno).
- El tablero **genera** las alertas al leerse (D-159): abrirlo es lo que las crea. Por eso se refresca siempre al abrir, no solo con la caché.

### 0.3 Límite que hay que explicar sin alarmar (racha sin red)
Una comida o un entrenamiento registrado sin conexión **no mueve la racha hasta sincronizar**: la racha la calcula el servidor con los eventos que le llegan. Resolución:
- La tarjeta de racha muestra una línea `bodySmall` **solo si hay algo pendiente en la cola** (o sin red con datos sin enviar): "Lo que registraste sin conexión se suma a tu racha cuando se sincronice."
- No hay contador optimista local (no se sube la racha "por las dudas"): daría un número que el servidor después podría corregir. Se prefiere el dato correcto y la explicación.
- Si `enRiesgoHoy` es verdadero **y** hay registros pendientes, la línea de riesgo se reemplaza por la de pendientes: no se le dice "hoy sumás un día" a quien ya registró (ver 6.1).

### 0.4 "Actualizado hace X"
Texto `bodySmall` `textSecondary` al pie de la tarjeta de racha (y en las pantallas del coach, bajo el título de la lista), **solo cuando el dato es viejo o no se pudo actualizar**: sin conexión, o el último intento falló. Con red y dato fresco no se muestra (ruido). Formato: "Actualizado hace menos de 1 minuto" / "hace {n} min" / "hace {n} h" / "ayer" / "hace {n} días". Se recalcula al volver a componer la pantalla, no cada segundo.

### 0.5 Terminología
"Racha", "días activos", "adherencia", "plan de alimentación", "comida", "entrenamiento", "serie", "volumen", "alumno", "coach", "alerta", "resumen". Prohibido "dieta", "tratamiento", "prescripción". Los datos de la semana se llaman **"asignadas"** cuando vienen del plan (nunca "indicadas", "obligatorias").

### 0.6 Datos de salud (RNF-14, RNF-27)
- **El tablero no muestra peso ni datos de salud**: ni variación, ni fotos, ni restricciones. Tampoco las alertas.
- El **peso solo aparece en el resumen semanal** (propio del alumno y, para el coach, el del alumno, que ya ve el peso por la decisión de la parte 13). Si el alumno no dio el consentimiento, el backend manda `variacionPesoKg = null` y la fila dice lo mismo que sin datos (ver 6.2): no se distingue el motivo.
- Nunca se loguean estos valores (regla 9).

### 0.7 Barra inferior y navegación
- **Alumno:** sin cambios. Racha vive en Hoy; "Tu semana" se abre desde la tarjeta de racha y **oculta la barra inferior** (es una pantalla de lectura con navegación propia anterior/siguiente; se vuelve con "Volver" o con Atrás del sistema a Hoy).
- **Coach, decidido por el usuario (D-164)** (cambia la preentrega, que decía "desde el Dashboard se accede a Alumnos, Rutinas, Planes y Tablero"): el **Tablero es la pantalla inicial del coach** y se suma una barra inferior de **2 destinos: Tablero y Alumnos**, reutilizando `GlassBottomNav` (recibe la lista de destinos, no cambia). Se oculta en el detalle del alumno y en todo lo que cuelga de él (Alertas, Resumen, constructores). **Rutinas y Planes** quedan accesibles hoy desde el detalle del alumno (el plan ya entra por ahí, `plan-alimentacion.md`); no hay biblioteca de rutinas ni de planes (cada una es de un alumno), así que no necesitan entrada propia.
- Íconos nuevos: `ic_layout_dashboard` (Tablero) e `ic_users` (Alumnos), Lucide, trazo 2.
- Atrás del sistema: en Tablero sale de la app (es la raíz); en Alumnos vuelve a Tablero.

### 0.8 Íconos nuevos (Lucide, trazo 2, solo los usados)
`ic_flame` (racha), `ic_layout_dashboard`, `ic_users`, `ic_chevron_left` / `ic_chevron_right` (ya existe `ic_chevron_right`; el izquierdo se suma para la navegación de semanas), `ic_calendar`. Reutilizados: `ic_alert`, `ic_check`, `ic_arrow_left`, `ic_arrow_up`, `ic_arrow_down` (de `progreso.md`). Mientras no existan, el texto ya cubre el significado.

---

## 1. Objetivo

| Pantalla | Pregunta o tarea | RF |
|---|---|---|
| Tarjeta de racha (Hoy) | "¿Cómo vengo esta semana y estoy sumando?" Se lee en 2 s sin tocar nada | RF-04 (racha, lado alumno) y §3 "Engagement: pantalla Hoy, racha" |
| Tu semana | "¿Cómo me fue la semana pasada?": entrenamientos, series, volumen, comidas, racha, peso | §3 Engagement (resumen semanal); sin RF numerado propio, a confirmar (pregunta 2) |
| Tablero | "¿A quién tengo que mirar hoy?" en una pasada | RF-04 |
| Alertas del alumno | "¿Qué avisos tiene este alumno y cuáles ya vi?"; marcar vista | RF-04 |
| Resumen semanal del alumno | "¿Cómo le fue a este alumno la semana?" | RF-04 (detalle del alumno) y §3 |

## 2. Usuario y contexto

- **Alumno** (racha y Tu semana): la racha se ve de pasada al abrir Hoy, de pie, con una mano; **no compite con "Empezá"**, que sigue siendo lo primero y vive fijo en el pie. "Tu semana" se abre en un momento más tranquilo (casa, descanso) pero igual con una mano y a veces sin red: 20 a 60 s.
- **Coach** (Tablero, Alertas, Resumen): sentado y con conexión; "consulta el tablero en ratos cortos" (§1), de 5 a 30 alumnos: **densidad** y velocidad por encima de la comodidad del pulgar. Aun así, la acción repetida (entrar a un alumno) tiene filas grandes y la acción "Marcar vista" va en el borde inferior de cada tarjeta de alerta. 48 dp y contraste AA no se negocian.
- Degradé `Default` en todas. Tablero y Alertas del coach no son offline-first: leen la última copia local, pero lo que importa es lo reciente.

## 3. Jerarquía

**Tarjeta de racha (Hoy)** — Principal: **la racha actual en días** (`NumeralMedium`) con la llama. Secundario: máxima, días activos de la semana (barra de 7), y la línea de riesgo. Oculto: fecha de última actividad (no se muestra al alumno; el dato queda para el coach). Va **debajo** de la tarjeta "Te toca" y fuera del pie: no empuja el botón "Empezá" ni cambia el conteo de toques.

**Tu semana** — Principal: **"Entrenaste {n} veces"** (el dato más frecuente) en una tarjeta grande arriba, y la semana que se está viendo en la cabecera con los botones de navegación **abajo** (zona del pulgar). Secundario: series, volumen, comidas con adherencia, racha al cierre. Terciario: peso (variación) y "calculado el…". Oculto: nada.

**Tablero** — Principal: **qué alumnos necesitan atención** (grupo "Para mirar" arriba, con inactivo y alertas) y entrar a uno. Secundario: entrenamientos, adherencia, racha y última actividad de cada fila. Oculto: peso y todo dato de salud (nunca), el detalle de las alertas (se abre en la pantalla del alumno).

**Alertas del alumno** — Principal: las **abiertas**, arriba, cada una con su texto y "Marcar vista". Secundario: las vistas (grupo aparte, más tenue, sin acción). Oculto: nada.

**Resumen semanal del alumno** — Igual que Tu semana, sin la tarjeta de racha en Hoy ni navegación de pestañas; título con el nombre.

## 4. Layout

### 4.1 Tarjeta de racha (en Hoy, debajo de "Te toca")
```
│ ┌──────────────────────────────────────┐ │
│ │ 🔥 Tu racha                           │ │  GlassCard Small; label labelSmall + ic_flame
│ │ 5 días                                │ │  NumeralMedium (tabular) + "días" bodyMedium
│ │ Tu máxima fue de 12 días              │ │  bodySmall, textSecondary
│ │ ▰▰▰▰▱▱▱  4 de 7 días activos          │ │  GlassProgressBar (4/7) + texto bodySmall
│ │ Hoy sumás un día si registrás algo.   │ │  bodySmall (solo si enRiesgoHoy)
│ │ Actualizado hace 3 h                  │ │  bodySmall (solo sin red / dato viejo)
│ │ [ Ver tu semana  › ]                  │ │  GlassTextButton, alto >= 48
│ └──────────────────────────────────────┘ │
```
Orden en Hoy (de arriba hacia abajo): saludo, fila de sincronización, tarjeta "Te toca", **tarjeta de racha**, `[Empezá]` fijo en el pie, barra inferior. Con `enRiesgoHoy` la línea de riesgo **no** cambia el color de la tarjeta ni agrega ícono de aviso; usa `bodySmall` `textPrimary` (el contraste lo da el texto, no el color).

### 4.2 Tu semana (alumno) y Resumen semanal (coach)
```
┌──────────────────────────────────────────┐
│ ←            Tu semana                    │  GlassTopBar (coach: nombre del alumno + "Resumen semanal")
├──────────────────────────────────────────┤
│ 26 oct al 1 nov                           │  titleMedium (heading), foco de la navegación
│ Semana pasada                             │  bodySmall: "Semana pasada" / "Hace {n} semanas"
│ ┌──────────────────────────────────────┐ │
│ │ Entrenaste                            │ │  GlassCard Normal
│ │ 4 veces                               │ │  NumeralLarge
│ │ 18 series · 12.450 kg de volumen      │ │  bodyMedium
│ └──────────────────────────────────────┘ │
│ ┌──────────────────────────────────────┐ │
│ │ Comidas                               │ │
│ │ 17 de 21 asignadas registradas        │ │  titleSmall
│ │ ▰▰▰▰▰▰▰▰▱▱  81 % de adherencia        │ │  GlassProgressBar + texto
│ └──────────────────────────────────────┘ │
│ ┌──────────────────────────────────────┐ │
│ │ Racha al cierre         5 días        │ │  fila clave/valor (48 dp si fuera clickeable; no lo es)
│ │ Peso        ▼ Bajaste 0,8 kg          │ │  texto + flecha; "Sin datos de peso" si null
│ └──────────────────────────────────────┘ │
│ Calculado el lun 2 nov a las 08:14.       │  bodySmall textSecondary
│ Lo que se sincronice después puede no     │
│ aparecer.                                 │
│                                            │
│ [ ‹ Semana anterior ]  [ Semana siguiente › ]│  2 GlassCompactButton (48 dp de área), borde inferior
└──────────────────────────────────────────┘
```
Los botones de semana van **al pie fijo** (zona del pulgar), no en la cabecera. No hay barra inferior de navegación en esta pantalla. El primer botón o el segundo se deshabilitan según 6.2.

### 4.3 Tablero (coach)
```
┌──────────────────────────────────────────┐
│ Tablero                                   │  GlassTopBar (sin volver: es raíz)
│ Actualizado hace 5 min                    │  bodySmall (solo sin red / dato viejo)
├──────────────────────────────────────────┤
│ Para mirar (2)                            │  titleMedium (heading)
│ ┌──────────────────────────────────────┐ │
│ │ (JP) Julia Pérez                    › │ │  GlassCard Normal clickable; avatar decorativo
│ │ [⚠ Sin actividad] [2 alertas]         │ │  GlassStatusChip Info (+ic_alert) y Neutral
│ │ Entrenó 0 veces · Adherencia 20 %     │ │  bodyMedium
│ │ Racha 0 días · Última actividad:      │ │
│ │ hace 5 días                           │ │
│ └──────────────────────────────────────┘ │
│ Al día (8)                                │  titleMedium (heading)
│ ┌──────────────────────────────────────┐ │
│ │ (TM) Tomás Medina                   › │ │
│ │ Entrenó 3 veces · Adherencia 85 %     │ │
│ │ Racha 5 días · Última actividad: hoy  │ │
│ └──────────────────────────────────────┘ │
│                 ⋮                          │
├──────────────────────────────────────────┤
│   (● Tablero)            Alumnos          │  GlassBottomNav (2 destinos)
└──────────────────────────────────────────┘
```
Cada fila es **una tarjeta clickeable** (≥ 48 dp, se funde en una sola lectura de TalkBack). Sin botones dentro de la tarjeta: tocar abre el detalle del alumno. El detalle es de `alumnos.md` 5; se le suman las dos tarjetas de 4.5.

### 4.4 Alertas del alumno (coach)
```
┌──────────────────────────────────────────┐
│ ←  Alertas · Julia Pérez                  │  GlassTopBar
├──────────────────────────────────────────┤
│ Abiertas (2)                              │  titleMedium (heading)
│ ┌──────────────────────────────────────┐ │
│ │ [⚠ Sin actividad]                     │ │  GlassStatusChip Info + ic_alert (tipo)
│ │ No registra actividad hace 5 días.    │ │  titleSmall
│ │ Semana del 2 nov · Aviso del 6 nov    │ │  bodySmall
│ │ [        Marcar vista        ]        │ │  GlassCompactButton (área 48 dp), ancho completo
│ └──────────────────────────────────────┘ │
│ ┌──────────────────────────────────────┐ │
│ │ [Racha]                               │ │
│ │ Perdió una racha de 5 días.           │ │
│ │ ...                                   │ │
│ └──────────────────────────────────────┘ │
│ Vistas (3)                                │  titleMedium; tarjeta Pending, sin botón
│ ┌──────────────────────────────────────┐ │
│ │ ✓ Sin entrenar · Vista el 28 oct      │ │
│ └──────────────────────────────────────┘ │
└──────────────────────────────────────────┘
```
Sin red: "Marcar vista" queda **deshabilitado** y arriba aparece el aviso (6.4).

### 4.5 Entrada desde el detalle del alumno (cambio a `alumnos.md` 5.4)
Dos tarjetas clickeables **arriba del formulario**, debajo del chip de estado ("Activo / Alumno desde…"), con alto ≥ 48 dp:
```
│ ┌──────────────────────────────────────┐ │
│ │ Alertas                  [2 abiertas]›│ │  GlassCard Normal clickable; GlassStatusChip Info
│ ├──────────────────────────────────────┤ │
│ │ Resumen semanal                      ›│ │
│ └──────────────────────────────────────┘ │
```
El chip "2 abiertas" sale del tablero ya cargado o de la caché; no hace una llamada extra solo para el contador. Si no se conoce, no se dibuja el chip (la tarjeta sigue siendo "Alertas").

## 5. Componentes

**Reutilizados:** `GlassScreen` (`Default`), `GlassTopBar`, `GlassCard` (`Small` para la racha, `Normal`, `Pending` para alertas vistas, clickable en tablero y detalle), `GlassProgressBar` (días activos y adherencia), `GlassStatusChip` (`Info` para "Sin actividad" y tipos de alerta, `Neutral` para el contador, `Positive` no se usa aquí), `GlassCompactButton` ("Marcar vista", semana anterior y siguiente), `GlassTextButton` ("Ver tu semana", "Reintentar"), `GlassPrimaryButton` (solo en estados vacíos con acción), `GlassErrorBanner` (solo errores del sistema), `GlassBottomNav` (2 destinos del coach), `Snackbar` M3, `GlassDialog` no se usa.

**Nuevos** (todos justificados; ninguno global salvo la fila de métrica):
- **`StreakCard`**: composición de `GlassCard Small` con llama, numeral, barra y líneas. **Justificación:** no existe una tarjeta que combine número, barra de 7 y estado de riesgo. Es una composición de piezas existentes, sin estilo nuevo.
- **`WeekSummaryContent`**: el cuerpo de "Tu semana"; **lo comparten alumno y coach** (título y navegación por parámetro). Evita dos pantallas casi iguales.
- **`StudentOverviewCard`** (fila del tablero): `GlassCard Normal` clickable con avatar decorativo (como `alumnos.md` 2.5: tokens de `Avatar` sin interacción propia), nombre, chips y dos líneas de datos. **Justificación:** tiene un orden de lectura TalkBack propio ("Julia Pérez, sin actividad, 2 alertas abiertas, …").
- **Fila clave/valor** (`MetricRow`): etiqueta `bodyMedium` `textSecondary` + valor `titleSmall`; **a 200 % pasa a dos líneas** (etiqueta arriba, valor abajo).
- **Íconos:** ver 0.8.
- No hay variante "advertencia" amarilla de `GlassStatusChip` (decisión consciente: un tercer color de estado es otro acento; "Sin actividad" y alertas usan `Info` violeta + `ic_alert` + texto). Pregunta abierta 6.

## 6. Estados

### 6.1 Tarjeta de racha (Hoy)
| Estado | Qué se ve |
|---|---|
| **Cargando (con datos de Room)** | Pinta al instante lo cacheado. Con Room vacío y primera vez: la tarjeta aparece con tres bloques `glassSmall` (esqueleto) con tope de 10 s; luego pasa a "Error" o "Sin conexión". **Nunca bloquea Hoy**: el resto de la pantalla y "Empezá" ya están disponibles |
| **Contenido** | 4.1 |
| **Racha en 0 / nueva** | `rachaActual = 0`: "Todavía no tenés racha" + "Registrá un entrenamiento o una comida para empezarla." La máxima se muestra si `rachaMaxima > 0`: "Tu máxima fue de {n} días". Barra con `diasActivosEstaSemana` |
| **Vacío (alumno sin ninguna actividad todavía)** | `rachaMaxima = 0` y `ultimaActividad = null`: "Empezá tu racha" + "Cada día que registrés un entrenamiento o una comida suma." Sin barra de 7 |
| **En riesgo (`enRiesgoHoy`)** | Línea: "Hoy sumás un día si registrás un entrenamiento o una comida." Sin color nuevo, sin ícono de alerta. Si hay registros pendientes de sincronizar, **se reemplaza** por la línea de 0.3 |
| **Sin conexión** | Se ve lo cacheado + "Actualizado hace {X}". Sin banner rojo (no es un error). La fila de sincronización de Hoy ya dice "Sin conexión. Todo se guarda en tu celular." |
| **Pendiente de sincronizar** | Línea de 0.3: "Lo que registraste sin conexión se suma a tu racha cuando se sincronice." La racha **no se mueve** hasta que la cola se vacíe; al vaciarse se refresca sola. El antirrebote de 5 s de Hoy (0.5 de `entrenamiento.md`) aplica: no se muestra con señal si se sincroniza enseguida |
| **Error al actualizar (servidor)** | Se mantiene lo cacheado + "No pudimos actualizar tu racha." (`bodySmall`, no banner) + "Actualizado hace {X}". Reintenta al próximo refresco. Sin caché: tarjeta con "No pudimos mostrar tu racha." y `GlassTextButton` "Reintentar" |
| **Error de lectura local (raro)** | Igual que el último: "No pudimos mostrar tu racha." + "Reintentar" |

La racha **nunca** hace fallar ni demorar Hoy: si algo de la tarjeta falla, el resto de Hoy sigue.

### 6.2 Tu semana / Resumen semanal del alumno
| Estado | Qué se ve |
|---|---|
| **Cargando (con datos de Room)** | Si la semana pedida está en la caché: se pinta al instante. Si no, esqueleto de 3 tarjetas `glassNormal` con tope de 10 s. La cabecera de semana y los botones de navegación están siempre |
| **Contenido** | 4.2 |
| **Semana sin actividad (ceros)** | Se muestra todo en 0 ("Entrenaste 0 veces", "0 de {n} asignadas registradas", "Racha al cierre 0 días") y, debajo de la tarjeta grande, "Esta semana no hubo registros." Sin juicio. `comidasAsignadas = 0`: en lugar de la barra, "No tenías comidas asignadas esta semana." |
| **Adherencia `null`** | No hay plan o no había comidas asignadas: se omite la barra y el porcentaje; queda "Sin comidas asignadas esta semana." |
| **Peso `null`** | Fila "Peso: Sin datos de peso esta semana." (no se esconde la fila: así no parece que falta información de la app). Alumno y coach igual |
| **Vacío (204)** | El alumno no tiene ninguna semana cerrada que mostrar: ícono `ic_calendar` + "Todavía no hay resumen" + "Cuando termine tu primera semana completa vas a ver cómo te fue." Sin botones de semana. Si el 204 llega al **navegar a una semana anterior**: "No hay resumen de esa semana." + `GlassTextButton` "Volver a la semana siguiente"; el botón "Semana anterior" queda deshabilitado en esa semana |
| **Límites de navegación** | "Semana siguiente" deshabilitado en la **última semana cerrada** (la actual no tiene resumen: está en curso). "Semana anterior" deshabilitado a las 12 semanas hacia atrás o al llegar a un 204. Un botón deshabilitado **dice por qué** (texto bajo los botones, `bodySmall`: "Es la última semana cerrada." / "No hay resúmenes más atrás.") |
| **Sin conexión** | Con la semana en caché: se muestra con "Actualizado hace {X}" (la foto no cambia, ver abajo). Sin caché: "Sin conexión. No pudimos traer el resumen de esta semana." + "Reintentar"; los botones de semana siguen activos (llevan a otra semana cacheada si hay) |
| **Error (servidor, 5xx)** | `GlassErrorBanner` "No pudimos cargar el resumen. Probá de nuevo." + "Reintentar" debajo; si había caché, se ve arriba del banner |
| **Pendiente de sincronizar** | No aplica a la pantalla (solo lectura). **Salvo:** si hay registros sin enviar de esa semana (cola no vacía), una línea `bodySmall` "Tenés registros sin enviar: pueden no estar en este resumen." (solo en la última semana cerrada, la única que puede estar afectada) |
| **Foto del momento** | `calculadoEn` se muestra siempre ("Calculado el lun 2 nov a las 08:14") y la nota "Lo que se sincronice después puede no aparecer." El resumen es una foto de la **primera lectura**: un registro sincronizado más tarde no lo cambia, y la UI no promete lo contrario. Volver a pedirlo no lo recalcula |

Coach: igual, con estos cambios de texto y de contexto: título con el nombre, textos en tercera persona ("Entrenó 4 veces", "17 de 21 comidas asignadas registradas", "Bajó 0,8 kg"), sin la línea de registros pendientes (no hay cola del alumno visible). Sin caché y sin red: el mismo "Sin conexión" con "Reintentar".

### 6.3 Tablero
| Estado | Qué se ve |
|---|---|
| **Cargando (con datos de Room)** | Si hay copia: lista al instante, con "Actualizado hace {X}" mientras refresca solo si ya pasaron > 1 min. Sin copia: esqueleto de 4 tarjetas con tope de 10 s (RNF-03: < 2 s con 30 alumnos) |
| **Contenido** | 4.3, agrupado en "Para mirar" (inactivo o con alertas abiertas) y "Al día". Dentro de cada grupo, por nombre. Si todos están al día no se dibuja "Para mirar" y se muestra arriba "Todos tus alumnos están al día." (`bodyMedium`) |
| **Vacío (sin alumnos activos)** | "Todavía no tenés alumnos para seguir" + "Agregá a tu primer alumno y vas a ver acá cómo viene cada uno." + `GlassPrimaryButton` "Agregar alumno" (lleva al alta, `alumnos.md` 3) |
| **Alumno sin actividad todavía** (`ultimaActividad = null`) | "Sin actividad todavía" (en lugar de "hace X días"); chip "Sin actividad" solo si `inactivo`. No dispara tono de alarma: el alumno puede ser recién invitado |
| **Adherencia `null`** | "Sin plan de alimentación" (no 0 %) |
| **Sin conexión** | Se ve la copia local con aviso `GlassErrorBanner` compacto informativo (como `alumnos.md` 2.6): "Estás sin conexión. Mostrando los últimos datos." Sin copia: "Sin conexión. No pudimos traer tu tablero." + "Reintentar" |
| **Error** | `GlassErrorBanner` "No pudimos cargar el tablero. Probá de nuevo." + `GlassTextButton` "Reintentar". Con copia local, la lista sigue arriba |
| **Pendiente de sincronizar** | No aplica (solo lectura) |
| **429 por límite de pedidos (si se agrega rate limiting, D-20)** | "Hiciste muchos pedidos seguidos. Esperá un momento y probá de nuevo." |

Un solo pedido lleva todo el tablero; no se pide por alumno.

### 6.4 Alertas del alumno
| Estado | Qué se ve |
|---|---|
| **Cargando** | Copia local al instante; sin copia, esqueleto de 3 tarjetas con tope de 10 s |
| **Contenido** | 4.4. Abiertas arriba (orden de más nueva a más vieja, como las devuelve la API); vistas abajo, `Pending`, sin botón, con "Vista el {fecha}" |
| **Vacío** | "No hay alertas de {nombre}" + "Cuando haya algo para mirar, aparece acá." |
| **Solo vistas** | Se omite "Abiertas" y se muestra "No tenés alertas abiertas de {nombre}." arriba de "Vistas" |
| **Sin conexión** | Aviso informativo "Estás sin conexión. Mostrando los últimos datos." y **"Marcar vista" deshabilitado** con texto debajo del botón: "Para marcar una alerta como vista necesitás conexión." (texto en la tarjeta, no solo el estado deshabilitado). Sin copia: "Sin conexión. No pudimos traer las alertas." + "Reintentar" |
| **Marcando** | Mientras responde el `POST`: el botón de **esa** tarjeta muestra `loading` y se deshabilita (las demás siguen disponibles); no bloquea la pantalla |
| **Marcada** | La tarjeta pasa de "Abiertas" a "Vistas" al instante con el dato del servidor; `Snackbar` "Alerta marcada como vista." (sin "Deshacer": no hay endpoint para reabrir, y la alerta no se regenera la misma semana por RF-04). Háptica `CONFIRM`. Es idempotente: si dos coaches o dispositivos la marcan, ambos ven "vista" |
| **Error al marcar** | `GlassErrorBanner` compacto dentro de **esa** tarjeta: "No pudimos marcar la alerta. Probá de nuevo." y el botón vuelve. Si es **404** (alumno o alerta no accesible): "Esta alerta ya no está disponible." y se refresca la lista |
| **Error al cargar** | `GlassErrorBanner` "No pudimos cargar las alertas. Probá de nuevo." + "Reintentar"; 404: "No encontramos a este alumno." + "Volver" (mismo criterio que `alumnos.md` 5.6) |
| **Pendiente de sincronizar** | No aplica: "Marcar vista" es una llamada en línea, no una acción en cola |

### 6.5 Entrada desde el detalle del alumno
Las dos tarjetas están siempre. Sin conexión no se deshabilitan: abren las pantallas, que muestran su propio estado sin conexión.

## 7. Interacciones

**Conteo de toques** (convención 0.2 de `entrenamiento.md`):
- **La racha no agrega toques a ninguna tarea del alumno.** Ícono → Hoy → "Empezá" sigue igual (1 toque desde Hoy). La racha es solo lectura, 0 toques.
- **Ver Tu semana:** Hoy → "Ver tu semana" = **1 toque**. Cada semana anterior o siguiente = 1 toque.
- **Coach, ver el estado de todos:** abrir la app = 0 toques (el Tablero es la inicial).
- **Coach, entrar a un alumno:** 1 toque (fila del tablero). **Ver sus alertas:** 2 toques (alumno, tarjeta "Alertas"). **Marcar una alerta como vista:** 3 toques desde el tablero (alumno, "Alertas", "Marcar vista"); el último es el que cambia datos.
- **Ver el resumen de un alumno:** 2 toques (alumno, "Resumen semanal").

**Gestos:** sin gestos obligatorios. Tu semana: deslizar lateral para cambiar de semana es **opcional** (alternativa: los botones); no se agrega en esta parte para no sumar un camino sin ser necesario. Pull-to-refresh en Tablero y Alertas del coach (alternativa visible: "Reintentar" en error); en el alumno, la racha no tiene pull-to-refresh (se refresca sola al abrir y al vaciarse la cola).

**Háptica y sonido:**
- Marcar vista: `CONFIRM` al volver la respuesta; `REJECT` en error. Sin sonido.
- Racha: **ninguna** háptica ni animación al abrir Hoy (no es un premio). Sin confeti ni conteo animado: el número aparece ya formado.
- Los botones de semana hacen un tic corto al cambiar de semana. Sin sonidos custom en nada de esta parte.

**Pantalla encendida:** no se modifica.

**Atrás del sistema:** Tu semana vuelve a Hoy; Resumen del alumno y Alertas vuelven al detalle del alumno; el detalle vuelve al origen (Tablero o Alumnos).

## 8. Textos (`strings.xml`, rioplatense con voseo)

### Tarjeta de racha (alumno)
- Etiqueta: "Tu racha"
- Valor: "{n} días" / "1 día"
- Máxima: "Tu máxima fue de {n} días" / "Tu máxima fue de 1 día"
- Días activos: "{n} de 7 días activos esta semana" / "1 de 7 días activos esta semana"
- En riesgo: "Hoy sumás un día si registrás un entrenamiento o una comida."
- Racha en 0: "Todavía no tenés racha" / "Registrá un entrenamiento o una comida para empezarla."
- Primera vez: "Empezá tu racha" / "Cada día que registrés un entrenamiento o una comida suma."
- Pendiente: "Lo que registraste sin conexión se suma a tu racha cuando se sincronice."
- Actualizado: "Actualizado hace menos de 1 minuto" / "Actualizado hace {n} min" / "Actualizado hace {n} h" / "Actualizado ayer" / "Actualizado hace {n} días"
- Error con caché: "No pudimos actualizar tu racha."
- Error sin caché: "No pudimos mostrar tu racha." / "Reintentar"
- Acción: "Ver tu semana"

### Tu semana (alumno)
- Título: "Tu semana"
- Rango: "{dia} {mes} al {dia} {mes}" (ejemplo "26 oct al 1 nov"); relativo: "Semana pasada" / "Hace {n} semanas"
- Tarjeta principal: "Entrenaste" / "{n} veces" / "1 vez"; "{s} series · {v} kg de volumen" / "1 serie · …"
- Comidas: "Comidas" / "{r} de {a} asignadas registradas" / "1 de {a} …" / "{p} % de adherencia" / "Sin comidas asignadas esta semana."
- Racha: "Racha al cierre" / "{n} días"
- Peso: "Peso" / "Bajaste {n} kg" / "Subiste {n} kg" / "Sin cambios en el peso" / "Sin datos de peso esta semana." (neutros, mismo criterio que `progreso.md`, sin "perdiste" ni "engordaste")
- Cálculo: "Calculado el {fecha} a las {HH:mm}." / "Lo que se sincronice después puede no aparecer."
- Sin actividad: "Esta semana no hubo registros."
- Pendientes: "Tenés registros sin enviar: pueden no estar en este resumen."
- Botones: "Semana anterior" / "Semana siguiente"
- Límites: "Es la última semana cerrada." / "No hay resúmenes más atrás."
- Vacío (204): "Todavía no hay resumen" / "Cuando termine tu primera semana completa vas a ver cómo te fue."
- Vacío al navegar: "No hay resumen de esa semana." / "Volver a la semana siguiente"
- Sin conexión sin caché: "Sin conexión. No pudimos traer el resumen de esta semana." / "Reintentar"
- Error: "No pudimos cargar el resumen. Probá de nuevo." / "Reintentar"

### Resumen semanal (coach)
- Título de barra: "{nombre}" con subtítulo/encabezado "Resumen semanal"
- "Entrenó {n} veces" / "1 vez"; "{s} series · {v} kg de volumen"
- "{r} de {a} comidas asignadas registradas" / "{p} % de adherencia" / "Sin comidas asignadas esta semana."
- "Racha al cierre" / "{n} días"
- "Peso" / "Bajó {n} kg" / "Subió {n} kg" / "Sin cambios en el peso" / "Sin datos de peso esta semana."
- "Esta semana no hubo registros."
- Vacío (204): "Todavía no hay resumen de {nombre}" / "Va a aparecer cuando termine su primera semana completa."
- Resto (navegación, errores, sin conexión): los del alumno.

### Tablero
- Título: "Tablero"; barra inferior: "Tablero" / "Alumnos"
- Grupos: "Para mirar ({n})" / "Al día ({n})"; todos al día: "Todos tus alumnos están al día."
- Chips: "Sin actividad" / "{n} alertas" / "1 alerta"
- Datos: "Entrenó {n} veces esta semana" / "Entrenó 1 vez esta semana" / "No entrenó esta semana" (hecho, no reproche) / "Adherencia {p} %" / "Sin plan de alimentación" / "Racha {n} días" / "Racha 1 día" / "Sin racha"
- Última actividad: "Última actividad: hoy" / "ayer" / "hace {n} días" / "Sin actividad todavía"
- Actualizado: igual que la racha ("Actualizado hace {X}")
- Vacío: "Todavía no tenés alumnos para seguir" / "Agregá a tu primer alumno y vas a ver acá cómo viene cada uno." / "Agregar alumno"
- Sin conexión: "Estás sin conexión. Mostrando los últimos datos." / sin copia: "Sin conexión. No pudimos traer tu tablero." / "Reintentar"
- Error: "No pudimos cargar el tablero. Probá de nuevo." / "Reintentar"
- Límite de pedidos: "Hiciste muchos pedidos seguidos. Esperá un momento y probá de nuevo."

### Alertas
- Tarjeta del detalle: "Alertas" / "{n} abiertas" / "1 abierta"; "Resumen semanal"
- Título de pantalla: "Alertas" (con el nombre del alumno)
- Secciones: "Abiertas ({n})" / "Vistas ({n})"
- Tipos (chip): INACTIVIDAD "Sin actividad", SIN_ENTRENAR "Sin entrenar", RACHA_PERDIDA "Racha cortada"
- Mensajes: INACTIVIDAD "No registra actividad hace {valor} días." (valor = 1: "No registra actividad desde ayer."); SIN_ENTRENAR "No registró entrenamientos esta semana."; RACHA_PERDIDA "Tuvo una racha de {valor} días que se cortó."
- Fechas: "Semana del {fecha}" / "Aviso del {fecha}" / "Vista el {fecha}"
- Acción: "Marcar vista" (contentDescription con contexto, ver 9)
- Éxito: "Alerta marcada como vista."
- Sin red: "Estás sin conexión. Mostrando los últimos datos." / bajo el botón: "Para marcar una alerta como vista necesitás conexión."
- Vacío: "No hay alertas de {nombre}" / "Cuando haya algo para mirar, aparece acá."
- Solo vistas: "No tenés alertas abiertas de {nombre}."
- Errores: "No pudimos cargar las alertas. Probá de nuevo." / "No pudimos marcar la alerta. Probá de nuevo." / "Esta alerta ya no está disponible." / "No encontramos a este alumno." / "Reintentar" / "Volver"

Prohibido en todos los textos: "dieta", "tratamiento", "prescripción"; y, por 0.1, "abandonó", "faltó", "fallaste", "perdiste tu racha", "incumplió", "alerta roja". Las palabras de plurales (días, veces) usan `plurals` de Android, no concatenación.

## 9. Accesibilidad

**Orden de lectura en TalkBack**
- **Hoy (racha):** ... "Te toca" → tarjeta de racha (una sola lectura fusionada) → "Ver tu semana" → "Empezá" → barra inferior. Lectura de la tarjeta: "Tu racha, 5 días. Tu máxima fue de 12 días. 4 de 7 días activos esta semana. Hoy sumás un día si registrás un entrenamiento o una comida. Actualizado hace 3 horas."
- **Tu semana:** título (heading) → rango de semana (heading, "Semana del 26 de octubre al 1 de noviembre, semana pasada") → "Entrenaste" (tarjeta fusionada: "Entrenaste 4 veces, 18 series, 12.450 kilos de volumen") → Comidas (fusionada: "Comidas, 17 de 21 asignadas registradas, 81 por ciento de adherencia") → Racha al cierre → Peso → "Calculado el…" → "Semana anterior" → "Semana siguiente".
- **Tablero:** título (heading) → "Para mirar" (heading) → filas → "Al día" (heading) → filas → barra inferior. Cada fila es un solo foco: "Julia Pérez, sin actividad, 2 alertas abiertas, entrenó 0 veces esta semana, adherencia 20 por ciento, racha 0 días, última actividad hace 5 días. Botón, abre el detalle".
- **Alertas:** título → "Abiertas" (heading) → cada tarjeta fusionada ("Sin actividad: no registra actividad hace 5 días. Semana del 2 de noviembre.") seguida de su botón → "Vistas" (heading) → tarjetas.

**`contentDescription` y semántica**
- Llama de la racha: decorativa (`null`); el texto ya dice "racha".
- Barra de días activos: `progressBarRangeInfo` 4 de 7 + `stateDescription` "4 de 7 días activos esta semana" (no se lee dos veces: el texto vecino se une a la tarjeta con `mergeDescendants` y la barra queda como parte de la descripción única).
- Barra de adherencia: `stateDescription` "81 por ciento de adherencia".
- Flechas de peso: decorativas; el texto "Bajaste 0,8 kg" lo dice. Los kilos y los números se leen con "kilos" y "coma" (convención de `progreso.md`).
- **"Marcar vista":** `contentDescription` "Marcar como vista la alerta de {tipo} de {nombre}" (el botón visible es solo "Marcar vista", ambiguo si hay varios). Deshabilitado: `stateDescription` "No disponible sin conexión".
- "Semana anterior" / "Semana siguiente": `contentDescription` que empieza con el texto visible y suma la semana de destino ("Semana anterior, del 12 de octubre al 18 de octubre"; WCAG 2.5.3, Voice Access). Deshabilitados: el motivo se lee una sola vez, con el texto visible debajo de los botones (sin `stateDescription` en el botón).
- Chips de tipo y de "Sin actividad": texto, se funden en la fila; `ic_alert` decorativo.
- Aviso de sin conexión y banners de error: `liveRegion = Polite`. Snackbar "Alerta marcada como vista.": anunciado.
- Barra inferior: "Tablero, pestaña 1 de 2" / "Alumnos, pestaña 2 de 2".
- Esqueletos: ocultos a TalkBack con `stateDescription` "Cargando" en el contenedor.

**Nada depende solo del color:** "inactivo" = chip con texto "Sin actividad" + ícono; alertas abiertas/vistas = secciones con título y texto "Vista el…"; racha en riesgo = texto; variación de peso = texto + flecha.

**Fuente al 200 % a 320 dp**
- `NumeralLarge` y `NumeralMedium` se reacomodan en varias líneas; sin alturas fijas (`heightIn(min)`).
- Las filas de métrica pasan a dos líneas (etiqueta arriba, valor abajo).
- Tarjeta del tablero: los chips pasan a `FlowRow`; las dos líneas de datos pasan a una por dato; nunca se trunca con ellipsis el nombre del alumno (hasta 3 líneas).
- Botones "Semana anterior" y "Semana siguiente": se **apilan a ancho completo** (anterior arriba) y el pie fijo, si ocupa más de 40 % de la altura, **scrollea con el contenido**.
- Racha: la barra de 7 baja debajo del texto; "Ver tu semana" a ancho completo.
- Alertas: "Marcar vista" a ancho completo siempre.

**Contraste** (sobre `glassNormal`/`glassSmall`/degradé; los ratios de la sección 2 del sistema; `ContrastTest` manda): `textPrimary`/`textSecondary` sobre tarjeta ≥ 7,2:1; sobre el degradé `textSecondary` 4,59:1; `textTertiary` no se usa en estas pantallas. El chip `Info` (`#DED2FF` sobre violeta 15 % sobre tarjeta, 6,9:1). `GlassProgressBar` lima sobre `progressTrack` ≥ 3:1 como componente. "Actualizado hace…" en `textSecondary` (en el tablero va sobre el degradé: ≥ 4,59:1, verificado, y fuera del 30 % superior donde aplicara `textTertiary`; no se usa ese). Banners de error siempre en `GlassErrorBanner`. Pares nuevos a sumar a `ContrastTest`: `textSecondary` sobre `glassSmall` (tarjeta de racha) y chip `Info` con `ic_alert` sobre tarjeta `Normal`.

**Áreas táctiles:** filas del tablero y tarjetas de entrada ≥ 56 dp de alto (crecen); "Marcar vista" 48 dp de área; botones de semana 48 dp; "Ver tu semana" 48 dp; separación ≥ 8 dp entre áreas.

**Acciones primarias del alumno en la mitad inferior:** "Empezá" (pie de Hoy, sin cambios), "Ver tu semana" (última fila de la tarjeta, mitad inferior de Hoy en la mayoría de los tamaños) y los botones de semana (pie). El coach no está sujeto a la zona del pulgar (RNF-15 es del alumno); igual "Marcar vista" va al borde inferior de cada tarjeta.

## 10. Criterios de aceptación de UX

1. La tarjeta de racha **no agrega toques** al recorrido ícono → Hoy → "Empezá" (sigue en 1 toque desde Hoy), y "Empezá" no se desplaza fuera del pie. Verificado con Compose UI Test.
2. Hoy se pinta en < 300 ms con la racha en caché; sin caché, la tarjeta muestra esqueleto y **el resto de Hoy y "Empezá" ya están disponibles** (la racha nunca bloquea).
3. En **modo avión**: racha en caché con "Actualizado hace {X}", sin banner rojo, sin spinner infinito (tope 10 s en esqueleto → "Sin conexión").
4. Con un registro pendiente de sincronizar, la tarjeta de racha muestra la línea de 0.3 y la racha **no cambia** hasta que la cola se vacía; al vaciarse, se refresca sola (prueba con cola falsa).
5. Con `enRiesgoHoy = true` no hay ícono de alerta ni color nuevo; el texto no contiene "perder", "fallar" ni signos de exclamación.
6. `diasActivosEstaSemana` de 0 a 7 se muestra en la barra y en el texto ("0 de 7" a "7 de 7"); valores fuera de rango no rompen la tarjeta.
7. "Tu semana": 1 toque para llegar desde Hoy; con 204 muestra el vacío (sin botones de semana); navegar hacia atrás se detiene en 12 semanas o en el primer 204 con el motivo escrito.
8. Una semana con ceros se ve con ceros y "Esta semana no hubo registros.", sin ocultar tarjetas; peso `null` muestra "Sin datos de peso esta semana." y adherencia `null` no muestra 0 %.
9. El resumen muestra siempre "Calculado el…" y no se recalcula al reabrir la misma semana.
10. **El Tablero no contiene peso ni ningún dato de salud** (prueba de UI: ningún nodo con "kg" de peso, foto o restricción en el tablero); el peso solo aparece en el resumen semanal.
11. Tablero con 30 alumnos: lista en < 2 s sobre 4G y con copia local al instante; "Para mirar" arriba y "Al día" abajo; `inactivo` con chip de texto + ícono, no solo color.
12. "Marcar vista" deshabilitado **sin conexión, con el texto del motivo visible**; con red, el estado de carga es por tarjeta y la alerta pasa a "Vistas" con el dato del servidor, nunca de forma optimista.
13. Ningún texto de alumno ni de coach contiene "dieta", "tratamiento", "prescripción", "abandonó", "faltó" ni "fallaste" (test de `strings.xml`).
14. Todo texto en `strings.xml` en voseo, con `plurals` para días, veces, series y alertas.
15. A 320 dp con `fontScale` 2.0 ningún texto se corta ni se superpone; "Semana anterior/siguiente" son alcanzables (scrollean si no entran); el nombre del alumno nunca se trunca con ellipsis.
16. Todo interactivo ≥ 48 x 48 dp (`assertTouchHeightIsAtLeast`); cada fila de tablero y cada alerta se lee en un solo foco de TalkBack con su descripción de 9.
17. Cada estado de 6.1 a 6.5 tiene su texto de 8 y una prueba de UI o preview; los pares nuevos de contraste están en `ContrastTest`.

---

## Decisiones para registrar (no se edita `docs/decisiones.md`)
1. **Racha en Hoy:** tarjeta `Small` debajo de "Te toca", fuera del pie; refresco al abrir Hoy (antirrebote 60 s) y al vaciarse la cola; sin contador optimista.
2. **Tono:** `enRiesgoHoy` sin color ni ícono de alerta; el rojo queda para errores del sistema; el coach lee hechos, no reproches (0.1).
3. **"Actualizado hace X"** solo con dato viejo o sin conexión (0.4).
4. **Tu semana** se abre solo desde la tarjeta de racha; oculta la barra inferior; botones de semana al pie.
5. **Resumen semanal compartido** alumno y coach (un componente, dos títulos y textos).
6. **Foto del momento:** se muestra "Calculado el…" y la advertencia de sincronización tardía.
7. **Coach:** Tablero como pantalla inicial con barra de 2 destinos (Tablero, Alumnos). **Cambia la preentrega** ("Dashboard con Alumnos, Rutinas, Planes y Tablero"): decidido por el usuario, D-164.
8. **Tablero agrupado** en "Para mirar" y "Al día" (orden en el cliente; la API ordena por nombre, D-159).
9. **"Marcar vista"** sin "Deshacer" y sin actualización optimista.
10. **Sin variante de advertencia** en `GlassStatusChip`: `Info` violeta + `ic_alert` + texto.
11. **Peso:** solo en el resumen semanal; sin el dato del consentimiento se muestra igual que sin datos.
12. **Íconos nuevos:** `ic_flame`, `ic_layout_dashboard`, `ic_users`, `ic_chevron_left`, `ic_calendar`.

## A confirmar (depende del Figma, del backend o del usuario)
1. **Navegación del coach (resuelta, D-164):** Rutinas y Planes se abren solo desde el detalle del alumno; la barra de 2 destinos es Tablero y Alumnos. Hoy el código no tiene Dashboard.
2. **Figma:** cotejar Hoy (racha, 3:222), el tablero y las pantallas del coach (27:83, 34:2, 35:2, 38:89) y si hay racha, tablero, alertas y resumen semanal; ninguna se vio. Si no existen, esta spec manda y se pide diseño.
3. **Número de RF** del resumen semanal y de la racha en `producto.md` (se citó sin número).
4. **`diasActivosEstaSemana` es un conteo, no los días:** la barra de 7 muestra "cuántos", no "cuáles". Si se quiere un calendario Lun a Dom, el backend tiene que devolver los días.
5. **Primera semana a mostrar en Tu semana:** ¿la API sin `semana` devuelve la última cerrada (200) o 204? Se asume que sí devuelve la última cerrada. Se necesita confirmar con backend, y si la UI debe conocer el tope inferior (consentimiento + 12 semanas) o se descubre por el 204.
6. **Estado "Sin actividad":** `GlassStatusChip Info` (violeta) en vez de un tono de advertencia. ¿Alcanza para "destacado"?
7. **Caché del coach en Room** (tablero, alertas, resúmenes) para mostrar "los últimos datos" sin red, o solo en memoria (pierde la copia al cerrar). Impacta 6.3, 6.4 y 6.2.
8. **Tablero en grupos o lista única por nombre** (la spec propone grupos; RF-04 solo pide "destacados").
9. **Mensaje al alumno** (RF-04 notifica solo al coach; las alertas del coach no se comunican al alumno): confirmar que el alumno no ve ninguna alerta ni su estado de "inactivo".
10. **Tipo `RACHA_PERDIDA`:** el texto "Tuvo una racha de {valor} días que se cortó." y el chip "Racha cortada" son propuesta; D-160 aclara que siempre viene junto a `INACTIVIDAD`, así que el coach verá dos alertas por el mismo corte. ¿Se agrupan en una sola tarjeta?
