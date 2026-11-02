# Plan de alimentación — constructor del coach (parte 14, RF-03 lado coach)

Alcance: el armado del plan de alimentación de un alumno por el coach (entrada desde el detalle del alumno, días de la semana, comidas del día, selector de alimentos, parámetros de cada alimento en una hoja inferior), la **precarga de la versión vigente** y el **guardado versionado** (cada guardado crea una versión nueva). **No cubre** la vista del alumno (`docs/diseno/nutricion.md`, parte 12), ni la carga manual de alimentos ni el escáner (parte 12b, fuera de esta parte).

Referencias: `docs/producto.md` §2, §6, §7, RF-03, RNF-28; `docs/diseno/rutinas.md` (patrón de constructor del coach: borrador, precarga, guardado, errores; esta spec lo **reutiliza** y solo documenta lo distinto); `docs/diseno/nutricion.md` (lado alumno: no se contradice, ver 0.9); `docs/diseno/sistema-de-diseno.md` ("el sistema"); `docs/diseno/alumnos.md` (detalle del alumno). Contrato: `GET /api/alumnos/{alumnoId}/plan-alimentacion` (200 con la versión, 204 sin plan), `PUT` mismo path (200 con la versión creada, 400 `VALIDACION`, 404 `NO_ENCONTRADO`, 409 `CONFLICTO_CONCURRENCIA`), `GET /api/alimentos?q=&pagina=` (50 por página, sin distinguir mayúsculas ni acentos).

**Fuente visual:** Figma, archivo `1H3dX1Vnaq1CgekBeqpMRO`, sección "Coach – Plan de alimentación" (node `98:32938`), 33 estados de 360 x 800 dp, aprobada por el usuario. **Esta spec se escribió con el panel de especificaciones del Figma y el brief del usuario; no se vieron los frames en detalle.** Todo texto marcado "(a cotejar)" es propuesta coherente con el panel y debe verificarse contra su node; si el frame dice otra cosa, manda el Figma y se corrige esta spec. Las medidas que no están en el panel van a la sección 13.

---

## 0. Notas transversales

### 0.1 Contexto del coach
Coach, sentado y con conexión (§1 de `producto.md`, `alumnos.md` 0.3): se prioriza densidad y velocidad. 48 dp y contraste AA no se negocian. Las acciones primarias (Guardar, Agregar) van abajo y a ancho completo por consistencia con `rutinas.md`.

### 0.2 Borrador, precarga y cambios sin guardar
Igual que `rutinas.md` 0.2 y 0.3, con estas particularidades:
- El borrador vive en un `ViewModel` con `StateFlow`; **no se persiste** en Room ni en disco. Rotación y cambio de tema no lo pierden. Si el proceso muere, se pierde (el panel del Figma lo confirma: "no se garantiza conservarlos al cerrar").
- **Al abrir el constructor siempre se pide la versión vigente al servidor** (GET). No se abre en blanco ante un error: si lo hiciera, el coach podría armar un plan desde cero y guardarlo encima del vigente sin saberlo.
- **"Hay cambios sin guardar"** = borrador distinto de lo cargado (comparación estructural por día, comida y alimento, en orden). Si el coach cambia algo y lo deja igual, no hay cambios. Base: la versión precargada, o "sin días" si el GET dio 204.
- **Identidad:** cada día, comida y alimento del borrador lleva una **clave local** generada por la app. Los ids del servidor no se usan como identidad en la UI (cambian en cada guardado). La clave local sostiene el foco al reordenar y las marcas de error del 400.
- Acciones **online-only** del coach: precarga y guardado. No pasan por Room ni por la outbox (la regla 2 de `CLAUDE.md` es del alumno). Armar el borrador es estado local. El selector de alimentos usa la red (ver 7.3).
- **"Guardar plan" no se deshabilita por falta de conexión** (igual que `rutinas.md` 0.3): se deshabilita solo por las reglas de 9.2. Sin red informada, falla al instante.

### 0.3 Terminología
"Plan de alimentación", "día" (día de la semana: Lunes a Domingo), "comida", "alimento", "porción", "cantidad", "macros", "calorías" (kcal), "P / C / G" en líneas compactas, "versión", "alumno", "coach". Prohibido "dieta", "tratamiento", "prescripción". El plan es lo **asignado**. Nunca "obligatorio", "indicado" ni "recetado".

### 0.4 Estructura del plan
- Plan = de **1 a 7 días distintos** (uno por día de la semana). Los días se ordenan **siempre de Lunes a Domingo**: no hay reorden de días. Por eso no existen botones subir/bajar en la pantalla de días.
- Día = de **0 a 8 comidas**. Un día con 0 comidas es válido (descanso: "Miércoles vacío").
- Comida = **nombre de 1 a 60 caracteres** (obligatorio) + de **1 a 20 alimentos**. Los nombres de comidas **no pueden repetirse dentro de un día**, sin distinguir mayúsculas (el backend responde 400); los ejemplos del Figma con 4 Desayunos y 4 Almuerzos en un día son solo datos de prueba (D-153). Las comidas se ordenan por el orden del coach y ese orden es el que ve el alumno.
- Alimento = alimento del catálogo + **porción** (obligatoria, una de las del alimento) + **cantidad** (decimal > 0 y <= 9.999,99).
- La comida del plan **nunca es libre**: "libre" es solo una modalidad de registro del alumno. En el plan no hay macros `null`.

### 0.5 Fórmula y formato de números (regla 5 de `CLAUDE.md`)
- Se guarda **solo** la porción del alimento (kcal, P, C, G) y los derivados se calculan: alimento = `cantidad x macros de la porción`; comida = suma de sus alimentos; día = suma de sus comidas. El plan no guarda totales editables. Los totales que muestra el coach se calculan **en el cliente** mientras arma, en la capa de dominio (Kotlin puro) con `BigDecimal`, nunca con `Double`.
- Reordenar o copiar no cambia los totales (los copiados son iguales al origen).
- **Formato es-AR** (`Locale("es", "AR")`): miles con punto, decimal con coma. Ejemplos: "2.720 kcal", "22,5 g", "9.999,99".
- **Redondeo de presentación:** kcal con hasta 1 decimal, P/C/G con hasta 1 decimal; se omiten los ceros finales ("150 kcal", "22,5 g", no "22,50"). El cálculo interno no redondea; solo se redondea al mostrar (half-up). Pregunta abierta 6 si el Figma muestra otra regla.
- Línea compacta de macros: "{kcal} kcal · P {p} · C {c} · G {g}" (igual que `nutricion.md` 3.8, para que alumno y coach lean lo mismo).
- Ejemplos de referencia del panel (sirven como datos de prueba de dominio):
  - Yogur natural pote 200 g, cantidad 1 = 100 kcal / P 10 / C 15 / G 0; cantidad 1,5 = 150 kcal / P 15 / C 22,5 / G 0.
  - Avena 40 g x 1 = 160 / P 6 / C 25 / G 4. Desayuno (yogur 1,5 + avena) = 310 kcal / P 21 / C 47,5 / G 4.
  - Arroz cocido 150 g x 1 = 200 / P 4 / C 45 / G 0. Pollo 100 g x 1 = 170 / P 30 / C 0 / G 5. Almuerzo = 370 kcal / P 34 / C 45 / G 5.
  - Lunes = Martes = 680 kcal / P 55 / C 92,5 / G 9. Miércoles vacío = 0.
  - 4 Desayunos + 4 Almuerzos = 2.720 kcal / P 220 / C 370 / G 36. 20 yogures x 1 = 2.000 kcal / P 200 / C 300 / G 0.

### 0.6 Versionado
- Guardar crea una versión nueva (`version` = anterior + 1) y **nunca sobrescribe** la anterior (regla 4). Lo que el alumno ya registró queda atado a su versión; las comidas pendientes del alumno pasan a mostrar la nueva (`nutricion.md` 0.6).
- Éxito: "Plan guardado · Versión 4" (node `98:31980`).
- Sin historial de versiones ni "volver a una versión anterior": no se promete.
- Dos coaches o dispositivos al mismo alumno: el servidor responde 409 al que llega segundo (ver 10), distinto de `rutinas.md` donde gana el último.

