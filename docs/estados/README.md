# Estados de UI por pantalla

Qué le comunica la app al usuario en cada pantalla principal cuando no hay datos, mientras carga, cuando algo falla y cuando no hay conexión, y qué puede hacer en cada caso (consigna 7.3). Todo sale del código de `main` al 2026-11-23 (commit `c472b4e`). Lo que no existe en el código figura como **no implementado**; no se completó con lo que "debería" pasar.

Abreviaturas de rutas:

| Abreviatura | Ruta |
|---|---|
| `ENT/` | `android/app/src/main/java/com/glasser/android/feature/entrenamiento/ui/` |
| `NUT/` | `android/app/src/main/java/com/glasser/android/feature/nutricion/ui/` |
| `PRO/` | `android/app/src/main/java/com/glasser/android/feature/progreso/ui/` |
| `PER/` | `android/app/src/main/java/com/glasser/android/feature/perfil/ui/` |
| `ENG/` | `android/app/src/main/java/com/glasser/android/feature/engagement/ui/` |
| `ALU/` | `android/app/src/main/java/com/glasser/android/feature/alumnos/ui/` |
| `RUT/` | `android/app/src/main/java/com/glasser/android/feature/rutinas/ui/` |
| `S` | `android/app/src/main/res/values/strings.xml` |

## Antes de leer las tablas

- **La UI lee de Room** (regla 1 de `CLAUDE.md`). Si los datos ya están en el celular, quedarse sin conexión no cambia lo que se ve. Por eso varias pantallas no tienen un estado "sin conexión" visible cuando hay datos guardados, y solo avisan cuando nunca se descargó nada.
- **"Backend apagado" se informa como "sin conexión".** Si la conexión es rechazada, OkHttp lanza `IOException` y los repositorios la traducen a `SinConexion`. Ejemplos: `feature/entrenamiento/data/RutinaAlumnoRepositoryImpl.kt:64-65`, `feature/perfil/data/PerfilRepositoryImpl.kt:70-71`. Los estados de "error" aparecen solo ante una respuesta 5xx, una respuesta ilegible o un tope de tiempo de la app (10 s para descargas en `ENT/InicioAlumnoViewModel.kt:50`).
- **"Inicializando"** (Room todavía no respondió) no dibuja nada a propósito, para evitar el destello de una pantalla falsa (`ENT/InicioAlumnoUiState.kt:12-17`).

## Alumno

### Hoy

Hoy y Entrenar comparten el ViewModel `InicioAlumnoViewModel` y el componente `EstadoSinRutina` (`ENT/RutinaAlumnoComponentes.kt:91-133`).

