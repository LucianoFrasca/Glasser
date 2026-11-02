# Progreso del alumno: peso corporal y fotos (parte 13)

Alcance: pantalla **Progreso** (peso actual, variación, historial), **Registrar peso**, **Tomar o elegir foto** (vista previa y confirmación), **grilla de fotos**, **foto ampliada** con borrar, y sus estados (vacío, cargando, sin conexión, pendiente, fallida, rechazada, permiso de cámara, sin consentimiento). **No cubre** la pantalla del coach (parte 15), el detalle por ejercicio, la comparación de fotos ni los gráficos avanzados.

Referencias: `docs/producto.md` §2, §6, §7, RNF de accesibilidad y de datos de salud; `docs/arquitectura.md` §3 (outbox); `docs/diseno/sistema-de-diseno.md` ("el sistema"); `docs/diseno/entrenamiento.md` (fila de sincronización 0.5, convención de toques 0.2, `GlassBottomNav`); `docs/diseno/alumnos.md` (consentimiento, `GlassDestructiveButton`); `docs/diseno/rutinas.md` (`GlassDialog`).

Visual: **esta spec se armó sin abrir el Figma**. La estructura sale de producto, de las decisiones cerradas por el usuario y del sistema. `android-ui` tiene que cotejar con el Figma (ver "A confirmar").

Decisiones cerradas por el usuario (no se discuten acá): peso en kg, entero o con 1 decimal máximo, rango 20 a 500; un peso por día (el mismo día se reemplaza); se carga hasta 7 días atrás, por defecto hoy; fotos libres con fecha (sin tipos), desde cámara (CameraX) o galería (Photo Picker), comprimidas en el celular, tope 5 MB por foto y 100 por alumno; se puede borrar una foto y un peso; "Progreso" es destino de la barra inferior aunque Nutrición todavía no esté; el coach ve el peso.

---

## 1. Objetivo
Responder "¿cómo vengo?" en una mirada (peso actual y cuánto cambió) y resolver dos tareas: **registrar el peso del día** y **guardar una foto de avance**, ambas sin conexión. RF asociado: RF de seguimiento de progreso corporal del alumno (peso y fotos; `producto.md`, a confirmar el número exacto con la sección de requisitos) y su visibilidad para el coach.

## 2. Usuario y contexto
- **Alumno**, de pie, una mano, a menudo recién entrenado o en el vestuario, con señal pobre. Pesarse es un momento breve: debe poder cargar el valor en 2 o 3 toques y guardar el teléfono.
- Las fotos se sacan en el espejo, con el teléfono lejos: el disparador va **abajo, a ancho completo**, lejos de la zona de error del pulgar.
- Tiempo por visita: 10 a 30 s para pesarse; 1 a 2 min para foto.
- Degradé `Default`. Barra inferior visible en Progreso; **oculta** en Registrar peso, Cámara, Vista previa y Foto ampliada (el pie es del botón primario).

## 3. Jerarquía

**Pantalla Progreso**
- Principal: **peso actual** (`NumeralLarge`, con "kg" y la fecha) y el botón **"Registrá tu peso"** (primario, 56 dp, en el pie, encima de la barra inferior).
- Secundario: variación (contra el primer registro y contra el anterior), historial, sección Fotos con "Sacá una foto".
- Oculto o al final del scroll: borrar (solo desde el detalle de cada ítem), aviso de datos de salud (una línea fija al pie de la sección Fotos y de nuevo en la primera foto).

**Registrar peso**: valor (campo grande, precargado) y "Guardar peso" abajo. La fecha es secundaria.

**Foto**: el disparador (cámara) o "Usar esta foto" (vista previa) abajo. Descartar es secundario y va arriba.

## 4. Layout

