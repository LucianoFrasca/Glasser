# Sistema de diseño base de Glasser

Alcance: tokens y componentes base para la **parte 3** (`core/designsystem/`). No incluye pantallas. Referencia visual: Figma de la preentrega (pantallas de color). Reglas de accesibilidad: CLAUDE.md reglas 7 y 8; `docs/producto.md` §6 y §7.

Principios:
- Tema **oscuro único** (sin tema claro ni color dinámico). Material 3 como base, con tokens extendidos.
- El Figma es referencia visual. En código se ajusta por accesibilidad (ver "Ajustes respecto al Figma").
- Nada depende solo del color: todo estado lleva texto o ícono además del color.
- Ninguna altura fija corta texto: se usa `heightIn(min = ...)` y las medidas de texto van en `sp`.

---

## 1. Color

### 1.1 Degradé de fondo (token `GlassGradient`)

Vertical (180°), fijo a la ventana (no scrollea con el contenido).

| Variante | 0 % | 38 % | 70 % | 100 % |
|---|---|---|---|---|
| `Default` (Hoy y el resto) | `#6B25CF` (Figma: `#8A36F2`) | `#4214B8` | `#0C076D` | `#01002A` |
| `Training` (entrenamiento en curso) | `#5320BE` | `#18045E` (a 36 %) | `#0B0344` (a 64 %) | `#030027` |

El tope de `Default` se oscurece respecto al Figma para que `textSecondary` llegue a AA sobre el degradé pelado (ver 2). Los demás stops quedan igual.

Elipses decorativas del Figma ("Brillo superior", "Brillo lima", "Resplandor violeta"): **no entran al sistema base**. Costo de rendimiento y batería, y vuelven impredecible el contraste. Se pueden agregar después como un token aparte.

### 1.2 Roles de Material 3 (`darkColorScheme`)

| Rol M3 | Hex | Uso |
|---|---|---|
| `primary` | `#A8F02A` | Lima. Botón primario, foco, progreso, estado activo |
| `onPrimary` | `#020050` | Texto e íconos sobre lima |
| `primaryContainer` | `#2F4A0B` | Sin uso en la parte 3 (completa el esquema) |
| `onPrimaryContainer` | `#D4FA8E` | Ídem |
| `secondary` | `#9E70FF` | Violeta. Carbos, chips de selección |
| `onSecondary` | `#020050` | Texto sobre violeta pleno |
| `secondaryContainer` | `#9E70FF` al 15 % | Fondo del chip violeta |
| `onSecondaryContainer` | `#DED2FF` | Texto del chip violeta |
| `tertiary` / `onTertiary` | igual que `secondary` / `onSecondary` | Sin rol propio (evita un tercer acento) |
| `background` | `#0C076D` | Relleno sólido de respaldo; el fondo real es `GlassGradient` |
| `onBackground` | `#FFFFFF` | Texto primario |
| `surface` | `#12065C` | Superficies opacas (diálogos, bottom sheets, menús) |
| `onSurface` | `#FFFFFF` | |
| `surfaceVariant` | `#2A1A8C` | Superficies opacas de apoyo |
| `onSurfaceVariant` | `#C9C7E6` | Texto secundario |
| `surfaceContainer*` | `surface` o `surfaceVariant` | Se completan para que no queden valores por defecto de M3 |
| `outline` | `#FFFFFF` al 55 % | Borde de campos (componente de entrada) |
| `outlineVariant` | `#FFFFFF` al 22 % | Bordes decorativos de tarjetas, botones e íconos |
| `error` | `#FF5449` | Solo borde e ícono de error (no texto) |
| `onError` | `#410002` | Contenido sobre relleno `error` |
| `errorContainer` | `#C4161C` | Banner de error (`GlassErrorBanner`) y anillo de error del campo de formulario |
| `onErrorContainer` | `#FFFFFF` | Texto e ícono del banner de error |
| `scrim` | `#000000` al 60 % | |
| `inverseSurface` / `inverseOnSurface` / `inversePrimary` | `#F1EFEC` / `#1B1840` / `#4A6A00` | Snackbar claro si hiciera falta |

El error es un rojo saturado (decisión del usuario, 2026-10-19). Un rojo fuerte no llega a 4.5:1 como texto sobre el violeta, así que **el mensaje de error siempre va dentro de un banner** con relleno `errorContainer` y texto blanco, con ícono de aviso. `error` se usa solo para bordes e íconos de estado.

### 1.3 Tokens extendidos (`GlassColors`, vía `CompositionLocal`)