### 0.7 Disclaimer (RNF-28)
El disclaimer fijo de `nutricion.md` 0.7 es del alumno. En el constructor del coach **se propone** una línea en el pie de la pantalla de comidas y de la hoja de parámetros: "Los valores son orientativos y no reemplazan la consulta profesional." Es propuesta, no está en el panel: pregunta abierta 5.

### 0.8 Tokens de color (usar los del código, no los del panel)
El panel muestra swatches `#080E26`, `#141D38`, `#A8F02A`, `#FFB4AB` y pares de contraste calculados con ellos (19,07 / 10,45 / 13,77 / 8,50:1). **No coinciden con el tema real.** Implementar con `MaterialTheme.colorScheme` y `GlassColors` de `core/designsystem/Color.kt`:

| Uso | Token | Valor del código |
|---|---|---|
| Fondo de pantalla | `GlassGradient.Default` (o `Training` no: el coach usa `Default`) | degradé `#6B25CF` a `#01002A` |
| Tarjeta | `GlassCard Normal` (`glassNormal`) / `colorScheme.surface` | `#12065C` |
| Tarjeta elevada, hoja inferior | `colorScheme.surfaceVariant` / `surfaceContainerHigh` | `#2A1A8C` |
| Texto | `textPrimary` / `textSecondary` | blanco / `#C9C7E6` |
| Acción primaria | `colorScheme.primary` + `onPrimary` | lima `#A8F02A` sobre `#020050` |
| Error (ícono y texto) | `colorScheme.error` | `#FF5449` |
| Fondo de banner de error | `colorScheme.errorContainer` + `onErrorContainer` | `#C4161C` + blanco |
| Chip "Revisá…" | `GlassStatusChip Info` con `ic_alert` | violeta |
| Macros (si se usan barras) | `macroProtein`, `macroCarbs`, `macroFat` | lima, violeta, blanco 80 % |

Los contrastes del panel no valen para el tema real; `android-ui` agrega a `ContrastTest` los pares usados (texto sobre `glassNormal`, error sobre tarjeta, `onPrimary` sobre lima). Pregunta abierta 1.

### 0.9 Coherencia con el lado alumno
- Mismos nombres y orden de comidas que ve el alumno; la comida del coach se muestra al alumno con el mismo nombre.
- Mismo formato de macros y de cantidad. Cantidad: "{n} {porción}", por ejemplo "1,5 x pote 200 g" (a cotejar con Figma; pregunta abierta 4).
- La estructura "día de la semana" coincide con D-71 (el alumno recibe el plan por día de la semana).

---

## 1. Componentes e íconos

Se reutiliza de `core/designsystem/components/`: `GlassScreen`, `GlassTopBar`, `GlassCard`, `GlassPrimaryButton` (con `loading`), `GlassCompactButton`, `GlassTextButton`, `GlassIconButton`, `GlassTextField`, `GlassNumericField`, `GlassSelectionChip`, `GlassStatusChip`, `GlassErrorBanner`, `GlassDestructiveButton`, `GlassDialog` y el `Snackbar` de M3. Íconos existentes: `ic_arrow_up`, `ic_arrow_down`, `ic_plus`, `ic_trash`, `ic_alert`, `ic_check`, `ic_close`, `ic_search`, `ic_chevron_right`, `ic_arrow_left`.

**Nuevos (justificados):**
1. **`GlassBottomSheet` (hoja inferior).** No existe en el sistema y el Figma lo usa para los parámetros del alimento (nodes `98:31207` a `98:31599`, radio superior 28 dp). Se construye sobre `ModalBottomSheet` de M3 con: fondo `surfaceVariant`, radio superior 28 dp, asa visual, `scrim` del tema, botón primario al pie dentro de la hoja. Justificación: hace falta mantener la lista de fondo visible y conservar su estado; una pantalla completa pierde ese contexto (decisión del usuario). **Propuesta de componente nuevo: confirmar con el sistema (pregunta abierta 2).**
2. **Fila seleccionable con casilla** (Copiar día a… y selector de día): el panel pide "fila seleccionable >= 56 dp". Se arma con `GlassCard Small` clickeable + `GlassSelectionChip(multiple = true)` o un `Checkbox`/`RadioButton` de M3 con tilde visible; **no es componente nuevo** si se resuelve con lo existente. Si `GlassSelectionChip` no alcanza a 56 dp de fila completa, se pide aparte.
3. **Íconos:** ninguno nuevo. El ícono de copiar ("Copiar día a…") puede usar `ic_plus` o requerir `ic_copy` (Lucide, trazo 2): pregunta abierta 3. No se pide `ic_grip` (sin arrastre).

**No se piden:** lista arrastrable, `Switch`, slider.

---

## 2. Mapa de pantallas y navegación

```
Detalle del alumno
 01 sin plan [Armar plan] / 02 con plan [Editar plan]
        |  (GET versión vigente: cargando / 200 / 204 / error)
        v
 A. Días del plan  (03 vacío, 04 sin cambios, 05 cambios válidos, 07 límite 7)
        |-- [Agregar día] ----> 06 selector de día (hoja o pantalla, ver 4.5)
        |-- [Copiar día a…] --> 08 multiselección
        |-- tocar un día -----> B. Comidas del día
        |-- [Guardar plan] ---> 31 Plan guardado -> detalle del alumno (versión nueva)
        |-- fallas -----------> 25 sin conexión / 26 alumno no disponible / 27 conflicto
        |-- Guardar bloqueado -> 28 día marcado (comida incompleta)
        |-- atrás con cambios -> 30 salir sin guardar

 B. Comidas del día (09 lista, 10 editar nombre, 11 reordenado, 12 eliminar, 13 vacío válido, 14 límite 8, 29 comida marcada)
        |-- [Agregar comida] / tocar comida --> C. Comida (alimentos)   [(*) ver nota]
        |-- [Agregar alimento] --> D. Selector de alimentos (15 resultados, 16 cargando, 17 sin resultados, 18 error, 19 límite 20)
                                       | tocar un alimento
                                       v
                                 E. Parámetros (hoja inferior) (20 válida, 21 elegir porción, 22 cantidad cero, 23 excede máximo, 24 formato inválido)
                                       | [Agregar alimento] -> vuelve a B/C

 32 y 33: vistas de accesibilidad al 200 % (Días y Parámetros).
```

Tabla de nodes:

| # | Estado | Node |
|---|---|---|
| 01 | Detalle del alumno sin plan | `98:30036` |
| 02 | Detalle del alumno con plan | `98:30081` |
| 03 | Días vacío | `98:30126` |
| 04 | Días sin cambios | `98:30157` |
| 05 | Días cambios válidos | `98:30205` |
| 06 | Agregar día (selector) | `98:30266` |
| 07 | Límite 7 días | `98:30320` |
| 08 | Copiar día a… multiselección | `98:30423` |
| 09 | Comidas del día, lista | `98:30483` |
| 10 | Editar nombre | `98:30535` |
| 11 | Reordenado | `98:30569` |
| 12 | Eliminar comida, confirmación | `98:30624` |
| 13 | Día vacío válido | `98:30687` |
| 14 | Límite 8 comidas | `98:30720` |
| 15 | Selector, resultados | `98:30844` |
| 16 | Selector, cargando | `98:30901` |
| 17 | Selector, sin resultados | `98:30936` |
| 18 | Selector, error | `98:30966` |
| 19 | Comida con 20 alimentos | `98:30996` |
| 20 | Parámetros, hoja válida | `98:31207` |
| 21 | Elegir porción | `98:31302` |
| 22 | Cantidad cero | `98:31413` |
| 23 | Excede máximo | `98:31506` |
| 24 | Formato inválido | `98:31599` |
| 25 | Sin conexión | `98:31692` |
| 26 | Alumno no disponible (404) | `98:31726` |
| 27 | Conflicto (409) | `98:31754` |
| 28 | Validación, día marcado | `98:31788` |
| 29 | Validación, comida marcada | `98:31841` |
| 30 | Salir sin guardar | `98:31909` |
| 31 | Plan guardado | `98:31980` |
| 32 | Accesibilidad 200 %, Días | `98:32012` |
| 33 | Accesibilidad 200 %, Parámetros | `98:32060` |

