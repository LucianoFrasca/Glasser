# Rutinas — constructor del coach (parte 8a, RF-02 pasos 1 a 4)

Alcance: el armado de una rutina por el coach, en memoria: entrada desde el detalle del alumno, lista de días (alta, baja, reorden), selector de ejercicios del catálogo y formulario por ejercicio. **No cubre** el guardado (paso 5 de RF-02: crear v1 o cerrar la vigente y crear la siguiente), que se conecta en la parte 8b cuando el backend de rutinas (7b) esté en main, ni la vista del alumno (parte 10).

Referencias: `docs/producto.md` §1, §6, §7 y RF-02; `docs/arquitectura.md` (entidades `Rutina`, `VersionRutina`, `DiaRutina`, `EjercicioRutina`); `docs/diseno/sistema-de-diseno.md` ("el sistema"); `docs/diseno/alumnos.md` (detalle del alumno, `GlassDestructiveButton`, `GlassDialog`). Catálogo ya en main (parte 7a): 8 grupos musculares (Pecho, Espalda, Hombros, Bíceps, Tríceps, Piernas, Glúteos, Core), búsqueda por texto `q` (máx. 100 caracteres) y filtro por grupo. La app no pagina: sincroniza el catálogo completo a Room (D-30) y el selector busca y filtra sobre esa copia local.

Marca de estado: **[PENDIENTE DE BACKEND]** = depende del contrato de rutinas de 7b. Esta spec no inventa ese contrato.

---

## 0. Notas transversales

### 0.1 Contexto del coach
El coach planifica sentado y con conexión (§1), así que valen las reglas de `alumnos.md` 0.3: se prioriza densidad y velocidad; 48 dp y contraste AA no se negocian. Las acciones primarias (Guardar, Agregar) van igual abajo y a ancho completo porque es consistente con el resto de la app y deja la mano libre en tablet y en celular, pero no es una exigencia de zona del pulgar.

### 0.2 Borrador en memoria (esta parte)
- Todo lo que arma el coach vive en un `ViewModel` con `StateFlow` (el borrador), **no se persiste** en Room ni en disco. Si el proceso muere o el coach sale, se pierde.
- Para que eso no sea una sorpresa: al salir del constructor con cambios sin guardar aparece un `GlassDialog` de descarte (3.8 y 8.2). Rotación y cambio de tema no pierden el borrador (el estado sobrevive en el `ViewModel`; la app es vertical, RNF-21).
- El borrador se identifica por alumno. Si abre otro alumno, es otro borrador.
- Decisión que queda abierta para la parte 8b: si al editar una rutina existente el borrador se precarga con la versión vigente (lo lógico para "cerrar la vigente y crear la siguiente"). Esta parte solo arma desde cero: el estado inicial es siempre "sin días". **[PENDIENTE DE BACKEND]**

### 0.3 Qué es online y qué no
- Catálogo (selector): **decidido** (D-30): la app sincroniza el catálogo completo a Room y la UI lee siempre de la copia local (regla 1 de `CLAUDE.md`). El buscador y el filtro funcionan sin señal una vez sincronizado. Al abrir el selector se pide una sincronización; si falla y ya hay copia local, se muestra la lista con un aviso discreto; si falla y no hay copia, es un error de pantalla (ver 4.6).
- Armar el borrador (días, ejercicios, parámetros) no necesita red: es puro estado local.
- Guardar: acción online del coach, **[PENDIENTE DE BACKEND]**; se comporta como las acciones del coach de `alumnos.md` 0.3 (deshabilitada sin conexión, no se encola).

### 0.4 Terminología
"Rutina", "día", "ejercicio", "serie", "repeticiones", "descanso", "carga", "RIR", "alumno" (§6). Sin "dieta", "tratamiento" ni "prescripción". Se usa "carga sugerida" (nunca "carga obligatoria" ni "prescrita"). "Día" es un día de entrenamiento de la rutina ("Día 1", "Piernas"), no un día de la semana.

### 0.5 Reglas de validación (fuente de verdad para el dominio)

Todas se validan en el cliente en el momento (campo por campo) y de nuevo al intentar guardar. El backend (7b) debe revalidar los mismos rangos; si difiere, manda 7b y se actualiza esta spec.

| Parámetro | Obligatorio | Rango | Paso en el stepper | Valor inicial | Justificación |
|---|---|---|---|---|---|
| Series | Sí | entero 1 a 10 | 1 | 3 | Más de 10 series de un mismo ejercicio no es una planificación realista; 1 es el mínimo con sentido |
| Repeticiones | Sí | entero 1 a 50 | 1 | 10 | 50 cubre trabajo de resistencia (core, gemelos); 1 cubre series de fuerza máxima |
| Descanso entre series | Sí | entero de 0 a 600 s (10 min) | 15 s | 90 s | El cronómetro del alumno tiene que alcanzar a 180 s habituales y a pausas largas de fuerza; 0 s permite series seguidas (biserie) |
| Carga sugerida | No | decimal > 0 y <= 500 kg, un decimal máximo, o vacío (`null`) | 2,5 kg | vacío | "Vacío" significa "sin sugerencia", no 0. Nunca se guarda 0: si el campo queda en 0 se trata como vacío. 500 kg cubre prensa de piernas; más es casi seguro un error de tipeo |
| Pide RIR | Sí (booleano) | sí / no | — | no | RIR 0 a 5 lo registra el alumno solo si el coach lo habilitó (RF-01); acá solo se habilita |
| Nombre del día | Sí | 1 a 40 caracteres, sin contar espacios de los extremos; no repetido dentro de la rutina (sin distinguir mayúsculas) | — | "Día N" | Evita ambigüedad en el listado del alumno |
| Días por rutina | Sí (>= 1 para guardar) | 1 a 7 | — | — | Más de 7 días no cabe en una semana sin pisarse |
| Ejercicios por día | Sí (>= 1 para guardar) | 1 a 15 | — | — | Más de 15 es un día de más de 2 horas; el tope evita tipeos accidentales y mantiene la lista usable |
| Ejercicio repetido en el mismo día | — | No permitido | — | — | El selector lo marca "Ya está en el día" y no lo deja agregar. Si el coach quiere dos bloques del mismo ejercicio, usa más series |