### 4.1 Progreso (con datos)
```
┌──────────────────────────────┐
│ Progreso                     │  GlassTopBar (sin volver, heading)
│                              │
│ ┌──────────────────────────┐ │  GlassCard Normal
│ │ Tu peso actual           │ │
│ │  72,5 kg                 │ │  NumeralLarge
│ │  Registrado hoy          │ │
│ │  -1,5 kg desde el inicio │ │  (texto + ícono flecha, no solo color)
│ │  -0,5 kg desde el último │ │
│ └──────────────────────────┘ │
│ ☁ Todo sincronizado          │  fila de sync (como Hoy, 0.5)
│                              │
│ Historial de peso            │  titleMedium (heading)
│ ┌──────────────────────────┐ │
│ │ ╱╲__╱‾‾╲___ (línea simple)│ │  resumen visual, ver 5
│ └──────────────────────────┘ │
│ ┌──────────────────────────┐ │
│ │ Hoy            72,5 kg   │ │  fila >= 48 dp, clickeable
│ │ Ayer           73 kg     │ │
│ │ Lun 26 oct     73,2 kg   │ │
│ └──────────────────────────┘ │
│ Fotos (12)                   │  titleMedium (heading)
│ ┌────┐┌────┐┌────┐           │  grilla de 3 (ver 4.4)
│ │    ││    ││    │           │
│ └────┘└────┘└────┘           │
│ Las fotos son datos de salud…│  bodySmall
│                              │
│ [  Sacá una foto  ] secund.  │  GlassCompactButton ancho completo
│ [ Registrá tu peso ]         │  GlassPrimaryButton 56 dp (pie)
├──────────────────────────────┤
│ Hoy  Entrenar  Progreso      │  GlassBottomNav (3 destinos)
└──────────────────────────────┘
```
El botón primario va **fijo en el pie** (no scrollea), sobre la barra inferior. "Sacá una foto" va al principio de la sección Fotos (no en el pie): la acción primaria del alumno en esta pantalla es el peso, que es la frecuente.

### 4.2 Registrar peso (pantalla propia)
```
┌──────────────────────────────┐
│ X   Registrá tu peso         │  GlassTopBar, X = "Cerrar"
│                              │
│ ┌──────────────────────────┐ │
│ │ Peso (kg)                │ │  GlassNumericField, decimal
│ │ 72,5                     │ │  precargado con el último valor
│ └──────────────────────────┘ │
│  [−0,5]            [+0,5]    │  GlassStepper (paso 0,5)
│ Fecha                        │
│ ( Hoy ) ( Ayer ) ( Otro día )│  GlassSelectionChip, único
│ El 30 oct. Si ya cargaste un │  bodySmall: aviso de reemplazo
│ peso ese día, se reemplaza.  │
│                              │
│ [    Guardar peso    ]       │  GlassPrimaryButton (pie)
└──────────────────────────────┘
```
"Otro día" abre un selector con los 7 días (lista de 7 filas de 48 dp en `GlassDialog`, ya con el día y "hoy/ayer"), no un calendario libre: el rango es de 7 días.

### 4.3 Cámara, vista previa y confirmación
```
CAMARA (pantalla negra, full screen)       VISTA PREVIA
┌──────────────────────────┐               ┌──────────────────────────┐
│ X                    ⚡? │               │ X   Revisá tu foto       │
│                          │               │ ┌──────────────────────┐ │
│    (preview CameraX)     │               │ │      foto            │ │
│                          │               │ └──────────────────────┘ │
│  Galería   (  ● )  Girar │               │ Fecha: hoy, 30 oct.      │
│                          │               │ Es un dato de salud…     │
│                          │               │ [  Usar esta foto  ]     │
│                          │               │ [  Sacar otra      ]     │
└──────────────────────────┘               └──────────────────────────┘
```
Disparador de 72 dp visual en el centro inferior (área >= 72), "Galería" a su izquierda (abre Photo Picker) y "Girar cámara" a la derecha, ambos `GlassIconButton` con 48 dp.

### 4.4 Grilla y foto ampliada
```
GRILLA (sección Fotos; "Ver todas" abre pantalla de grilla completa)
┌────┐ ┌────┐ ┌────┐     celda cuadrada (ancho/3 menos gaps), mínimo 96 dp
│foto│ │foto│ │foto│     fecha en esquina inferior ("30 oct"), badge de estado
│30oc│ │29oc│ │... │     de subida con ícono + texto corto si no está subida
└────┘ └────┘ └────┘

AMPLIADA
┌──────────────────────────┐
│ <  30 de octubre de 2026 │ GlassTopBar; acción: ícono "Borrar foto"
│ ┌──────────────────────┐ │
│ │      foto grande     │ │ zoom con pellizco (opcional, ver A confirmar)
│ └──────────────────────┘ │
│ ☁ Subida                 │ estado de la foto (texto + ícono)
│ < anterior    siguiente >│ GlassIconButton x2 (48 dp), abajo
└──────────────────────────┘
```
"Borrar foto" es un ícono arriba (lejos del pulgar, destructivo a propósito). El diálogo de confirmación usa `GlassDialog` con `GlassDestructiveButton` (ver 8).