| Token | Valor | Uso |
|---|---|---|
| `textPrimary` | `#FFFFFF` | = `onBackground` |
| `textSecondary` | `#C9C7E6` | = `onSurfaceVariant` |
| `textTertiary` | `#B3B0DA` (Figma: `#9E9BC7`) | Leyendas y navegación inactiva |
| `textDisabled` | `#9E9BC7` | Solo deshabilitado (exento de contraste) |
| `glassNormal` / `glassNormalBorder` | `#080347` al 42 % / blanco 22 % | Tarjeta normal |
| `glassActive` / `glassActiveBorder` | `#080342` al 91 % / lima 44 % | Tarjeta activa |
| `glassCompleted` / `glassCompletedBorder` | lima 14 % **sobre `glassNormal`** / lima 44 % | Tarjeta completada |
| `glassPending` / `glassPendingBorder` | `#080347` al 44 % / blanco 14 % | Tarjeta pendiente |
| `glassSmall` / `glassSmallBorder` | `#080347` al 30 % / blanco 22 % (era blanco 8 %: `textSecondary` daba 3,93:1 en el tope del degradé, D-183; el borde sube de 14 a 22 % para separar la tarjeta del fondo, pero sigue < 3:1 contra el degradé: 1,26:1 en el tope y 1,87:1 al pie) | Tarjeta chica (racha) |
| `controlFill` / `controlBorder` | blanco 9 % / blanco 22 % | Stepper, botón secundario (12 %), botón ícono (10 %/24 %) |
| `fieldFill` | blanco 8 % | Campo numérico |
| `formFieldFill` / `formFieldText` / `formFieldHint` | `#F1EFEC` / `#1B1840` / `#5C5880` | Campo de texto de formulario |
| `chipNeutralFill` / `Border` / `Text` | blanco 9 % / blanco 18 % / `#C9C7E6` | Chip neutro |
| `chipPositiveFill` / `Border` / `Text` | lima 15 % / lima 40 % / `#A8F02A` | Chip positivo |
| `macroProtein` / `macroCarbs` / `macroFat` | `#A8F02A` / `#9E70FF` / blanco 80 % | Solo los colores; la barra de macros se arma en la parte 6 |
| `progressTrack` | blanco 12 % | Pista de la barra de progreso |
| `navFill` / `navBorder` | `#050237` al 91 % / blanco 15 % | Navegación inferior (parte 5) |
| `limeGlow` | lima 24 % | Sombra del botón primario |

Los translúcidos son alfas sobre el color de abajo. El efecto compuesto sobre el peor caso está en la sección 2.

---

## 2. Contraste (WCAG AA)

Criterio: texto >= 4.5:1; componentes y bordes de campos >= 3:1. Peor caso del degradé = `#6B25CF` (tope ajustado, luminancia 0.0895). Colores efectivos compuestos sobre ese peor caso:

| Superficie | Efectivo sobre el peor caso | Luminancia |
|---|---|---|
| Tarjeta normal (`glassNormal`) | `#411796` | 0.0394 |
| Tarjeta activa | `#11064F` | 0.0081 |
| Tarjeta completada (lima 14 % sobre la normal) | `#4F3587` | 0.0595 |
| Tarjeta pendiente | `#3F1693` | 0.0374 |
| Chip neutro sobre tarjeta | `#522CA0` | 0.0613 |
| Chip positivo sobre tarjeta | `#503886` | 0.0625 |
| Campo numérico sobre tarjeta | `#50299E` | 0.0576 |
| Campo numérico sobre degradé pelado | `#7736D3` | 0.1126 |

Contrastes (calculados a mano; el test de la parte 3 es la fuente de verdad):