Notas:
- No hay "repeticiones mínimas y máximas" (rango tipo 8-12) en esta parte: el modelo de la preentrega define "repeticiones" como un valor. Si el coach lo pide, es una decisión de producto aparte.
- Los topes de los steppers (`min`/`max` de `GlassStepper`) coinciden con estos rangos, de modo que con el stepper nunca se llega a un valor inválido. La invalidez solo aparece al **tipear** (ver 6.6).

---

## 1. Componentes nuevos propuestos

Todo lo demás se reutiliza de `core/designsystem/components/` (`GlassScreen`, `GlassTopBar`, `GlassCard`, `GlassPrimaryButton`, `GlassCompactButton`, `GlassTextButton`, `GlassIconButton`, `GlassTextField`, `GlassStepper`, `GlassNumericField`, `GlassSelectionChip`, `GlassStatusChip`, `GlassErrorBanner`, `GlassDestructiveButton`, `GlassDialog`).

### 1.1 Íconos nuevos (assets, no componentes)
Mismo estilo que el set actual (Lucide, trazo 2, extremos redondeados):
- `ic_arrow_up` y `ic_arrow_down` — mover un día o un ejercicio. Agregados en 8a.
- `ic_grip` (opcional) — asa visual del reorden; solo si se agrega arrastre (ver 5.3). Si no, no hace falta.

Ya existen y se reutilizan: `ic_plus` (agregar), `ic_trash` (quitar), `ic_edit`, `ic_search`, `ic_chevron_right`, `ic_close`, `ic_check`, `ic_alert`, `ic_arrow_left`.

### 1.2 Componentes de sistema que NO se piden
- **Reordenar por arrastre:** no se crea un componente de lista arrastrable. El reorden primario es con botones subir/bajar (accesible y de un toque, sin gestos ocultos). Ver 5.3.
- **Selector de duplicado / interruptor:** el "pide RIR" se resuelve con `GlassSelectionChip` con `multiple = true` (semántica `Checkbox`), que ya existe y tiene tilde visible. No se pide `Switch`.

Si en la implementación se descubre que falta algo más, se pide acá antes de inventar.

---

## 2. Mapa del flujo