Nota (*): el panel enumera los estados 09 a 14 como "comidas del día" y 15 a 19 como "comida con N alimentos"; **no hay un frame separado de "comida" distinto de B**. Se asume que la lista de comidas del día muestra cada comida con sus alimentos resumidos y que "Agregar alimento" se hace desde la tarjeta de la comida hacia el selector D. Cómo se edita la lista de alimentos de una comida ya creada (pantalla propia vs. expandida en B) **no se pudo confirmar**: pregunta abierta 7. Hasta confirmarlo, `android-ui` abre el node `98:30996` (estado 19) y sigue lo que ahí se dibuje.

Profundidad: Detalle > A > B > D (+ hoja E). El atrás del sistema sube un nivel; en A con cambios pregunta (30). Atrás en la hoja E cierra la hoja (con valores modificados descarta sin diálogo: la hoja es corta; ver 8.4).

---

## 3. Entrada desde el detalle del alumno (estados 01 y 02)

### 3.1 Jerarquía, componentes y estados
Se agrega una `GlassCard Normal` "Alimentación" **junto a** la tarjeta "Rutina" (definida en `rutinas.md` 3.4), debajo del bloque de datos y arriba de "Estado de la cuenta". Los dos botones son:
- **01 (`98:30036`), alumno sin plan:** botón "Armar plan".
- **02 (`98:30081`), alumno con plan:** botón "Editar plan".

Como en `rutinas.md` 3.4, **la tarjeta es estática**: no hace GET propio para saber si hay plan (el detalle lee de Room). Por lo tanto el cartel "con plan / sin plan" del Figma **no se puede resolver solo con la tarjeta estática**. Pregunta abierta 8: ¿el detalle del alumno ya sabe si tiene plan (dato en el listado/Room) o se muestra una única etiqueta? **Decisión propuesta:** si el detalle ya recibe `tienePlanAlimentacion` del listado de alumnos, se muestra "Armar plan"/"Editar plan"; si no, un único botón "Plan de alimentación" y el estado vive en la pantalla A. `android-data-sync` confirma el dato disponible.

Solo se muestra si el alumno está `ACTIVO`, `PAUSADO` o `INVITADO`; para `BAJA` no aparece (igual que Rutina).

### 3.2 Textos
- Título de la tarjeta: "Alimentación". Subtítulo: "Armá o actualizá el plan de {nombre}" (a cotejar).
- Botones: "Armar plan" / "Editar plan".

### 3.3 Accesibilidad
Tarjeta como un grupo con el botón como foco principal. `contentDescription` del botón: "Armar el plan de alimentación de {nombre}" / "Editar el plan de alimentación de {nombre}". Área >= 48 dp (el botón mide >= 56 dp según el panel). A 200 % las dos tarjetas (Rutina y Alimentación) se apilan en una columna.

### 3.4 Criterio
Entrar al constructor: 1 toque.

---

## 4. Pantalla A — Días del plan

### 4.1 Objetivo
Cargar el plan vigente (si lo hay), definir en qué días de la semana hay comidas (agregar, copiar y quitar días) y guardar como versión nueva.

### 4.2 Usuario y contexto
Coach sentado, con conexión, 2 a 10 minutos. Pantalla "hogar" del constructor.

### 4.3 Jerarquía
Primario: lista de días con su resumen y "Guardar plan" (al pie). Secundario: versión vigente, "Agregar día", "Copiar día a…", quitar. Oculto: nada.

### 4.4 Layout (estado 04/05, plan con cambios; node `98:30157` y `98:30205`)

```
+------------------------------------------+
| <-       Plan de Tomás                    |  GlassTopBar
+------------------------------------------+
| Versión 3 · vigente desde el 12/10/2026   |  bodySmall, textSecondary (solo si ya tenía plan)
| 2 días · 4 comidas                        |  bodySmall, textSecondary
|                                            |
| +--------------------------------------+ |
| | Lunes                              > | |  GlassCard Normal, clickeable
| | 2 comidas · 680 kcal                  | |
| | P 55 · C 92,5 · G 9                   | |  macros del día calculados
| | [Copiar día a…]  [^] ...              | |  acciones (ver 4.7)
| +--------------------------------------+ |
| | Martes ... (igual)                    | |
| +--------------------------------------+ |
| | Miércoles                          > | |  05: día agregado vacío
| | Sin comidas · 0 kcal                  | |
| +--------------------------------------+ |
|                                            |
| [+  Agregar día]                          |  GlassCompactButton con ic_plus
|                                            |
| [            Guardar plan            ]   |  GlassPrimaryButton (pie, >= 56 dp)
|  Se guarda como versión 4. Lo que Tomás   |  bodySmall (ayuda del botón)
|  ya registró no cambia.                   |
+------------------------------------------+
```

Los días **no tienen botones subir/bajar**: están fijos de Lunes a Domingo. Las acciones por día son "Copiar día a…" y quitar (`ic_trash`, 48 x 48 dp). La disposición exacta de las acciones dentro de la tarjeta se toma del node `98:30157`.

### 4.5 Estados

| Estado | Qué se ve |
|---|---|
| **Cargando** (GET) | Spinner centrado con "Cargando el plan…". Tope de 10 s, pasa a error. Atrás funciona. A no es editable. |
| **03 Días vacío** (`98:30126`): 204 o se quitaron todos | Vacío con título y cuerpo (ver 4.8) y `GlassPrimaryButton` "Agregar día". "Guardar plan" deshabilitado con ayuda "Agregá al menos un día para guardar." |
| **04 Sin cambios** (`98:30157`): versión cargada | Lista de días. "Guardar plan" **deshabilitado** con ayuda "No hay cambios para guardar." |
| **05 Cambios válidos** (`98:30205`) | Lista con el cambio (p. ej. Miércoles vacío). "Guardar plan" habilitado. Ayuda: "Se guarda como versión {n+1}. Lo que {nombre} ya registró no cambia." |
| **06 Agregar día** (`98:30266`) | Selector con **solo los días que todavía no están en el plan** (de Lunes a Domingo, en ese orden). 1 toque en un día lo agrega, vacío, y **entra a B**. Cierre sin elegir: no cambia nada. Hoja o pantalla: lo que muestre el node. |
| **07 Límite 7 días** (`98:30320`) | "Agregar día" deshabilitado y debajo "Un plan puede tener hasta 7 días." |
| **08 Copiar día a…** (`98:30423`) | Multiselección (ver 4.7). |
| **Con comida incompleta** | "Guardar plan" deshabilitado, ayuda "Completá las comidas marcadas para guardar." y el día queda marcado (ver 9 y estado 28). |
| **Guardando** | `GlassPrimaryButton(loading = true)`; se deshabilitan agregar, copiar, quitar, abrir días y atrás. Tope 15 s. |
| **Éxito (31)** | Ver 10. |
| **Errores** | 25, 26, 27, 28, 29, 30: ver 10. |
| **Pendiente de sincronizar** | No aplica: el guardado del coach no se encola. |

Estado de error en la precarga: sin conexión, "Estás sin conexión. Conectate para armar el plan de {nombre}." + "Reintentar"; otros errores, "No pudimos cargar el plan. Probá de nuevo." + "Reintentar"; 404, pantalla 26 (sin "Reintentar"). El constructor **no se abre en blanco**.