| Estado | Cómo se ve | Acción | Archivo:línea |
|---|---|---|---|
| Cargando | Spinner con `entrenamiento_cargando` = "Buscando tu rutina…" (TalkBack lo anuncia) | Ninguna | `ENT/RutinaAlumnoComponentes.kt:99-106` · `S:219` |
| Vacío (sin rutina asignada) | `entrenamiento_sin_rutina_titulo` = "Tu coach todavía no te asignó una rutina" / `entrenamiento_sin_rutina_cuerpo` = "Cuando la arme, la vas a ver acá." | `entrenamiento_sin_rutina_boton` = "Volver a revisar": vuelve a pedir la rutina (con spinner en el botón) | `ENT/RutinaAlumnoComponentes.kt:107-114, 177` · `S:220-222` |
| Error (nunca se descargó la rutina) | `entrenamiento_error_titulo` = "No pudimos bajar tu rutina" / `entrenamiento_error_cuerpo` = "Probá de nuevo en un rato." | `entrenamiento_reintentar` = "Reintentar" | `ENT/RutinaAlumnoComponentes.kt:123-130` · `S:225-227` |
| Sin conexión (nunca se descargó la rutina) | `entrenamiento_sin_conexion_titulo` = "Todavía no bajamos tu rutina" / `entrenamiento_sin_conexion_cuerpo` = "Conectate una vez para descargarla. Después la vas a poder usar sin conexión." | "Reintentar". Si sigue sin red: snackbar `entrenamiento_snackbar_sin_conexion` = "Sin conexión. No pudimos revisar tu rutina." | `ENT/RutinaAlumnoComponentes.kt:115-122, 220-226` · `S:223-224, 228` |
| Sin conexión (con rutina descargada) | Línea de sincronización `entrenamiento_sync_sin_conexion` = "Sin conexión. Todo se guarda en tu celular." (o el plural `entrenamiento_sync_sin_conexion_pendientes` = "Sin conexión. %d registro(s) sin enviar."). Sigue la red en vivo (D-186). | Ninguna: la rutina se ve desde Room y "Empezá" funciona | `ENT/HoyScreen.kt:239-264` · `S:231, 236-241` |
| Pendiente de envío (con red) | `entrenamiento_sync_pendientes` = "%d registro(s) sin enviar" (aparece unos 16 s después de registrar) | Ninguna: envía WorkManager | `ENT/HoyScreen.kt:247-248` · `S:232-235` |
| Sincronizado | Check y `entrenamiento_sync_ok` = "Todo sincronizado" | Ninguna | `ENT/HoyScreen.kt:249-262` · `S:230` |
| Rechazados por el servidor | Banner `entrenamiento_sync_error` = "%d registro no se pudo enviar. Quedó guardado en tu celular, pero tu coach no lo va a ver." | Ninguna (decisión de diseño: un 4xx no se arregla reintentando) | `ENT/HoyScreen.kt:179-186` · `S:242-245` |
| Racha: sin datos y sin red | `engagement_racha_sin_conexion_sin_cache` = "Sin conexión. No pudimos mostrar tu racha." (cargando: esqueleto, TalkBack lee "Cargando tu racha") | `engagement_reintentar` = "Reintentar" | `ENG/StreakCard.kt:52-98` · `S:1265, 1274-1278` |

### Entrenar

| Estado | Cómo se ve | Acción | Archivo:línea |
|---|---|---|---|
| Cargando, vacío, error y sin conexión sin rutina | Los mismos textos y botones que Hoy (mismo componente) | Igual que Hoy | `ENT/EntrenarScreen.kt:161` → `ENT/RutinaAlumnoComponentes.kt:98-130` |
| Sin conexión (con rutina descargada) | **No implementado.** `sinConexion` está en el UiState, pero Entrenar no lo dibuja: se ve igual que con red | — | `ENT/EntrenarScreen.kt:116-160` |
| Pendiente o rechazado | **No implementado** en esta pantalla (solo lo muestra Hoy) | — | `ENT/EntrenarScreen.kt:116-160` |
| Sesión en curso | `entrenamiento_entrenar_aviso_en_curso` = "Terminá o finalizá tu entrenamiento en curso para empezar otro." | "Continuar" en el día en curso; los otros "Empezá" quedan deshabilitados | `ENT/EntrenarScreen.kt:135-156` · `S:274` |
| No se pudo empezar | Snackbar `entrenamiento_empezar_error` = "No pudimos empezar el entrenamiento. Probá de nuevo." | Ninguna (el botón vuelve a estar habilitado) | `ENT/EntrenarScreen.kt:68-72` · `S:265` |

### Sesión