```
Detalle del alumno ──[Rutina]──► A. Rutina (lista de días)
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

Profundidad máxima: 4 niveles. El botón atrás del sistema sube un nivel; en A con cambios sin guardar pregunta si descarta (ver 3.8).

Por qué pantallas separadas y no una sola: en un celular de 320 dp, días + ejercicios + parámetros en una vista sería ilegible a fuente 200 %. Cada pantalla responde una pregunta ("qué días tiene", "qué hace ese día", "qué ejercicio", "con qué parámetros").

---

## 3. Pantalla A — Rutina del alumno (lista de días)

### 3.1 Objetivo
Armar la estructura de la rutina: agregar, renombrar, quitar y ordenar días, ver de un vistazo qué trae cada uno y dejar lista la rutina para guardar. RF-02 pasos 1 y 2. El "Guardar" es **[PENDIENTE DE BACKEND]**.

### 3.2 Usuario y contexto
Coach, sentado, con conexión, entre 2 y 10 minutos por rutina. Es la pantalla "hogar" del constructor: vuelve acá después de cada ejercicio.

### 3.3 Jerarquía
Primario: la lista de días y "Agregá un día". Secundario: reordenar, quitar, renombrar. El Guardar va al pie, siempre visible. Oculto: nada.

### 3.4 Entrada desde el detalle del alumno
**Propuesta** (modifica `alumnos.md` pantalla 3, que hoy no tiene este acceso): en el detalle del alumno, debajo del bloque de datos y arriba de "Estado de la cuenta", una `GlassCard` clickeable con título "Rutina" y subtítulo "Armá o actualizá la rutina de {nombre}", chevron a la derecha. 1 toque entra a la pantalla A. Solo se muestra si el alumno está `ACTIVO`, `PAUSADO` o `INVITADO`; para `BAJA` no aparece (solo lectura).

```
│ ── Rutina ───────────────────────────────│
│ ┌──────────────────────────────────────┐ │
│ │ Rutina                              ›│ │  GlassCard Normal, clickeable
│ │ Armá o actualizá la rutina de Tomás  │ │
│ └──────────────────────────────────────┘ │
```

Mientras no exista el backend de rutinas (7b), la tarjeta no muestra la versión vigente ni su fecha: solo abre el constructor vacío. **[PENDIENTE DE BACKEND]** cuando 8b muestre "Versión vigente: v3".

### 3.5 Layout

```
┌──────────────────────────────────────────┐
│ ←        Rutina de Tomás                  │  GlassTopBar
├──────────────────────────────────────────┤
│ 3 días · 12 ejercicios                    │  bodySmall, textSecondary
│                                            │
│ ┌──────────────────────────────────────┐ │
│ │ Día 1 · Pecho y tríceps           ›  │ │  GlassCard Normal, clickeable
│ │ 5 ejercicios                          │ │
│ │ [↑] [↓]                    [🗑]     │ │  GlassIconButton x3, 48 dp c/u
│ └──────────────────────────────────────┘ │
│ ┌──────────────────────────────────────┐ │
│ │ Día 2 · Espalda                   ›  │ │
│ │ [Sin ejercicios]                      │ │  GlassStatusChip Neutral
│ │ [↑] [↓]                    [🗑]     │ │
│ └──────────────────────────────────────┘ │
│                                            │
│ [+  Agregá un día]                        │  GlassCompactButton con ic_plus
│                                            │
│ (si hay problemas:)                       │
│ ⚠ El Día 2 no tiene ejercicios.          │  GlassErrorBanner
│                                            │
│ [            Guardar rutina          ]   │  GlassPrimaryButton (pie)
│  Disponible cuando se conecte el guardado │  ver 3.6, pendiente de backend
└──────────────────────────────────────────┘
```

Los días se numeran por su posición actual ("Día 1", "Día 2"…) si el coach no les puso nombre; el nombre del día es opcional en la UI y por defecto vale "Día N". Si el coach lo escribió, se muestra "Día 1 · Pecho y tríceps". Se renombra desde la pantalla B (campo "Nombre del día"). La numeración se recalcula al reordenar o quitar.

### 3.6 Componentes
Reutilizados: `GlassScreen`, `GlassTopBar`, `GlassCard` (`Normal`, clickeable), `GlassStatusChip` (`Neutral` "Sin ejercicios"), `GlassIconButton` (subir, bajar, quitar), `GlassCompactButton` ("Agregá un día"), `GlassErrorBanner`, `GlassPrimaryButton` ("Guardar rutina"), `GlassDialog` + `GlassDestructiveButton` (confirmar quitar un día con ejercicios), `GlassTextButton` ("descartar"/"seguir editando").

Nuevos: solo `ic_arrow_up`, `ic_arrow_down` (ver 1.1).

Anidamiento: los botones subir/bajar/quitar viven **dentro** de una tarjeta clickeable. Compose lo permite (el hijo consume el toque), pero para TalkBack se expone la tarjeta como un grupo con acciones personalizadas (ver 3.10), y los botones se separan del texto con una fila propia de alto >= 48 dp con 8 dp entre áreas. No se usa `mergeDescendants` sobre los tres botones: quedarían inaccesibles.

### 3.7 Estados
- **Cargando:** no aplica en esta parte (el borrador es local y no hay nada que pedir). En 8b, si se precarga la versión vigente: spinner "Cargando la rutina…" **[PENDIENTE DE BACKEND]**.
- **Vacío (sin días):** título "Todavía no hay días", cuerpo "Agregá un día para empezar a armar la rutina de {nombre}.", `GlassPrimaryButton` "Agregá un día" (reemplaza al `GlassCompactButton` mientras no haya ninguno). "Guardar rutina" está deshabilitado.
- **Contenido:** lista como en el layout.
- **Error de validación:** `GlassErrorBanner` con el primer problema y dos líneas máximo de detalle; se muestra al tocar "Guardar rutina" **o** al volver a esta pantalla con un día vacío. Ver reglas en 0.5 y la validación previa al guardado en 7. Cada día con problema lleva además el chip de texto "Sin ejercicios" (no depende del color). Tocar el banner no hace nada; para corregir, se toca el día.
- **Error de red / sin conexión:** esta pantalla no lee de la red. Solo afecta al "Guardar rutina": **[PENDIENTE DE BACKEND]**; propuesta: deshabilitado con `GlassErrorBanner` "Necesitás conexión para guardar la rutina." (igual que `alumnos.md` 0.3). Armar el borrador sigue funcionando sin señal.
- **Pendiente de sincronizar:** no aplica en esta parte (nada se encola; el guardado es online). Ver 0.3.

### 3.8 Interacciones
- Agregar un día: 1 toque. Crea "Día N" al final y **entra directo** a la pantalla B de ese día (el coach casi siempre quiere cargarlo).
- Abrir un día: 1 toque en la tarjeta.
- Subir / bajar: 1 toque cada uno; el primer día no tiene "subir" habilitado y el último no tiene "bajar" (botón deshabilitado, no oculto, para que el layout no salte). Háptica: tic leve (`HapticFeedbackType.TextHandleMove`, el mismo del stepper). Foco: sigue al día movido; TalkBack anuncia "Día movido a la posición 2 de 3".
- Quitar un día: 1 toque en el ícono. Si el día **no tiene ejercicios**, se quita al instante con un `Snackbar` "Día quitado." + acción "deshacer" 5 s. Si **tiene ejercicios**, antes se abre un `GlassDialog` ("¿Quitar el Día 2?", ver 3.9) con `GlassDestructiveButton`; sin check extra porque el borrador es en memoria y recuperable volviendo a armarlo, y se ofrece el mismo "deshacer" de 5 s tras confirmar.
- Salir con cambios sin guardar (atrás o flecha): `GlassDialog` "¿Descartar los cambios?" con "seguir editando" (`GlassTextButton`, primaria) y "descartar" (`GlassDestructiveButton`). Sin cambios, sale directo.
- Gesto de arrastre: no hay (ver 5.3). Sin gestos ocultos.
- Cantidad de toques de la tarea principal ("agregar un día con un ejercicio con parámetros por defecto"): Agregar día (1) + Agregar ejercicio (1) + elegir del catálogo (1) + Agregar al día (1) = **4 toques**, más tipeo del buscador si se usa. Ajustar parámetros suma 1 toque por cada paso del stepper o 1 toque + tipeo para valor directo.

### 3.9 Textos
- Título: "Rutina de {nombre}".
- Resumen: "{n} días · {m} ejercicios" (singular: "1 día · 1 ejercicio"; con 0: "Sin días todavía").
- Fila de día: "{Día N}" o "{Día N} · {nombre}"; subtítulo "{k} ejercicios" / "1 ejercicio"; chip "Sin ejercicios".
- Botón alta (con días): "Agregá un día". Botón alta (vacío): "Agregá un día".
- Vacío — título: "Todavía no hay días". Cuerpo: "Agregá un día para empezar a armar la rutina de {nombre}."
- `contentDescription` de botones: "Subir el {Día N}", "Bajar el {Día N}", "Quitar el {Día N}".
- Quitar día con ejercicios — título: "¿Quitar el {Día N}?". Cuerpo: "Vas a perder los {k} ejercicios que cargaste en este día." Botones: "cancelar", "quitar día".
- Snackbars: "Día quitado." / "deshacer".
- Salir con cambios — título: "¿Descartar los cambios?". Cuerpo: "Todavía no guardaste esta rutina. Si salís, se pierde lo que armaste." Botones: "seguir editando", "descartar".
- Botón principal: "Guardar rutina".
- Banner de validación (uno de los dos): "Revisá la rutina antes de guardarla." seguido de la lista: "El {Día N} no tiene ejercicios." / "Agregá al menos un día."
- Tope de días: al llegar a 7, el botón "Agregá un día" queda deshabilitado y debajo se lee "Una rutina puede tener hasta 7 días."
- Sin conexión (guardar) **[PENDIENTE DE BACKEND]**: "Necesitás conexión para guardar la rutina."
- Error al guardar **[PENDIENTE DE BACKEND]**: "No pudimos guardar la rutina. Probá de nuevo."

### 3.10 Accesibilidad
- Orden de TalkBack: título (heading) → volver → resumen → cada día (tarjeta) → "Agregá un día" → banner de validación (si está) → "Guardar rutina".
- Cada tarjeta de día se lee "Día 1, Pecho y tríceps, 5 ejercicios, botón". Las tres acciones (subir, bajar, quitar) se exponen **además** como acciones personalizadas de la tarjeta (menú de acciones de TalkBack), para llegar a ellas sin recorrer tres botones por día; los botones visuales siguen existiendo para quien no usa TalkBack. El resultado tiene que ser equivalente.
- Fuente al 200 %: la fila nombre + resumen se apila; los tres botones pasan a una fila propia que se acomoda con `FlowRow` si no entran a 320 dp (3 x 48 + 2 x 8 = 160 dp, entra). Sin altura fija en la tarjeta.
- Contraste: texto sobre `GlassCard Normal` con `textPrimary`/`textSecondary` (ya verificado en el sistema, 7.2:1). El estado "Sin ejercicios" va en chip con texto, no solo color. El banner usa `errorContainer`+blanco (6.04:1).
- Áreas táctiles: botones de 40 dp visuales con área de 48 dp; separación de 8 dp entre áreas contiguas.

### 3.11 Criterios de aceptación de UX
1. Entrar al constructor desde el detalle del alumno: 1 toque.
2. Agregar un día: 1 toque y queda dentro del día nuevo, listo para cargar ejercicios.
3. Reordenar un día una posición: 1 toque, con háptica y anuncio por TalkBack, sin gestos de arrastre.
4. Quitar un día con ejercicios exige confirmación; sin ejercicios, 1 toque con "deshacer" 5 s.
5. Con 0 días, "Guardar rutina" está deshabilitado y la pantalla dice por qué (vacío con mensaje).
6. Rotar o minimizar la app no pierde el borrador; salir con cambios sin guardar pide confirmación explícita.
7. Con fuente 200 % a 320 dp ningún texto ni botón se corta ni se superpone.
8. Todo botón mide >= 48 x 48 dp.

---

## 4. Pantalla C — Selector de ejercicios del catálogo

(Se numera antes que B porque B es sencilla y depende de esta; el orden de lectura sigue el flujo del mapa.)

### 4.1 Objetivo
Encontrar rápido un ejercicio del catálogo y agregarlo al día. RF-02 paso 3 ("con buscador y filtro por grupo muscular").

### 4.2 Usuario y contexto
Coach, sentado, con conexión (o con la copia local del catálogo, ver 0.3). Usa el selector varias veces seguidas en un mismo día (5 a 8 ejercicios): tiene que ser rápido de abrir, de filtrar y de **volver al mismo punto**.

### 4.3 Jerarquía
Primario: la lista de resultados. Secundario: buscador y chips de grupo (arriba, fijos). Oculto: nada. El grupo muscular elegido y el texto de búsqueda se **conservan mientras el coach agrega ejercicios al mismo día**, para no tener que volver a filtrar.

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
Reutilizados: `GlassScreen`, `GlassTopBar`, `GlassTextField` (variante búsqueda, con ícono `ic_search` y botón de borrar `ic_close` de 48 dp), `GlassSelectionChip` (selección única, `selectableGroup`; "Todos" + los 8 grupos), `GlassCard` (`Normal`, clickeable), `GlassStatusChip`, `GlassErrorBanner`, `GlassTextButton` ("reintentar", "limpiar filtros"). La lista es un `LazyColumn`, así que `GlassScreen` admite `scrollable = false` para esta pantalla.

Nuevos: ninguno.

Cada chip de grupo tiene alto visual 36 y área 48 dp; con 9 chips en `FlowRow` ocupan 3 filas a 360 dp (el filtro queda fijo arriba mientras la lista scrollea; ocupa unos 150 dp). A fuente 200 % el filtro puede ocupar más de la mitad de la pantalla: por eso **el bloque buscador+chips scrollea con la lista** (no queda fijo) cuando `fontScale >= 1.5`, para no dejar menos de una fila de resultados visible.

### 4.6 Estados
- **Cargando (primera carga):** spinner centrado con "Buscando ejercicios…" mientras no llega la primera lectura de la copia local, o mientras se sincroniza por primera vez sin copia local. Al tipear, la búsqueda espera 300 ms sin tipeo (debounce, en el `ViewModel`); la lista previa se mantiene visible hasta que llega la nueva (sin parpadeo). Vaciar el campo busca de inmediato. No hay indicador de progreso fino: la consulta es local.
- **Contenido:** lista completa filtrada, alfabética por nombre, en un `LazyColumn`. No hay paginación ni "Ver más ejercicios".
- **Vacío (catálogo sin ejercicios, caso raro):** título "El catálogo está vacío", cuerpo "Todavía no hay ejercicios para elegir.". Es "sin copia local y la sincronización terminó sin error". No debería ocurrir (hay semilla de 40 ejercicios); está por completitud.
- **Sin resultados** (búsqueda o filtro sin coincidencias): título "No encontramos ejercicios", cuerpo "Probá con otra palabra o con otro grupo muscular.", `GlassTextButton` "limpiar filtros" (resetea texto y vuelve a "Todos"). El texto de búsqueda queda visible.
- **Error de red** (falló `sincronizar()` y la copia local está vacía): `GlassErrorBanner` con "No pudimos cargar los ejercicios. Probá de nuevo." (o, si no hay conexión, "Estás sin conexión. Conectate para ver el catálogo.") y `GlassTextButton` "reintentar". Nunca spinner infinito: la espera de la sincronización tiene un tope de 10 s y pasa a error de falta de conexión.
- **Sincronización fallida con copia local:** se muestra la lista y arriba un `GlassErrorBanner` discreto: "Estás sin conexión. Mostrando los ejercicios guardados." (sin conexión) o "No pudimos actualizar el catálogo. Mostrando los ejercicios guardados." (otro fallo). No bloquea nada.
- **Ya está en el día:** la tarjeta del ejercicio ya agregado al día actual muestra `GlassStatusChip` "Ya está en el día" y **no** es clickeable. Para TalkBack se lee "Press inclinado con mancuernas, Pecho, ya está en el día, no disponible".
- **Pendiente de sincronizar:** no aplica (solo lectura).
- **Ya está en el día:** la tarjeta del ejercicio ya agregado al día actual muestra `GlassStatusChip` "Ya está en el día" y **no** es clickeable. Para TalkBack se lee "Press inclinado con mancuernas, Pecho, ya está en el día, no disponible".

### 4.7 Interacciones
- Elegir un ejercicio: 1 toque en la tarjeta → abre la pantalla D (parámetros) con ese ejercicio.
- Filtrar por grupo: 1 toque en el chip. Un chip seleccionado a la vez; "Todos" lo deselecciona. El resultado se recarga desde la página 0.
- Buscar: tocar el campo y tipear. `ImeAction.Done` cierra el teclado (`GlassTextField` no ofrece acción de búsqueda). El botón borrar (X) limpia el texto de 1 toque. El máximo de caracteres es 100 (límite del backend), más allá no deja tipear.
- Sin paginación: la lista completa filtrada scrollea en un `LazyColumn`. Al cambiar el filtro, un anuncio polite de TalkBack dice cuántos ejercicios hay.
- Al volver de D (después de "Agregar al día"), el selector se cierra y se vuelve a B (el coach agrega de a uno). Para agregar otro, "Agregar ejercicio" en B reabre el selector **con el mismo filtro y texto** de la última vez (en memoria, mientras dure el borrador).
- Háptica: ninguna. Sonido: ninguno.

### 4.8 Textos
- Título: "Agregar ejercicio" (+ "· {Día N}" cuando entra).
- Campo búsqueda — etiqueta (a11y): "Buscar ejercicio". Hint: "Buscar ejercicio". `contentDescription` del botón borrar: "Borrar búsqueda".
- Chips: "Todos", "Pecho", "Espalda", "Hombros", "Bíceps", "Tríceps", "Piernas", "Glúteos", "Core".
- Chip "Ya está en el día".
- Cargando: "Buscando ejercicios…".
- Vacío (catálogo): "El catálogo está vacío" / "Todavía no hay ejercicios para elegir."
- Sin resultados: "No encontramos ejercicios" / "Probá con otra palabra o con otro grupo muscular." / botón "limpiar filtros".
- Error: "No pudimos cargar los ejercicios. Probá de nuevo." / botón "reintentar".
- Sin conexión: "Estás sin conexión. Mostrando los ejercicios guardados." (con copia) o "Estás sin conexión. Conectate para ver el catálogo." (sin copia). Otro fallo con copia: "No pudimos actualizar el catálogo. Mostrando los ejercicios guardados."
- Anuncio de resultados (solo TalkBack): "{n} ejercicios".

### 4.9 Accesibilidad
- Orden de TalkBack: título (heading) → volver → campo de búsqueda → grupo de chips ("Pecho, seleccionado, 2 de 9") → ejercicios en orden. Los resultados se anuncian como lista; al cambiar el filtro, un anuncio polite "{n} ejercicios" (o "Sin resultados").
- Cada tarjeta: "Press de banca plano con barra, Pecho, botón".
- Fuente 200 % a 320 dp: nombres largos de ejercicio ("Encogimientos de hombros con barra") pasan a varias líneas, sin `maxLines`; chips en `FlowRow`.
- Contraste: texto sobre tarjeta con `textPrimary`/`textSecondary`; chips con las especificaciones del sistema (5.7); el selector usa el mismo campo de búsqueda que `alumnos.md` 2.5.

### 4.10 Criterios de aceptación de UX
1. Del botón "Agregar ejercicio" a un ejercicio abierto en el formulario D: 2 toques (abrir selector + elegir), sin buscar; con búsqueda, 2 toques + tipeo.
2. El filtro por grupo muscular es de 1 toque y muestra los 8 grupos más "Todos".
3. Buscar y filtrar se combinan (texto y grupo a la vez), como en el backend.
4. La lista completa del catálogo está disponible y filtrada en la pantalla; no hay paginación.
5. Un ejercicio ya agregado al día no se puede agregar de nuevo y lo dice por texto.
6. Sin resultados, error y sin conexión tienen un mensaje y una acción distintos, y ninguno deja la pantalla en blanco ni con spinner infinito.
7. El texto y el filtro se recuerdan al reabrir el selector dentro del mismo borrador.

---

## 5. Pantalla B — Día (lista de ejercicios)

### 5.1 Objetivo
Armar el contenido de un día: nombrarlo, agregar ejercicios del catálogo, ordenarlos, editar sus parámetros y quitarlos. RF-02 pasos 3 y 4.

### 5.2 Usuario y contexto
Coach sentado, con conexión (no necesaria para esta pantalla). Es donde pasa la mayor parte del tiempo.

### 5.3 Jerarquía y decisión de reorden
Primario: la lista de ejercicios y "Agregar ejercicio". Secundario: nombre del día, reorden, quitar. 

**Reorden:** botones subir/bajar por ejercicio (igual que en A), no arrastre. Motivos: (1) arrastre es un gesto oculto, inaccesible con TalkBack sin alternativa y de baja precisión en pantalla chica; (2) los botones cuestan 1 toque por posición, que es aceptable en listas de hasta 15 ejercicios. Si más adelante se agrega arrastre, se suma como complemento, nunca como único camino (requeriría `ic_grip` y un componente nuevo, ver 1.1).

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
│ │ 4 x 8 · descanso 90 s · 60 kg        │ │  resumen de parámetros
│ │ [Pide RIR]                            │ │  GlassStatusChip Positive (si corresponde)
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

Un ejercicio con parámetros inválidos no puede existir en la lista (D no deja agregarlo), así que en B no hace falta un estado visual de inválido por ejercicio.

### 5.5 Componentes
Reutilizados: `GlassScreen`, `GlassTopBar`, `GlassTextField`, `GlassCard`, `GlassStatusChip` (`Positive` "Pide RIR"), `GlassIconButton` (subir/bajar/quitar), `GlassPrimaryButton` ("Agregar ejercicio"), `GlassErrorBanner`, `GlassDialog`, `GlassDestructiveButton`.

Nuevos: ninguno (los íconos `ic_arrow_up/down`, ver 1.1).

### 5.6 Estados
- **Cargando:** no aplica (borrador local).
- **Vacío (día sin ejercicios):** título "Este día todavía no tiene ejercicios", cuerpo "Agregá los ejercicios que va a hacer {nombre} este día.", `GlassPrimaryButton` "Agregar ejercicio" (único, en el lugar del pie).
- **Contenido:** lista como en el layout.
- **Error:** el nombre del día inválido (vacío o > 40 o repetido) se marca con `errorMessage` del `GlassTextField` (ver 5.9). Al intentar salir de este día vacío no se bloquea la navegación (el coach puede estar a medias): la validación dura ocurre en A al guardar (3.7).
- **Sin conexión:** no afecta esta pantalla; el único acceso a red es el selector (4.6).
- **Pendiente de sincronizar:** no aplica.
- **Tope de ejercicios:** al llegar a 15, "Agregar ejercicio" queda deshabilitado y se lee "Un día puede tener hasta 15 ejercicios."

### 5.7 Interacciones
- Agregar ejercicio: 1 toque → selector (C).
- Tocar un ejercicio de la lista: 1 toque → D en modo edición, precargado.
- Subir/bajar: 1 toque, tic leve, anuncio por TalkBack ("Press de banca movido a la posición 2 de 3").
- Quitar ejercicio: 1 toque, sin diálogo (es un solo ejercicio del borrador), con `Snackbar` "Ejercicio quitado." y "deshacer" 5 s.
- Nombre del día: se guarda al salir del campo o al navegar; `ImeAction.Done`.
- Si el nombre queda vacío, se vuelve a "Día N" automáticamente (no es un error).

### 5.8 Textos
- Título: "{Día N}".
- Etiqueta: "Nombre del día (opcional)". Hint: "Ej.: Pecho y tríceps".
- Resumen: "{n} ejercicios" / "1 ejercicio".
- Resumen de parámetros por ejercicio: "{series} x {reps} · descanso {descanso}" + " · {carga} kg" si hay carga. Formato del descanso: el de 6.8 ("1 min 30 s", "2 min", "45 s", "Sin descanso").
- Chip: "Pide RIR".
- Botón: "Agregar ejercicio".
- `contentDescription` de botones: "Subir {ejercicio}", "Bajar {ejercicio}", "Quitar {ejercicio}".
- Vacío: "Este día todavía no tiene ejercicios" / "Agregá los ejercicios que va a hacer {nombre} este día."
- Snackbar: "Ejercicio quitado." / "deshacer".
- Errores del nombre: "Escribí un nombre de hasta 40 caracteres." (si > 40) / "Ya hay otro día con ese nombre." (repetido).
- Tope: "Un día puede tener hasta 15 ejercicios."

### 5.9 Accesibilidad
- Orden de TalkBack: título (heading) → volver → nombre del día → resumen → ejercicios en orden → "Agregar ejercicio".
- Tarjeta de ejercicio: "1, Press de banca plano con barra, 4 series de 8 repeticiones, descanso 90 segundos, 60 kilos, pide RIR, botón". Las acciones de reorden y quitar se exponen como acciones personalizadas de la tarjeta, igual que en A.
- Fuente 200 % a 320 dp: el resumen de parámetros pasa a varias líneas; los botones de acción se acomodan en `FlowRow`; el botón del pie queda dentro del scroll (sin barra fija que tape contenido).
- Contraste: como en A.

### 5.10 Criterios de aceptación de UX
1. Un ejercicio en la lista muestra de un vistazo sus series, repeticiones, descanso, carga (si hay) y si pide RIR.
2. Reordenar y quitar un ejercicio es de 1 toque y reversible 5 s.
3. Se puede editar un ejercicio ya agregado sin quitarlo.
4. Un día con 15 ejercicios no deja agregar más y lo explica.
5. El nombre del día vacío vuelve a "Día N", no es un error.
6. Todo botón >= 48 dp; nada se corta con fuente 200 % a 320 dp.

---

## 6. Pantalla D — Parámetros del ejercicio

### 6.1 Objetivo
Definir (o editar) los parámetros de un ejercicio en el día: series, repeticiones, descanso, carga sugerida (opcional) y si pide RIR. RF-02 paso 4.

### 6.2 Usuario y contexto
Coach, sentado. Se repite por cada ejercicio (5 a 8 veces por día): tiene que ser rápido con los valores por defecto y claro al ajustarlos.

### 6.3 Jerarquía
Primario: los cuatro valores numéricos, arriba y grandes, y el botón "Agregar al día" (o "Guardar cambios" en edición) al pie. Secundario: "Pide RIR". Oculto: nada. El nombre del ejercicio y su grupo van en el encabezado, no se editan.

### 6.4 Layout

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
│ [ − ]       10        [ + ]               │  GlassStepper, 1 a 50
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
│ [           Agregar al día           ]   │  GlassPrimaryButton (pie)
└──────────────────────────────────────────┘
```