### 4.6 Interacciones
- Agregar un día: 2 toques ("Agregar día" + elegir el día) y queda dentro de B.
- Abrir un día: 1 toque en la tarjeta.
- Quitar un día: 1 toque. Sin comidas: al instante con `Snackbar` "Quitaste el {día}." + "Deshacer" 5 s. Con comidas: antes `GlassDialog` "¿Quitar el {día}?" / "Vas a perder las {k} comidas que armaste en este día." / "Cancelar" / "Quitar día" (`GlassDestructiveButton`), y "Deshacer" 5 s tras confirmar (a cotejar con Figma).
- Guardar plan: 1 toque, sin confirmación previa (igual que `rutinas.md` 7.4).
- Háptica: confirmación al guardar con éxito, tic en acciones de reorden de comidas, error en fallas. Sin sonido.

### 4.7 Copiar día a… (estado 08, `98:30423`)
- Se abre desde un día de origen. El **día de origen no es elegible** (se muestra deshabilitado o no se lista; cualquiera de los dos es válido si el texto lo explica: "Este es el día de origen" a cotejar).
- Lista de los otros 6 días, cada uno con casilla (fila >= 56 dp). Un día **ya ocupado** (con comidas en el borrador) muestra el texto "Tiene {k} comidas: se reemplazan" (a cotejar) y, **si se elige, reemplaza sus comidas** por las del origen. Un día no ocupado se crea.
- **Nunca repite días ni supera 7**: si copiar a los elegidos llevaría el plan a más de 7 días, las filas de días nuevos que excedan el cupo se deshabilitan con el texto "El plan ya tiene 7 días." (a cotejar).
- Botón al pie "Copiar" (deshabilitado sin selección; muestra la cantidad: "Copiar a 2 días"). Tras copiar: vuelve a A con `Snackbar` "Copiaste el {origen} a {n} días." y "Deshacer" 5 s. Los copiados tienen **claves locales nuevas** y quedan sin marcas de error.
- **Decisión de diseño:** reemplazar un día ocupado **sin diálogo extra** porque el texto de la fila ya lo avisa y "Deshacer" lo revierte; menos toques. Pregunta abierta 9 si el Figma agrega confirmación.

### 4.8 Textos (a cotejar con el Figma salvo los del panel)
- Título: "Plan de {nombre}". Versión: "Versión {n} · vigente desde el {dd/MM/yyyy}" (fecha de `fechaInicio` en zona del dispositivo). Resumen: "{n} días · {m} comidas" ("1 día · 1 comida"; sin días: "Sin días todavía").
- Fila de día: "{Lunes}", "{k} comidas" / "1 comida" / "Sin comidas", "{kcal} kcal", macros "P {p} · C {c} · G {g}"; chip "Revisá este día" si lo marcó la validación.
- Vacío (03): título "Todavía no hay días", cuerpo "Agregá un día para armar el plan de {nombre}.", botón "Agregar día".
- Botones: "Agregar día", "Copiar día a…", "Guardar plan", "Quitar día".
- Tope: "Un plan puede tener hasta 7 días."
- Ayuda de Guardar: ver tabla (4.5).
- Selector de día (06): título "Elegí un día", cuerpo opcional "Solo ves los días que todavía no tienen comidas." (a cotejar).
- `contentDescription`: "Copiar el {día} a otros días", "Quitar el {día}".

### 4.9 Accesibilidad
- Orden de TalkBack: título (heading) > volver > versión > resumen > cada día > "Agregar día" > banner (si está) > "Guardar plan" > ayuda del botón.
- Tarjeta de día: "Lunes, 2 comidas, 680 kilocalorías, 55 de proteínas, 92,5 de carbohidratos, 9 de grasas, botón" (+ ", revisá este día"). "Copiar" y "Quitar" se exponen además como acciones personalizadas de la tarjeta (no se fusionan los botones con `mergeDescendants`).
- Versión: "Versión 3, vigente desde el 12 de octubre de 2026".
- Al agregar un día, el foco de lectura va al día nuevo ya dentro de B. Al volver de B a A, el foco queda en el día que se editó.
- Anuncios (`liveRegion` polite): "Copiaste el Lunes a 2 días", "Día quitado".
- Fuente al 200 %: la fila día + resumen se apila; las acciones de la tarjeta van en `FlowRow` (3 x 48 + espacios entra en 320 dp); sin altura fija en la tarjeta; versión y ayuda pasan a varias líneas (node `98:32012`). El botón "Guardar plan" queda al pie dentro del scroll.
- Contraste: ver 0.8; el chip "Revisá" lleva ícono y texto.

### 4.10 Criterios de aceptación
1. 1 toque desde el detalle del alumno entra y precarga la versión vigente.
2. Con alumno sin plan (204) se ve "Todavía no hay días" sin tratarlo como error.
3. Sin conexión al abrir: error con "Reintentar", nunca en blanco.
4. Agregar un día solo ofrece días libres; con 7 días el botón se deshabilita y lo explica.
5. Copiar nunca duplica un día ni supera 7; un destino ocupado se reemplaza y lo dice por texto.
6. Con 0 días, sin cambios o con comida incompleta, "Guardar plan" está deshabilitado y la pantalla dice por qué.
7. Con fuente 200 % a 320 dp nada se corta ni se superpone; todo botón >= 48 x 48 dp.

---

## 5. Pantalla B — Comidas del día

### 5.1 Objetivo
Armar las comidas de un día: crear, nombrar, ordenar y quitar comidas y agregar alimentos.

### 5.2 Usuario y contexto
Coach sentado; sin red en esta pantalla. Aquí pasa la mayor parte del tiempo.

### 5.3 Jerarquía
Primario: lista de comidas con macros y "Agregar comida". Secundario: nombre, reorden, quitar. Arriba, el **total del día** (kcal y P/C/G) siempre visible.

### 5.4 Layout (node `98:30483`)

```
+------------------------------------------+
| <-            Lunes                       |  GlassTopBar
+------------------------------------------+
| Total del día: 680 kcal                   |  titleSmall
| P 55 · C 92,5 · G 9                       |  bodySmall, textSecondary
|                                            |
| +--------------------------------------+ |
| | 1. Desayuno                    [edit]| |  GlassCard Normal
| | 310 kcal · P 21 · C 47,5 · G 4        | |
| | Yogur natural · 1,5 x pote 200 g      | |  resumen de alimentos
| | Avena · 1 x 40 g                      | |
| | [+ Agregar alimento]                  | |
| | [^] [v]                      [trash]  | |  GlassIconButton, 48 x 48
| +--------------------------------------+ |
| | 2. Almuerzo ... 370 kcal ...          | |
| +--------------------------------------+ |
|                                            |
| [+  Agregar comida]                       |  GlassPrimaryButton o Compact (a cotejar)
+------------------------------------------+
```

### 5.5 Componentes
`GlassScreen`, `GlassTopBar`, `GlassCard`, `GlassTextField` (editar nombre), `GlassIconButton`, `GlassStatusChip` (`Info` + `ic_alert`: "Completá esta comida"), `GlassPrimaryButton`, `GlassCompactButton`, `GlassDialog` + `GlassDestructiveButton`, `Snackbar`. Nuevos: ninguno.

### 5.6 Estados