## 5. Componentes
Reutilizados: `GlassScreen` (`Default`), `GlassTopBar`, `GlassCard` (`Normal`), `GlassPrimaryButton`, `GlassCompactButton`, `GlassTextButton`, `GlassIconButton`, `GlassNumericField`, `GlassStepper`, `GlassSelectionChip`, `GlassStatusChip`, `GlassErrorBanner`, `GlassDialog`, `GlassDestructiveButton`, `GlassBottomNav` y `Snackbar` de M3.

Nuevos (todos justificados, ninguno global salvo la grilla):
- **Destino "Progreso" en `GlassBottomNav`**, ícono `ic_chart` (Lucide `trending-up`, trazo 2). La barra pasa a 3 destinos (Hoy, Entrenar, Progreso); el componente no cambia, "Progreso, pestaña 3 de 3". Cuando lleguen Nutrición y Perfil, el índice se recalcula. **Propuesta**: el orden final de 5 destinos (preentrega) deja Progreso en 4.º lugar; hoy queda 3.º y se reordena en la parte 12/Perfil.
- **Gráfico de línea simple** del historial (`WeightLineChart`, `Canvas`, sin librería): ~60 líneas, sin ejes con grilla; puntos con la fecha del primero y del último; línea lima de 2 dp y puntos de 8 dp. Es decorativo para TalkBack (el dato está en la lista). **Justificación:** una lista sola no da "tendencia" de un vistazo. Si el costo es alto, la lista basta (decisión del usuario: "lista o línea simple"). Con menos de 2 pesos no se dibuja.
- **`GlassPhotoThumb`**: celda cuadrada con imagen (Coil), fecha y marca de estado de subida; clickeable. Es un componente propio porque no hay nada parecido y combina imagen, texto y estado. Forma `medium` (16 dp), borde `outlineVariant`. La fecha va sobre una franja `#000000` al 60 % para sostener 4.5:1 sobre cualquier foto.
- **`ic_camera`, `ic_image` (galería), `ic_trash`, `ic_cloud_off`/`ic_arrow_up`/`ic_arrow_down`**: vectores Lucide, solo los usados.
- No se crea un campo de peso nuevo: `GlassNumericField` con sufijo "kg".

## 6. Estados

### 6.1 Pantalla Progreso
| Estado | Qué se ve |
|---|---|
| **Cargando** | Lee de Room: pinta al instante lo que haya. Solo si Room está vacío y es la primera vez, esqueleto (3 bloques de `glassNormal`) con tope de 10 s. Nunca bloquea esperando la red |
| **Contenido** | 4.1 |
| **Vacío (sin peso ni fotos)** | `GlassCard` central: título, texto y "Registrá tu peso" (primario) y "Sacá una foto" (secundario) |
| **Vacío solo de fotos** | En Fotos: "Todavía no tenés fotos" + "Sacá una foto" |
| **Vacío solo de pesos** | La tarjeta de peso con "Todavía no registraste tu peso" |
| **Un solo peso** | Peso actual sin variación ("Es tu primer registro"); sin gráfico |
| **Error de lectura local** | `GlassErrorBanner` "No pudimos mostrar tu progreso. Probá de nuevo." (raro) + "Reintentar" |
| **Sin conexión** | No cambia nada: se ve todo lo local. La fila de sync dice "Sin conexión. Todo se guarda en tu celular." Al guardar algo: "Se sube cuando vuelva la conexión" |
| **Pendiente de sincronizar** | Fila de sync de 0.5 de `entrenamiento.md`: "{n} registros sin enviar" / "Hay datos sin enviar." (misma lógica: antirrebote de 5 s, texto en `bodySmall` `textSecondary`, no color solo). Cada peso o foto pendiente lleva texto "Sin enviar" en su fila o miniatura |
| **Rechazado de forma definitiva (4xx)** | `GlassErrorBanner` en el lugar de la fila: "1 foto no se pudo subir. Quedó guardada en tu celular, pero tu coach no la va a ver." (ídem peso, y plural "{n} fotos/registros"). La fila/miniatura lleva "No se pudo enviar" con `ic_alert`. Sin botones de reintento (un 4xx no cambia) pero la foto se puede **borrar** desde la ampliada |
| **Foto con subida fallida transitoria (red o 5xx)** | Es "Pendiente", no error; se reintenta sola con backoff |
| **Foto demasiado pesada tras comprimir (> 5 MB)** | No llega a guardarse: ver 6.3 |
| **Tope de 100 fotos** | El botón "Sacá una foto" sigue habilitado pero al elegir muestra `GlassErrorBanner` en la vista previa: "Llegaste al máximo de 100 fotos. Borrá alguna para sumar otra." El botón "Usar esta foto" queda deshabilitado. Si el servidor responde con el límite, se trata como rechazo (4xx) |