| Par (texto / fondo) | Ratio | Resultado |
|---|---|---|
| `#FFFFFF` / degradé tope `#6B25CF` | 7.5 | OK |
| `#FFFFFF` / `#8A36F2` (Figma) | 5.4 | OK |
| `#C9C7E6` / degradé tope `#6B25CF` | 4.59 | OK (ajustado) |
| `#C9C7E6` / `#8A36F2` (Figma) | 3.29 | **Falla** -> se oscurece el tope a `#6B25CF` |
| `#C9C7E6` / tarjeta normal | 7.2 | OK |
| `#C9C7E6` / tarjeta completada | 5.8 | OK |
| `#C9C7E6` / tarjeta pendiente | 7.3 | OK |
| `#C9C7E6` / chip neutro | 5.7 | OK |
| `#9E9BC7` / tarjeta normal (Figma) | 4.46 (3.68 con el tope original) | **Falla** -> `textTertiary` `#B3B0DA` |
| `#B3B0DA` / tarjeta normal | 5.7 | OK |
| `#B3B0DA` / tarjeta completada | 4.63 | OK |
| `#B3B0DA` / tarjeta pendiente | 5.8 | OK |
| `#B3B0DA` / degradé al 38 % (`#4214B8`) | 5.0 | OK |
| `#B3B0DA` / degradé tope | 3.64 | **Falla** -> regla: no se usa sobre el 30 % superior sin tarjeta |
| `#B3B0DA` / navegación (`#050236`) | 9.5 | OK |
| `#A8F02A` / degradé tope | 5.44 | OK |
| `#A8F02A` / tarjeta normal | 8.5 | OK |
| `#A8F02A` / tarjeta completada | 6.9 | OK |
| `#A8F02A` / chip positivo | 6.7 | OK |
| `#A8F02A` / navegación | 14.2 | OK |
| `#020050` / `#A8F02A` (botón primario, chip seleccionado) | 13.6 | OK |
| `#020050` / `#9E70FF` | 5.6 | OK |
| `#DED2FF` / chip violeta sobre tarjeta | 6.9 | OK |
| `#FFFFFF` / botón secundario sobre tarjeta | 8.7 | OK |
| `#FFFFFF` / campo numérico sobre tarjeta | 9.8 | OK |
| `#FFFFFF` / campo numérico sobre degradé tope | 6.5 | OK |
| `#C9C7E6` / campo numérico sobre degradé tope | 3.93 | **Falla** -> regla: la etiqueta usa `textPrimary` si el campo no está en una tarjeta |
| `#1B1840` / `#F1EFEC` (campo de formulario) | 14.6 | OK |
| `#5C5880` / `#F1EFEC` (hint) | 5.8 | OK |
| `#FFFFFF` / `#C4161C` (banner de error) | 6.04 | OK |
| `#410002` / `#FF5449` | 5.4 | OK |
| `#FF5449` como texto / tarjeta normal | 3.7 | **No se usa como texto** -> el mensaje va en el banner |

No textuales (>= 3:1):

| Par | Ratio | Resultado |
|---|---|---|
| Borde de campo numérico (blanco 55 %) / degradé tope | 3.27 | OK. Con el 32 % del Figma daba 2.8 y con el 50 % 2.95 (ContrastTest) -> `outline` al 55 % |
| Borde de campo numérico / tarjeta normal | 4.45 | OK |
| `#F1EFEC` (campo de formulario) / degradé tope | 6.5 | OK |
| Botón primario lima / degradé tope | 5.44 | OK |
| Foco (anillo blanco) / degradé tope | 7.5 | OK |
| `#9E70FF` (carbos) / tarjeta normal | 3.48 | OK |
| Borde `error` `#FF5449` / tarjeta normal | 3.7 | OK |
| Borde `error` `#FF5449` / `surface` | 5.48 | OK |
| Anillo `errorContainer` `#C4161C` / campo de formulario `#F1EFEC` | 5.26 | OK |
| Borde `error` / degradé tope pelado | 2.37 | No alcanza solo: el estado lo comunica el banner con texto e ícono |
| Bordes decorativos (22 % y 14 %) | < 3 | No cuentan: el componente se identifica por su texto o ícono |

Pendiente: el Figma baja la opacidad de toda la tarjeta pendiente a 0.7. Eso deja `textSecondary` en 4.3:1. **No se aplica opacidad al contenido**: la tarjeta pendiente se distingue por fondo y borde más tenues, más el chip "Pendiente" (texto).

Reglas de uso para quien implemente:
1. Sobre el degradé pelado: `textPrimary` en cualquier zona, `textSecondary` en cualquier zona, `textTertiary` solo debajo del 30 % de la altura.
2. `textDisabled` solo en elementos deshabilitados. Nunca para información.
3. El color de error nunca va solo: el mensaje va en `GlassErrorBanner` (relleno `errorContainer`, texto blanco, ícono de aviso). Nunca se escribe texto en `error`.
4. Test unitario `ContrastTest` en `core/designsystem` (parte 3): compone los alfas y verifica los pares de esta sección. Falla el build si baja de 4.5 (texto) o 3 (componentes).

---

## 3. Tipografía

Familia **Inter** empaquetada en `res/font` (`inter_regular`, `inter_medium`, `inter_semibold`, `inter_bold`; pesos 400, 500, 600, 700; licencia OFL, incluir el archivo de licencia en el repo). Se prefiere no usar ExtraBold 800. Subset latino para cuidar el tamaño del APK. Fallback `FontFamily.SansSerif`.

Tracking: -1.5 % del tamaño en estilos de 24 sp o más; 0 en los menores (a tamaños chicos achica la legibilidad).

Todos en `sp`, mínimo 12 sp. Altura de línea siempre en `sp` (escala con la fuente).

