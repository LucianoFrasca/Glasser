# Rutinas — constructor del coach (partes 8a y 8b, RF-02)

Alcance: el armado de una rutina por el coach (entrada desde el detalle del alumno, lista de días, selector de ejercicios del catálogo, formulario por ejercicio), la **precarga de la versión vigente** y el **guardado versionado** (paso 5 de RF-02: cada guardado crea una versión nueva). **No cubre** la vista del alumno (parte 10).

Referencias: `docs/producto.md` §1, §6, §7 y RF-02; `docs/arquitectura.md`; `docs/decisiones.md` D-30, D-38 a D-43; `docs/diseno/sistema-de-diseno.md` ("el sistema"); `docs/diseno/alumnos.md` (detalle del alumno, `GlassDestructiveButton`, `GlassDialog`). Contrato real: `backend/.../domain/rutina/dto/` (`GuardarRutinaRequest`, `DiaRutinaRequest`, `EjercicioRutinaRequest`, `RutinaResponse`, `LimitesRutina`) y `ApiError`. Catálogo (parte 7a): 8 grupos musculares (Pecho, Espalda, Hombros, Bíceps, Tríceps, Piernas, Glúteos, Core), búsqueda por texto (máx. 100 caracteres) y filtro por grupo; la app sincroniza el catálogo completo a Room (D-30) y el selector busca y filtra sobre esa copia local.

---

## 0. Notas transversales

### 0.1 Contexto del coach
El coach planifica sentado y con conexión (§1), así que valen las reglas de `alumnos.md` 0.3: se prioriza densidad y velocidad; 48 dp y contraste AA no se negocian. Las acciones primarias (Guardar, Agregar) van abajo y a ancho completo por consistencia con el resto de la app; no es una exigencia de zona del pulgar.

### 0.2 Borrador, precarga y cambios sin guardar
- Todo lo que arma el coach vive en un `ViewModel` con `StateFlow` (el borrador), **no se persiste** en Room ni en disco. Rotación y cambio de tema no lo pierden (la app es vertical, RNF-21).
- **Alcance del borrador:** el `ViewModel` vive mientras el coach está dentro del constructor (pantallas A a D) de un alumno. Al salir del constructor —por guardado exitoso o por "descartar"— el borrador desaparece. Si el proceso muere, también se pierde.
- **Al abrir el constructor siempre se pide la versión vigente al servidor** (ver 3.7). No hay borrador "recordado" entre aperturas: volver a abrir muestra lo que hay guardado. Esto es coherente porque salir con cambios exige confirmar el descarte (3.8): el coach nunca pierde cambios sin haberlo decidido, salvo que el sistema mate el proceso.
- **"Hay cambios sin guardar"** significa *borrador distinto de lo cargado*: si el coach cambia algo y lo vuelve a dejar igual, no hay cambios y se sale sin diálogo. La base de comparación es la versión vigente precargada (o "sin días" si no tenía rutina).
- **Identidad de días y ejercicios en el borrador:** cada día y cada ejercicio lleva una **clave local** generada por la app al armar o precargar el borrador. Los ids que devuelve el servidor (`DiaRutinaResponse.id`, `EjercicioRutinaResponse.id`) **no se usan como identidad en la UI**: cambian en cada guardado (D-38) y solo importan a la vista del alumno (parte 10). La clave local sirve para mantener el foco al reordenar y para marcar los problemas que devuelve el servidor (ver 7.3).
- Dos coaches (o dos dispositivos) editando al mismo alumno: gana el último guardado (el `PUT` reemplaza la rutina completa y no lleva número de versión). No se avisa; es el comportamiento del contrato.

### 0.3 Qué es online y qué no
- **Catálogo (selector):** la UI lee la copia local en Room (D-30); buscar y filtrar funcionan sin señal una vez sincronizado (ver 4.6).
- **Armar el borrador** (días, ejercicios, parámetros): puro estado local, sin red.
- **Precarga y guardado de la rutina:** acciones **online-only** del coach. No pasan por Room ni por la cola de salida (regla 2 de `CLAUDE.md` aplica a lo que registra el alumno). Si no hay conexión: la precarga muestra error con "reintentar" y el guardado falla con una explicación y conserva el borrador (ver 3.7 y 7).
- **El botón "Guardar rutina" no se deshabilita por estar sin conexión:** un botón gris sin explicación es peor que un toque que responde "estás sin conexión". Al tocarlo, si el sistema informa que no hay red, falla al instante sin esperar un timeout.

### 0.4 Terminología
"Rutina", "día", "ejercicio", "serie", "repeticiones", "descanso", "carga", "RIR", "nota", "versión", "alumno" (§6). Sin "dieta", "tratamiento" ni "prescripción". Se usa "carga sugerida" (nunca "obligatoria" ni "prescrita"). "Día" es un día de entrenamiento de la rutina ("Día 1", "Piernas"), no un día de la semana. "Versión" es el número que sube con cada guardado; no hay pantalla de historial.

### 0.5 Reglas de validación (fuente de verdad: el contrato de 7b, D-39)

Se validan en el cliente campo por campo y de nuevo al intentar guardar. El servidor revalida los mismos rangos; si difiere, manda el servidor y se actualiza esta spec.

| Parámetro | Obligatorio | Regla | Control | Valor inicial |
|---|---|---|---|---|
| Series | Sí | entero 1 a 10 | `GlassStepper`, paso 1 | 3 |
| Repeticiones | Sí | `repeticionesMin` y `repeticionesMax`, enteros 1 a 100, `min <= max`. Número fijo = `min = max` | un `GlassStepper` (fijo) o dos (rango), paso 1; ver 6.4 | 10 (fijo, `min = max = 10`) |
| Descanso entre series | Sí | entero 0 a 600 s | `GlassStepper`, paso 15 s | 90 s |
| Carga sugerida | No | 0 a 999,99 kg, hasta 2 decimales, o **vacío = `null`** | `GlassNumericField` decimal | vacío |
| Pide RIR | Sí (booleano) | sí / no | `GlassSelectionChip` `multiple` | no |
| Nota | No | hasta 200 caracteres; admite saltos de línea; vacía o en blanco = `null` (se envía recortada) | `GlassTextField` multilínea | vacía |
| Nombre del día | Sí para el servidor | 1 a 60 caracteres sin contar espacios de los extremos; sin caracteres de control; único en la rutina sin distinguir mayúsculas | `GlassTextField` | "Día N" |
| Días por rutina | >= 1 para guardar | 1 a 7 | — | — |
| Ejercicios por día | >= 1 para guardar | 1 a 20 | — | — |
| Ejercicio repetido en el mismo día | — | No permitido **por la app** (el selector lo marca "Ya está en el día"); si el coach quiere más volumen, usa más series | — | — |

Notas:
- **Carga: vacío no es 0.** Vacío se envía como `null` ("sin sugerencia"). Nunca se manda 0 para representar "sin carga". Un 0 solo se envía si el coach lo tipea explícitamente, y se muestra como "0 kg"; el texto de ayuda le indica que deje vacío si no quiere sugerir carga. (Cambia 8a, que trataba 0 como vacío.)
- **Nombre del día:** el servidor lo exige no vacío, pero en la UI es opcional (por defecto "Día N" por posición). Al guardar se envía el nombre **resuelto** ("Día 2" si no tiene nombre). La unicidad se valida sobre los nombres resueltos: un día llamado "día 2" en la posición 1 choca con el día sin nombre de la posición 2. Eso se detecta en la validación previa (7.1).
- **Precarga y nombres:** un nombre precargado que sea exactamente "Día {posición}" (sin distinguir mayúsculas) se trata como "sin nombre" y vuelve a seguir la posición si se reordena; cualquier otro nombre se conserva tal cual.
- Los topes de los steppers coinciden con estos rangos, así que con el stepper nunca se llega a un valor inválido. La invalidez solo aparece al **tipear** (carga, nota, nombre del día).
- El campo de nombre del día elimina silenciosamente caracteres de control (saltos de línea, tabulaciones, también pegados). La nota conserva los saltos de línea.

