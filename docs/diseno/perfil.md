# Spec de diseño: Perfil (alumno)

Fuentes: `docs/producto.md` §2, §6 y §7; `sistema-de-diseno.md` (5.14 `GlassBottomNav`, `GlassDialog`, botones); `entrenamiento.md` 0.7 y 9.2 (cierre de sesión y patrón de diálogo); `progreso.md` 4 y 5 (barra inferior).

## 1. Objetivo
Dar al alumno un lugar fijo para lo que **no es entrenar**: cerrar sesión, exportar sus datos y eliminar su cuenta. Responde a RNF-29 (exportar y eliminar datos) y reubica el "Cerrar sesión" que hoy está provisorio en la barra superior de Hoy (`entrenamiento.md` 0.7 y 11).

## 2. Usuario y contexto
Alumno, de a ratos y casi siempre fuera del gimnasio (en casa, con tiempo). Es una pantalla de uso raro: se optimiza la claridad y evitar toques accidentales, no la velocidad. Exportar y eliminar necesitan red.

## 3. Jerarquía
- **Principal:** las tres acciones, como filas grandes de ancho completo (alto mín. 56 dp), en la mitad inferior-media de la pantalla.
- **Secundario:** encabezado con nombre y email del alumno (solo si ya están en Room; si no, se omite) y textos de ayuda de cada fila.
- **Se oculta:** nada de configuración, avatar, versión ni ajustes que hoy no existen.
- Orden: Exportar, Cerrar sesión, y separada por espacio y un divisor, **Eliminar mi cuenta** (último, en color de error, para que no quede pegada a las acciones de uso normal).

## 4. Layout
```
┌────────────────────────────────┐
│ Perfil                         │ GlassTopBar, sin acciones
│ Tomás Pérez                    │ titleMedium
│ tomas@mail.com                 │ bodySmall textSecondary
│                                │
│ [aviso de estado, si hay]      │ GlassErrorBanner / fila "Preparando"
│                                │
│ ┌────────────────────────────┐ │
│ │ ⇪ Exportar mis datos     > │ │ GlassCard clickeable, 56 dp
│ │   Te llevás una copia (JSON)│ │
│ └────────────────────────────┘ │
│ ┌────────────────────────────┐ │
│ │ ⎋ Cerrar sesión         > │ │
│ └────────────────────────────┘ │
│ ──────────────────────────────  │
│ ┌────────────────────────────┐ │
│ │ 🗑 Eliminar mi cuenta     > │ │ ícono y texto en colorScheme.error
│ │   Borra tus datos para siempre│
│ └────────────────────────────┘ │
├────────────────────────────────┤
│ Hoy Entrenar Nutri. Progr. [Perfil] │ GlassBottomNav
└────────────────────────────────┘
```

## 5. Componentes
- **Reutilizados:** `GlassScreen` (`Default`), `GlassTopBar`, `GlassCard` clickeable (como fila), `GlassErrorBanner`, `GlassDialog`, `GlassTextButton`, `GlassDestructiveButton`, `GlassBottomNav`, `Snackbar` M3.
- **Barra inferior:** Perfil es el **5.º y último destino**. Etiqueta **"Perfil"** (cierra la pregunta abierta de `sistema-de-diseno.md` ~420 a favor de Perfil, según decisión del usuario; el "Chat" del Figma no entra). Ícono: **nuevo `ic_user`** (Lucide `user`, trazo 2, 24 dp). `ic_users` no sirve: es de grupo y el coach lo usa para "Alumnos"; usarlo acá confunde. Es el único vector nuevo.
- **Orden final:** Hoy 1, Entrenar 2, Nutrición 3, Progreso 4, Perfil 5. Hoy `progreso.md` deja Progreso 3.º y esta parte lo reordena. Si Nutrición todavía no existe cuando se implemente Perfil, el índice y el total salen de la lista (Perfil sería "4 de 4"); el texto de TalkBack se arma con `index + 1` y `size`, nunca fijo.
- **Íconos de fila:** `ic_share` (exportar), `ic_log_out` (cerrar sesión), `ic_trash` (eliminar); `ic_chevron_right` al final; `ic_cloud_off` y `ic_alert` en avisos. Todos existen.
- **Se saca de Hoy** el `GlassTextButton` "Cerrar sesión" y la acción de su `GlassTopBar`; la barra de Hoy queda sin acciones.