### 6.2 Registrar peso
- **Contenido:** campo precargado con el último peso (o vacío con hint "72" si no hay ninguno), fecha "Hoy" seleccionada.
- **Error de validación** (en el campo, `GlassErrorBanner` compacto): fuera de rango o formato inválido. "Guardar peso" queda deshabilitado con el valor vacío o inválido.
- **Ya hay un peso ese día:** el texto de ayuda de la fecha cambia a "Ya tenés un peso cargado el {día}: {valor} kg. Se reemplaza por este." (texto, no solo color).
- **Sin conexión / guardando:** igual que online (guarda en Room + outbox, vuelve a Progreso). Snackbar "Peso guardado" (sin "Deshacer": la cola no lo admite, D-141); sin red, el mensaje agrega "Se sube cuando vuelva la conexión".
- **Error al guardar localmente (raro):** `GlassErrorBanner` "No pudimos guardar tu peso. Probá de nuevo." y el valor se conserva.
- Si el valor es muy distinto del último (más de 10 kg de diferencia): ayuda en `bodySmall` "Es muy distinto de tu último peso ({valor} kg). Revisalo antes de guardar." No bloquea.

### 6.3 Foto: cámara, galería y confirmación
| Estado | Qué ve el alumno |
|---|---|
| **Sin consentimiento** | La sección Fotos y "Sacá una foto" se reemplazan por una `GlassCard` con el texto de 8 y el botón "Revisar consentimiento" que abre la pantalla de consentimiento existente. El peso **sigue disponible solo si** el consentimiento del alumno cubre peso (ver A confirmar). Mientras no haya consentimiento no se abre cámara ni galería |
| **Permiso de cámara: primera vez** | Antes del diálogo del sistema, una pantalla corta de contexto (`GlassCard`): "Para sacar la foto necesitamos usar la cámara" + "Continuar" (primario) y "Elegir de la galería" (secundario). La galería no pide permiso |
| **Permiso denegado (se puede volver a preguntar)** | `GlassErrorBanner`/`GlassCard`: "Sin permiso de cámara no podemos sacar la foto. Podés darlo o elegir una foto de tu galería." Botones: "Dar permiso" (primario, vuelve a pedirlo) y "Elegir de la galería" |
| **Permiso denegado con "no volver a preguntar"** | "Desactivaste el permiso de cámara. Para usarla, activalo en los ajustes de Glasser. También podés elegir una foto de tu galería." Botones: "Abrir ajustes" (primario, abre ajustes de la app) y "Elegir de la galería". Al volver de ajustes se revisa el permiso solo |
| **Cámara no disponible o error de CameraX** | Banner "No pudimos abrir la cámara. Probá de nuevo o elegí una foto de tu galería." |
| **Galería cancelada** | Vuelve a Progreso sin mensaje |
| **Procesando** | Tras elegir o sacar: la vista previa aparece **al instante** con la imagen reducida; "Usar esta foto" queda con texto "Preparando foto…" deshabilitado hasta terminar la compresión (típico < 1 s). Nunca espera a la red |
| **Foto > 5 MB tras comprimir (raro)** | Banner "La foto es muy pesada. Probá con otra." |
| **Vista previa** | 4.3. "Usar esta foto" guarda en archivo local + Room + outbox y vuelve a Progreso |
| **Guardada** | Snackbar "Foto guardada. Se sube cuando vuelva la conexión" (sin red) o "Foto guardada" (con red) |
| **Error de disco lleno** | Banner "No pudimos guardar la foto: tu celular no tiene espacio." |

### 6.4 Foto ampliada
- Contenido, cargando (miniatura mientras carga la grande), error de imagen (ícono + "No pudimos mostrar la foto"), estado de subida: "Subida" / "Se sube cuando vuelva la conexión" / "No se pudo enviar".
- Borrado: diálogo de confirmación (8). Borrar una foto aún no subida la saca de la cola; una ya subida emite un borrado (offline, outbox). Mientras el borrado está pendiente, la foto sale de la grilla de inmediato.