---

## 1. Componentes e íconos

Todo se reutiliza de `core/designsystem/components/` (`GlassScreen`, `GlassTopBar`, `GlassCard`, `GlassPrimaryButton`, `GlassCompactButton`, `GlassTextButton`, `GlassIconButton`, `GlassTextField`, `GlassStepper`, `GlassNumericField`, `GlassSelectionChip`, `GlassStatusChip`, `GlassErrorBanner`, `GlassDestructiveButton`, `GlassDialog`).

**Nuevos pedidos en 8b: ninguno.** Se apoya en lo que ya existe:
- `GlassPrimaryButton(loading = true)` para "Guardando…" (ya existe y está pensado para acciones de red que no pueden hacerse sin conexión).
- `GlassTextField(singleLine = false)` y `helperText` para la nota (ya existen). El contador "n de 200" es un `Text` `bodySmall` debajo del campo, no un componente.
- `GlassStatusChip` con `ic_alert` para marcar "Revisá este día" / "Revisá este ejercicio".
- `GlassStepper` con `valueFormatter` (ya agregado en 8a) para los dos steppers de rango.
- Íconos: `ic_arrow_up` y `ic_arrow_down` (agregados en 8a). No hay íconos nuevos. `ic_grip` no se pide (no hay arrastre).

**No se piden:** lista arrastrable (el reorden es con botones, ver 5.3), `Switch` (el "pide RIR" y el "rango" usan `GlassSelectionChip` con `multiple = true`, que tiene tilde visible), campo de contador (ver arriba).

Si en la implementación falta algo, se pide acá antes de inventar.

---

## 2. Mapa del flujo

```
Detalle del alumno ──[Rutina]──► P. Precarga (GET de la versión vigente)
                                     │ 200 / 204
                                     ▼
                                 A. Rutina (lista de días) ──[Guardar rutina]──► detalle del alumno
                                     │ tocar un día
                                     ▼
                                 B. Día (lista de ejercicios)
                                     │ [Agregar ejercicio]
                                     ▼
                                 C. Selector de ejercicios (catálogo)
                                     │ tocar un ejercicio
                                     ▼
                                 D. Parámetros del ejercicio (formulario)
                                     │ [Agregar al día]  ─► vuelve a B

Editar un ejercicio ya agregado: B ─► D (mismo formulario, precargado)
```

P no es una pantalla aparte: es el estado de carga y de error de A (3.7). Profundidad máxima: 4 niveles. El botón atrás del sistema sube un nivel; en A con cambios sin guardar pregunta si descarta (3.8).

Por qué pantallas separadas: en un celular de 320 dp, días + ejercicios + parámetros en una vista sería ilegible a fuente 200 %. Cada pantalla responde una pregunta.

---

## 3. Pantalla A — Rutina del alumno (lista de días)

### 3.1 Objetivo
Cargar la rutina vigente del alumno (si la tiene), armar o modificar su estructura (agregar, renombrar, quitar y ordenar días) y guardarla como versión nueva. RF-02 pasos 1, 2 y 5.

### 3.2 Usuario y contexto
Coach, sentado, con conexión, entre 2 y 10 minutos por rutina. Es la pantalla "hogar" del constructor: vuelve acá después de cada ejercicio.

### 3.3 Jerarquía
Primario: la lista de días y "Guardar rutina". Secundario: la versión vigente, reordenar, quitar, renombrar. El Guardar va al pie. Oculto: nada.

### 3.4 Entrada desde el detalle del alumno
En el detalle del alumno, debajo del bloque de datos y arriba de "Estado de la cuenta", una `GlassCard` clickeable con título "Rutina" y subtítulo "Armá o actualizá la rutina de {nombre}", chevron a la derecha. 1 toque entra a la pantalla A. Solo se muestra si el alumno está `ACTIVO`, `PAUSADO` o `INVITADO` (D-41); para `BAJA` no aparece.

**Decisión: la tarjeta es estática y no muestra la versión vigente ni "Sin rutina asignada".** Mostrarlos obligaría a que el detalle haga su propio GET (otra espera en una pantalla que hoy lee de Room) para dar un dato que el coach necesita recién al editar. El estado "Sin rutina asignada" y la versión viven en A, donde ya está la respuesta del GET. (Propuesta de cambio a `alumnos.md` pantalla 3: esta tarjeta.)

```
│ ── Rutina ───────────────────────────────│
│ ┌──────────────────────────────────────┐ │
│ │ Rutina                              ›│ │  GlassCard Normal, clickeable
│ │ Armá o actualizá la rutina de Tomás  │ │
│ └──────────────────────────────────────┘ │
```

### 3.5 Layout

Con la rutina cargada:

```
┌──────────────────────────────────────────┐
│ ←        Rutina de Tomás                  │  GlassTopBar
├──────────────────────────────────────────┤
│ Versión 3 · vigente desde el 12/10/2026   │  bodySmall, textSecondary (solo si ya tenía rutina)
│ 3 días · 12 ejercicios                    │  bodySmall, textSecondary
│                                            │
│ ┌──────────────────────────────────────┐ │
│ │ Día 1 · Pecho y tríceps           ›  │ │  GlassCard Normal, clickeable
│ │ 5 ejercicios                          │ │
│ │ [↑] [↓]                    [🗑]     │ │  GlassIconButton x3, 48 dp c/u
│ └──────────────────────────────────────┘ │
│ ┌──────────────────────────────────────┐ │
│ │ Día 2 · Espalda                   ›  │ │
│ │ [Revisá este día]                     │ │  GlassStatusChip Info + ic_alert (problema del servidor, 7.3)
│ │ [↑] [↓]                    [🗑]     │ │
│ └──────────────────────────────────────┘ │
│                                            │
│ [+  Agregá un día]                        │  GlassCompactButton con ic_plus
│                                            │
│ (si hay problemas o falló el guardado:)   │
│ ⚠ Revisá la rutina antes de guardarla.   │  GlassErrorBanner (7.2 y 7.3)
│                                            │
│ [            Guardar rutina          ]   │  GlassPrimaryButton (pie); loading = true mientras guarda
│  Se guarda como versión 4. Lo que Tomás   │  bodySmall: efecto del guardado (7.4)
│  ya registró no cambia.                   │
└──────────────────────────────────────────┘
```

Los días se numeran por su posición actual ("Día 1", "Día 2"…). El nombre del día es opcional en la UI y por defecto vale "Día N"; si el coach lo escribió, se muestra "Día 1 · Pecho y tríceps". Se renombra desde la pantalla B. La numeración se recalcula al reordenar o quitar.

### 3.6 Componentes
Reutilizados: `GlassScreen`, `GlassTopBar`, `GlassCard` (`Normal`, clickeable), `GlassStatusChip` (`Neutral` "Sin ejercicios", `Info` "Revisá este día"), `GlassIconButton` (subir, bajar, quitar), `GlassCompactButton`, `GlassErrorBanner`, `GlassPrimaryButton` (con `loading`), `GlassDialog` + `GlassDestructiveButton` (quitar un día con ejercicios, descartar, alumno no disponible), `GlassTextButton`.

Anidamiento: los botones subir/bajar/quitar viven **dentro** de una tarjeta clickeable. Para TalkBack se expone la tarjeta como grupo con acciones personalizadas (3.10) y los botones van en una fila propia de alto >= 48 dp con 8 dp entre áreas. No se usa `mergeDescendants` sobre los tres botones.