| Estado | Qué se ve |
|---|---|
| **09 Lista** (`98:30483`) | Comidas con sus macros y alimentos; total del día arriba. |
| **10 Editar nombre** (`98:30535`) | `GlassTextField` en la tarjeta (o en línea) con 1 a 60 caracteres. Vacío o solo espacios: error "Escribí un nombre de hasta 60 caracteres." (con ícono + texto) y la comida queda incompleta. Se confirma con `ImeAction.Done` o al salir del campo. Contador a 60 al pegar texto más largo (se recorta). |
| **11 Reordenado** (`98:30569`) | La comida movida sube o baja una posición; **los totales no cambian**. Los extremos tienen la flecha **deshabilitada** (no oculta): la primera sin "subir", la última sin "bajar". |
| **12 Eliminar comida** (`98:30624`) | `GlassDialog` "¿Quitar {nombre}?" con los alimentos que se pierden y `GlassDestructiveButton` "Quitar comida" (a cotejar). Tras confirmar: `Snackbar` "Quitaste {nombre}." + "Deshacer" 5 s. |
| **13 Día vacío válido** (`98:30687`) | Cero comidas es **válido**: "Este día no tiene comidas" / "Es válido: el alumno lo ve como un día sin comidas." / "Agregar comida". Total del día "0 kcal". No bloquea Guardar. |
| **14 Límite 8 comidas** (`98:30720`) | "Agregar comida" deshabilitado y debajo "Un día puede tener hasta 8 comidas." Ejemplo del panel: 4 Desayunos + 4 Almuerzos = 2.720 kcal / P 220 / C 370 / G 36. |
| **19 Comida con 20 alimentos** (`98:30996`) | "Agregar alimento" deshabilitado en esa comida y debajo "Una comida puede tener hasta 20 alimentos." |
| **29 Comida marcada** (`98:31841`) | Comida con nombre vacío, o sin alimentos: chip "Completá esta comida" con ícono + texto y el motivo: "Falta el nombre." / "Agregá al menos un alimento." Ver 9. |
| **Cargando / sin conexión / pendiente** | No aplican a B (borrador local). |

Una comida **recién creada** nace con nombre vacío y sin alimentos, y se muestra marcada como incompleta hasta que tenga ambos. Al crearla, el foco va al campo de nombre.

### 5.7 Interacciones
- Agregar comida: 1 toque (crea la comida y enfoca el nombre).
- Subir/bajar: 1 toque; háptica tic leve; anuncio TalkBack "{Nombre} movida a la posición 2 de 4". El foco sigue a la comida movida (por clave local).
- Quitar: 1 toque + confirmación (12).
- Agregar alimento: 1 toque, abre el selector D.
- Tocar un alimento ya agregado: abre la hoja E precargada (editar porción o cantidad) y permite quitarlo.
- Sin gestos de arrastre. Sin sonido.

### 5.8 Textos (a cotejar)
- Título: "{Día}". Total: "Total del día: {kcal} kcal"; macros "P {p} · C {c} · G {g}".
- Comida: "{n}. {nombre}", "{kcal} kcal · P {p} · C {c} · G {g}", alimento "{nombre} · {cantidad} x {porción}".
- Botones: "Agregar comida", "Agregar alimento", "Quitar comida". Etiqueta del campo: "Nombre de la comida"; hint "Ej.: Desayuno".
- Errores: "Escribí un nombre de hasta 60 caracteres." / "Agregá al menos un alimento."
- `contentDescription`: "Subir {comida}", "Bajar {comida}", "Quitar {comida}", "Editar el nombre de {comida}".

### 5.9 Accesibilidad
- Orden: título (heading) > volver > total del día > cada comida (tarjeta, con sus alimentos como un solo foco y botones aparte) > "Agregar comida".
- Tarjeta: "Desayuno, posición 1 de 2, 310 kilocalorías, 21 de proteínas, 47,5 de carbohidratos, 4 de grasas. Yogur natural, 1,5 de pote de 200 gramos. Avena, 1 de 40 gramos." + ", incompleta, falta el nombre" si corresponde.
- El **error aparece** como `liveRegion` assertive ("Falta el nombre de la comida") y el foco va al campo con `error()`.
- Reordenar: anuncio polite de la nueva posición. Reorden y quitar también como acciones personalizadas.
- Fuente 200 %: macros pasan a una línea por valor; botones en `FlowRow`; sin `maxLines` en nombres; el botón del pie queda en el scroll.
- Contraste: texto sobre `GlassCard Normal` con `textPrimary`/`textSecondary`; errores con ícono y texto.

### 5.10 Criterios de aceptación
1. Los totales de la comida y del día se ven al instante y coinciden con la fórmula de 0.5.
2. Reordenar es de 1 toque y no cambia los totales; los extremos tienen la flecha deshabilitada.
3. Cero comidas es válido y se explica.
4. Con 8 comidas o 20 alimentos no se puede agregar más y se explica por texto.
5. Una comida sin nombre o sin alimentos queda marcada con ícono + texto.

---

## 6. Pantalla D — Selector de alimentos

### 6.1 Objetivo
Encontrar rápido un alimento del catálogo y agregarlo a la comida. Escáner y carga manual quedan **fuera** (parte 12b).

### 6.2 Layout (node `98:30844`)

```
+------------------------------------------+
| <-     Agregar alimento · Desayuno        |  GlassTopBar
+------------------------------------------+
| [ (lupa) Buscar alimento           (x) ] |  GlassTextField búsqueda
| +--------------------------------------+ |
| | Yogur natural                         | |  GlassCard Normal, clickeable (>= 56 dp)
| | Pote 200 g · 100 kcal · P 10 · C 15 · G 0 |
| +--------------------------------------+ |
| | ...                                   | |
| [Ver más resultados]                      |  GlassTextButton (50 por página)
+------------------------------------------+
```

### 6.3 Estados

| Estado | Qué se ve |
|---|---|
| **Cargando (16, `98:30901`)** | Spinner con "Buscando alimentos…". Si ya había resultados, **se mantienen visibles** hasta que llegan los nuevos (debounce 300 ms; vaciar el campo busca de inmediato). Tope 10 s. |
| **Resultados (15, `98:30844`)** | Lista, 50 por página, "Ver más resultados" (botón, no scroll infinito). La búsqueda no distingue mayúsculas ni acentos (lo resuelve el servidor). |
| **Sin resultados (17, `98:30936`)** | Título "No encontramos alimentos", cuerpo "Probá con otra palabra." + "Borrar búsqueda". Sin carga manual (fuera de alcance). |
| **Error (18, `98:30966`)** | `GlassErrorBanner` "No pudimos buscar alimentos. Probá de nuevo." + "Reintentar". Sin conexión: "Estás sin conexión. Conectate para buscar alimentos." |
| **Inicial (sin texto)** | Pregunta abierta 10: el Figma no lo detalla en el brief; propuesta: "Escribí el nombre de un alimento." |
| **Límite 20 (19)** | La comida con 20 alimentos no llega al selector: "Agregar alimento" ya está deshabilitado. |
| **Cargando más** | "Ver más resultados" con `loading`. |

Esta búsqueda **necesita red** (a diferencia de `rutinas.md`, que usa copia local del catálogo): `GET /api/alimentos`. Sin conexión no hay copia local salvo que `android-data-sync` decida cachear (pregunta abierta 11). Nunca spinner infinito.

### 6.4 Interacciones
Elegir un alimento: 1 toque, abre la hoja E con ese alimento. Búsqueda con `ImeAction.Search`, máximo 100 caracteres, la "x" limpia (48 dp). Texto de búsqueda y resultados se **conservan** al volver, mientras dure el borrador.

### 6.5 Textos (a cotejar)
Barra "Agregar alimento"; hint "Buscar alimento"; fila "{nombre}", "{porción base} · {kcal} kcal · P {p} · C {c} · G {g}"; "Ver más resultados"; `contentDescription` de la X: "Borrar búsqueda".

### 6.6 Accesibilidad
Orden: título > volver > búsqueda > resultados > "Ver más resultados". Cada fila: "Yogur natural, pote de 200 gramos, 100 kilocalorías, 10 de proteínas, 15 de carbohidratos, 0 de grasas, botón". Anuncio polite de "{n} resultados" con antirrebote de 1 s. El error se anuncia assertive. 200 % a 320 dp: filas crecen sin tope, macros pasan a una segunda línea. Contraste como en B.

### 6.7 Criterios
1. De "Agregar alimento" a la hoja de parámetros: 2 toques (abrir selector + elegir), tras escribir si hace falta.
2. Cargando, sin resultados, error y sin conexión tienen texto y salida distintos; ninguno deja la pantalla en blanco.
3. Los resultados previos no desaparecen mientras llegan los nuevos.

---