### 6.5 Componentes
Reutilizados: `GlassScreen`, `GlassTopBar`, `GlassStatusChip` (grupo), `GlassStepper` (series, repeticiones, descanso; estilo `Box`), `GlassNumericField` (carga sugerida), `GlassSelectionChip` (`multiple = true`, "Que el alumno cargue el RIR"), `GlassErrorBanner`, `GlassPrimaryButton`, `GlassDialog` (descartar cambios).

Nuevos: ninguno. El descanso reutiliza `GlassStepper` con el parámetro opcional `valueFormatter` (agregado en 8a, compatible: `valueText` pasó a ser opcional) para mostrar "1 min 30 s".

### 6.6 Estados
- **Cargando:** no aplica (el ejercicio ya viene del selector; los datos están en memoria).
- **Contenido:** valores iniciales por defecto (3 series, 10 repeticiones, 90 s, carga vacía, RIR sin tildar) en modo alta; valores actuales en modo edición.
- **Vacío:** no aplica.
- **Error de validación:** ver abajo.
- **Sin conexión / error de red / pendiente de sincronizar:** no aplican. Esta pantalla no usa red.

**Validación en D:**
- Los tres `GlassStepper` limitan por `min`/`max` (rangos de 0.5): con ellos no se llega a un valor inválido. El botón del extremo se deshabilita.
- **Implementado:** `GlassStepper` no admite tipear el número, así que series, repeticiones y descanso solo se cambian con los botones y nunca pueden quedar inválidos; los mensajes "Ingresá un número entre…" quedan para si el componente suma tipeo en el futuro.
- Carga: si se tipea un valor > 500, <= 0 o con más de un decimal: "Ingresá un peso mayor a 0 y hasta 500 kg." Si el campo queda en 0 o vacío, se interpreta como "sin carga sugerida" y no es error.
- "Agregar al día" / "Guardar cambios" está deshabilitado mientras haya algún campo inválido. No hay forma de agregar un ejercicio con parámetros inválidos.
- Cambios sin guardar al salir (atrás): `GlassDialog` "¿Descartar los cambios de este ejercicio?" solo si se modificó algo respecto a los valores iniciales.