| Estilo | Tamaño / línea (sp) | Peso | Estilo M3 | Uso |
|---|---|---|---|---|
| `NumeralDisplay` | 72 / 76 | Bold | propio | Cronómetro de descanso, cifras tabulares (`tnum`) |
| `headlineLarge` | 30 / 32 | Bold | `headlineLarge` | Saludo ("Hola, Tomás.") |
| `headlineMedium` | 28 / 29 | Bold | `headlineMedium` | Título de ejercicio |
| `headlineSmall` | 24 / 26 | Bold | `headlineSmall` | Título de tarjeta |
| `NumeralLarge` | 32 / 36 | Bold | propio | Valores de registro (carga, repeticiones), tabulares |
| `NumeralMedium` | 24 / 28 | Bold | propio | Contador, valor del stepper, tabulares |
| `titleLarge` | 20 / 26 | Bold | `titleLarge` | Título de barra superior |
| `titleMedium` | 16 / 22 | Bold | `titleMedium` | Título de sección |
| `titleSmall` | 15 / 20 | SemiBold | `titleSmall` | Nombre de comida o ejercicio en lista |
| `bodyLarge` | 15 / 22 | Regular | `bodyLarge` | Cuerpo |
| `bodyMedium` | 14 / 20 | Regular | `bodyMedium` | Cuerpo secundario |
| `bodySmall` | 13 / 18 | Regular | `bodySmall` | Leyendas, ayuda de campo |
| `labelLarge` | 16 / 20 | Bold | `labelLarge` | Botón primario |
| `labelMedium` | 14 / 20 | SemiBold | `labelMedium` | Botón de texto, etiqueta de campo de formulario |
| `labelSmall` | 12 / 16 | SemiBold | `labelSmall` | Chips, botón compacto, etiqueta de campo numérico, navegación |

Escalado: se respeta `fontScale` del sistema, sin topes, salvo `NumeralDisplay`: ya es muy grande, así que se limita a 1.3x (`maxLines = 1`, sin cortar). Todo el resto se acomoda con saltos de línea o reacomodando.

---

## 4. Formas, espaciado, elevación

### Formas (`Shapes`)

| Token | dp | Uso |
|---|---|---|
| `small` | 12 | Campos (numérico, texto), stepper |
| `medium` | 16 | Tarjeta chica y tarjeta de serie |
| `large` | 20 | Tarjeta de vidrio |
| `extraLarge` | 28 | Bottom sheets y diálogos |
| `Pill` | 50 % | Botones, chips, barra de progreso, ícono circular |

### Espaciado (múltiplos de 4)

`xs 4`, `s 8`, `m 12`, `l 16`, `xl 20`, `xxl 24`, `xxxl 32`.
- Margen lateral de pantalla: 20 dp (24 dp desde 600 dp).
- Gap entre tarjetas: 12. Padding interno de tarjeta: 16.
- En pantallas >= 600 dp el contenido se centra con ancho máximo de 560 dp.

### Elevación y sombras

- **Sin blur real en ningún nivel de API.** Sobre un degradé liso el blur no aporta, cuesta GPU y rompe la coherencia entre API 26-30 y 31+. Las superficies de vidrio son un relleno translúcido más borde.
- Tarjeta: sombra `Modifier.shadow(8.dp, shape, ambientColor/spotColor = negro 20 %)`. En API < 28 el color de sombra es el del sistema (aceptable).
- Botón primario: sombra con color `limeGlow` (24 %), 8 dp. En API < 28 sin brillo (aceptable).
- Resto de componentes: sin sombra.

---

## 5. Componentes base (parte 3)

Convenciones:
- Nombres con prefijo `Glass` en `core/designsystem/component/`.
- Presionado: ripple blanco al 16 %, dentro de la forma del componente.
- Foco (teclado, D-pad, TalkBack): anillo blanco de 2 dp con separación de 2 dp.
- Deshabilitado: relleno blanco 8 %, texto e ícono `textDisabled`, sin sombra, `enabled = false` en semántica.
- Los textos de botón están **escritos en minúscula en `strings.xml`** (no con transformación de texto).
- Todo componente interactivo tiene un área táctil >= 48 x 48 dp (`minimumInteractiveComponentSize` o padding transparente), aunque el visual sea menor.

### 5.1 `GlassPrimaryButton`
- **Anatomía:** pastilla lima, texto `labelLarge` en `onPrimary`, ícono opcional a la izquierda (20 dp).
- **Tamaño:** alto mín. 56 dp, ancho completo por defecto, padding horizontal 24.
- **Estados:** normal; presionado (ripple); deshabilitado; foco; `loading` (spinner de 20 dp en `onPrimary` en lugar del texto, solo para acciones de red que no pueden ser offline, como el login; el botón queda deshabilitado).
- **Error:** no tiene. El error se muestra en el contenedor o el campo.
- **Ejemplos:** "iniciar entrenamiento", "completar serie", "crear alumno".