### 3.7 Estados

**Precarga (GET de la versión vigente, al abrir A):** mientras no llega la respuesta, A no es editable.

- **Cargando:** `GlassTopBar` con volver y, centrado, spinner con "Cargando la rutina…". Tope de espera 10 s; pasa a error de red. Atrás funciona (no hay nada que descartar).
- **200 — rutina cargada:** el borrador se precarga con la versión vigente (días y ejercicios en el orden recibido, con claves locales nuevas). Se muestra la línea "Versión {n} · vigente desde el {fecha}". La fecha es `fechaInicio` convertida a la zona del dispositivo, formato `dd/MM/yyyy`.
- **204 — sin rutina asignada (estado normal, no error, D-40):** borrador sin días, sin línea de versión. Se muestra el vacío "Sin rutina asignada" (ver abajo).
- **Error de red / sin conexión en la precarga:** pantalla de error con `GlassErrorBanner` y `GlassTextButton` "reintentar". **El constructor no se abre en blanco:** si lo hiciera, el coach podría armar una rutina desde cero y guardarla encima de la vigente sin saberlo. Textos en 3.9.
- **404 `NO_ENCONTRADO`** (alumno ajeno, inexistente o dado de baja, D-41): pantalla "Este alumno ya no está disponible" con el botón "Volver a mis alumnos" (ver 3.9). No hay "reintentar": reintentar da lo mismo.
- Otros errores (500, timeout): igual que error de red, con el texto "No pudimos cargar la rutina. Probá de nuevo."

**Con la rutina ya cargada:**
- **Vacío (sin días):** hay dos variantes según el origen, con el mismo botón:
  - Alumno sin rutina (204) y todavía sin días: título "Sin rutina asignada", cuerpo "{nombre} todavía no tiene rutina. Armá la primera.", `GlassPrimaryButton` "Armá la rutina". La acción es la misma que "Agregá un día": crea "Día 1" y **entra directo** a él.
  - El coach quitó todos los días de una rutina existente: título "Todavía no hay días", cuerpo "Agregá un día para armar la rutina de {nombre}.", `GlassPrimaryButton` "Agregá un día".
  En ambas "Guardar rutina" está deshabilitado y debajo se lee "Agregá al menos un día para guardar."
- **Contenido:** lista como en el layout.
- **Sin cambios:** si el borrador es igual a lo cargado, "Guardar rutina" está deshabilitado y debajo se lee "No hay cambios para guardar." Evita crear versiones idénticas (no hay historial para distinguirlas).
- **Error de validación local** (al tocar "Guardar rutina"): `GlassErrorBanner` con el primer problema y hasta 3 líneas (ver 7.1). No se llama al servidor.
- **Guardando:** ver 7.2.
- **Error al guardar** (400, 404, 409, red, otros): ver 7.3.
- **Pendiente de sincronizar:** no aplica. El guardado del coach no se encola; no existe un estado "guardado localmente, pendiente".

### 3.8 Interacciones
- Abrir el constructor: 1 toque en la tarjeta del detalle. Precarga automática, sin toques extra.
- Agregar un día: 1 toque. Crea "Día N" al final y **entra directo** a la pantalla B de ese día.
- Abrir un día: 1 toque en la tarjeta.
- Subir / bajar: 1 toque cada uno; el primer día no tiene "subir" habilitado y el último no tiene "bajar" (deshabilitado, no oculto). Háptica: tic leve (`HapticFeedbackType.TextHandleMove`). El foco sigue al día movido (por clave local); TalkBack anuncia "Día movido a la posición 2 de 3".
- Quitar un día: 1 toque. Sin ejercicios: se quita al instante con `Snackbar` "Día quitado." + "deshacer" 5 s. Con ejercicios: antes `GlassDialog` "¿Quitar el Día 2?" con `GlassDestructiveButton`, y "deshacer" 5 s tras confirmar.
- **Guardar rutina: 1 toque** desde A (sin confirmación previa: ver 7.4). Con éxito vuelve al detalle del alumno.
- Salir con cambios sin guardar (atrás o flecha): `GlassDialog` "¿Descartar los cambios?" con "seguir editando" (`GlassTextButton`, primaria) y "descartar" (`GlassDestructiveButton`). Sin cambios, sale directo. Mientras se está guardando, atrás no hace nada.
- Sin gestos de arrastre.
- Cantidad de toques de "armar un alumno nuevo con un día y un ejercicio con parámetros por defecto y guardar": tarjeta (1) + Armá la rutina (1) + Agregar ejercicio (1) + elegir del catálogo (1) + Agregar al día (1) + volver a A (1) + Guardar rutina (1) = **7 toques**, más tipeo del buscador si se usa.

### 3.9 Textos
- Título: "Rutina de {nombre}".
- Versión: "Versión {n} · vigente desde el {dd/MM/yyyy}".
- Resumen: "{n} días · {m} ejercicios" (singular: "1 día · 1 ejercicio"; con 0: "Sin días todavía").
- Fila de día: "{Día N}" o "{Día N} · {nombre}"; subtítulo "{k} ejercicios" / "1 ejercicio"; chips "Sin ejercicios" y "Revisá este día".
- Cargando: "Cargando la rutina…".
- Error de red en la precarga: "No pudimos cargar la rutina. Probá de nuevo." / sin conexión: "Estás sin conexión. Conectate para armar la rutina de {nombre}." / botón "reintentar".
- Alumno no disponible (precarga y guardado): título "Este alumno ya no está disponible". Cuerpo: "No está en tu lista o fue dado de baja, así que no se puede ver ni guardar su rutina." Botón: "Volver a mis alumnos".
- Sin rutina asignada: título "Sin rutina asignada". Cuerpo: "{nombre} todavía no tiene rutina. Armá la primera." Botón: "Armá la rutina".
- Vacío (quitó todos): título "Todavía no hay días". Cuerpo: "Agregá un día para armar la rutina de {nombre}." Botón: "Agregá un día".
- Botón alta (con días): "Agregá un día".
- Tope de días: al llegar a 7, "Agregá un día" queda deshabilitado y debajo se lee "Una rutina puede tener hasta 7 días."
- `contentDescription` de botones: "Subir el {Día N}", "Bajar el {Día N}", "Quitar el {Día N}".
- Quitar día con ejercicios — título: "¿Quitar el {Día N}?". Cuerpo: "Vas a perder los {k} ejercicios que cargaste en este día." Botones: "cancelar", "quitar día".
- Snackbars: "Día quitado." / "deshacer".
- Salir con cambios — título: "¿Descartar los cambios?". Cuerpo: "Todavía no guardaste esta rutina. Si salís, se pierde lo que armaste." Botones: "seguir editando", "descartar".
- Guardar: botón "Guardar rutina"; mientras guarda, el spinner del botón (anuncio "Guardando la rutina…").
- Ayuda bajo el botón: con rutina previa "Se guarda como versión {n+1}. Lo que {nombre} ya registró no cambia."; sin rutina previa "Se guarda como la primera versión de la rutina."; sin días "Agregá al menos un día para guardar."; sin cambios "No hay cambios para guardar."
- Éxito (Snackbar en el detalle del alumno): "Rutina guardada. Ahora es la versión {n}."
- Errores de guardado y validación: ver 7.