## 7. Interacciones

**Conteo** (convención 0.2 de `entrenamiento.md`: escribir el número no suma toques):
- **Registrar peso, caso típico: 3 toques desde la pantalla anterior.** "Registrá tu peso" (1) → "Guardar peso" (2). Valor precargado y fecha "Hoy" ya seleccionada. Si cambia el valor: +1 (el campo o un paso del stepper) = **3 toques**. Ícono de la app → pestaña Progreso → registrar → guardar = 4 si no empieza en Progreso; la regla de "ícono a registro" no está definida para Progreso (no es el recorrido crítico).
- **Cambiar la fecha** suma 1 toque ("Ayer") o 2 ("Otro día" + el día) y puede llevar el caso a 4. Se acepta: es poco frecuente y no es el recorrido crítico (≤ 3 aplica a series).
- **Foto con cámara:** "Sacá una foto" (1) → disparador (2) → "Usar esta foto" (3) = **3 toques** (con permiso ya dado). Desde galería: "Sacá una foto" (1) → "Galería" (2) → elegir en el Photo Picker (3) → "Usar esta foto" (4).
- **Borrar peso:** toque en la fila (1) → "Borrar peso" (2) → confirmar (3). **Borrar foto:** miniatura (1) → ícono borrar (2) → confirmar (3).

**Gestos:** sin gestos obligatorios. Foto ampliada: deslizar lateral para pasar de foto (alternativa con botones anterior/siguiente). Pellizcar para zoom (alternativa: sin zoom, ver A confirmar). Atrás del sistema: cierra ampliada, cámara o Registrar peso sin guardar; en Registrar peso con el valor cambiado **no** pide confirmación (el costo de perderlo es 2 s).

**Fila del historial:** tocar abre un `GlassDialog`/hoja con el día, el peso y dos botones: "Cambiar peso" (abre Registrar peso con esa fecha y ese valor, que reemplaza) y "Borrar peso" (`GlassDestructiveButton`).

**Háptica:** tic en cada paso del stepper (como el sistema); `CONFIRM` al guardar peso o foto; `REJECT` en error de validación. Cámara: háptica corta y sonido del obturador del sistema (que el sistema obliga en algunos países; no se silencia). Sin otros sonidos.

**Pantalla encendida:** solo en Cámara.

## 8. Textos (`strings.xml`, rioplatense con voseo)

Pantalla Progreso
- Título: "Progreso"
- Peso actual: "Tu peso actual" / "{peso} kg" / "Registrado hoy" / "Registrado ayer" / "Registrado el {fecha}"
- Variación: "Bajaste {n} kg desde el inicio" / "Subiste {n} kg desde el inicio" / "Igual que al inicio"; "{n} kg menos que la última vez" / "{n} kg más que la última vez" / "Igual que la última vez". Con ícono de flecha. Nunca se usa rojo/verde como único portador, y el texto es neutro (sin juicios: no "perdiste", no "engordaste").
- Primer registro: "Es tu primer registro"
- Secciones: "Historial de peso" / "Fotos ({n})" / "Ver todas"
- Botones: "Registrá tu peso" / "Sacá una foto"
- Vacío general: título "Empezá a seguir tu progreso" / cuerpo "Registrá tu peso y sumá fotos para ver cómo avanzás. Tu coach también puede ver tu peso." / botones "Registrá tu peso" y "Sacá una foto"
- Vacío fotos: "Todavía no tenés fotos"
- Vacío peso: "Todavía no registraste tu peso"
- Error de lectura: "No pudimos mostrar tu progreso. Probá de nuevo." / "Reintentar"
- Aviso de datos de salud (siempre bajo la sección Fotos, `bodySmall`): "Tus fotos y tu peso son datos de salud. Solo los ven vos y tu coach, y se guardan cifrados." (**confirmar la parte "cifrados" con backend antes de usar**; si no es cierto, dejar "Solo los ven vos y tu coach.")
- Sin conexión: "Sin conexión. Todo se guarda en tu celular." / al guardar: "Se sube cuando vuelva la conexión"
- Fila de sync: las de 0.5 de `entrenamiento.md`
- Rechazo: "1 foto no se pudo subir. Quedó guardada en tu celular, pero tu coach no la va a ver." / "{n} fotos no se pudieron subir. Quedaron guardadas en tu celular, pero tu coach no las va a ver." / ídem "peso": "1 peso no se pudo enviar. Quedó guardado en tu celular, pero tu coach no lo va a ver."
- Marcas: "Sin enviar" / "No se pudo enviar" / "Subida"