### 5.2 `GlassCompactButton` (secundario)
- **Anatomía:** pastilla, relleno blanco 12 %, borde blanco 22 %, texto `labelSmall` blanco.
- **Tamaño:** visual 36 dp de alto, ancho mín. 64 dp, padding horizontal 16. **Área táctil 48 dp de alto**. Las filas que lo contienen tienen alto mín. 48 dp para que las áreas no se pisen.
- **Estados:** normal, presionado, deshabilitado, foco.
- **Ejemplo:** "cargar".

### 5.3 `GlassTextButton`
- **Anatomía:** sin relleno, texto `labelMedium` blanco (variante `Accent` en lima; variante `Danger` en `error`), chevron opcional.
- **Tamaño:** alto mín. 48, ancho mín. 48.
- **Estados:** normal, presionado, deshabilitado, foco.
- **Ejemplos:** "ver detalle", "finalizar entrenamiento" (mínimo 12 sp, no 9 como en el Figma).

### 5.4 `GlassIconButton` (circular)
- **Anatomía:** círculo con relleno blanco 10 %, borde blanco 24 %, ícono de 24 dp (20 dp en la variante compacta).
- **Tamaño:** visual 40 dp (compacto 32). **Área táctil 48 dp.**
- **Variante `Avatar`:** iniciales en `labelMedium` Bold ("TM"), visual 48.
- **Estados:** normal, presionado, deshabilitado, foco.
- **Parámetro `contentDescription` obligatorio** (no admite `null`).

### 5.5 `GlassCard`
- **Anatomía:** contenedor con forma `large` (20 dp; `medium` en `Size.Small` y en la tarjeta de serie), relleno translúcido, borde de 1 dp, sombra, padding 16. Es un slot de contenido.
- **Variantes:**
  - `Normal`: `glassNormal` y borde blanco 22 %.
  - `Active`: `glassActive` y borde lima 44 %.
  - `Completed`: lima 14 % sobre `glassNormal` y borde lima 44 % (el Figma no aclara si va sobre el vidrio; se apila para sostener 4.5:1).
  - `Pending`: `glassPending` y borde blanco 14 %, **sin opacidad en el contenido**.
  - `Small` (racha): `#080347` al 30 % y borde blanco 22 %, alto mín. 48.
- **Estados:** normal, presionado (solo si es clickeable), foco (solo si es clickeable), deshabilitado (solo si es clickeable).
- **Interactivo:** si recibe `onClick`, `Role.Button` y alto >= 48 (siempre se cumple por padding).
- **Semántica:** el parámetro `state` publica `stateDescription`: `Active` -> "En curso", `Completed` -> "Completada", `Pending` -> "Pendiente".
- **El contenido de una tarjeta de estado siempre incluye texto o ícono que diga el estado.** El color solo no alcanza.

### 5.6 `GlassStatusChip` (informativo, no interactivo)
- **Anatomía:** pastilla de 26 dp de alto mín., padding horizontal 10 y vertical 4, texto `labelSmall`, ícono de 16 dp opcional.
- **Variantes:** `Neutral` (texto `#C9C7E6`), `Positive` (texto lima), `Info` (violeta, texto `#DED2FF`).
- **Tamaño:** crece con la fuente; sin área táctil porque no es interactivo.
- **Estados:** solo normal.
- **Ejemplos:** "Pendiente", "Cargada", "Activa".

### 5.7 `GlassSelectionChip`
- **Anatomía:** pastilla, texto `labelSmall`. Seleccionado: relleno lima, texto `onPrimary` e ícono de tilde de 18 dp a la izquierda (no se depende solo del color). No seleccionado: violeta 15 %, borde violeta claro 40 %, texto `#DED2FF`.
- **Tamaño:** visual 36 dp de alto mín., padding horizontal 14. **Área táctil 48 dp.**
- **Estados:** no seleccionado, seleccionado, presionado, deshabilitado, foco.
- **Semántica:** `Role.RadioButton` en un grupo de selección única (`selectableGroup`), `Role.Checkbox` en selección múltiple.
- **Ejemplos:** "Principiante", "Intermedio", "Avanzado".