## 6. Estados

### 6.1 Pantalla
Es estática y no depende de la red: el nombre y el email salen de Room. Sin cargando propio, sin vacío. Si el nombre no está, se muestran solo las filas.

### 6.2 Exportar (operación en línea, no usa la outbox)
| Estado | Qué se ve |
|---|---|
| **Reposo** | Fila "Exportar mis datos". Si hay registros sin enviar, debajo: "Los registros sin enviar no se incluyen hasta que se sincronicen." |
| **Cargando** | Al tocar, la fila queda con `CircularProgress` y el texto "Preparando tus datos…"; las tres filas deshabilitadas (evita doble pedido). Tope de 30 s, después pasa a error. `stateDescription` "Cargando" |
| **Éxito** | Se abre la **hoja de compartir del sistema** con `glasser-mis-datos-AAAA-MM-DD.json` (`application/json`, `FileProvider` desde la caché de la app; **no** va a la galería ni a Descargas). Al volver, la fila vuelve a reposo sin mensaje; si el sistema no tiene con qué compartir, error genérico. El archivo temporal se borra al volver o en la siguiente apertura |
| **Error** | `GlassErrorBanner` arriba de las filas con "Reintentar" (`GlassTextButton` `Accent`); las filas se rehabilitan |
| **Sin conexión** | Se chequea al tocar. `GlassErrorBanner` con `ic_cloud_off` + "Reintentar". No se intenta el pedido |
| **Pendiente de sincronizar** | No bloquea: solo la nota de la fila de reposo |

### 6.3 Eliminar cuenta (diálogo)
| Estado | Qué se ve |
|---|---|
| **Abierto** | Título, lista de lo que se borra, aviso de pendientes (si `n` >= 1), cierre. "Cancelar" con foco inicial |
| **Sin conexión al abrir** | Se agrega el párrafo "Estás sin conexión. Para eliminar tu cuenta necesitás conexión." El botón sigue activo (la red puede volver) |
| **Cargando** | Botón destructivo en `loading`, "Cancelar" deshabilitado, el diálogo no se cierra con atrás ni tocando afuera. TalkBack: "Eliminando tu cuenta" (liveRegion polite) |
| **Error** | El diálogo sigue abierto, con texto de error de `colorScheme.error` e ícono `ic_alert` sobre los botones (liveRegion assertive). Botones rehabilitados |
| **Sin conexión al confirmar** | Igual que error, con el texto de conexión. **No se borra nada local ni se cierra la sesión** |
| **Éxito** | El backend confirmó: se borran sesión, Room y outbox (los pendientes se pierden, como avisó el diálogo), se cierra el diálogo y se navega a **Login** (limpia el back stack) con un `Snackbar` "Eliminamos tu cuenta y tus datos." |

Nota para datos: si el backend borró pero la respuesta se perdió, el reintento da 401/404; se trata como éxito (idempotente). Esto lo decide `android-data-sync`.

### 6.4 Cerrar sesión
Idéntico a `entrenamiento.md` 0.7: mismo `GlassDialog`, mismos párrafos y mismo error ("No pudimos cerrar tu sesión. Probá de nuevo."). Solo cambia dónde se abre. Se mantiene el aviso de pendientes (se conservan para el mismo alumno), que contrasta con el de Eliminar (se pierden).

## 7. Interacciones
- Exportar: **1 toque** + hoja del sistema. Cerrar sesión: 1 toque abre el diálogo, 1 confirma. Eliminar: 1 abre, 1 confirma (sin contraseña, por decisión del usuario; la fricción es el diálogo, el color y el orden).
- Sin gestos especiales. Háptica: `Reject`/`LongPress` suave al abrir el diálogo de eliminar; `Confirm` al terminar la exportación. Sin sonido.
- El foco vuelve a la fila que abrió el diálogo al cancelar.
- Perfil no se oculta la barra inferior; en cambio, durante "cargando" de Eliminar el diálogo es modal.