### 6.7 Interacciones
- Aceptar los valores por defecto: 1 toque ("Agregar al día").
- Cambiar un valor: 1 toque por paso en el stepper (mantener presionado repite), o 1 toque en el número + tipeo.
- Tildar "Que el alumno cargue el RIR": 1 toque.
- Teclado: `Number` (series, repeticiones, descanso), `Decimal` (carga), `ImeAction.Next` entre campos y `Done` en el último. Al tomar foco se selecciona todo el valor.
- Háptica: tic en cada paso del stepper (ya en el componente). Al agregar, vuelve a B y el nuevo ejercicio queda con el foco de lectura de TalkBack.
- Sonido: ninguno.

### 6.8 Textos
- Título: nombre del ejercicio (ej. "Press de banca plano con barra").
- Etiquetas: "Series", "Repeticiones", "Descanso entre series", "Carga sugerida (opcional)". El campo numérico: "Carga (kg)".
- Ayuda de la carga: "Dejalo vacío si no querés sugerir carga."
- Check: "Que el alumno cargue el RIR". Ayuda: "RIR: repeticiones que le quedaron antes de llegar al fallo."
- Botón en alta: "Agregar al día". En edición: "Guardar cambios".
- Valor del descanso: "1 min 30 s" (90), "2 min" (120), "45 s" (< 60 s), "Sin descanso" (0). El mismo formato se usa en el resumen de la pantalla B (5.8).
- Errores (todos van en `GlassErrorBanner`): "Ingresá un número entre 1 y 10." / "Ingresá un número entre 1 y 50." / "Ingresá un tiempo entre 0 y 600 segundos." / "Ingresá un peso mayor a 0 y hasta 500 kg."
- Descarte — título: "¿Descartar los cambios?". Cuerpo: "Si salís ahora, no se guarda este ejercicio." Botones: "seguir editando", "descartar".