### 5.8 `GlassNumericField` (campo numérico grande)
- **Anatomía:** caja con relleno blanco 8 % y borde `outline` (blanco 55 %), forma `small` (12). Etiqueta arriba (`labelSmall`, `textSecondary`), valor `NumeralLarge` blanco, sufijo de unidad opcional ("kg", `bodyMedium`).
- **Tamaño:** alto mín. 82 dp (crece con la fuente), ancho flexible, mín. 96 dp.
- **Teclado:** `KeyboardType.Decimal` (carga) o `Number` (repeticiones), acción `Done`. Al tomar el foco, se selecciona todo el valor para sobrescribir de una.
- **Estados:** normal; foco (borde lima de 2 dp); error (borde `error` de 2 dp y `GlassErrorBanner` compacto debajo con el mensaje); deshabilitado; vacío (valor "0" en `textDisabled`, o el valor sugerido).
- **Regla:** la etiqueta usa `textSecondary` dentro de una tarjeta; en el degradé pelado usa `textPrimary` (ver sección 2).
- **Ejemplos de etiqueta:** "Carga (kg)", "Repeticiones".

### 5.9 `GlassStepper` (−/valor/+)
- **Anatomía:** [−] valor [+]. Botones de 52 x 48 dp, relleno blanco 9 %, borde blanco 22 %, forma `small`, símbolo de 24 dp. Celda central con relleno blanco 6 % y valor `NumeralMedium`.
- **Variante `Pill`** (ej. "4 días" en alta de alumno): pastilla de 56 dp de alto, botones circulares de 48 dp y valor en `NumeralMedium` con unidad.
- **Interacción:** un toque suma o resta un paso (parámetro `step`: 1 o 2,5). Mantener presionado repite: a los 500 ms y luego unas 8 veces por segundo. Háptica de tic en cada paso.
- **Estados:** normal; presionado; límite (el botón del extremo queda deshabilitado en `min`/`max`); deshabilitado; foco.
- **Semántica:** cada botón con `Role.Button`. La celda central publica `stateDescription` con el valor y la unidad ("8 repeticiones"). El contenedor expone acciones `increment` y `decrement` para TalkBack.

### 5.10 `GlassTextField` (formulario)
- **Anatomía:** etiqueta arriba en blanco (`labelMedium`), caja con relleno `#F1EFEC`, forma `small` (12), texto `bodyLarge` en `#1B1840`, hint en `#5C5880`. Título de grupo opcional en `labelSmall` `textSecondary`. Ayuda o error debajo en `bodySmall`.
- **Tamaño:** alto mín. 48 dp (crece con la fuente, admite varias líneas en `multiline`).
- **Variantes:** texto, email, contraseña (botón de ojo de 48 dp: "Mostrar contraseña"/"Ocultar contraseña"), búsqueda.
- **Estados:** normal; foco (anillo lima de 2 dp por fuera, porque el lima no contrasta sobre el relleno claro); error (anillo `errorContainer` de 2 dp y `GlassErrorBanner` compacto debajo con el mensaje); deshabilitado (relleno blanco 12 %, texto `textDisabled`); cargando no aplica.
- **IME:** `ImeAction.Next` entre campos y `Done` en el último; `imePadding()` en la pantalla.

### 5.10b `GlassErrorBanner`
- **Anatomía:** caja con relleno `errorContainer`, forma `small` (12), ícono de aviso de 20 dp y texto `bodyMedium` en `onErrorContainer` (blanco). Variante compacta (debajo de un campo): padding 8 y texto `bodySmall`.
- **Tamaño:** ancho del contenedor, alto mín. 40 dp (compacto: 32), crece con la fuente.
- **Semántica:** `liveRegion = Polite` para que TalkBack lo anuncie al aparecer; el ícono es decorativo (`contentDescription = null`) porque el texto ya dice el error.
- **Ejemplos:** "Ingresá un número válido", "No pudimos guardar. Probá de nuevo."

### 5.11 `GlassProgressBar`
- **Anatomía:** pista `progressTrack`, relleno lima, extremos redondeados (`Pill`).
- **Tamaño:** alto 4 dp (parámetro `height`, el Figma usa 7 en macros). Ancho completo.
- **Estados:** determinado (0 a 1) y sin datos (pista vacía). No es interactivo.
- **Semántica:** `progressBarRangeInfo` más `stateDescription` provisto por quien la usa ("1 de 4 comidas cargadas").
- La barra de macros de tres segmentos se arma en la parte 6; en esta parte solo se fijan los tokens `macro*`.

### 5.12 `GlassTopBar` (barra superior simple)
- **Anatomía:** transparente (se ve el degradé), respeta el inset de la barra de estado. Navegación a la izquierda (`GlassIconButton`, ícono de volver o cerrar), título `titleLarge` (un renglón, hasta dos con fuente grande), acción opcional a la derecha (`GlassIconButton` o `GlassTextButton`).
- **Tamaño:** alto mín. 64 dp.
- **Estados:** normal; con acción deshabilitada.
- **Semántica:** el título es un `heading()`.