## 8. Textos (`strings.xml`, prefijo `perfil_`)
| Recurso | Texto |
|---|---|
| `perfil_titulo` | Perfil |
| `perfil_nav_etiqueta` | Perfil |
| `perfil_exportar_titulo` | Exportar mis datos |
| `perfil_exportar_detalle` | Te llevás una copia de tu información en un archivo. |
| `perfil_exportar_pendientes` | Los registros sin enviar no se incluyen hasta que se sincronicen. |
| `perfil_exportar_cargando` | Preparando tus datos… |
| `perfil_exportar_error` | No pudimos preparar tus datos. Probá de nuevo. |
| `perfil_exportar_sin_conexion` | Necesitás conexión para exportar tus datos. Conectate y probá de nuevo. |
| `perfil_exportar_compartir_titulo` | Compartir mis datos |
| `perfil_reintentar` | Reintentar |
| `perfil_cerrar_sesion_titulo` | Cerrar sesión |
| `perfil_eliminar_titulo` | Eliminar mi cuenta |
| `perfil_eliminar_detalle` | Borra tu cuenta y tus datos para siempre. |
| `perfil_eliminar_dialogo_titulo` | ¿Eliminar tu cuenta? |
| `perfil_eliminar_dialogo_intro` | Vas a borrar para siempre tu cuenta y todo lo que cargaste o te asignaron: |
| `perfil_eliminar_item_entrenamientos` | Tus entrenamientos y series |
| `perfil_eliminar_item_comidas` | Tus comidas |
| `perfil_eliminar_item_peso_fotos` | Tu peso y tus fotos de progreso |
| `perfil_eliminar_item_plan` | Tu rutina y tu plan de alimentación |
| `perfil_eliminar_item_salud` | Tus restricciones de salud |
| `perfil_eliminar_dialogo_cierre` | Tu coach deja de ver tus datos. No se puede deshacer. Si querés una copia, exportala antes. |
| `perfil_eliminar_pendientes` (plurals) | one: "Tenés %d registro sin enviar en este celular. Si eliminás tu cuenta, se pierde." / other: "Tenés %d registros sin enviar en este celular. Si eliminás tu cuenta, se pierden." |
| `perfil_eliminar_sin_conexion_aviso` | Estás sin conexión. Para eliminar tu cuenta necesitás conexión. |
| `perfil_eliminar_confirmar` | Eliminar mi cuenta |
| `perfil_eliminar_confirmar_descripcion` | Eliminar mi cuenta y todos mis datos para siempre |
| `perfil_eliminar_cancelar` | Cancelar |
| `perfil_eliminar_cargando` | Eliminando tu cuenta… |
| `perfil_eliminar_error` | No pudimos eliminar tu cuenta. No se borró nada. Probá de nuevo. |
| `perfil_eliminar_sin_conexion` | Sin conexión no podemos eliminar tu cuenta. No se borró nada. Conectate y probá de nuevo. |
| `perfil_eliminar_exito` | Eliminamos tu cuenta y tus datos. |

Los textos del diálogo de cerrar sesión se reutilizan de `entrenamiento.md` 0.7 (sin duplicarlos: se mueven a recursos compartidos o se conservan sus claves actuales).

**Consentimiento (cambio en `alumnos_consentimiento_dialogo_cuerpo`):** reemplazar la frase "Podés pedir que te exportemos o eliminemos tus datos cuando quieras, escribiéndole a tu coach." por: **"Podés exportar o eliminar tus datos cuando quieras desde Perfil."** El resto del texto no cambia.