### 6.9 Accesibilidad
- Orden de TalkBack: título (heading) → volver → grupo → Series (nombre, valor, ajustable) → Repeticiones → Descanso → Carga → check de RIR → "Agregar al día".
- Steppers: según el sistema 6.1: "Restar 1 serie / Sumar 1 serie", "Restar 1 repetición / Sumar 1 repetición", "Restar 15 segundos / Sumar 15 segundos". Valor: "3 series", "10 repeticiones", "1 minuto 30 segundos". Acciones `increment`/`decrement` expuestas.
- Carga: "Carga sugerida en kilos, opcional" + valor; error con `error()`.
- Check: "Que el alumno cargue el RIR, casilla, tildada/no tildada".
- Fuente 200 % a 320 dp: cada bloque (etiqueta + control) se apila verticalmente; el stepper `Box` (52 + valor + 52 dp) entra a 320 dp; el título del `GlassTopBar` puede ocupar dos o tres líneas sin cortar. El botón del pie queda dentro del scroll.
- Contraste: etiquetas en `textPrimary` si están sobre el degradé pelado (regla del sistema 5.8), `textSecondary` si están en una tarjeta. Errores siempre en banner.

### 6.10 Criterios de aceptación de UX
1. Con los valores por defecto, agregar un ejercicio ya elegido: 1 toque.
2. Ningún campo acepta un valor fuera de rango: el stepper lo impide y el tipeo lo rechaza con mensaje y vuelve al último válido.
3. La carga sugerida es opcional: vacío o 0 se guarda como "sin carga" (null), nunca como 0.
4. "Pide RIR" es una casilla con texto y tilde visible, no depende del color.
5. "Agregar al día" está deshabilitado con un campo inválido, y el mensaje lo explica.
6. Todos los controles >= 48 dp; con fuente 200 % a 320 dp nada se corta ni se superpone.