### 5.13 `GlassScreen` (contenedor con el degradé)
- **Anatomía:** `Box` que pinta `GlassGradient` (`Default` o `Training`) a ventana completa, detrás de barras del sistema (edge-to-edge). Íconos de barra de estado en claro. Contenido con margen lateral de 20 dp, scroll vertical, ancho máx. 560 dp centrado.
- **Slots:** `topBar`, `content`, `bottomBar`.
- **Estados:** no tiene estado propio. Las pantallas aportan cargando, vacío, error y sin conexión.
- **Semántica:** el contenido sigue el orden visual, de arriba hacia abajo.

### 5.14 `GlassBottomNav` (implementado en la parte 10a)
- **Anatomía:** barra con relleno `navFill`, borde superior `navBorder`. Recibe la lista de destinos (`GlassNavDestination`: etiqueta e ícono) y el índice seleccionado, así que no cambia al sumar destinos. El alumno tiene hoy dos: Hoy y Entrenar (`ic_house`, `ic_dumbbell`); después van Nutrición, Progreso y Perfil (utensils, chart, message-circle; el último ícono y etiqueta están en "A confirmar").
- **Tamaño:** alto 78 dp más el inset inferior. El relleno se pinta también detrás de la barra de navegación del sistema. Cada destino con `weight(1f)` (no ancho fijo), alto mín. 56 dp, ícono de 24 dp y etiqueta `labelSmall` (12 sp, no 10), una línea con ellipsis.
- **Estados por destino:** activo (ícono y etiqueta lima, etiqueta en Bold, **más una raya lima de 3 dp arriba**; propuesta nueva para no depender solo del color), inactivo (`textTertiary`), presionado, foco.
- **Semántica:** `Role.Tab`, `selected`, `contentDescription` "Hoy, pestaña 1 de 2" (TalkBack agrega "seleccionada").
- **Dónde se oculta:** en Sesión, Registrar serie, Cronómetro y Resumen (propuesta de la spec de entrenamiento); Hoy y Entrenar la muestran.

---

## 6. Accesibilidad

### 6.1 TalkBack por componente

| Componente | Rol | `contentDescription` / semántica |
|---|---|---|
| Botón primario, compacto, de texto | `Button` | El texto visible. Si el texto es ambiguo ("cargar"), el llamador agrega contexto: "Cargar almuerzo". `loading`: `stateDescription` "Cargando" |
| Botón ícono | `Button` | Obligatorio y descriptivo: "Cerrar", "Más opciones", "Perfil de Tomás" |
| Tarjeta | `Button` si clickea; si no, sin rol | `stateDescription` según variante: "En curso", "Completada", "Pendiente". Hijos agrupados con `mergeDescendants` |
| Chip de estado | Texto | Se lee el texto; se fusiona con la fila ("Almuerzo, Pendiente") |
| Chip de selección | `RadioButton` o `Checkbox` | "Intermedio, seleccionado, 2 de 3" |
| Campo numérico | Campo de texto | Etiqueta como nombre ("Carga en kilos"), valor actual, error con `error()` ("Ingresá un número válido") |
| Stepper | Botones | "Restar 1 repetición", "Sumar 1 repetición"; "Restar 2,5 kilos", "Sumar 2,5 kilos". Valor: "8 repeticiones" |
| Campo de formulario | Campo de texto | Etiqueta como nombre; error y ayuda anunciados |
| Barra de progreso | `ProgressBar` | "1 de 4 comidas cargadas" |
| Barra superior | `heading` | Título como encabezado; botón de volver con "Volver" |
| Navegación inferior (parte 10a) | `Tab` | "Hoy, pestaña 1 de 2" y "seleccionada" que agrega TalkBack |

Los íconos decorativos llevan `contentDescription = null`. Los que comunican algo (tilde, aviso) se fusionan al texto vecino.

### 6.2 Áreas táctiles
- >= 48 x 48 dp en todo elemento interactivo, incluso con visual menor (compacto 36, ícono 40/32, chips 36). Las áreas no se pisan entre vecinos: separación mínima de 8 dp entre áreas contiguas, o filas de alto >= 48.
- Acciones primarias del alumno en la mitad inferior de la pantalla (lo verifica cada pantalla, no el componente).

### 6.3 Anchos de 320 a 600 dp
- Probar en 320, 360, 411 y 600 dp.
- A 320 dp, las filas con texto más chip más botón (ej. comida: "Pendiente" + "cargar") usan `FlowRow`: el botón pasa abajo antes que truncar el texto.
- Desde 600 dp: contenido centrado con ancho máx. 560 dp, margen lateral 24.
- Texto sin `maxLines` fijo salvo títulos de barra superior y `NumeralDisplay`.