## 9. Accesibilidad
- **Orden de TalkBack:** "Perfil" (heading) → nombre → email → aviso de estado (si hay) → Exportar mis datos → Cerrar sesión → Eliminar mi cuenta → barra inferior.
- Cada fila es un solo foco (`mergeDescendants`, rol `Button`): título + detalle ("Exportar mis datos. Te llevás una copia de tu información en un archivo."). Los íconos decorativos van con `contentDescription = null`.
- **Barra inferior:** "Hoy, pestaña 1 de 5", "Entrenar, pestaña 2 de 5", "Nutrición, pestaña 3 de 5", "Progreso, pestaña 4 de 5", "Perfil, pestaña 5 de 5" (TalkBack agrega "seleccionada"). Se recalcula con la lista; ver 5.
- **Diálogo de eliminar:** el foco entra al título y recorre cuerpo; "Cancelar" es el foco inicial (`GlassTextButton` `Accent`, patrón 9.2 de `entrenamiento.md`). El botón destructivo (`GlassDestructiveButton`, color `error`) lee `perfil_eliminar_confirmar_descripcion`. La lista se anuncia como lista ("elemento 1 de 5"). El destructivo no depende solo del color: tiene texto y, en la fila, `ic_trash`.
- **Fuente al 200 %:** tamaños en `sp`, filas sin altura fija (mín. 56 dp, crecen), el detalle pasa a varias líneas; el diálogo scrollea y los botones se apilan en vertical si no entran.
- **Contraste:** texto de error sobre `surface` y sobre el degradé ≥ 4.5:1; si `error` no alcanza sobre `#12065C`, usar `onErrorContainer` sobre `errorContainer` para el texto de la fila (verificar con el valor real del tema).
- Áreas táctiles ≥ 48 dp (filas 56 dp, botones del diálogo ≥ 48 dp).

## 10. Criterios de aceptación de UX
1. Perfil es el 5.º destino de la barra del alumno, con etiqueta "Perfil" e `ic_user`; TalkBack lo lee "Perfil, pestaña N de N" con N igual a la cantidad real de destinos.
2. Hoy ya no tiene "Cerrar sesión"; solo se cierra sesión desde Perfil (y desde el consentimiento, que mantiene el suyo).
3. Del ícono de la app a "Cerrar sesión" confirmado: ≤ 4 toques; a abrir la hoja de exportar: ≤ 3 toques.
4. Exportar: sin conexión muestra el aviso sin hacer el pedido; con error muestra "Reintentar"; con éxito abre la hoja de compartir del sistema y no deja el archivo en galería ni Descargas.
5. Mientras exporta o elimina, no se puede disparar la misma acción dos veces.
6. El diálogo de eliminar lista las cinco categorías, "Cancelar" tiene el foco inicial, y con `n` registros sin enviar muestra la frase en singular o plural correcta.
7. Eliminar sin conexión o con error no borra nada local y no cierra la sesión; el diálogo sigue abierto con el motivo.
8. Eliminar con éxito deja al alumno en Login, sin poder volver con atrás, con el mensaje "Eliminamos tu cuenta y tus datos."
9. Ningún texto usa "dieta", "tratamiento" ni "prescripción"; todo en voseo y en `strings.xml`.
10. Con fuente al 200 % ningún texto se corta y los botones del diálogo siguen siendo alcanzables.
11. No se loguea contenido de la exportación ni datos de salud.

## 11. A confirmar / propuestas
- **Propuesta:** `ic_user` nuevo en lugar de reutilizar `ic_users`.
- **Propuesta:** nombre y email en el encabezado (solo si ya están en Room; si no, se descarta sin costo).
- **Para `docs/decisiones.md`:** Perfil = 5.º destino (cierra la duda Perfil/Chat); Exportar y Eliminar son operaciones en línea fuera de la outbox; Eliminar sin contraseña, con pérdida explícita de lo pendiente; "Cerrar sesión" se mueve de Hoy a Perfil (cierra la propuesta de `entrenamiento.md` 11).
- Actualizar `sistema-de-diseno.md` 5.14 y ~420, `entrenamiento.md` 0.7/~176/~235/~246/~263/~835 y `progreso.md` 5 cuando se implemente (no se tocan en esta spec).