### 3.10 Accesibilidad
- Orden de TalkBack: título (heading) → volver → versión → resumen → cada día (tarjeta) → "Agregá un día" → banner (si está) → "Guardar rutina" → ayuda del botón.
- Estados de carga y error de la precarga: el spinner anuncia "Cargando la rutina"; el error se anuncia como `liveRegion` assertive y el foco va a "reintentar".
- Cada tarjeta de día se lee "Día 1, Pecho y tríceps, 5 ejercicios, botón" (+ ", revisá este día" si lleva el chip). Subir, bajar y quitar se exponen **además** como acciones personalizadas de la tarjeta.
- Versión: se lee "Versión 3, vigente desde el 12 de octubre de 2026" (fecha larga para TalkBack).
- "Guardar rutina" deshabilitado: la ayuda de debajo explica por qué y se lee junto con el botón (`stateDescription`).
- Fuente al 200 %: la fila nombre + resumen se apila; los tres botones pasan a una fila propia con `FlowRow` (3 x 48 + 2 x 8 = 160 dp, entra en 320 dp). Sin altura fija en la tarjeta. La línea de versión y la ayuda del botón pasan a varias líneas.
- Contraste: texto sobre `GlassCard Normal` con `textPrimary`/`textSecondary` (7.2:1). Los problemas van en chip con texto e ícono, no solo color. El banner usa `errorContainer`+blanco (6.04:1).
- Áreas táctiles: botones de 40 dp visuales con área de 48 dp; 8 dp entre áreas contiguas.

### 3.11 Criterios de aceptación de UX
1. Entrar al constructor desde el detalle del alumno: 1 toque, y la rutina vigente aparece precargada sin otro toque.
2. Con un alumno sin rutina, el constructor dice "Sin rutina asignada" (no es un error) y "Armá la rutina" crea el Día 1 y entra: 1 toque.
3. Sin conexión al abrir, el constructor no se abre en blanco: muestra el error con "reintentar".
4. Agregar un día: 1 toque y queda dentro del día nuevo.
5. Reordenar un día una posición: 1 toque, con háptica y anuncio por TalkBack, sin arrastre.
6. Quitar un día con ejercicios exige confirmación; sin ejercicios, 1 toque con "deshacer" 5 s.
7. Con 0 días o sin cambios, "Guardar rutina" está deshabilitado y la pantalla dice por qué.
8. Rotar o minimizar la app no pierde el borrador; salir con cambios sin guardar pide confirmación; salir sin cambios no pregunta.
9. Con fuente 200 % a 320 dp ningún texto ni botón se corta ni se superpone.
10. Todo botón mide >= 48 x 48 dp.

---

## 4. Pantalla C — Selector de ejercicios del catálogo

(Se numera antes que B porque B es sencilla y depende de esta; sin cambios respecto de 8a.)

### 4.1 Objetivo
Encontrar rápido un ejercicio del catálogo y agregarlo al día. RF-02 paso 3 ("con buscador y filtro por grupo muscular").

### 4.2 Usuario y contexto
Coach, sentado, con conexión (o con la copia local del catálogo). Usa el selector varias veces seguidas en un mismo día (5 a 8 ejercicios): tiene que ser rápido de abrir, de filtrar y de **volver al mismo punto**.

### 4.3 Jerarquía
Primario: la lista de resultados. Secundario: buscador y chips de grupo (arriba). Oculto: nada. El grupo elegido y el texto de búsqueda se **conservan mientras el coach agrega ejercicios al mismo día**.

### 4.4 Layout

```
┌──────────────────────────────────────────┐
│ ←     Agregar ejercicio · Día 1           │  GlassTopBar
├──────────────────────────────────────────┤
│ [ 🔍  Buscar ejercicio              ✕ ]  │  GlassTextField búsqueda (ic_search, borrar)
│                                            │
│ (Todos) (Pecho) (Espalda) (Hombros)       │  GlassSelectionChip, selección única,
│ (Bíceps) (Tríceps) (Piernas) (Glúteos)    │  FlowRow (8 grupos + "Todos")
│ (Core)                                    │
├──────────────────────────────────────────┤
│ ┌──────────────────────────────────────┐ │
│ │ Press de banca plano con barra       │ │  GlassCard Normal, clickeable
│ │ Pecho                             ›  │ │  grupo en bodySmall
│ └──────────────────────────────────────┘ │
│ ┌──────────────────────────────────────┐ │
│ │ Press inclinado con mancuernas       │ │
│ │ Pecho            [Ya está en el día] │ │  GlassStatusChip Neutral, no clickeable
│ └──────────────────────────────────────┘ │
│        ⋮                                  │  lista completa filtrada, sin paginar
└──────────────────────────────────────────┘
```

### 4.5 Componentes
Reutilizados: `GlassScreen` (`scrollable = false`), `GlassTopBar`, `GlassTextField` (variante búsqueda, `ic_search`, borrar `ic_close` de 48 dp), `GlassSelectionChip` (selección única, `selectableGroup`), `GlassCard`, `GlassStatusChip`, `GlassErrorBanner`, `GlassTextButton`. Nuevos: ninguno.

Cada chip de grupo tiene alto visual 36 y área 48 dp; con 9 chips en `FlowRow` ocupan 3 filas a 360 dp. A fuente 200 % el filtro puede ocupar más de la mitad de la pantalla: **el bloque buscador + chips scrollea con la lista** cuando `fontScale >= 1.5`.

### 4.6 Estados
- **Cargando (primera carga):** spinner centrado con "Buscando ejercicios…" mientras no llega la primera lectura de la copia local o se sincroniza por primera vez sin copia. Al tipear, debounce de 300 ms; la lista previa se mantiene visible hasta que llega la nueva. Vaciar el campo busca de inmediato.
- **Contenido:** lista completa filtrada, alfabética, en un `LazyColumn`. Sin paginación.
- **Vacío (catálogo sin ejercicios, caso raro):** "El catálogo está vacío" / "Todavía no hay ejercicios para elegir."
- **Sin resultados:** "No encontramos ejercicios" / "Probá con otra palabra o con otro grupo muscular." + `GlassTextButton` "limpiar filtros".
- **Error de red** (falló la sincronización y no hay copia local): `GlassErrorBanner` "No pudimos cargar los ejercicios. Probá de nuevo." (o, sin conexión, "Estás sin conexión. Conectate para ver el catálogo.") y "reintentar". Nunca spinner infinito: tope de 10 s.
- **Sincronización fallida con copia local:** se muestra la lista y arriba un banner discreto: "Estás sin conexión. Mostrando los ejercicios guardados." o "No pudimos actualizar el catálogo. Mostrando los ejercicios guardados." No bloquea.
- **Ya está en el día:** la tarjeta del ejercicio ya agregado muestra el chip "Ya está en el día" y **no** es clickeable. TalkBack: "Press inclinado con mancuernas, Pecho, ya está en el día, no disponible".
- **Pendiente de sincronizar:** no aplica (solo lectura).

### 4.7 Interacciones
- Elegir un ejercicio: 1 toque → pantalla D con ese ejercicio.
- Filtrar por grupo: 1 toque; un chip seleccionado a la vez; "Todos" lo deselecciona.
- Buscar: `ImeAction.Done` cierra el teclado. La X limpia el texto de 1 toque. Máximo 100 caracteres.
- Al cambiar el filtro, un anuncio polite de TalkBack dice cuántos ejercicios hay.
- Al volver de D ("Agregar al día") se vuelve a B. "Agregar ejercicio" reabre el selector **con el mismo filtro y texto** (en memoria, mientras dure el borrador).
- Háptica y sonido: ninguno.

### 4.8 Textos
- Título: "Agregar ejercicio" (+ "· {Día N}").
- Búsqueda: etiqueta e hint "Buscar ejercicio"; `contentDescription` del borrar: "Borrar búsqueda".
- Chips: "Todos", "Pecho", "Espalda", "Hombros", "Bíceps", "Tríceps", "Piernas", "Glúteos", "Core"; chip "Ya está en el día".
- Cargando, vacío, sin resultados, error y sin conexión: los de 4.6.
- Anuncio de resultados (TalkBack): "{n} ejercicios".