---

## 7. Ubicación del botón Guardar y qué queda pendiente

- **Dónde:** "Guardar rutina" es un `GlassPrimaryButton` de ancho completo al **pie de la pantalla A** (lista de días), debajo de "Agregá un día". Es el único lugar: ni en B ni en D se guarda (esas pantallas agregan al borrador).
- **Por qué en A y no en B:** una rutina se guarda completa (todos sus días) en una sola acción; guardar un día solo crearía versiones parciales (RF-02 paso 5: la v1 o la siguiente versión incluye toda la estructura).
- **Estado actual:** **[PENDIENTE DE BACKEND]**. En 8a el botón existe en la pantalla A pero está **deshabilitado**, con el texto de ayuda "Disponible cuando se conecte el guardado." Se retira ese texto y se conecta el caso de uso en 8b. No se especifica en esta spec: endpoint, forma del payload, versionado (v1 vs. cierre de la vigente), ni los errores de servidor. Esos textos quedan escritos (3.9) como **provisionales**.
- **Validación previa al guardado** (se evalúa al tocar "Guardar rutina", y el botón se habilita solo si hay al menos un día):
  1. Hay al menos 1 día. Si no: "Agregá al menos un día."
  2. Cada día tiene al menos 1 ejercicio. Si no: "El {Día N} no tiene ejercicios." (uno por día vacío; se enumeran hasta 3 y luego "y {n} más").
  3. Los parámetros de cada ejercicio están en rango (siempre se cumple por construcción en D; se revalida por si 8b agrega precarga desde backend).
  4. Los nombres de día no se repiten.
  Si hay problemas, no se llama al backend, se muestra el banner, y el foco de TalkBack va al banner (liveRegion). Si no hay problemas, se ejecuta el guardado (8b).