Registrar peso
- Título: "Registrá tu peso" / etiqueta "Peso (kg)" / sufijo "kg" / hint "72"
- Fecha: "Fecha" / chips "Hoy" / "Ayer" / "Otro día" / selector "Elegí el día"
- Ayuda: "Si ya cargaste un peso ese día, se reemplaza." / "Ya tenés un peso cargado el {día}: {valor} kg. Se reemplaza por este."
- Botón: "Guardar peso"
- Errores: "Ingresá un peso entre 20 y 500 kg." / "Usá un solo decimal, por ejemplo 72,5." / "Ingresá un número válido." / "Es muy distinto de tu último peso ({valor} kg). Revisalo antes de guardar." / "No pudimos guardar tu peso. Probá de nuevo."
- Confirmación: "Peso guardado" / "Peso guardado. Se sube cuando vuelva la conexión" (sin "Deshacer", D-141)
- Detalle de fila: "Cambiar peso" / "Borrar peso"
- Borrar peso (diálogo): título "¿Borrar este peso?" / cuerpo "Se borra el registro del {fecha} ({valor} kg). Esta acción no se puede deshacer." / botones "Cancelar" (foco inicial) y "Borrar"

Foto
- Contexto de permiso: "Para sacar la foto necesitamos usar la cámara." / "Continuar" / "Elegir de la galería"
- Denegado: "Sin permiso de cámara no podemos sacar la foto. Podés darlo o elegir una foto de tu galería." / "Dar permiso"
- No volver a preguntar: "Desactivaste el permiso de cámara. Para usarla, activalo en los ajustes de Glasser. También podés elegir una foto de tu galería." / "Abrir ajustes"
- Cámara: "Sacá una foto" / "Galería" / "Girar cámara" / "Sacar foto" (disparador) / "Cerrar"
- Vista previa: título "Revisá tu foto" / "Fecha: {fecha}" / aviso "Esta foto es un dato de salud. Solo la ven vos y tu coach." / botones "Usar esta foto" / "Sacar otra" / "Preparando foto…"
- Errores: "No pudimos abrir la cámara. Probá de nuevo o elegí una foto de tu galería." / "La foto es muy pesada. Probá con otra." / "Llegaste al máximo de 100 fotos. Borrá alguna para sumar otra." / "No pudimos guardar la foto: tu celular no tiene espacio."
- Guardada: "Foto guardada" / "Foto guardada. Se sube cuando vuelva la conexión"
- Ampliada: título "{fecha larga}" / "Foto anterior" / "Foto siguiente" / "Borrar foto" / "No pudimos mostrar la foto"
- Borrar foto (diálogo): título "¿Borrar esta foto?" / cuerpo "Se borra la foto del {fecha} de tu celular y de tu cuenta. Tu coach deja de verla. Esta acción no se puede deshacer." / botones "Cancelar" (foco inicial) y "Borrar"

Sin consentimiento
- Título "Necesitamos tu consentimiento" / cuerpo "Para guardar tus fotos y tu peso necesitamos tu consentimiento para tratar tus datos de salud. Podés revisarlo y aceptarlo cuando quieras." / botón "Revisar consentimiento"

Barra inferior: etiqueta "Progreso".

Prohibido en todos los textos: "dieta", "tratamiento", "prescripción". Terminología: "peso", "foto", "registro", "coach".

## 9. Accesibilidad

**Orden de lectura en TalkBack (Progreso):** título "Progreso" (heading) → peso actual (tarjeta fusionada: "Tu peso actual, 72,5 kilos, registrado hoy, bajaste 1,5 kilos desde el inicio") → fila de sync → "Historial de peso" (heading) → gráfico (se salta o "Gráfico de tu peso, de 74 a 72,5 kilos entre el 1 y el 30 de octubre"; los puntos no se enfocan) → filas del historial → "Fotos" (heading) → grilla → aviso de datos de salud → "Sacá una foto" → "Registrá tu peso" → barra inferior.