## 7. Hoja inferior E — Parámetros del alimento

### 7.1 Objetivo
Elegir la **porción** y la **cantidad** del alimento y ver el cálculo resultante antes de agregarlo.

### 7.2 Layout (estado 20, node `98:31207`)

```
+------------------------------------------+
|        (lista de fondo atenuada)          |
+==========================================+  hoja inferior, radio superior 28 dp
|              ---                          |  asa
| Yogur natural                         [x] |  título + cerrar (48 x 48)
| Porción                                   |
| [ Pote 200 g                          v ]  |  selector de porción (>= 56 dp)
| Cantidad                                  |
| [ - ]        1,5        [ + ]             |  controles de cantidad + campo decimal
| 150 kcal · P 15 · C 22,5 · G 0            |  cálculo (porción x cantidad)
| [         Agregar alimento           ]   |  GlassPrimaryButton (>= 56 dp)
+==========================================+
```

### 7.3 Componentes
`GlassBottomSheet` (nuevo, sección 1), selector de porción (campo + lista, ver estado 21), `GlassStepper` o botones `-`/`+` con `GlassNumericField` (decimal, teclado con coma), `GlassPrimaryButton`. Los controles de cantidad son los del lado alumno (`nutricion.md` 4.7) con el mismo patrón de campo + stepper; el paso del stepper del coach no está en el panel: pregunta abierta 12.

### 7.4 Estados

| Estado | Qué se ve |
|---|---|
| **20 Válida** (`98:31207`) | Porción y cantidad válidas; cálculo visible; "Agregar alimento" habilitado. |
| **21 Elegir porción** (`98:31302`) | Lista de las porciones del alimento (fila seleccionable >= 56 dp, con tilde visible). **La porción es obligatoria**: sin elegir, "Agregar alimento" está bloqueado y se lee "Elegí una porción." |
| **22 Cantidad cero** (`98:31413`) | Error con **ícono + texto** debajo del campo: "La cantidad tiene que ser mayor que 0." Sin cálculo ficticio (el cálculo se reemplaza por "—" o se oculta; nunca "0 kcal"). "Agregar alimento" bloqueado. |
| **23 Excede máximo** (`98:31506`) | "La cantidad máxima es 9.999,99." Mismo tratamiento. |
| **24 Formato inválido** (`98:31599`) | "Escribí la cantidad con coma, por ejemplo 1,5." Mismo tratamiento. |
| **Cantidad vacía** | "Ingresá una cantidad." Mismo tratamiento. |
| **Edición de un alimento ya agregado** | Mismo contenido, precargado; el botón dice "Guardar cambios" y se suma "Quitar alimento" (`GlassTextButton`, ícono `ic_trash`). |

Reglas de cantidad: decimal **> 0 y <= 9.999,99**, **coma decimal es-AR**, hasta 2 decimales. El teclado es numérico decimal y **solo acepta dígitos y coma**; el punto no es separador decimal (qué hacer con "1.5" y con separadores de miles: pregunta abierta 13). Ningún error depende solo del color. El campo recibe el error con `error()` y el texto se asocia con `supportingText`.

### 7.5 Interacciones
- Agregar alimento: 1 toque (con los valores por defecto: ver pregunta 12 sobre cantidad inicial; **propuesta: cantidad inicial 1 y porción preseleccionada la primera del alimento**, así "elegir alimento + Agregar" son 2 toques desde el selector).
- Al agregar: la hoja se cierra, vuelve a la comida y el alimento nuevo queda con el foco de lectura de TalkBack. Mientras estaba abierta, la lista de fondo mantiene su estado (scroll y texto de búsqueda).
- Cerrar: botón "x", gesto hacia abajo, atrás del sistema o tocar el scrim. Si se cambió algo, **no hay diálogo** (la hoja es corta y reabrirla cuesta 1 toque).
- Háptica: tic al cambiar la cantidad con los botones; confirmación al agregar.

### 7.6 Textos (a cotejar)
Título: nombre del alimento. Etiquetas: "Porción", "Cantidad". Cálculo: "{kcal} kcal · P {p} · C {c} · G {g}". Botones: "Agregar alimento" / "Guardar cambios", "Quitar alimento". Errores: los de 7.4. `contentDescription`: "Cerrar", "Restar a la cantidad", "Sumar a la cantidad".