- **Después de guardar** (8b): se vuelve al detalle del alumno con `Snackbar` "Rutina guardada." y el borrador se descarta. Texto provisional.

---

## 8. Resumen de componentes

| Componente | Pantallas | Estado |
|---|---|---|
| `GlassScreen`, `GlassTopBar` | A, B, C, D | Reutilizado |
| `GlassCard` | A, B, C, detalle del alumno | Reutilizado |
| `GlassPrimaryButton` | A (Guardar), B (Agregar ejercicio), D | Reutilizado |
| `GlassCompactButton` | A (Agregá un día) | Reutilizado |
| `GlassTextButton` | C (reintentar, limpiar filtros), diálogos | Reutilizado |
| `GlassIconButton` | A y B (subir, bajar, quitar), C (borrar búsqueda) | Reutilizado |
| `GlassTextField` | B (nombre del día), C (búsqueda) | Reutilizado |
| `GlassStepper` | D (series, repeticiones, descanso) | Reutilizado; `valueFormatter` opcional agregado en 8a (6.5) |
| `GlassNumericField` | D (carga) | Reutilizado |
| `GlassSelectionChip` | C (grupos), D (RIR) | Reutilizado |
| `GlassStatusChip` | A, B, C, D | Reutilizado |
| `GlassErrorBanner` | A, B, C, D | Reutilizado |
| `GlassDialog`, `GlassDestructiveButton` | A (quitar día, descartar), D (descartar) | Reutilizado (ya existen) |
| `ic_arrow_up`, `ic_arrow_down` | A, B | **Nuevo (asset)** |

### 8.1 Textos que no se usan (regla 7)
Ningún texto de esta spec usa "dieta", "tratamiento" ni "prescripción". Se usa "carga sugerida", no "carga prescrita".

### 8.2 Diálogos de descarte
Salir de A, o de D, con cambios sin guardar abre un `GlassDialog` con botones "seguir editando" (acción por defecto, `GlassTextButton`) y "descartar" (`GlassDestructiveButton`). El foco inicial va a "seguir editando".

---

## 9. Criterios de aceptación globales (los pedidos)

1. **"Agrega días."** En A, "Agregá un día" crea un día y entra a él (1 toque). Hasta 7 días.
2. **"Agrega ejercicios del catálogo, con buscador y filtro por grupo muscular."** En B, "Agregar ejercicio" abre C: buscador por texto, 8 grupos más "Todos", lista completa desde la copia local, estados de cargando, error, sin conexión y sin resultados.
3. **"Define series, repeticiones, descanso, carga sugerida y si pide RIR."** En D, con los rangos de 0.5.
4. **"No se puede guardar un día sin ejercicios ni con parámetros inválidos."** Parámetros inválidos: D no permite agregar el ejercicio con valores fuera de rango (6.6). Día sin ejercicios: A no permite guardar la rutina y lo dice por texto en un banner y en un chip en el día. El guardado real queda **[PENDIENTE DE BACKEND]** (8b).
5. Todo componente interactivo mide >= 48 x 48 dp; contraste AA por reutilizar el sistema; nada depende solo del color.
6. Todo el copy en rioplatense con voseo y sin los términos prohibidos.

---

## 10. Pendientes y decisiones a registrar

- **[PENDIENTE DE BACKEND] (7b / 8b):** contrato de guardado, versionado v1 vs. siguiente, precarga de la versión vigente, textos de éxito y error de servidor, validación de los mismos rangos en el servidor.
- **Decisión de datos (`android-data-sync`):** el catálogo se cachea completo en Room (D-30). Cerrada.
- **Propuesta de cambio a `alumnos.md`:** tarjeta "Rutina" en el detalle del alumno (3.4).
- **Producto:** rango de repeticiones (ej. 8-12), superseries y técnicas especiales quedan fuera de esta parte.
- **Assets:** `ic_arrow_up`, `ic_arrow_down` (y `ic_grip` solo si se agrega arrastre).
- **Componente:** `GlassStepper` con `valueFormatter` (6.5): hecho en 8a. `GlassScreen` con `scrollable = false` para la lista del selector: hecho en 8a.