**`contentDescription`:**
- Miniatura: "Foto del {fecha larga}" + estado ("sin enviar", "no se pudo enviar", nada si está subida) + acción "Abrir foto". La imagen no tiene descripción de contenido (no se describe el cuerpo de la persona).
- Foto ampliada: "Foto del {fecha larga}, {n} de {total}". Anterior/siguiente: "Foto anterior" / "Foto siguiente". Borrar: "Borrar foto".
- Disparador: "Sacar foto". Galería: "Elegir de la galería". Girar: "Girar cámara".
- Fila del historial: "{día}, {valor} kilos" + estado; el valor se lee "72 coma 5 kilos".
- Variación: ícono decorativo (`null`), el texto ya lo dice.
- Campo de peso: "Peso en kilos", valor, error con `error()`. Stepper: "Restar 0,5 kilos" / "Sumar 0,5 kilos".
- Chips de fecha: `RadioButton` en `selectableGroup`, "Hoy, seleccionado, 1 de 3".
- Banners: `liveRegion = Polite`.
- Barra inferior: "Progreso, pestaña 3 de 3".
- Diálogos de borrado: foco inicial en "Cancelar".

**Fuente al 200 % a 320 dp:**
- Peso actual (`NumeralLarge`) y variación se reacomodan en varias líneas; sin alturas fijas.
- Filas del historial pasan a dos líneas (día arriba, valor abajo) en vez de truncar.
- Grilla: pasa de **3 a 2 columnas** a 320 dp con fuente >= 1,5x; nunca menos de 96 dp por celda; la fecha de la miniatura va en una franja que crece.
- Botones pasan a dos líneas; con fuente grande "Sacá una foto" y "Registrá tu peso" se apilan a ancho completo; el pie fijo ocupa a lo sumo 40 % de la altura y, si no entra, **scrollea con el contenido** (no se fija) para no tapar el campo.
- Registrar peso: chips de fecha en `FlowRow`; el campo y el stepper se apilan; el teclado (`imePadding`) no tapa "Guardar peso".

**Contraste:** todo en `textPrimary`/`textSecondary` sobre tarjeta `Normal` (>= 7,2:1) o sobre el degradé (>= 4,59:1); `textTertiary` solo bajo el 30 % de la altura. La fecha de la miniatura va en blanco sobre franja negra al 60 % (>= 4,5:1 sobre cualquier foto; verificar con foto blanca). Los iconos de variación y de estado llevan texto al lado. Línea del gráfico lima sobre tarjeta (8,5:1). Errores siempre en `GlassErrorBanner`. Cámara: controles en `GlassIconButton` (blanco 10 % + borde 24 %, **no verificado sobre una vista previa de cámara clara**): sumar franja oscura translúcida detrás de los controles: negro al 50 % (el 40 % no llega a 3:1 sobre blanco, D-145).

**Áreas táctiles:** disparador 72 dp; miniaturas >= 96 dp; filas >= 48 dp; chips 48 dp de área; iconos 48 dp; separación entre áreas de 8 dp o más.

**Acciones primarias en la mitad inferior:** "Registrá tu peso" (pie de Progreso), "Guardar peso", disparador, "Usar esta foto", anterior/siguiente. Lo destructivo (borrar) va arriba.

**Nada depende solo del color:** variación con ícono más texto; estados de subida con texto e ícono.

## 10. Criterios de aceptación de UX
1. Registrar peso con valor precargado y fecha "Hoy": **2 toques** desde Progreso ("Registrá tu peso" → "Guardar peso"); con un cambio de valor, 3. Verificado con Compose UI Test.
2. Foto con cámara y permiso ya dado: **3 toques** hasta guardar.
3. Sacar y guardar un peso y una foto funcionan en **modo avión**; la UI no espera a la red y vuelve a Progreso en < 300 ms tras guardar (el peso se ve ya en la tarjeta).
4. El mismo día se reemplaza: al guardar un segundo peso en la misma fecha, el historial muestra una sola fila y el aviso lo anticipa.
5. El peso rechaza < 20, > 500 y más de 1 decimal con mensaje en `GlassErrorBanner`; "72" y "72,5" se aceptan; la coma y el punto se aceptan como separador.
6. No se puede elegir una fecha anterior a hace 7 días ni futura.
7. La foto guardada pesa <= 5 MB; con 100 fotos no se puede sumar otra y el mensaje lo dice.
8. Con permiso de cámara denegado (con y sin "no volver a preguntar") siempre queda una salida a la galería; "Abrir ajustes" aparece solo en el segundo caso.
9. Sin consentimiento no se abre cámara ni galería.
10. Borrar una foto y borrar un peso piden confirmación con "Cancelar" como foco inicial; no hay borrado de un solo toque.
11. Cada estado de 6.1 a 6.4 tiene su texto de 8 y una prueba de UI o preview.
12. Todo el texto está en `strings.xml` en voseo, sin "dieta", "tratamiento" ni "prescripción"; el aviso de datos de salud está en Fotos y en la vista previa.
13. A 320 dp con `fontScale` 2.0 ningún texto se corta ni se superpone; los botones primarios son alcanzables (scrollean si no entran).
14. Todo elemento interactivo >= 48 x 48 dp (`assertTouchHeightIsAtLeast`); toda miniatura tiene `contentDescription` con la fecha.
15. Los pares de contraste de 9 se agregan a `ContrastTest` (franja de fecha sobre blanco; controles de cámara).