| Estado | Cómo se ve | Acción | Archivo:línea |
|---|---|---|---|
| Cargando | Spinner con `entrenamiento_sesion_cargando` = "Abriendo tu entrenamiento…" | Volver | `ENT/SesionScreen.kt:199` · `S:282` |
| Vacío | **No implementado** como estado propio: una sesión sin ejercicios cae en "No disponible"; con 0 series se ve el contenido normal ("Registrar serie 1") | — | `ENT/SesionViewModel.kt:79` |
| Error / no disponible | `entrenamiento_sesion_error_titulo` = "No pudimos abrir este entrenamiento" | `entrenamiento_sesion_volver_hoy` = "Volver a Hoy" | `ENT/SesionScreen.kt:200, 829-847` · `S:284-285` |
| Sin conexión | Primera fila: `entrenamiento_sync_sin_conexion` = "Sin conexión. Todo se guarda en tu celular." Se consulta al abrir y en cada ON_RESUME, no en vivo | Ninguna: registrar sigue funcionando | `ENT/SesionScreen.kt:415-422` · `S:231` |
| Serie pendiente / rechazada | En la fila: `entrenamiento_serie_sin_enviar` = "Sin enviar" / `entrenamiento_serie_no_se_pudo_enviar` = "No se pudo enviar" | Ninguna | `ENT/SesionScreen.kt:811-822` · `S:302-303` |
| Serie guardada | Snackbar `entrenamiento_serie_guardada` = "Serie guardada" (10 s) | `entrenamiento_deshacer` = "Deshacer" | `ENT/SesionScreen.kt:236-259` · `S:308-309` |
| Finalizando | Botones deshabilitados, sin spinner ni texto | Ninguna | `ENT/SesionScreen.kt:320, 329` |
| No se pudo finalizar | Snackbar `entrenamiento_sesion_finalizar_error` = "No pudimos finalizar el entrenamiento. Probá de nuevo." | Los botones vuelven a estar habilitados | `ENT/SesionScreen.kt:117-119` · `S:307` |

### Resumen

| Estado | Cómo se ve | Acción | Archivo:línea |
|---|---|---|---|
| Cargando | No dibuja nada (solo el título), para no mostrar ceros falsos | Atrás del sistema | `ENT/ResumenScreen.kt:85` |
| Vacío | **No implementado**: con 0 series muestra "0 kg", "0" y "Menos de 1 min", sin mensaje especial | "Listo" | `ENT/ResumenScreen.kt:87-94` |
| Error / no disponible | "No pudimos abrir este entrenamiento" | "Volver a Hoy" | `ENT/ResumenScreen.kt:86` · `S:284-285` |
| Sin conexión | `entrenamiento_resumen_envio_sin_conexion` = "Guardado en tu celular. Se envía cuando haya conexión." | `entrenamiento_resumen_listo` = "Listo" | `ENT/ResumenScreen.kt:190-197, 241` · `S:411, 417` |
| Enviando / enviado | `entrenamiento_resumen_envio_enviando` = "Guardado en tu celular. Enviando…" / `entrenamiento_resumen_envio_ok` = "Guardado y enviado." | "Listo" | `ENT/ResumenScreen.kt:240-242` · `S:410, 412` |
| Rechazadas | Banner `entrenamiento_resumen_error` = "%d serie no se pudo enviar. Tu coach no la va a ver." | "Listo" | `ENT/ResumenScreen.kt:180-189` · `S:413-416` |

### Nutrición