### 4.9 Accesibilidad
- Orden de TalkBack: título (heading) → volver → búsqueda → grupo de chips ("Pecho, seleccionado, 2 de 9") → ejercicios.
- Cada tarjeta: "Press de banca plano con barra, Pecho, botón".
- Fuente 200 % a 320 dp: nombres largos pasan a varias líneas, sin `maxLines`; chips en `FlowRow`.
- Contraste: `textPrimary`/`textSecondary` sobre tarjeta; chips según el sistema (5.7).

### 4.10 Criterios de aceptación de UX
1. De "Agregar ejercicio" a un ejercicio abierto en D: 2 toques (abrir selector + elegir), sin buscar.
2. El filtro por grupo es de 1 toque y muestra los 8 grupos más "Todos".
3. Buscar y filtrar se combinan.
4. La lista completa está disponible y filtrada; sin paginación.
5. Un ejercicio ya agregado al día no se puede agregar de nuevo y lo dice por texto.
6. Sin resultados, error y sin conexión tienen mensaje y acción distintos; ninguno deja la pantalla en blanco ni con spinner infinito.
7. El texto y el filtro se recuerdan al reabrir el selector dentro del mismo borrador.

---

## 5. Pantalla B — Día (lista de ejercicios)

### 5.1 Objetivo
Armar el contenido de un día: nombrarlo, agregar ejercicios del catálogo, ordenarlos, editar sus parámetros y quitarlos. RF-02 pasos 3 y 4.

### 5.2 Usuario y contexto
Coach sentado; no necesita red en esta pantalla. Es donde pasa la mayor parte del tiempo.

### 5.3 Jerarquía y decisión de reorden
Primario: la lista de ejercicios y "Agregar ejercicio". Secundario: nombre del día, reorden, quitar.

**Reorden:** botones subir/bajar por ejercicio (igual que en A), no arrastre. (1) El arrastre es un gesto oculto, inaccesible con TalkBack sin alternativa y poco preciso en pantalla chica; (2) los botones cuestan 1 toque por posición, aceptable en listas de hasta 20 ejercicios. Si más adelante se agrega arrastre, es complemento, nunca único camino (requeriría `ic_grip` y un componente nuevo).

### 5.4 Layout

```
┌──────────────────────────────────────────┐
│ ←              Día 1                      │  GlassTopBar
├──────────────────────────────────────────┤
│ Nombre del día (opcional)                 │
│ [ Pecho y tríceps                    ]   │  GlassTextField
│                                            │
│ 3 ejercicios                              │
│ ┌──────────────────────────────────────┐ │
│ │ 1. Press de banca plano con barra   ›│ │  GlassCard Normal, clickeable → D (editar)
│ │ 4 x 8-12 · descanso 90 s · 60 kg     │ │  resumen de parámetros
│ │ Nota: Pausa de un segundo abajo       │ │  bodySmall, solo si hay nota (máx. 2 líneas)
│ │ [Pide RIR]                            │ │  GlassStatusChip Positive (si corresponde)
│ │ [Revisá este ejercicio]               │ │  GlassStatusChip Info + ic_alert (7.3)
│ │ [↑] [↓]                    [🗑]     │ │
│ └──────────────────────────────────────┘ │
│ ┌──────────────────────────────────────┐ │
│ │ 2. Aperturas planas con mancuernas  ›│ │
│ │ 3 x 12 · descanso 60 s               │ │
│ │ [↑] [↓]                    [🗑]     │ │
│ └──────────────────────────────────────┘ │
│                                            │
│ [+  Agregar ejercicio]                    │  GlassPrimaryButton (pie)
└──────────────────────────────────────────┘
```

Un ejercicio con parámetros inválidos no puede existir en la lista (D no deja agregarlo), así que B no tiene estado de inválido por tipeo. Lo único que puede marcar un ejercicio es un problema devuelto por el servidor al guardar (7.3).

### 5.5 Componentes
Reutilizados: `GlassScreen`, `GlassTopBar`, `GlassTextField`, `GlassCard`, `GlassStatusChip` (`Positive` "Pide RIR", `Info` "Revisá este ejercicio"), `GlassIconButton`, `GlassPrimaryButton`, `GlassErrorBanner`, `GlassDialog`, `GlassDestructiveButton`. Nuevos: ninguno.

### 5.6 Estados
- **Cargando:** no aplica (borrador local).
- **Vacío (día sin ejercicios):** "Este día todavía no tiene ejercicios" / "Agregá los ejercicios que va a hacer {nombre} este día." + `GlassPrimaryButton` "Agregar ejercicio".
- **Contenido:** lista como en el layout.
- **Error del nombre:** vacío→vuelve a "Día N" (no es error); > 60 caracteres o repetido se marca con `errorMessage` del `GlassTextField`. El tope de 60 se aplica al tipear (no deja pasar de 60), así que el mensaje de largo solo aparece al pegar texto más largo. Salir de un día vacío no se bloquea: la validación dura es en A al guardar (7.1).
- **Problema devuelto por el servidor:** chips "Revisá este día"/"Revisá este ejercicio" (7.3). Se quitan cuando el coach edita ese día o ese ejercicio.
- **Sin conexión / pendiente de sincronizar:** no afectan esta pantalla.
- **Tope de ejercicios:** al llegar a 20, "Agregar ejercicio" queda deshabilitado y se lee "Un día puede tener hasta 20 ejercicios."

### 5.7 Interacciones
- Agregar ejercicio: 1 toque → selector (C).
- Tocar un ejercicio: 1 toque → D en modo edición, precargado.
- Subir/bajar: 1 toque, tic leve, anuncio por TalkBack ("Press de banca movido a la posición 2 de 3").
- Quitar ejercicio: 1 toque, sin diálogo, con `Snackbar` "Ejercicio quitado." y "deshacer" 5 s.
- Nombre del día: se guarda al salir del campo o al navegar; `ImeAction.Done`. Vacío vuelve a "Día N".

### 5.8 Textos
- Título: "{Día N}".
- Etiqueta: "Nombre del día (opcional)". Hint: "Ej.: Pecho y tríceps".
- Resumen: "{n} ejercicios" / "1 ejercicio".
- Parámetros por ejercicio: "{series} x {reps} · descanso {descanso}" + " · {carga} kg" si hay carga (incluye "0 kg" si se cargó 0). `{reps}` es "8" cuando `min = max` y "8-12" cuando son distintos. Descanso con el formato de 6.8.
- Nota en la tarjeta: "Nota: {texto}" (los saltos de línea se muestran como espacio; vista previa de hasta 2 líneas con puntos suspensivos, el texto completo se ve en D). Es el único texto que la spec permite recortar; TalkBack lo lee completo.
- Chips: "Pide RIR", "Revisá este ejercicio".
- Botón: "Agregar ejercicio".
- `contentDescription` de botones: "Subir {ejercicio}", "Bajar {ejercicio}", "Quitar {ejercicio}".
- Vacío, snackbar y tope: los de arriba.
- Errores del nombre: "Escribí un nombre de hasta 60 caracteres." / "Ya hay otro día con ese nombre."

### 5.9 Accesibilidad
- Orden de TalkBack: título (heading) → volver → nombre del día → resumen → ejercicios → "Agregar ejercicio".
- Tarjeta de ejercicio: "1, Press de banca plano con barra, 4 series de 8 a 12 repeticiones, descanso 90 segundos, 60 kilos, pide RIR, con nota: Pausa de un segundo abajo, botón" (con repeticiones fijas: "4 series de 8 repeticiones"). Reordenar y quitar como acciones personalizadas.
- Fuente 200 % a 320 dp: el resumen pasa a varias líneas; los botones en `FlowRow`; el botón del pie queda dentro del scroll.
- Contraste: como en A.