### 7.7 Accesibilidad
- **Foco al abrir:** va al título de la hoja ("Parámetros de Yogur natural"), no al primer campo, para no abrir el teclado sin pedirlo. **Al cerrar** vuelve al elemento que la abrió (el resultado del selector, o el alimento editado en B).
- La hoja se anuncia como diálogo modal (`paneTitle`); el contenido de fondo queda fuera del árbol de accesibilidad mientras está abierta.
- **Orden:** título > cerrar > porción > cantidad (restar, campo, sumar) > cálculo > error (si hay) > botón. El cálculo es `liveRegion` polite con antirrebote de 1 s ("150 kilocalorías, 15 de proteínas…").
- **Al aparecer un error:** `liveRegion` assertive con el texto del error y `error()` en el campo; el foco **no se mueve** del campo (el coach sigue tipeando).
- Porción: "Porción, pote de 200 gramos, lista desplegable". Cada opción: "Pote de 200 gramos, seleccionada, 1 de 3".
- Controles >= 48 dp; campo y selector >= 56 dp; botón >= 56 dp.
- **Fuente al 200 % a 320 dp (node `98:32060`):** los controles de cantidad **refluyen** (restar y sumar pasan a una fila propia debajo del campo, o campo arriba y botones abajo); el título puede ocupar tres líneas; la hoja scrollea internamente y el botón "Agregar alimento" queda **visible al pie** (fijo) o al final del scroll; sin altura fija. Con el teclado abierto, `imePadding()`.
- Contraste: texto sobre `surfaceVariant` (#2A1A8C) con `textPrimary`; error con ícono y texto (`error` sobre `surfaceVariant` se verifica en `ContrastTest`: pregunta abierta 1).

### 7.8 Criterios
1. Con porción y cantidad válidas, "Agregar alimento" son 1 toque.
2. Cero, máximo excedido, formato inválido y vacío bloquean el botón, muestran ícono + texto y **no muestran cálculo**.
3. El cálculo coincide con `cantidad x macros de la porción` (1,5 x yogur = 150 kcal / P 15 / C 22,5 / G 0).
4. La hoja no pierde el estado de la lista de fondo; el foco vuelve a donde estaba.

---

## 8. Reglas de validación y bloqueos de Guardar

### 8.1 Tabla de reglas

| Elemento | Regla | Dónde se muestra |
|---|---|---|
| Plan | 1 a 7 días distintos | A (03, 07) |
| Día | 0 a 8 comidas (0 es válido) | B (13, 14) |
| Comida | nombre 1 a 60 caracteres sin contar espacios de los extremos; sin caracteres de control; 1 a 20 alimentos | B (10, 19, 29) |
| Alimento | porción obligatoria; cantidad > 0 y <= 9.999,99, coma es-AR | E (20 a 24) |
| Nombre repetido | no permitido en un mismo día, sin distinguir mayúsculas. Aviso en la comida: "Ya hay una comida con ese nombre en este día." y Guardar bloqueado | B (10, 29) |
| Alimento repetido | no permitido en una misma comida. Al elegirlo de nuevo se avisa "Ya agregaste {alimento} en esta comida. Editá su porción." y no se agrega | D, E |
| Plan sin comidas | el plan necesita al menos una comida en algún día. Ayuda: "Cargá al menos una comida para guardar." | A |

### 8.2 "Guardar plan" deshabilitado cuando
1. El plan tiene **0 días**. Ayuda: "Agregá al menos un día para guardar."
2. **No hay cambios** respecto de lo cargado. Ayuda: "No hay cambios para guardar."
3. Hay una **comida incompleta** (sin nombre o sin alimentos), o un nombre repetido en un día, en cualquier día. Ayuda: "Completá las comidas marcadas para guardar." El día y la comida quedan marcados (estados 28 y 29).
4. Está guardando.

**No** se deshabilita por falta de conexión (0.2). Cada causa tiene su texto (nunca un botón gris sin explicación). Si hay varias causas a la vez, la ayuda muestra la **primera** en este orden: sin días, comida incompleta, sin cambios.

### 8.3 Marcas de validación (estados 28 y 29)
- **28 (`98:31788`), día marcado:** en A, el día con una comida incompleta muestra el chip "Revisá este día" (ícono + texto). Tocarlo abre B.
- **29 (`98:31841`), comida marcada:** en B, la comida incompleta muestra "Completá esta comida" y el motivo. Al corregirla, la marca desaparece en el acto y, si ya no queda ninguna, Guardar se habilita. Es el recorrido "28 a 29 corrección" del panel.
- No hay banner de bloqueo ni llamada al servidor: la validación es **preventiva** (el botón ya está deshabilitado), así que no hace falta un toque para descubrir el problema. Todo se explica con texto.

### 8.4 Hoja E
La hoja no guarda nada en el servidor; "Agregar alimento" solo escribe en el borrador. Un valor inválido nunca llega al borrador.

---

## 9. Guardado versionado

### 9.1 Flujo
Tocar "Guardar plan" (habilitado) > `GlassPrimaryButton(loading = true)`, "Guardando el plan…" (anuncio) > `PUT /api/alumnos/{alumnoId}/plan-alimentacion` con el plan completo (los días, comidas y alimentos del borrador; porciones por id; cantidades como decimal; el alumno sale del path, nunca de un dato del cliente) > respuesta.

### 9.2 Éxito (31, `98:31980`)
Háptica de confirmación, el borrador se descarta y se muestra la confirmación **"Plan guardado · Versión 4"** con el resumen "3 días · 4 comidas" (a cotejar: pantalla de confirmación o `Snackbar`; el estado 31 es un frame completo, así que **se asume pantalla de confirmación** con botón "Volver al perfil" que lleva al detalle del alumno con la versión nueva visible). El número sale de `version` de la respuesta, no de "anterior + 1". Pregunta abierta 14 si prefiere `Snackbar` (como `rutinas.md`).

### 9.3 Qué ve el coach después
Al volver al detalle, la tarjeta "Alimentación" muestra el botón "Editar plan". El próximo "Editar plan" abre la versión 4.

---

## 10. Mapeo de errores HTTP a pantallas y qué se conserva

| Respuesta / falla | Pantalla | Qué ve el coach | Salida | Borrador |
|---|---|---|---|---|
| Sin red informada o `IOException` al guardar | **25 Sin conexión** (`98:31692`) | Banner: "Estás sin conexión. Conectate y guardá de nuevo." Sin versión creada y sin pantalla de éxito. | "Guardar plan" otra vez (1 toque) | **Se conserva solo en la edición actual**; no se garantiza si se cierra la app (se pierde si muere el proceso) |
| Timeout o 5xx | Banner en A | "No pudimos guardar el plan. Probá de nuevo." | "Guardar plan" | Se conserva |
| `400 VALIDACION` | **28 / 29** | Marcas por texto en el día o la comida que indique `detalles[].campo` + banner con "Revisá el plan antes de guardarlo." y las líneas del servidor (hasta 3 y "y {n} más") | Corregir y guardar | Se conserva |
| `404 NO_ENCONTRADO` | **26 Alumno no disponible** (`98:31726`) | "Este alumno ya no está disponible" | "Volver a mis alumnos" | **Se pierde** (no hay a dónde guardarlo) |
| `409 CONFLICTO_CONCURRENCIA` | **27 Conflicto** (`98:31754`) | Aviso de que el plan cambió mientras se editaba | "Recargar" | Ver abajo |
| `401` | La resuelve la capa de sesión | — | — | Se pierde si cierra sesión |
| Cualquier otro | Igual que timeout/5xx | | | Se conserva |
| Salir con cambios (atrás) | **30 Salir sin guardar** (`98:31909`) | Diálogo "¿Descartar los cambios?" | "Seguir editando" / "Descartar" | Descartar la pierde y **no crea versión** |

**409 en detalle (27).** "Recargar" **reemplaza los cambios locales** por la versión vigente del servidor (hace un nuevo GET). Como destruye trabajo, antes de reemplazar el botón dice "Recargar" y el texto aclara el efecto. Mientras no se toca "Recargar", **el coach puede seguir revisando** el borrador (lo ve y lo scrollea) pero "Guardar plan" queda deshabilitado con "El plan cambió. Recargalo para seguir." Alternativa que descarta el panel: no hay "Guardar igual". Pregunta abierta 15 si conviene ofrecer copiar el borrador antes de recargar.

**Mapeo de `400` a pantalla** (campo del servidor a marca local, igual que `rutinas.md` 7.3): `dias[i].comidas[j].alimentos[k].*` marca el alimento, la comida y el día; `dias[i].comidas[j].nombre` marca la comida y el día; `dias[i]...` marca el día; cualquier otro campo va como línea del banner. Los índices se traducen enseguida a **claves locales**. Nunca se muestran nombres de campo ni códigos al coach.

**Reintento tras timeout:** puede crear una versión extra idéntica (la petición pudo llegar). No hay historial, no se advierte.

**Qué se conserva y qué se pierde, resumen:**
- Se conserva: sin conexión, timeout, 5xx, 400, 409 (hasta recargar), seguir editando en el diálogo de salida.
- Se pierde: 404, "Descartar", "Recargar" tras 409, cierre de la app o muerte del proceso, cierre de sesión.

---

## 11. Textos de estados y diálogos (a cotejar con Figma)

| Dónde | Texto |
|---|---|
| Éxito (31) | "Plan guardado · Versión 4" |
| Sin conexión (25) | título "Estás sin conexión" / cuerpo "Conectate y guardá de nuevo. Los cambios solo siguen acá mientras no cierres la edición." / "Guardar plan" |
| Alumno no disponible (26) | título "Alumno no disponible" / cuerpo "No está en tu lista o fue dado de baja, así que no se puede guardar su plan." / "Volver a mis alumnos" |
| Conflicto (27) | título "El plan cambió" / cuerpo "Otra persona guardó una versión nueva mientras editabas. Si recargás, perdés los cambios que hiciste acá." / "Recargar" |
| Salir sin guardar (30) | "¿Descartar los cambios?" / "Todavía no guardaste este plan. Si salís, se pierde lo que armaste." / "Seguir editando" (`GlassTextButton`, foco inicial) / "Descartar" (`GlassDestructiveButton`) |
| Cargando | "Cargando el plan…" |
| Error de red en la precarga | "No pudimos cargar el plan. Probá de nuevo." / sin red: "Estás sin conexión. Conectate para armar el plan de {nombre}." / "Reintentar" |

Los textos de pantalla 25 a 27 deben ser **los del Figma**: los de arriba son propuesta con la información del panel ("Sin versión ni éxito", "Recargar reemplaza los cambios locales; se puede seguir revisando"). Ningún texto usa "dieta", "tratamiento" ni "prescripción".

---

## 12. Accesibilidad transversal y criterios globales

### 12.1 Reglas comunes
- Áreas táctiles >= 48 x 48 dp (íconos de 22 dp dentro de un área de 48 x 48); botón principal >= 56 dp; campos >= 56 dp; fila seleccionable >= 56 dp; 8 dp entre áreas contiguas.
- Escala: títulos 26 sp, cuerpo 14 sp, mínimo 12 sp. Al 200 % (panel): título 52, cuerpo 28, mínimo 24, botón y cantidad 16 a 32 sp. **Todo en `sp`, sin alturas fijas.** La barra de sistema conserva su tamaño. Márgenes laterales 20 dp (tarjetas con radio 20, hojas con radio superior 28).
- **A 200 % y 320 dp** (nodes `98:32012` y `98:32060`): etiquetas saltan de línea, el contenido queda alto y se ven menos elementos por pantalla; el scroll es obligatorio y el botón de pie queda al final del scroll (o fijo si no tapa contenido). Prohibido `maxLines` en nombres de comidas y alimentos. Los textos largos de macros pasan a una línea por valor.
- Ningún estado depende solo del color: error, marcado y seleccionado llevan ícono y texto.
- TalkBack: los anuncios usan `liveRegion` (polite para totales y reordenes, assertive para errores). Un error nuevo se anuncia sin mover el foco; el foco solo se mueve a un banner cuando se tocó "Guardar" y falló.
- No se probó con TalkBack ni con escalado real en el Figma (lo dice el panel): `android-ui` lo verifica en dispositivo.

### 12.2 Criterios de aceptación globales
1. **Precarga:** 200 muestra la versión vigente; 204 muestra el vacío sin tratarlo como error; sin conexión no se abre en blanco.
2. **Reglas:** 1 a 7 días distintos; 0 a 8 comidas por día; nombre 1 a 60; 1 a 20 alimentos; cantidad > 0 y <= 9.999,99 con coma es-AR; porción obligatoria.
3. **Guardar:** 1 toque; "Plan guardado · Versión {n}" con el `version` de la respuesta; cada guardado es una versión nueva y la anterior nunca se sobrescribe.
4. **Bloqueos:** 0 días, sin cambios o comida incompleta deshabilitan Guardar **con texto que lo explica**.
5. **Errores:** sin conexión, 400, 404, 409 y otros tienen mensaje y salida distintos; solo 404 y "Recargar" pierden el borrador.
6. **Cálculo:** los totales del cliente coinciden con la fórmula y los ejemplos de 0.5 y están en `BigDecimal`; formato es-AR.
7. **Alumno:** el plan que guarda el coach es el que el alumno ve en Nutrición (mismo nombre, orden y macros), sin contradecir `nutricion.md`.
8. Ninguna cadena usa "dieta", "tratamiento" ni "prescripción"; todo el copy está en `strings.xml` con voseo.
9. Todo botón >= 48 dp; nada se corta con fuente 200 % a 320 dp.

---

## 13. Decisiones del usuario sobre las preguntas abiertas (2026-11-02)

Las preguntas 1, 2, 5, 6, 7, 8, 11, 12 y 13 de la lista de abajo quedan resueltas así. Las demás siguen abiertas y se cotejan con el Figma al implementar.

- **1. Colores:** el panel es ilustrativo; se usan los tokens del código (0.8).
- **2. `GlassBottomSheet`:** aprobado como componente nuevo sobre `ModalBottomSheet`.
- **5. RNF-28 en el constructor del coach:** no se agrega (no está en el diseño aprobado).
- **7. Alimentos de una comida:** pantalla propia "Alimentos de la comida" (frame 19, `98:30996`). Se abre al tocar la tarjeta de la comida en B, que lleva un chevron y es un área táctil de al menos 48 dp, con descripción "{comida}, {kcal} kilocalorías, abrir alimentos". El lápiz sigue editando solo el nombre (frame 10). "Agregar alimento" abre D y D abre la hoja E. Falta agregar el chevron en el Figma.
- **8. Detalle del alumno:** "Armar plan" o "Editar plan" según el `GET` del plan vigente (204 = sin plan).
- **6. Redondeo:** los macros se muestran como los calcula `CalculoDeMacros` (centésimas, igual que el backend).
- **11. Selector sin conexión:** solo en línea, sin Room.
- **12 y 13. Cantidad:** inicial 1 y primera porción preseleccionada; "1.5" es formato inválido.
- **Reglas del backend:** nombres de comida repetidos en un día, alimento repetido en una comida y plan sin comidas se bloquean en el cliente (8.1, D-153). La spec y el Figma se ajustan; el backend no cambia.

## 14. Preguntas abiertas

1. **Colores del panel vs. tema real.** El panel usa `#080E26`, `#141D38`, `#A8F02A`, `#FFB4AB` y contrastes calculados con esos pares; el tema real usa el degradé `#6B25CF` a `#01002A` (o el `Training` `#5320BE` a `#030027`), tarjeta `#12065C`, elevada `#2A1A8C`, error `#FF5449`, contenedor de error `#C4161C`. Se manda usar los tokens del código (0.8). Falta confirmar con el usuario si el panel es solo ilustrativo, y verificar en `ContrastTest` los pares nuevos (error sobre `surfaceVariant` y sobre tarjeta).
2. **`GlassBottomSheet`.** No existe en el sistema. ¿Se aprueba como componente nuevo (sobre `ModalBottomSheet`) o se usa `ModalBottomSheet` de M3 directo estilado en la pantalla? Altura máxima, asa y comportamiento al 200 % no están en el brief.
3. **Ícono de "Copiar día a…".** ¿`ic_copy` nuevo (Lucide) o solo texto?
4. **Formato de la cantidad en la línea del alimento.** El panel da "Yogur natural pote 200 g, cantidad 1,5" pero no la cadena exacta en la tarjeta. Propuesta: "{nombre} · {cantidad} x {porción}". Cotejar con `98:30483`.
5. **Disclaimer RNF-28 en el constructor del coach.** No está en el panel. ¿Va (propuesto en 0.7) o solo en la vista del alumno?
6. **Redondeo de macros.** El panel muestra "22,5 g". Falta saber si el Figma redondea kcal a entero y P/C/G a 1 decimal (propuesto) o muestra más decimales.
7. **Editar los alimentos de una comida ya creada.** El panel no muestra una pantalla "Comida" aparte de B. ¿Los alimentos se editan expandidos dentro de B (propuesto, estados 09 y 19) o en una pantalla propia? Abrir `98:30996` antes de implementar.
8. **Detalle del alumno con y sin plan.** El Figma distingue "Armar plan" y "Editar plan" (nodes 01 y 02), pero `alumnos.md`/`rutinas.md` decidieron una tarjeta estática sin GET propio. ¿El listado/Room ya trae si el alumno tiene plan? Si no, ¿se agrega ese dato al contrato o se usa un único botón?
9. **Copiar sobre un día ocupado.** Propuesta: reemplaza sin diálogo extra, con aviso por texto y "Deshacer". ¿El Figma (08) agrega confirmación?
10. **Selector de alimentos sin texto escrito.** ¿Qué se ve antes de buscar (vacío con instrucción, recientes)? No está en el brief.
11. **Selector sin conexión.** Hoy `GET /api/alimentos` es online-only. ¿`android-data-sync` cachea resultados vistos en Room (para el coach también) o el selector exige conexión? Esta spec asume que exige conexión y lo dice por texto.
12. **Valores iniciales y paso de la cantidad.** Propuesta: cantidad inicial 1 y primera porción preseleccionada; paso de los botones +/-: 0,5 o 1 según el alimento. No están en el brief.
13. **Entrada con punto o separador de miles.** ¿"1.5" es formato inválido (estado 24) o se interpreta como 1,5? ¿"1.500" se acepta como 1500? Propuesta: el teclado solo ofrece coma y dígitos; punto se rechaza como formato inválido.
14. **Éxito: pantalla o `Snackbar`.** El estado 31 es un frame; se asumió pantalla de confirmación con "Volver al perfil". Si es `Snackbar` sobre el detalle (como `rutinas.md`), se simplifica.
15. **409.** ¿Se ofrece copiar o conservar el borrador antes de "Recargar"? Esta spec no lo ofrece (el panel no lo muestra).
16. **Textos exactos.** Todos los marcados "(a cotejar)" son propuestos: los frames 03, 06, 08, 12, 25, 26, 27 y 30 definen el copy final.
17. **Quitar un día.** El panel no muestra un frame de confirmación de quitar día (solo de eliminar comida, 12). Propuesta en 4.6; ¿se mantiene?
18. **Alumno en estado `BAJA`.** Esta spec oculta la tarjeta como en Rutina; el 404 cubre el caso si el estado cambia con la pantalla abierta.