| Estado | Cómo se ve | Acción | Archivo:línea |
|---|---|---|---|
| Cargando | Spinner con `nutricion_cargando` = "Buscando tu plan…" | Ninguna | `NUT/NutricionScreen.kt:193-196` · `S:665` |
| Vacío (sin plan) | `nutricion_sin_plan_titulo` = "Tu coach todavía no te asignó un plan de alimentación" / `nutricion_sin_plan_cuerpo` = "Cuando lo arme, lo vas a ver acá." | `nutricion_sin_plan_boton` = "Volver a revisar" | `NUT/NutricionScreen.kt:197-204` · `S:666-668` |
| Vacío (hoy sin comidas) | `nutricion_dia_sin_comidas_titulo` = "Hoy no tenés comidas asignadas" / `nutricion_dia_sin_comidas_cuerpo` = "Tu plan no incluye comidas para este día." | Ninguna | `NUT/NutricionScreen.kt:221-224` · `S:674-675` |
| Error (nunca se descargó el plan) | `nutricion_error_titulo` = "No pudimos bajar tu plan" / `nutricion_error_cuerpo` = "Probá de nuevo en un rato." | `nutricion_reintentar` = "Reintentar" | `NUT/NutricionScreen.kt:213-220` · `S:671-673` |
| Sin conexión (nunca se descargó el plan) | `nutricion_sin_conexion_titulo` = "Todavía no bajamos tu plan" / `nutricion_sin_conexion_cuerpo` = "Conectate una vez para descargarlo. Después lo vas a poder usar sin conexión." | "Reintentar"; si sigue sin red, snackbar `nutricion_snackbar_sin_conexion` = "Sin conexión. No pudimos revisar tu plan." | `NUT/NutricionScreen.kt:205-212, 130-131` · `S:669-670, 676` |
| Sin conexión o error (con plan descargado) | **No implementado**: muestra la copia de Room sin aviso; el refresco falla en silencio (`avisarSiNoHayConexion = false`) | — | `NUT/NutricionViewModel.kt:106` |
| Registrando ("Comí lo asignado") | Botón deshabilitado hasta que Room confirma, sin spinner | — | `NUT/NutricionScreen.kt:509-511` · `S:727` |
| Registrada | Snackbar `nutricion_registraste_el` = "Registraste el %1$s" (10 s) | `nutricion_deshacer` = "Deshacer" | `NUT/NutricionScreen.kt:107-128` · `S:736-741` |
| Pendiente / rechazada | En la tarjeta: `nutricion_marca_sin_enviar` = " · Sin enviar" / `nutricion_marca_no_se_pudo_enviar` = " · No se pudo enviar"; banner `nutricion_rechazadas` = "%d comida no se pudo enviar. Quedó guardada en tu celular, pero tu coach no la va a ver." | Ninguna | `NUT/NutricionScreen.kt:265-269, 556-557, 607-612` · `S:677-680, 715-716` |

### Progreso

| Estado | Cómo se ve | Acción | Archivo:línea |
|---|---|---|---|
| Cargando | Esqueleto de 3 bloques sin texto visible; TalkBack lee `progreso_cargando` = "Cargando tu progreso…" | Ninguna | `PRO/ProgresoScreen.kt:210, 366-385` · `S:919` |
| Vacío | `progreso_vacio_titulo` = "Empezá a seguir tu progreso" / `progreso_vacio_cuerpo` = "Registrá tu peso y sumá fotos para ver cómo avanzás. Tu coach también puede ver tu peso." | `progreso_registrar_peso` = "Registrá tu peso" y `progreso_sacar_foto` = "Sacá una foto" | `PRO/ProgresoScreen.kt:211-217, 297-338` · `S:915-918` |
| Sin consentimiento | `progreso_consentimiento_titulo` = "Necesitamos tu consentimiento" | `progreso_consentimiento_boton` = "Revisar consentimiento" | `PRO/ProgresoScreen.kt:341-363` · `S:923-925` |
| Error de lectura local | Banner `progreso_error_lectura` = "No pudimos mostrar tu progreso. Probá de nuevo." | `progreso_reintentar` = "Reintentar" | `PRO/ProgresoScreen.kt:285-289` · `S:929-930` |
| Error del servidor al refrescar | **No implementado**: si no hay pendientes, la fila puede decir `progreso_sync_ok` = "Todo sincronizado" | — | `PRO/ProgresoViewModel.kt:146` · `PRO/ProgresoScreen.kt:496` |
| Sin conexión | `progreso_sync_sin_conexion` = "Sin conexión. Todo se guarda en tu celular." (o `progreso_sync_sin_conexion_pendientes`) | Ninguna; reintenta al volver a la pantalla | `PRO/ProgresoScreen.kt:492-510` · `S:935, 940-943` |
| Guardado sin conexión | Snackbar `progreso_peso_guardado_sin_conexion` = "Peso guardado. Se sube cuando vuelva la conexión" | — | `PRO/ProgresoScreen.kt:110-126` · `S:971-974` |
| Borrar peso sin conexión o con error | Snackbar `progreso_borrar_sin_conexion` = "Para borrar necesitás conexión." / `progreso_borrar_error` = "No pudimos borrar. Probá de nuevo." | Ninguna en el snackbar | `PRO/ProgresoScreen.kt:128-142` · `S:967-969` |