### 5.10 Criterios de aceptación de UX
1. Un ejercicio muestra de un vistazo series, repeticiones (fijas o rango), descanso, carga (si hay) y si pide RIR; si tiene nota, se ve una vista previa.
2. Reordenar y quitar es de 1 toque y reversible 5 s.
3. Se puede editar un ejercicio ya agregado sin quitarlo.
4. Un día con 20 ejercicios no deja agregar más y lo explica.
5. El nombre del día vacío vuelve a "Día N", no es un error.
6. Todo botón >= 48 dp; nada se corta con fuente 200 % a 320 dp (salvo la vista previa de la nota).

---

## 6. Pantalla D — Parámetros del ejercicio

### 6.1 Objetivo
Definir (o editar) los parámetros de un ejercicio en el día: series, repeticiones (fijas o rango), descanso, carga sugerida (opcional), si pide RIR y una nota (opcional). RF-02 paso 4.

### 6.2 Usuario y contexto
Coach, sentado. Se repite por cada ejercicio (5 a 8 veces por día): tiene que ser rápido con los valores por defecto y claro al ajustarlos.

### 6.3 Jerarquía
Primario: los valores numéricos, arriba, y el botón "Agregar al día" (o "Guardar cambios") al pie. Secundario: "Pide RIR" y la nota. El nombre del ejercicio y su grupo van en el encabezado, no se editan.

### 6.4 Layout

Repeticiones fijas (por defecto):

```
┌──────────────────────────────────────────┐
│ ←          Press de banca plano           │  GlassTopBar (título puede ocupar 2 líneas)
│            con barra                      │
├──────────────────────────────────────────┤
│ [Pecho]                                   │  GlassStatusChip Neutral
│                                            │
│ Series                                    │
│ [ − ]        3        [ + ]               │  GlassStepper, 1 a 10
│                                            │
│ Repeticiones                              │
│ [ − ]       10        [ + ]               │  GlassStepper, 1 a 100
│ [ ] Usar un rango de repeticiones         │  GlassSelectionChip (multiple), sin tildar
│                                            │
│ Descanso entre series                     │
│ [ − ]    1 min 30 s   [ + ]               │  GlassStepper, 0 a 600 s, paso 15
│                                            │
│ Carga sugerida (opcional)                 │
│ ┌──────────────────────────────┐          │
│ │ Carga (kg)           60      │          │  GlassNumericField, decimal
│ └──────────────────────────────┘          │
│  Dejalo vacío si no querés sugerir carga. │  bodySmall
│                                            │
│ [✓ Que el alumno cargue el RIR]           │  GlassSelectionChip (multiple)
│  RIR: repeticiones que le quedaron antes  │  bodySmall
│  de llegar al fallo.                      │
│                                            │
│ Nota para el alumno (opcional)            │
│ ┌──────────────────────────────┐          │
│ │ Pausa de un segundo abajo    │          │  GlassTextField multilínea (singleLine = false)
│ │                              │          │
│ └──────────────────────────────┘          │
│  No cargues datos de salud acá: van en    │  helperText, texto exacto de D-39
│  las restricciones del alumno             │
│                                    12 de 200 │  Text bodySmall (contador)
│                                            │
│ [           Agregar al día           ]   │  GlassPrimaryButton (pie)
└──────────────────────────────────────────┘
```

Con el chip de rango tildado, el bloque de repeticiones cambia a dos steppers apilados (el chip queda debajo, tildado):

```
│ Repeticiones mínimas                      │
│ [ − ]        8        [ + ]               │  GlassStepper, 1 a 100
│ Repeticiones máximas                      │
│ [ − ]       12        [ + ]               │  GlassStepper, 1 a 100
│ [✓] Usar un rango de repeticiones         │  tildado
```

**Cómo se comunica "fijo" vs "rango":**
- Por defecto es fijo: un solo stepper rotulado "Repeticiones" y el chip de rango sin tildar. No hay que decidir nada para el caso común (1 toque, ver 6.7).
- Rango: el chip "Usar un rango de repeticiones" (casilla con tilde visible, no solo color) y los rótulos cambian a "Repeticiones mínimas" y "Repeticiones máximas". El cambio de rótulos y la casilla tildada lo dicen por texto.
- Al tildar: la mínima conserva el valor actual y la máxima pasa a `mínima + 2` (tope 100), por ejemplo 10 → "10 a 12". Al destildar: queda un solo valor igual a la mínima, y la máxima se descarta (se rearma en un toque si fue un error).
- Los dos steppers conservan el rango completo 1 a 100 (no hay botones deshabilitados por la otra mitad del rango): si el coach sube la mínima por encima de la máxima, la máxima sube con ella; si baja la máxima por debajo de la mínima, la mínima baja con ella. TalkBack anuncia (polite) el valor que se movió: "Repeticiones máximas: 13".
- En edición, un ejercicio con `min != max` abre con el chip tildado; con `min = max`, en fijo.
- Si el rango tiene `min = max`, es válido y se envía igual; en la tarjeta se muestra como fijo ("8").

### 6.5 Componentes
Reutilizados: `GlassScreen`, `GlassTopBar`, `GlassStatusChip` (grupo), `GlassStepper` (series, repeticiones o repeticiones mín./máx., descanso; estilo `Box`; descanso con `valueFormatter`), `GlassNumericField` (carga), `GlassSelectionChip` (`multiple = true`, para "Usar un rango de repeticiones" y "Que el alumno cargue el RIR"), `GlassTextField` (`singleLine = false`, `helperText`, para la nota), `GlassErrorBanner`, `GlassPrimaryButton`, `GlassDialog` (descartar). Nuevos: ninguno.

Alternativa evaluada y descartada: un solo componente de "rango" con dos manijas (slider doble). Es de baja precisión en pantalla chica, no es accesible sin acciones extra, y el sistema no lo tiene. Dos steppers cubren 1 a 100 con el componente existente.

### 6.6 Estados
- **Cargando / vacío / sin conexión / pendiente de sincronizar:** no aplican. Esta pantalla no usa red; los datos están en memoria.
- **Contenido:** valores iniciales por defecto (3 series, 10 repeticiones fijas, 90 s, carga vacía, RIR sin tildar, nota vacía) en alta; valores actuales en edición.
- **Error de validación:**
  - Los `GlassStepper` limitan por `min`/`max`: no se llega a un valor inválido. El botón del extremo se deshabilita (series 1/10, repeticiones 1/100, descanso 0/600).
  - Carga: si se tipea un valor > 999,99, negativo o con más de 2 decimales: "Ingresá un peso de 0 a 999,99 kg, con hasta 2 decimales." Vacío es válido (= `null`, sin carga sugerida).
  - Nota: no se puede tipear ni pegar más de 200 caracteres (se recorta). Cuando faltan 20 o menos, el contador "{n} de 200" pasa de `textSecondary` a `textPrimary` con la palabra "quedan {k}" (ver 6.8); no depende del color.
  - "Agregar al día" / "Guardar cambios" está deshabilitado mientras la carga sea inválida y el banner lo explica.
- Cambios sin guardar al salir: `GlassDialog` "¿Descartar los cambios de este ejercicio?" solo si se modificó algo respecto de los valores iniciales.