### 6.4 Escala de fuente (hasta 200 %)
- Todo en `sp`. Alturas con `heightIn(min = ...)`. Ningún contenedor con alto fijo que corte texto.
- Botones, chips y campos crecen en alto. Los botones con texto largo pasan a dos líneas.
- Navegación inferior: etiqueta de una línea con `maxLines = 1` y ellipsis. El destino aloja el ícono más la etiqueta y su alto mín. crece.
- `NumeralDisplay` se limita a 1.3x (ver sección 3).
- Verificar con `fontScale` 1.0, 1.3 y 2.0 en cada componente (prueba de Compose con `LocalDensity`).

### 6.5 Contraste
Ver sección 2. Verificado por test automático. Además: nada depende solo del color (el estado siempre lleva texto o ícono).

---

## 7. Criterios de aceptación de UX del sistema

1. Todo par texto/fondo de la sección 2 cumple su ratio, verificado por `ContrastTest`.
2. Todo componente interactivo mide >= 48 x 48 dp en su área táctil (test de Compose con `assertTouchHeightIsAtLeast(48.dp)` y `assertTouchWidthIsAtLeast(48.dp)`).
3. Ningún texto de la librería baja de 12 sp.
4. Con `fontScale` 2.0 ningún texto de los componentes se corta ni se superpone, en 320 dp de ancho.
5. Cada componente tiene preview de sus estados normal, presionado, deshabilitado, foco y, si aplica, error.
6. Ningún componente depende de blur real ni de una API >= 31 para ser legible.
7. Ningún `contentDescription` de `GlassIconButton` es `null` ni vacío (el parámetro es obligatorio).

---

## Ajustes respecto al Figma

| # | Figma | Código | Motivo |
|---|---|---|---|
| 1 | Tope del degradé `#8A36F2` | `#6B25CF` | `#C9C7E6` daba 3.29:1 |
| 2 | Texto terciario `#9E9BC7` | `#B3B0DA` | 3.68-4.46:1 sobre tarjeta |
| 3 | Borde de campo numérico blanco 32 % | blanco 50 % | 2.8:1; los campos piden >= 3:1 |
| 4 | Tarjeta pendiente con opacidad 0.7 | Sin opacidad en el contenido, fondo y borde tenues | `textSecondary` caía a 4.3:1 |
| 5 | Tarjeta completada: lima 14 % | Lima 14 % sobre el vidrio normal | `textSecondary` daba 4.0:1 |
| 6 | Texto de 9 a 11 sp | Mínimo 12 sp | Decisión de accesibilidad |
| 7 | Botón "cargar" de 36 dp | Visual 36, área táctil 48 | Regla de 48 dp |
| 8 | Navegación inferior: etiqueta de 10 y destino de 56 x 54 | Etiqueta de 12, destino con `weight(1f)` y alto mín. 56, raya lima en el activo | 12 sp mínimo y no depender solo del color |
| 9 | Radios 10, 12, 14, 18, 20 | 12, 16, 20 más pastilla | Se reducen valores |
| 10 | Tracking -1.5 % en todo | Solo en 24 sp o más | Legibilidad en tamaños chicos |
| 11 | Blur 12 en vidrio | Sin blur | Rendimiento y consistencia entre APIs |
| 12 | Elipses decorativas | Fuera del sistema base | Ver 1.1 |
| 13 | Campo de formulario: radio ~10 | 12 | Unifica `shapes.small` |

---

## A confirmar

Resuelto por el usuario el 2026-10-19: tope del degradé `#6B25CF`; error en rojo fuerte con banner (`GlassErrorBanner`); íconos como vectores propios (`VectorDrawable`) estilo Lucide, solo los que se usan y reemplazables cuando haya set de íconos y logo propios (sin `material-icons-extended`).

1. Los ratios de este documento se calcularon a mano. El `ContrastTest` de la parte 3 los confirma. Si alguno difiere, se corrige el documento o el token según el test.
2. Navegación: la preentrega dice "Perfil" y el Figma muestra un ícono de chat ("message-circle") con la etiqueta "Chat". ¿Cuál es el cuarto o quinto destino correcto? **Resuelto (D-188):** el 5.º destino es Perfil, con exportar mis datos, eliminar mi cuenta y cerrar sesión; ver `perfil.md`.
3. Valor del stepper: ¿tocar el número abre el teclado numérico para tipear? Se propone que sí.
4. Texto de botones en minúscula ("iniciar entrenamiento"), según el Figma. ¿Se mantiene también en errores y diálogos, o solo en botones?
5. Raya lima en el destino activo de la navegación: propuesta de diseño, no está en el Figma.
6. ExtraBold 800: no se empaqueta. Si alguna pantalla lo pide, se agrega en esa parte.