### Perfil

La pantalla es estática (`PER/PerfilUiState.kt:7`): no carga datos propios.

| Estado | Cómo se ve | Acción | Archivo:línea |
|---|---|---|---|
| Vacío / cargando | **No implementado**, a propósito: si el nombre o el email no llegaron, no se dibujan | — | `PER/PerfilScreen.kt:152-157` |
| Sin conexión (general) | **No implementado**: la red se consulta recién al exportar o al abrir el diálogo de eliminar | — | `PER/PerfilViewModel.kt:74-77, 102-105` |
| Exportando | La fila dice `perfil_exportar_cargando` = "Preparando tus datos…" con spinner; las filas se deshabilitan | — | `PER/PerfilScreen.kt:163-169, 264-269` · `S:1448` |
| Exportar sin conexión | Banner `perfil_exportar_sin_conexion` = "Necesitás conexión para exportar tus datos. Conectate y probá de nuevo." | `perfil_reintentar` = "Reintentar" | `PER/PerfilScreen.kt:219-231` · `S:1450, 1452` |
| Exportar con error | Banner `perfil_exportar_error` = "No pudimos preparar tus datos. Probá de nuevo." | "Reintentar" | `PER/PerfilScreen.kt:219-231` · `S:1449` |
| Exportar bien | Vibra y abre la hoja de compartir `perfil_exportar_compartir_titulo` = "Compartir mis datos" | Elegir la app | `PER/PerfilScreen.kt:86-88, 304-317` · `S:1451` |
| Cerrando sesión | Filas atenuadas y deshabilitadas, sin spinner ni texto | — | `PER/PerfilScreen.kt:256-260` |
| Error al cerrar sesión | Snackbar `entrenamiento_logout_error` = "No pudimos cerrar tu sesión. Probá de nuevo." | Ninguna en el snackbar | `PER/PerfilScreen.kt:80, 90` · `S:256` |

#### Eliminar la cuenta, paso a paso