### 6.7 Interacciones
- Aceptar los valores por defecto: 1 toque ("Agregar al día").
- Cambiar un valor: 1 toque por paso en el stepper (mantener presionado repite a los 500 ms y luego unas 8 por segundo, háptica en cada paso). Llegar a 100 repeticiones con el stepper lleva unos 12 s de mantener presionado; es un valor atípico y alcanza.
- Usar un rango: 1 toque en el chip + toques en los steppers (de 10 a "8-12": chip, bajar mínima 2 y subir máxima 0 = 3 toques).
- Tildar "Que el alumno cargue el RIR": 1 toque.
- Nota: tocar el campo y tipear; `Enter` hace salto de línea (`ImeAction.Default`), el teclado se cierra con atrás.
- Teclado: `Decimal` en la carga con `ImeAction.Next` hacia la nota. Al tomar foco, la carga selecciona todo el valor.
- Háptica: tic en cada paso del stepper. Al agregar, vuelve a B y el nuevo ejercicio queda con el foco de lectura de TalkBack.
- Sonido: ninguno.

### 6.8 Textos
- Título: nombre del ejercicio.
- Etiquetas: "Series", "Repeticiones" (fijo) o "Repeticiones mínimas" / "Repeticiones máximas" (rango), "Descanso entre series", "Carga sugerida (opcional)", "Nota para el alumno (opcional)". Campo numérico: "Carga (kg)".
- Chip de rango: "Usar un rango de repeticiones". Ayuda del rango (bodySmall, solo tildado): "Ej.: de 8 a 12. La máxima nunca es menor que la mínima."
- Ayuda de la carga: "Dejalo vacío si no querés sugerir carga."
- RIR: "Que el alumno cargue el RIR". Ayuda: "RIR: repeticiones que le quedaron antes de llegar al fallo."
- Nota — hint: "Ej.: Pausa de un segundo abajo". **Texto de ayuda (exacto):** "No cargues datos de salud acá: van en las restricciones del alumno". Contador: "{n} de 200"; con 20 o menos de margen: "{n} de 200 · quedan {k}".
- Botón en alta: "Agregar al día". En edición: "Guardar cambios".
- Valor del descanso: "1 min 30 s" (90), "2 min" (120), "45 s" (< 60 s), "Sin descanso" (0).
- Error de carga (banner): "Ingresá un peso de 0 a 999,99 kg, con hasta 2 decimales."
- Descarte — título: "¿Descartar los cambios de este ejercicio?". Cuerpo: "Si salís ahora, no se guarda este ejercicio." Botones: "seguir editando", "descartar".

### 6.9 Accesibilidad
- Orden de TalkBack: título (heading) → volver → grupo → Series → Repeticiones (o mínimas, máximas) → casilla de rango → Descanso → Carga → casilla de RIR → Nota (campo, ayuda, contador) → botón.
- Steppers: "Restar 1 serie / Sumar 1 serie", "Restar 1 repetición / Sumar 1 repetición" (en rango: "…repetición mínima / máxima"), "Restar 15 segundos / Sumar 15 segundos". Valores: "3 series", "10 repeticiones", "8 repeticiones mínimas", "12 repeticiones máximas", "1 minuto 30 segundos". Acciones `increment`/`decrement` expuestas.
- Casilla de rango: "Usar un rango de repeticiones, casilla, tildada/no tildada".
- Carga: "Carga sugerida en kilos, opcional" + valor; error con `error()`.
- Nota: el campo anuncia su nombre y el texto de ayuda como descripción; el contador se actualiza sin anunciar cada carácter, solo al llegar a "quedan 20" y al tope.
- Fuente 200 % a 320 dp: cada bloque (etiqueta + control) se apila; el stepper `Box` (52 + valor + 52 dp) entra a 320 dp; el título puede ocupar tres líneas; el campo de nota crece con el contenido (altura mínima de 3 líneas, sin altura fija). El botón del pie queda dentro del scroll.
- Contraste: etiquetas en `textPrimary` sobre el degradé pelado, `textSecondary` dentro de tarjeta. Errores en banner.

### 6.10 Criterios de aceptación de UX
1. Con los valores por defecto, agregar un ejercicio ya elegido: 1 toque.
2. Se puede cargar un número fijo de repeticiones sin tocar el rango (caso común) y un rango en pocos toques; el modo se distingue por texto y casilla, no por color.
3. Ningún campo acepta un valor fuera de rango: el stepper lo impide y el tipeo lo rechaza con mensaje.
4. La carga vacía se envía como `null`; jamás se envía 0 por defecto.
5. La nota admite saltos de línea, se corta en 200 caracteres y muestra debajo, textual, el aviso de no cargar datos de salud.
6. "Pide RIR" y el rango son casillas con texto y tilde visible.
7. Todos los controles >= 48 dp; con fuente 200 % a 320 dp nada se corta ni se superpone.

---

## 7. Guardado versionado (pantalla A)

### 7.1 Validación previa (local)
Se evalúa al tocar "Guardar rutina". Si hay problemas **no se llama al servidor**, se muestra el banner y el foco de TalkBack va al banner (`liveRegion`).
1. Hay al menos 1 día. Si no: "Agregá al menos un día."
2. Cada día tiene al menos 1 ejercicio: "El {Día N} no tiene ejercicios." (uno por día; hasta 3 y luego "y {n} más").
3. Los nombres resueltos de los días no se repiten (sin distinguir mayúsculas): "El {Día N} y el {Día M} tienen el mismo nombre. Cambiá uno."
4. Los parámetros están en rango (siempre por construcción en D; se revalida por la precarga).
Encabezado del banner: "Revisá la rutina antes de guardarla."

### 7.2 Guardando
- Al pasar la validación: `GlassPrimaryButton(loading = true)` (spinner, deshabilitado). La pantalla A no cambia de lugar.
- Mientras guarda: se deshabilitan subir/bajar/quitar/agregar, la apertura de días y el atrás del sistema. Es un guardado corto y bloquear evita editar un borrador que ya se envió.
- Tope de espera: 15 s; pasa al error de red (7.3).
- **Éxito:** háptica de confirmación, el borrador se descarta, vuelve al detalle del alumno y muestra `Snackbar` "Rutina guardada. Ahora es la versión {n}." El número sale de `version` en la respuesta. No hay pantalla intermedia.

### 7.3 Errores al guardar
Todos conservan el borrador completo. El botón vuelve a "Guardar rutina" habilitado: reintentar es 1 toque. Háptica de error. El banner se anuncia con `liveRegion` assertive y desaparece al tocar de nuevo "Guardar rutina".

| Respuesta | Qué ve el coach | Acción |
|---|---|---|
| Sin conexión (`IOException`, sin red informada) | Banner: "Estás sin conexión. Conectate y guardá de nuevo: tu borrador sigue acá." | "Guardar rutina" |
| Timeout o 5xx | Banner: "No pudimos guardar la rutina. Probá de nuevo. Tu borrador sigue acá." | "Guardar rutina" |
| `400 VALIDACION` | Banner con "Revisá la rutina antes de guardarla." + los problemas (ver abajo) | Corregir y "Guardar rutina" |
| `404 NO_ENCONTRADO` (alumno ajeno, inexistente o en BAJA) | `GlassDialog` sin cierre por fuera, un botón: título/cuerpo de 3.9 "Este alumno ya no está disponible" | "Volver a mis alumnos" (descarta el borrador, no hay a dónde guardarlo) |
| `409 CONFLICTO_CONCURRENCIA` | Banner: "Se estaba guardando otro cambio de esta rutina. Probá de nuevo." | "Guardar rutina" |
| `413` (no debería pasar: la rutina más grande ronda los 30 KB y el tope es 256 KB, D-43), `411` y cualquier otro código | Mismo banner genérico de timeout/5xx | "Guardar rutina" |
| `401` | Lo resuelve la capa de sesión existente (renovar el token o ir al ingreso). Fuera de esta spec; si cierra sesión, el borrador se pierde (es en memoria). | — |