---

## A confirmar (depende del Figma o del usuario)
1. **Figma:** no hay diseño de Progreso (confirmado 2026-10-30): esta spec manda y se pide uno al Figma; si llega, cotejar Progreso, Registrar peso, cámara, grilla y ampliada con sus nodos; si no hay diseño de Progreso en el Figma, esta spec manda y se pide uno.
2. **Número de RF** de Progreso en `docs/producto.md` (se citó sin número).
3. **Gráfico de línea o solo lista:** DECIDIDO (2026-10-30): línea simple chica encima de la lista; si cuesta, queda solo la lista.
4. **Consentimiento:** ¿el consentimiento actual (`alumnos.md`) cubre peso y fotos o hace falta uno nuevo? Se asumió que fotos requieren consentimiento explícito de datos de salud; para el peso se propone lo mismo.
5. **"Se guardan cifrados"** (aviso): confirmar con backend (almacenamiento y transporte); si no, se quita esa parte.
6. **"Deshacer" tras guardar peso:** DECIDIDO (2026-11-01): no hay; la cola no retiene un peso (D-141). Se corrige con "Cambiar peso" en la fila del historial.
7. **Zoom con pellizco** en la foto ampliada: DECIDIDO (2026-10-30): queda fuera por ahora; la foto se ve ajustada a la pantalla.
8. **Orden de la barra inferior** con 3 destinos y con 5: ¿Progreso queda 3.º hoy y 4.º después? Propuesta.
9. **Variación "desde el inicio":** contra el primer registro del alumno (propuesta) o contra una fecha elegida.
10. **Borrado del peso** del día que además es el "último": DECIDIDO (2026-10-30): el peso actual pasa a ser el registro anterior; si no queda ninguno, estado vacío.
11. **Disparador de cámara:** flash, enfoque y cuadrícula quedan fuera salvo que el Figma los muestre.
12. **Ícono de Progreso** (`trending-up`) y etiqueta "Progreso" (la preentrega usa "Progreso").

---

## Cambios de la revisión de la parte 13c (decisiones D-146 a D-150)
- **Sin consentimiento (6.3):** la marca local `consentimiento_local` y el `409` `CONSENTIMIENTO_REQUERIDO` reemplazan Fotos por la tarjeta con "Revisar consentimiento"; Nueva foto muestra la misma tarjeta y no abre cámara ni galería. El peso sigue disponible.
- **Sin conexión (6.1):** se vuelve a revisar con cada `ON_RESUME`; no hay monitor de red en vivo (como Hoy y Entrenar). El diálogo de borrar un peso dice "Para borrar necesitás conexión." cuando no hay red, y las filas no responden mientras se borra.
- **Pendiente (6.1):** "Sin enviar" espera 5 s (el antirrebote de Hoy); los banners de rechazo van arriba y la fila de sync debajo.
- **Cargando (6.1):** esqueleto de tres bloques solo con Room vacío, tope de 10 s.
- **Historial (4.1):** los últimos 30 pesos y "Ver todos (n)" / "Ver menos".
- **Vacío (6.1):** "Registrá tu peso" en el pie fijo.
- **Selector de día (4.2):** filas `RadioButton` con tilde en el elegido.
- **Foto ampliada (6.4):** sin red y sin archivo, "Para ver esta foto necesitás conexión." con "Reintentar". Nueva foto y la ampliada bloquean capturas de pantalla (`FLAG_SECURE`).
- **Háptica (7):** `Confirm` solo al mostrarse el aviso en Progreso; el obturador suena al guardarse la foto.