| Momento | Qué ve el usuario | Acción | Archivo:línea |
|---|---|---|---|
| Fila | `perfil_eliminar_titulo` = "Eliminar mi cuenta" / `perfil_eliminar_detalle` = "Borra tu cuenta y tus datos para siempre." Al tocarla se consulta la red | Abre el diálogo | `PER/PerfilScreen.kt:187-194` · `PER/PerfilViewModel.kt:102-105` · `S:1454-1455` |
| Confirmación | `perfil_eliminar_dialogo_titulo` = "¿Eliminar tu cuenta?", la lista de lo que se borra, `perfil_eliminar_dialogo_cierre` = "Tu coach deja de ver tus datos. No se puede deshacer. Si querés una copia, exportala antes." Si hay registros sin enviar, `perfil_eliminar_pendientes` avisa que se pierden | `perfil_eliminar_cancelar` = "Cancelar" (con el foco inicial) / `perfil_eliminar_confirmar` = "Eliminar mi cuenta" | `PER/DialogosDePerfil.kt:111-201` · `S:1458-1472` |
| Sin red al abrir | Además: `perfil_eliminar_sin_conexion_aviso` = "Estás sin conexión. Para eliminar tu cuenta necesitás conexión." El botón sigue activo y el texto no se actualiza si la red vuelve con el diálogo abierto | — | `PER/DialogosDePerfil.kt:178-180` · `S:1469` |
| Mientras carga | Los dos botones se deshabilitan; arriba de ellos, spinner con `perfil_eliminar_cargando` = "Eliminando tu cuenta…" (TalkBack lo anuncia). El diálogo no se cierra con atrás ni tocando afuera. Sin tope de tiempo propio (timeouts por defecto de OkHttp) | Ninguna | `PER/DialogosDePerfil.kt:129, 189, 199, 248-264` · `S:1473` |
| Sin red al confirmar | La red se vuelve a consultar antes de llamar; si no hay, no se hace el pedido. Banner `perfil_eliminar_sin_conexion` = "Sin conexión no podemos eliminar tu cuenta. No se borró nada. Conectate y probá de nuevo." | Volver a tocar "Eliminar mi cuenta" o "Cancelar" | `PER/PerfilViewModel.kt:120-124` · `PER/DialogosDePerfil.kt:211-221` · `S:1475` |
| Falla del servidor | Banner `perfil_eliminar_error` = "No pudimos eliminar tu cuenta. No se borró nada. Probá de nuevo." El diálogo sigue abierto y los botones se rehabilitan | Volver a tocar "Eliminar mi cuenta" (no hay un "Reintentar" aparte) | `PER/PerfilViewModel.kt:129-134` · `S:1474` |
| Al terminar | Se borran los datos locales y la sesión, la app vuelve a Login con la pila vacía y muestra el snackbar `perfil_eliminar_exito` = "Eliminamos tu cuenta y tus datos." | Ninguna | `feature/perfil/data/PerfilRepositoryImpl.kt:75-76` · `navigation/GlasserNavHost.kt:89-99` · `feature/auth/ui/LoginScreen.kt:52-56` · `S:1476` |

## Coach

El coach no tiene una pestaña Rutinas: la barra inferior tiene Tablero y Alumnos (`navigation/BarraDeNavegacionCoach.kt:10-14`). A Rutinas se entra desde el detalle del alumno, y la primera pantalla es la lista de días (`RutinaDiasScreen`, `navigation/GlasserNavHost.kt:258-268`).

### Tablero

| Estado | Cómo se ve | Acción | Archivo:línea |
|---|---|---|---|
| Cargando | Esqueleto de 4 tarjetas; TalkBack lee `engagement_tablero_cargando` = "Cargando el tablero" | Ninguna | `ENG/TableroScreen.kt:128-129` · `S:1396` |
| Vacío | `engagement_tablero_vacio_titulo` = "Todavía no tenés alumnos activos con consentimiento" / `engagement_tablero_vacio_cuerpo` = "Cuando un alumno acepte el uso de sus datos de salud, vas a ver acá cómo viene." | `engagement_tablero_vacio_boton` = "Ver alumnos" | `ENG/TableroScreen.kt:130, 224-248` · `S:1390-1392` |
| Sin conexión, con copia | Banner `engagement_tablero_sin_conexion_con_copia` = "Estás sin conexión. Mostrando los últimos datos." y "Actualizado hace…" | `engagement_reintentar` = "Reintentar" | `ENG/TableroScreen.kt:105-119` · `S:1393, 1278` |
| Sin conexión, sin copia | `engagement_tablero_sin_conexion_sin_copia` = "Sin conexión. No pudimos traer tu tablero." | "Reintentar" | `ENG/TableroScreen.kt:131-135` · `S:1394` |
| Error (con o sin copia) | Banner `engagement_tablero_error` = "No pudimos cargar el tablero. Probá de nuevo." | "Reintentar" | `ENG/TableroScreen.kt:121-123, 137-139` · `S:1395` |

### Alertas