Nota sobre el reintento tras un timeout: la petición pudo haber llegado al servidor. Reintentar puede crear una versión extra idéntica (el número de versión salta de a 2). No hay historial en la UI, así que no se advierte; el reintento no pierde ni corrompe nada.

**Mapeo de `400 VALIDACION` a la pantalla.** La respuesta trae `mensaje` (español, voseo) y `detalles[{campo, mensaje}]`. Como el cliente ya valida los mismos rangos, esto es raro (cambios de reglas, catálogo desactualizado, colisiones de nombre que no vio el cliente). Mapeo por `campo`:

| `campo` (patrón) | Dónde se marca |
|---|---|
| `dias[i].ejercicios[j].<propiedad>` | Chip "Revisá este ejercicio" en el ejercicio `j` del día `i` (pantalla B) + chip "Revisá este día" en el día `i` (A) + línea en el banner |
| `dias[i].nombre` o `dias[i].ejercicios` | Chip "Revisá este día" en el día `i` + línea en el banner |
| `dias` o cualquier otro (`ejercicioId` inexistente, sin detalle) | Solo línea(s) en el banner |
| `detalles` vacío y `mensaje` con texto | El `mensaje` del servidor como única línea del banner |

- Los índices `i` y `j` son posiciones de las listas enviadas; durante el guardado el borrador está congelado, así que corresponden a lo que el coach ve. Se traducen enseguida a la **clave local** del día/ejercicio (no al id del servidor) para que la marca siga al elemento si después se reordena.
- Formato de cada línea del banner: "{Día N}: {mensaje}" o "{Día N}, {ejercicio}: {mensaje}", con `{mensaje}` tal cual lo manda el servidor (ya viene en español con voseo, p. ej. "Las series tienen que ser entre 1 y 10."). Máximo 3 líneas, sin repetidos, y luego "y {n} más". Los mensajes del servidor que mencionan "día N" usan el mismo numeral que ve el coach.
- Un campo que no se puede mapear no se descarta: va como línea sin prefijo.
- Las marcas desaparecen cuando el coach edita ese día o ese ejercicio, o al siguiente intento de guardar.
- Tocar el banner no hace nada; para corregir se toca el día marcado.
- Nunca se muestran datos técnicos (nombre del campo, índices, código de error) al coach.

### 7.4 Versionado y confirmación
- Cada guardado crea una versión nueva (`version` = anterior + 1) y el servidor cierra la vigente; lo que el alumno ya registró queda atado a su versión (D-38). El coach lo ve así:
  - Antes de guardar: la línea de versión arriba (3.5) y la ayuda bajo el botón ("Se guarda como versión {n+1}. Lo que {nombre} ya registró no cambia.").
  - Después de guardar: el snackbar con el número de versión nuevo.
  - No hay historial ni forma de volver a una versión anterior en 8b; no se promete.
- **No hay diálogo de confirmación antes de guardar.** Guardar es la acción primaria y esperada, no destructiva (lo registrado por el alumno no se toca), la ayuda bajo el botón ya informa el efecto y un diálogo agregaría un toque a la tarea más frecuente del coach. Sí se confirma el descarte (3.8) porque ahí sí se pierde trabajo.
- "Guardar rutina" se deshabilita sin cambios (3.7) para no crear versiones idénticas.

---

## 8. Resumen de componentes

| Componente | Pantallas | Estado |
|---|---|---|
| `GlassScreen`, `GlassTopBar` | A, B, C, D | Reutilizado |
| `GlassCard` | A, B, C, detalle del alumno | Reutilizado |
| `GlassPrimaryButton` (con `loading`) | A (Guardar rutina, Armá la rutina), B, D | Reutilizado |
| `GlassCompactButton` | A (Agregá un día) | Reutilizado |
| `GlassTextButton` | A (reintentar), C, diálogos | Reutilizado |
| `GlassIconButton` | A y B (subir, bajar, quitar), C | Reutilizado |
| `GlassTextField` | B (nombre del día), C (búsqueda), D (nota, multilínea) | Reutilizado |
| `GlassStepper` | D (series, repeticiones, mín./máx., descanso) | Reutilizado (`valueFormatter` agregado en 8a) |
| `GlassNumericField` | D (carga) | Reutilizado |
| `GlassSelectionChip` | C (grupos), D (rango, RIR) | Reutilizado |
| `GlassStatusChip` | A, B, C, D | Reutilizado (`Info` + `ic_alert` para "Revisá…") |
| `GlassErrorBanner` | A, B, C, D | Reutilizado |
| `GlassDialog`, `GlassDestructiveButton` | A (quitar día, descartar, alumno no disponible), D (descartar) | Reutilizado |
| `ic_arrow_up`, `ic_arrow_down` | A, B | Asset agregado en 8a |

Sin componentes ni íconos nuevos en 8b.

### 8.1 Textos que no se usan (regla 7)
Ningún texto de esta spec usa "dieta", "tratamiento" ni "prescripción". Se usa "carga sugerida".

### 8.2 Diálogos
Salir de A o D con cambios sin guardar abre un `GlassDialog` con "seguir editando" (acción por defecto, `GlassTextButton`) y "descartar" (`GlassDestructiveButton`). El foco inicial va a "seguir editando". El diálogo de alumno no disponible tiene un solo botón y no se cierra tocando afuera.

---

## 9. Criterios de aceptación globales

1. **Precarga:** al abrir el constructor se muestra la versión vigente (200) o "Sin rutina asignada" (204, sin tratarlo como error). Cargando y error de red tienen estado propio; sin conexión no se abre en blanco.
2. **Parámetros:** series 1-10; repeticiones fijas o rango (1-100, mín <= máx); descanso 0-600; carga 0-999,99 con 2 decimales o vacía (`null`); nota hasta 200 caracteres con la ayuda de salud; día hasta 60 caracteres y único; 1-7 días y 1-20 ejercicios por día.
3. **Guardado:** 1 toque desde A; muestra "Guardando…", vuelve al detalle con "Rutina guardada. Ahora es la versión {n}."; cada guardado es una versión nueva y la ayuda lo dice antes.
4. **Errores:** sin conexión, 400, 404, 409 y otros tienen mensaje y salida distintos; todos conservan el borrador salvo 404; ninguno bloquea la pantalla.
5. Un día sin ejercicios o un nombre repetido no llega al servidor: lo frena la validación local con un banner por texto.
6. Ningún id de día o ejercicio del servidor se usa como identidad en la UI.
7. Todo componente interactivo mide >= 48 x 48 dp; contraste AA; nada depende solo del color.
8. Todo el copy en rioplatense con voseo y sin los términos prohibidos.

---

## 10. Pendientes y decisiones a registrar

- **Decisiones de diseño de 8b a registrar en `docs/decisiones.md`:** (1) la precarga es obligatoria antes de editar y no se abre en blanco ante error; (2) "Guardar rutina" no se deshabilita por falta de conexión sino por falta de días o de cambios; (3) 0 explícito de carga se envía como 0, vacío como `null`; (4) identidad local de días y ejercicios en el borrador (clave local, no ids del servidor); (5) sin confirmación previa al guardado.
- **Propuesta de cambio a `alumnos.md`:** tarjeta "Rutina" estática en el detalle del alumno (3.4).
- **Para `android-ui`:** el nombre resuelto "Día N" es el que se envía; la validación de unicidad se hace sobre nombres resueltos.
- **Producto (fuera de 8b):** historial de versiones, superseries y técnicas especiales.