| Estado | Cómo se ve | Acción | Archivo:línea |
|---|---|---|---|
| Cargando | Esqueleto de 3 tarjetas; TalkBack lee `engagement_alertas_cargando` = "Cargando las alertas" | Volver | `ENG/AlertasScreen.kt:144-145` · `S:1440` |
| Vacío | `engagement_alertas_vacio_titulo` = "No hay alertas de %1$s" / `engagement_alertas_vacio_cuerpo` = "Cuando haya algo para mirar, aparece acá." | Ninguna | `ENG/AlertasScreen.kt:174-179` · `S:1433-1434` |
| Sin conexión, con copia | Banner `engagement_alertas_sin_conexion_con_copia` = "Estás sin conexión. Mostrando los últimos datos." y `engagement_alertas_marcar_necesita_conexion` = "Para marcar una alerta como vista necesitás conexión." ("Marcar vista" deshabilitado) | "Reintentar" | `ENG/AlertasScreen.kt:124-136, 279-289` · `S:1431-1432` |
| Sin conexión, sin copia | `engagement_alertas_sin_conexion_sin_copia` = "Sin conexión. No pudimos traer las alertas." | "Reintentar" | `ENG/AlertasScreen.kt:147-151` · `S:1437` |
| Error | Banner `engagement_alertas_error` = "No pudimos cargar las alertas. Probá de nuevo." | "Reintentar" | `ENG/AlertasScreen.kt:137-139, 152-154` · `S:1436` |
| No encontrado | `engagement_coach_no_encontrado` = "No encontramos a este alumno." | `engagement_coach_volver` = "Volver" | `ENG/AlertasScreen.kt:156-160` · `S:1352-1353` |
| Marcando / marcada / error al marcar | `engagement_alertas_marcando` = "Marcando…" → snackbar `engagement_alertas_marcada` = "Alerta marcada como vista." o, en la tarjeta, `engagement_alertas_error_marcar` = "No pudimos marcar la alerta. Probá de nuevo." | "Marcar vista" de nuevo | `ENG/AlertasScreen.kt:65-74, 265-282` · `S:1427, 1430, 1438` |

### Alumnos

| Estado | Cómo se ve | Acción | Archivo:línea |
|---|---|---|---|
| Cargando | Spinner con `alumnos_listado_cargando` = "Cargando a tus alumnos…" (casi no se ve: se apaga con la primera respuesta de Room) | Ninguna | `ALU/ListadoAlumnosScreen.kt:96-112` · `S:109` |
| Vacío | `alumnos_listado_vacio_titulo` = "Todavía no tenés alumnos" / `alumnos_listado_vacio_cuerpo` = "Agregá a tu primer alumno para armarle la rutina y el plan." | `alumnos_listado_vacio_boton` = "agregar alumno" (en minúscula) y el "+" de la barra | `ALU/ListadoAlumnosScreen.kt:162-186` · `S:102-104` |
| Sin resultados de búsqueda | `alumnos_listado_sin_resultados` = "No encontramos a nadie con ese nombre o email." | Editar la búsqueda | `ALU/ListadoAlumnosScreen.kt:188-196` · `S:108` |
| Filtro de estado sin resultados | **No implementado**: con la búsqueda vacía y un filtro sin coincidencias se ve una lista vacía, sin mensaje | — | `ALU/ListadoAlumnosUiState.kt:31` · `ALU/ListadoAlumnosScreen.kt:198-203` |
| Sin conexión | Banner `alumnos_listado_sin_conexion` = "Estás sin conexión. Mostrando los últimos datos." | **Sin acción**: `onReintentarSincro` llega al contenido pero no se usa en el cuerpo | `ALU/ListadoAlumnosScreen.kt:118-126, 75` · `S:107` |
| Error | Banner `alumnos_listado_error` = "No pudimos cargar tus alumnos. Probá de nuevo." | **Sin botón**, aunque el texto dice "Probá de nuevo" | `ALU/ListadoAlumnosScreen.kt:121-124` · `S:105` |

### Rutinas (lista de días)

| Estado | Cómo se ve | Acción | Archivo:línea |
|---|---|---|---|
| Cargando | Spinner con `rutinas_cargando` = "Cargando la rutina…" | Volver | `RUT/RutinaDiasScreen.kt:188` · `S:556` |
| Vacío (alumno sin rutina) | `rutinas_sin_rutina_titulo` = "Sin rutina asignada" / `rutinas_sin_rutina_cuerpo` = "%1$s todavía no tiene rutina. Armá la primera." | `rutinas_sin_rutina_boton` = "Armá la rutina" | `RUT/RutinaDiasScreen.kt:298-303, 452-480` · `S:564-567` |
| Sin conexión al cargar | Banner `rutinas_carga_sin_conexion` = "Estás sin conexión. Conectate para armar la rutina de %1$s." | `rutinas_carga_reintentar` = "Reintentar" (recibe el foco) | `RUT/RutinaDiasScreen.kt:189-193, 378-394` · `S:558-560` |
| Error al cargar | Banner `rutinas_carga_error` = "No pudimos cargar la rutina. Probá de nuevo." | "Reintentar" | `RUT/RutinaDiasScreen.kt:380, 387-393` · `S:557` |
| Alumno no disponible | `rutinas_alumno_no_disponible_titulo` = "Este alumno ya no está disponible" | `rutinas_alumno_no_disponible_volver` = "Volver" | `RUT/RutinaDiasScreen.kt:194, 396-421` · `S:561-563` |
| Guardando | Spinner en "Guardar rutina" (TalkBack: `state_loading` = "Cargando"); se bloquean la edición y el atrás | Ninguna | `RUT/RutinaDiasScreen.kt:358-366` · `S:545, 6` |
| Sin conexión al guardar | Banner `rutinas_guardar_error_sin_conexion` = "Estás sin conexión. Conectate y guardá de nuevo: tu borrador sigue acá." | "Guardar rutina" de nuevo | `RUT/RutinaDiasScreen.kt:346, 351-354` · `S:551` |
| Error al guardar | Banner `rutinas_guardar_error_generico` = "No pudimos guardar la rutina. Probá de nuevo. Tu borrador sigue acá." (409: `rutinas_guardar_error_conflicto`) | "Guardar rutina" de nuevo | `RUT/RutinaDiasScreen.kt:347-348` · `S:552-553` |
| Guardada | Sin texto: vibración y vuelve al detalle del alumno | — | `RUT/RutinaDiasScreen.kt:91-96` |

## Huecos encontrados

Solo se listan, sin arreglarlos. Cada uno se puede verificar en el archivo y la línea de su tabla.

1. **Backend caído con el celular conectado** se informa como "sin conexión" en todas las pantallas. El mensaje le atribuye el problema a la red del usuario.
2. **Entrenar** no muestra sin conexión ni pendientes, aunque el UiState los tiene. Hoy sí los muestra.
3. **Nutrición con el plan ya descargado:** un refresco fallido no avisa nada y no hay forma de reintentar desde la pantalla.
4. **Progreso con 5xx al refrescar:** no muestra error y puede decir "Todo sincronizado".
5. **Alumnos:** los banners de sin conexión y de error no tienen botón, aunque el de error dice "Probá de nuevo" y el callback `onReintentarSincro` existe.
6. **Alumnos, filtro sin resultados:** lista vacía sin mensaje.
7. **Snackbars de error sin acción de reintento:** `nutricion_registrar_error`, `nutricion_snackbar_sin_conexion`, `progreso_borrar_error`, `progreso_borrar_sin_conexion`, `entrenamiento_logout_error`.
8. **Estados de guardado sin indicador** (solo se deshabilita el botón): "Empezá", "Finalizar entrenamiento", "Comí lo asignado" y cerrar sesión en Perfil.
9. **Eliminar la cuenta:** el aviso de sin conexión del diálogo se calcula al abrirlo y no se actualiza; no hay tope de tiempo propio.
10. **Resumen y Sesión vacíos:** con 0 series se ven ceros, sin un mensaje que lo explique.
