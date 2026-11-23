# Glasser — Decisiones

Registro de las decisiones técnicas y de producto que no están en la preentrega o que la corrigen. Una decisión **abierta** no se implementa hasta que el equipo la cierra.

Formato: `D-NN — Título` · Estado · Decisión o propuesta · Motivo.

## Abiertas

**D-01 — Chat coach↔alumno**
- Estado: ABIERTA.
- Problema: la preentrega lo describe como funcionalidad (§5.1 y §5.2) y a la vez lo deja fuera de alcance (§8.2).
- Propuesta: dejarlo **fuera del MVP** y corregir §5 en la entrega final.
- Motivo: requiere tiempo real, moderación y notificaciones; §8.2 ya lo justifica.

**D-03 — Sección 14.3 faltante**
- Estado: ABIERTA.
- Problema: la preentrega referencia la §14.3 (el mecanismo de la cola), pero el documento salta de §14.2 a §14.4.
- Propuesta: renumerar o completar la sección en la entrega final.

**D-05 — Notificaciones push**
- Estado: DIFERIDA (2026-11-03): queda fuera del MVP.
- Problema: el RF-04 pide notificar al coach cuando aparece una alerta nueva, y eso requiere un servicio de push. La preentrega no lo nombra.
- Decisión (cierre, parte 16): el MVP no tiene push. La alerta se ve cuando el coach abre el tablero (D-158 y D-159) y la última línea del RF-04 queda sin cumplir, documentada como pendiente conocido. Se retoma cuando la app esté alojada en la nube, con la propuesta original: Firebase Cloud Messaging (FCM), un job en el backend que genere las alertas (`alerta_inactividad.notificada_en` ya está reservada) y el token del dispositivo del coach.

**D-20 — Pendientes de auth (fuera de la parte 4)**
- Estado: ABIERTA.
- Actualización (parte 16a, D-182): el rate limiting quedó resuelto (login, registro-coach y refresh por IP; escrituras autenticadas y consulta por código de barras por usuario). Después (D-185): el login también cuenta por cuenta, las IPv6 por /64 y los proxies de confianza aceptan CIDR. Siguen pendientes: HTTPS obligatorio en el proxy o la plataforma (el backend no termina TLS); recuperación de contraseña; y el límite es por instancia, no distribuido (con varias réplicas, cada una cuenta aparte; para compartirlo haría falta Redis u otro almacén).
- Pendientes originales: HTTPS obligatorio en el despliegue (el backend no termina TLS; lo hace el proxy o la plataforma); recuperación de contraseña; rate limiting en `/api/auth/**`, incluido `registro-coach` (hoy un atacante puede probar contraseñas sin límite). El logout se resolvió en la parte 5 (D-23).
- Riesgo aceptado: `POST /api/auth/registro-coach` responde `409 EMAIL_EN_USO` para un email ya registrado y no calcula BCrypt en ese camino, así que es más rápido que un `201`. Sin rate limiting, eso permite armar una lista de coaches registrados probando emails. No hay forma de evitarlo sin enviar un email de confirmación en todos los casos (fuera del MVP). Lo acota el rate limiting pendiente.
- Propuesta: rate limiting antes de la parte 16 (revisión de seguridad), cubriendo explícitamente `registro-coach` y `login`; recuperación de contraseña cuando se defina el envío de emails.
- Sumado en la parte 7b: el rate limiting también tiene que cubrir las escrituras autenticadas, empezando por `PUT /api/alumnos/{alumnoId}/rutina` (cada llamada agrega hasta 148 filas y no hay tope de versiones). El tamaño de cada request ya está acotado (D-43).
- Sumado en la parte 9: el rate limiting también tiene que cubrir los `POST` de entrenamientos (`POST /api/alumno/entrenamientos`, `.../series` y `.../finalizar`): cada uno escribe filas con ids que elige el cliente. Mientras tanto, D-44 acota las filas por cuenta (20 sesiones cada 24 horas de inicio, 200 series por sesión y fechas desde 2020), pero no la frecuencia de los pedidos.
- Sumado en la parte 11a: el rate limiting también tiene que cubrir `POST /api/alimentos` (cada llamada escribe un alimento y una porción, y no hay tope por usuario) y `GET /api/alimentos/codigo-barras/{codigo}` (un código desconocido dispara una consulta saliente a Open Food Facts y, si lo conoce, una escritura). Mientras tanto, el servidor espera como máximo `OPEN_FOOD_FACTS_TIMEOUT_MS` (3 segundos) por consulta y guarda cada código una sola vez.
- Sumado en la parte 11b: el rate limiting también tiene que cubrir `PUT /api/alumnos/{alumnoId}/plan-alimentacion` (cada llamada agrega hasta 1.120 alimentos planificados más sus comidas y días, y no hay tope de versiones). El tamaño de cada request ya está acotado (D-43, ver D-56) y el lock del plan serializa los guardados de un mismo alumno (3 s de espera máxima).
- Sumado en la parte 12: el rate limiting también tiene que cubrir `POST /api/alumno/registros-comida` (cada llamada escribe un registro y hasta 20 alimentos consumidos con un id que elige el cliente). Mientras tanto, D-101 acota las filas por fecha (16 registros por alumno y fecha, 20 alimentos por registro, fechas hasta 90 días atrás y un día adelante), pero no la frecuencia de los pedidos ni la cantidad de fechas distintas.
- Sumado en la parte 13a: el rate limiting también tiene que cubrir `PUT /api/alumno/registros-peso/{fecha}` y `PUT /api/alumno/fotos-progreso/{id}` (la foto cuesta decodificar y re-codificar hasta 16 megapíxeles, y escribe un archivo de hasta 5 MB). Mientras tanto, D-116 acota las fotos (100 por alumno, tope blando), los pesos son uno por alumno y fecha, y las fechas del peso van de hoy a 7 días atrás (D-115).

## Cerradas

**D-125 — Escáner: CameraX y ML Kit incluido en la app, cámara opcional (parte 12b)**
- Estado: CERRADA (2026-10-31).
- Decisión: CameraX 1.6.2 (`camera-core`, `camera2`, `lifecycle`, `view`) para la vista previa y el análisis de cuadros, y ML Kit
  `barcode-scanning` 17.3.0 **incluido en la app** (bundled) y no `play-services-mlkit-barcode-scanning`. Versiones estables con más de
  dos semanas de publicadas. Formatos: EAN-13, EAN-8, UPC-A y UPC-E (spec 6.7).
- Motivo: la versión bundled pesa unos 2,4 MB por arquitectura contra unos 200 KB de la de Play services, pero lee desde el primer uso
  sin red y sin Google Play services. La app es offline first y el escáner resuelve sin red los códigos que el celular ya conoce
  (spec 0.3): una descarga del modelo en el primer uso dejaría al alumno sin escáner justo cuando no tiene señal, y el emulador y los
  equipos sin servicios de Google no lo tendrían. El costo de tamaño es aceptable para una app de este alcance.
- Manifiesto: permiso `CAMERA` y `uses-feature` de cámara y autofoco con `required="false"`: el escáner tiene un camino completo sin
  cámara (escribir el código o cargar el alimento a mano, spec 6.9), así que la app se instala igual en equipos sin ella.
- La cámara vive en un único archivo (`CamaraDeEscaneo`) y `EscanerContent` la recibe como un parámetro composable: los tests de UI
  ponen un reemplazo y no tocan hardware. Al salir de la pantalla se desenlaza la cámara (apaga la linterna), se cierra el lector y
  el hilo de análisis. Sin sonido; la lectura se confirma con háptica. Los códigos leídos y el texto buscado no se loguean.

**D-126 — Pantallas de Nutrición del alumno: decisiones de la spec (parte 12b)**
- Estado: CERRADA (2026-10-31).
- Nutrición es la tercera pestaña de la barra inferior (Hoy, Entrenar, Nutrición) y Hoy suma una tarjeta de acceso directo; la barra
  se oculta en Registrar comida, Búsqueda, Escáner y Carga manual.
- La modalidad se deduce y no se elige: sin cambios es el plan completo, otras cantidades o menos alimentos es EDITADO y cualquier
  alimento que no es de la comida es REEMPLAZADO (misma regla que el backend, D-101); solo "Libre" es una elección.
- "Comí lo asignado" no pide confirmación y ofrece "Deshacer" 10 s; la comparativa usa tres barras separadas (con `color` opcional en
  `GlassProgressBar`) en lugar de la barra de tres segmentos.
- "Libre" es un texto de hasta 200 caracteres dentro de una comida del plan; no suma macros (regla 5).
- Búsqueda: lo local primero. Los resultados salen de Room al escribir y la red solo suma, tras 300 ms sin teclear y con un tope de
  5 s; sin red lo dice al instante. "De tu plan" y "Usados antes" se ven sin escribir y sin red.
- Escáner sin sonido y con salida manual completa. Alimento manual solo con red hasta resolver la pregunta 3 de la spec 11
  (`POST /api/alimentos` no es idempotente).

**D-127 — Elegir un alimento y volver a Registrar comida (parte 12b)**
- Estado: CERRADA (2026-10-31).
- Búsqueda, Escáner y Carga manual no devuelven un resultado por la pila: llaman a `RegistrarComidaViewModel.onAlimentoElegido` (que
  sigue vivo debajo) y vuelven a Registrar comida, que es la dueña de la comida en edición y muestra el `Snackbar`. La ruta lleva solo
  la clave del alimento que se cambia (`reemplazaClave`), no el alimento.
- El alimento elegido arranca con la porción base: hereda la cantidad del que reemplaza si están en la misma unidad (gramos o
  porciones); si no, 100 g o 1 porción. `AlimentoEnEdicion.deAlimento` lo arma sobre la misma estructura que un alimento del plan.
- Un alimento no puede estar dos veces en una comida (el backend lo rechaza, D-101): elegir uno que ya está avisa "Ya tenés {A} en
  esta comida." y no cambia nada.
- Carga manual: el error de cada campo se ve al dejarlo o al intentar guardar, y el primer campo con error toma el foco. "Guardar
  alimento" se habilita con nombre y los cuatro valores escritos; un campo vacío nunca vale 0. Con un código ya cargado se ofrece
  "Usar el que ya cargaste", que elige el alimento existente.
- Escáner: pedir el permiso va precedido de una explicación; si se niega, se ofrece escribir el código, cargar a mano y abrir los
  ajustes. El estado "no volver a preguntar" no se recuerda entre aperturas: el sistema responde "denegado" al instante al pedirlo.
- El campo de búsqueda usa la acción `Done` del teclado en lugar de `Search`: los resultados se actualizan al escribir y
  `GlassTextField` solo conecta esa acción.

**D-124 — Macros de la porción en el plan local (Room v9), sugeridos de la búsqueda, carga manual en línea y rechazadas por comida (parte 12b, datos)**
- Estado: CERRADA (2026-10-31).
- Macros de la porción (D-106): `AlimentoPlanificadoDto.macrosPorcion` se lee con `null` por defecto (un backend anterior no
  lo manda) y se guarda en `alimento_planificado` (4 columnas nullable en centésimas, migración `DE_8_A_9` con `ALTER TABLE`,
  sin recrear la tabla) y en la copia de la comida de cada registro (campos con `null` por defecto, así se leen las copias
  viejas). No se llenan `alimento` ni `porcion_alimento` con lo del plan, como proponía D-102: el plan no trae la fuente, el
  código ni la porción base, y un MANUAL del coach aparecería en la búsqueda del alumno y en otras comidas, donde el backend
  lo rechaza (solo acepta un alimento que el alumno no ve dentro de su propia comida, D-101). La regla es
  `macrosDeLaPorcion` (dominio): la porción guardada de ese alimento o, si no está, la del plan para ese mismo alimento y
  porción **en esa comida**. La usan la validación de `registrar` y el cálculo del consumido al leer, que sale de la copia
  aunque el plan cambie de versión.
- "De tu plan" y "Usados antes" (spec 5.3): consultas locales de hasta 10, acotadas por `alumnoId` y solo sobre alimentos
  guardados (con todas sus porciones). "De tu plan" son los guardados que están en el plan vigente, por nombre; "Usados antes",
  los guardados que aparecen en un alimento consumido, por el último registro que los usó. Un alimento del plan que el celular
  nunca buscó no aparece en "De tu plan": no se sabe si el alumno lo ve en su catálogo. Para listarlos todos hace falta que el
  backend mande la fuente (o si es visible para el alumno) en `AlimentoPlanificadoResponse`.
- Carga manual (`AlimentoRepository.crear`, spec 7): en línea, porque `POST /api/alimentos` no es idempotente (spec 11.3).
  Sin red falla al instante. Valida antes con los límites de `CrearAlimentoRequest` (nombre de 1 a 150 y marca hasta 100 sin
  los espacios de las puntas y sin caracteres de control ni de formato, código de 8 a 14 dígitos, valores de 0 a 10.000) y
  manda una sola porción "100 g" de 100 g con los valores de la etiqueta. El `400` `VALIDACION` sin detalles por campo con un
  código pedido es `CodigoYaCargado` (el resto de las validaciones del backend traen detalles). Lo creado se guarda con el
  alumno en la clave (D-104), solo si la sesión no cambió y si la respuesta es MANUAL y con el código pedido.
- Estado de envío por comida (spec 0.8): `RegistroDeComida.envio` y `creadoEn` ya alcanzan para " · Sin enviar" (el
  antirrebote de 5 s después de la ventana de deshacer es de la pantalla) y " · No se pudo enviar". Se suma
  `RegistroComidaRepository.observarRechazadas()`, que cuenta los registros de cualquier fecha con una fila en `ERROR`
  (mismo criterio que el estado por registro), para el aviso de Nutrición sin depender del dominio del entrenamiento.

**D-102 — Copia local del plan de alimentación y macros en centésimas (Room v8, parte 12a)**
- Estado: CERRADA (2026-10-30).
- Tablas (migración `DE_7_A_8`, que solo agrega tablas): `plan_alimentacion` (una por alumno: `versionId`, `numero`,
  `fechaInicioMillis`) → `dia_plan` (`diaSemana` y los 4 totales del backend) → `comida_planificada` (`nombre`, `orden` =
  posición en la respuesta) → `alimento_planificado` (`alimentoId`, nombre, marca, `porcionId`, descripción y gramos de
  la porción, `cantidad` y los 4 macros que trae la respuesta). Claves foráneas sin cascada (D-38). Cada descarga reemplaza
  la copia entera en una transacción (ids por versión, D-71); `204` la deja vacía y `404` la borra (como D-40/D-41). La
  descarga la dispara la pantalla, como la rutina (`sincronizar()`, igual que `RutinaAlumnoRepositoryImpl`).
- Decimales: cantidades, gramos, kcal y macros en **centésimas `Long`** en Room, en el dominio y en el JSON
  (`CentesimasSerializer`, `BigDecimal` exacto, nunca `Double`). La réplica de `CalculoDeMacros`
  (`round(cantidad × macro / 100)` HALF_UP con `multiplyExact`) da los mismos resultados que el backend (test con los
  ejemplos de `PlanAlimentacionServiceTests`).
- Regla 5 y el plan: `AlimentoPlanificadoResponse` trae `macros` = `cantidad × porción` ya redondeado, **no** los macros
  de la porción, y derivarlos dividiendo por la cantidad pierde precisión (con cantidad < 1 hay más de una porción
  posible). Se decide: (1) los macros de una porción solo se guardan en `porcion_alimento` (D-104), que llena una
  búsqueda o un escaneo con valores exactos; (2) el `macros` del alimento planificado se guarda como **copia del valor
  derivado que calculó el backend** (igual que los totales del día, que el backend persiste, D-73) y se usa solo como
  lo asignado; nunca se multiplica ni se toma como macros de la porción. Lo consumido de un PLAN_COMPLETO es la suma de
  esas copias (D-101: lo consumido es lo planificado).
- Consecuencia y pendiente del backend: un EDITADO que cambia la cantidad o la porción de un alimento del plan necesita
  la porción guardada en el celular (`ErrorDeRegistroComida.AlimentoNoDisponible` si falta). Un alimento MANUAL del coach
  no aparece en la búsqueda del alumno (D-52), así que hoy no hay forma de obtener su porción. Se propone sumar al
  backend los macros de la porción en `AlimentoPlanificadoResponse` (o el `AlimentoResponse` entero); con eso la descarga
  del plan llenaría `porcion_alimento` sin cambiar el modelo local.

**D-103 — Registro de comidas offline: tabla local, cola `COMIDA_REGISTRADA`, deshacer y validaciones (parte 12a)**
- Estado: CERRADA (2026-10-30).
- Tablas: `registro_comida` (`id` UUID v4 del dispositivo, `alumnoId`, `comidaPlanificadaId`, `versionId` con que se
  registró (regla 4), `fecha` ISO local, `modalidad`, `descripcion` solo en LIBRE, `copiaComida`, `creadoEnMillis`;
  índice único `(alumnoId, comidaPlanificadaId, fecha)` como el `UNIQUE` del backend) y `alimento_consumido` (`registroId`,
  `orden`, alimento, porción y cantidad), con clave foránea al registro sin cascada (D-38, D-76). No referencia a la tabla
  `alimento`: un alimento igual al planificado se calcula con la copia y puede no estar guardado.
- `copiaComida` (JSON, `CopiaComidaConverter`, como `copiaDia` de D-76): nombre, orden y alimentos planificados con lo
  asignado, tal como estaban al registrar. La copia del plan se reemplaza con cada versión nueva, y sin la foto un
  registro de la versión anterior perdería su asignado y su consumido. Los macros no se guardan (regla 5): se calculan al
  leer. EDITADO y REEMPLAZADO: un alimento igual a uno planificado (mismo alimento, porción y cantidad) vale lo de la copia;
  el resto, `cantidad × porción` guardada. LIBRE: `null`.
- Escritura (`RegistroComidaRepository.registrar`): validación pura antes de abrir la transacción (contenido por
  modalidad, descripción de 1 a 300 sin caracteres de control ni de formato, 1 a 20 alimentos sin repetir, cantidad de
  0,01 a 9999,99, fecha entre hoy − 90 y hoy + 1 en la zona del celular); dentro de una transacción que vuelve a leer la
  sesión, las reglas que dependen del plan y de lo guardado (comida del plan del alumno, día de la semana de la fecha,
  comida ya registrada ese día, tope de 16 por fecha, reglas de EDITADO y REEMPLAZADO del backend y porciones guardadas),
  la fila de la cola y después el registro. Errores tipados `ErrorDeRegistroComida`, sin textos. Validar en el cliente
  evita filas que el backend rechazaría con `400` y que quedarían en ERROR sin acción posible.
- Cola: tipo `COMIDA_REGISTRADA`, entidad `COMIDA`, `entidadId` = id del registro, payload cifrado (D-74) = cuerpo exacto
  de `RegistrarComidaRequest` (`null` explícitos, cantidad con 2 decimales). Se encola retenida
  (`elegibleDesde = creadoEn + 11 s`, D-77) y, al terminar la transacción, se llama a `sincronizarAhora()`; el worker la
  difiere con `sync-diferido` mientras siga retenida, igual que una serie. `ManejadorComidaRegistrada` (`@IntoSet` en
  `NutricionDataModule`) no redefine `yaAplicada`: 201 y 200 son 2xx; `409 COMIDA_YA_REGISTRADA` y
  `LIMITE_DE_REGISTROS_DE_COMIDA` son rechazos (ERROR); `409 CONFLICTO_CONCURRENCIA`, 401, 408, 429 y 5xx se reintentan.
  `ProcesadorOutbox.clasificarHttp` ya lo hacía: no se cambió, solo se agregó el test con estos códigos.
- Deshacer (`deshacer(id)`): una transacción que busca el registro del alumno, corre `ColaDeSalida.quitarRetenida` y,
  solo si borró la fila, borra los alimentos consumidos y el registro. Si no, `NoSePuedeDeshacer` sin tocar nada.

**D-104 — Alimentos guardados por alumno, búsqueda local primero y limpieza parcial al cerrar sesión (parte 12a)**
- Estado: CERRADA (2026-10-30).
- Tablas: `alimento` y `porcion_alimento` con **`alumnoId` en la clave primaria** (`(alumnoId, id)`, la porción con
  clave foránea compuesta a su alimento). Un MANUAL es privado de quien lo cargó (D-52) y los registros pendientes de una
  cuenta sobreviven al logout: con la clave por alumno, la copia de una cuenta nunca aparece en la búsqueda de otra del
  mismo celular. Se escriben con `@Upsert` (un `REPLACE` borraría el alimento y rompería la clave de sus porciones); las
  porciones no cambian en el backend (D-73), así que nunca se borran durante la sesión. `fuente` se guarda como la manda
  el backend y el dominio la reduce a `GLOBAL` | `MANUAL`.
- Búsqueda: `buscar(texto)` lee de Room al instante (`instr` sobre nombre y marca normalizados como el backend); la red
  solo suma: `buscarEnLinea(texto, pagina)` (50 por página, `hayMas`) y `porCodigoDeBarras` guardan lo que traen y
  `buscar` lo emite. Sin red (`Conectividad`) fallan al instante con `ErrorDeAlimento.SinConexion`, sin esperar timeouts;
  un `404` del código es `NoEncontrado` y un código que no tiene de 8 a 14 dígitos, `CodigoInvalido` sin consultar. El tope
  de 5 s y el antirrebote de 300 ms (spec 5.6) son de la pantalla.
- Logout (`DatosLocalesDeUsuarioRoom`, misma transacción): el plan se borra entero. Se borran los registros de comida sin
  ninguna fila en la cola (ya enviados) con sus alimentos consumidos, y se conservan los que tienen fila en cualquier
  estado (pendiente, retenida o ERROR), como D-76. Después se borran las porciones y alimentos guardados que ningún
  registro restante usa (también los MANUAL) y se conservan, con todas sus porciones, los que sí, para calcular sus macros
  cuando esa cuenta vuelva. Las tablas nuevas están clasificadas en `DatosLocalesDeUsuarioTest`.
- Riesgo aceptado (el de D-76): los registros con fila en la cola, la copia de su comida y los alimentos que usan quedan
  en Room sin cifrar después del logout, hasta que esa cuenta vuelva y se envíen. Son datos de alimentación (no
  restricciones de salud), y la descripción de una comida LIBRE es texto libre del alumno.
  Tampoco hay plazo para descartar las filas en ERROR (revisión de seguridad, BAJO): se asume igual que las series. Un
  registro ya enviado se borra en el logout y no se vuelve a bajar, así que registrar otra vez la misma comida tras
  reiniciar sesión recibe `409` `COMIDA_YA_REGISTRADA` y queda en ERROR; la 12b tiene que mostrar ese rechazo con un
  mensaje propio, o bajar los registros del día al sincronizar.

**D-105 — Estado de envío con comidas (parte 12a)**
- Estado: CERRADA (2026-10-30).
- `OperacionEnCola` suma `COMIDA` (las filas `COMIDA_REGISTRADA`) y `EstadoDeEnvio` suma `comidasSinEnviar` y
  `comidasRechazadas` (con 0 por defecto, así las pantallas existentes no cambian). Una comida pendiente también enciende
  `hayOtrasOperacionesSinEnviar`, de modo que Hoy sigue diciendo "Hay datos sin enviar" con los mismos textos; cambiar la
  unidad a "registros" (spec de nutrición 0.8 y 11.5) queda para la 12b. El estado por registro
  (`EstadoDeEnvioDeRegistro`: enviado, pendiente o rechazado) sale de la misma subconsulta a la cola que las series (D-76).

**D-96 — Reemplazar o sumar ejercicios en la sesión: tabla `ejercicio_de_sesion` (Room v7) y reglas (parte 10d-1, D-37)**
- Estado: CERRADA (2026-10-27). Decisiones del usuario: reemplazar solo un ejercicio con 0 series; el reemplazo
  hereda series, descanso y rango del planificado; el extra no tiene objetivo de series, descansa 90 s y no tiene
  carga sugerida. El backend no cambia: la serie ya acepta `ejercicioId` del catálogo y `ejercicioRutinaId` del
  planificado o `null` (D-44).
- Tabla (migración `DE_6_A_7`, que solo la crea vacía): una fila por ejercicio que el alumno cambió o sumó en una
  sesión. `id` (UUID v4), `entrenamientoId` (clave foránea sin cascada, como D-76), `alumnoId`, `ejercicioId`,
  `nombre` y `grupoMuscular` copiados del catálogo (sin clave foránea a `ejercicio`, que se reemplaza entero en
  cada descarga, D-46), `ejercicioRutinaId` (el planificado que reemplaza, o `null` en un extra), `orden`,
  `seriesObjetivo` (las del planificado en un reemplazo, `null` en un extra) y `descansoSegundos`. Índice único
  `(entrenamientoId, ejercicioRutinaId)`: un reemplazo por planificado; SQLite no compara los `NULL`, así que
  admite varios extras. Los planificados sin cambios no tienen fila: salen de la copia del día, que no se toca.
- Vive solo en el celular y **no pasa por la cola**: reemplazar o sumar no tiene nada que enviar. Lo que llega al
  backend son las series, cada una con el ejercicio que se hizo (`ejercicioId`) y el planificado que ocupa
  (`ejercicioRutinaId`, `null` en un extra). Un reemplazo o un extra sin series no queda en el backend. La rutina
  guardada (`ejercicio_rutina_vigente`) y la copia del día nunca cambian (regla 4).
- Dominio (`EjercicioEnSesion.kt`, Kotlin puro): `EjercicioEnSesion` cubre planificados, reemplazos y extras.
  Su `id` es el `ejercicioRutinaId` del planificado (también para su reemplazo, así reemplazar no cambia la
  referencia ni la navegación) o el UUID de la fila en un extra. `ejerciciosDeLaSesion(copia, cambios)` arma la
  lista: los del día en su orden con su reemplazo, y después los extras por `orden`. El reemplazo toma de su fila
  las series y el descanso, del planificado el rango y `pideRir`, y no hereda la carga sugerida ni la nota (eran
  para otro ejercicio); guarda `reemplazaA` con el nombre del planificado. El extra no tiene `objetivo`, ni carga,
  ni nota, ni pide RIR. `SesionDeEntrenamiento.ejercicios` pasa a ser esta lista.
- Series de un extra: no llevan `ejercicioRutinaId` y se reconocen por el ejercicio del catálogo
  (`EjercicioEnSesion.incluye`), así que **un ejercicio del catálogo no se repite en la sesión**: no se puede sumar
  como extra uno que ya está (planificado, reemplazo u otro extra), ni reemplazar por uno que ya está
  (`EjercicioYaEnLaSesion`). Es la misma información que tiene el backend, que tampoco distingue dos extras del
  mismo ejercicio. Para hacer más series de un planificado está la serie extra de su tarjeta (spec 5.6).
- Reemplazar (`EntrenamientoRepository.reemplazarEjercicio`): solo un planificado de la copia del día
  (`EjercicioFueraDelDia`; un extra no se reemplaza) y sin series (`EjercicioConSeries`, que garantiza que todas
  sus series sean del mismo ejercicio). Elegir el ejercicio que planificó el coach borra el reemplazo; reemplazar
  otra vez deja una sola fila. El ejercicio tiene que estar en el catálogo guardado (`EjercicioNoEncontrado`).
  `agregarEjercicio` suma el extra después de los del día y de los extras anteriores y devuelve su id.
- Progreso (`ProgresoDeSesion`): un extra no suma a lo planificado ni a lo que falta y nunca es el ejercicio
  actual. `siguienteTras(id)` tras una serie de un extra devuelve su serie siguiente sin total (`de = null`),
  porque no tiene objetivo que lo dé por terminado. `descansoTrasSerie` recibe la serie y no hay cronómetro solo
  si no queda una serie siguiente: un extra siempre descansa lo suyo, aunque el día esté completo.
  `ValoresIniciales.repeticiones` puede ser `null` (extra sin historial: no tiene rango).
- Aislamiento (regla 3): las consultas filtran por el `alumnoId` de la sesión; el repositorio vuelve a leer la
  sesión dentro de la transacción, como en el resto de las escrituras.
- Logout (D-57, D-76): `ejercicio_de_sesion` se suma a `TABLAS_QUE_SE_LIMPIAN_EN_PARTE` con la misma regla que las
  sesiones: se borran las filas de las sesiones finalizadas que se borran (entre las series y las sesiones, por la
  clave foránea) y se conservan las de la sesión en curso y las de sesiones con filas en la cola. El riesgo
  aceptado de D-76 se extiende a estas filas (nombre y grupo de ejercicios, sin datos de salud).
- Pantallas: en esta parte los ViewModels se adaptaron al nuevo dominio sin cambiar ninguna pantalla. Sesión ya
  muestra el nombre del reemplazo (la lista sale de la sesión), pero todavía no dibuja las tarjetas de los extras,
  y Registrar serie y el Cronómetro no abren un extra (no tiene `objetivo` ni "de {n}"): no hay forma de crear uno
  desde la app hasta que `android-ui` sume la pantalla en la 10d-2.

**D-97 — El catálogo de ejercicios del alumno se descarga en segundo plano al abrir Hoy (parte 10d-1)**
- Estado: CERRADA (2026-10-27).
- `InicioAlumnoViewModel` llama a `EjercicioRepository.sincronizar()` (feature/rutinas) al crearse, en una
  corrutina aparte de la de la rutina: no cambia el estado de Hoy, no tiene tope ni indicador y su resultado se
  ignora. El backend ya permite `GET /api/grupos-musculares` y `GET /api/ejercicios` al alumno.
- Sin red falla y el catálogo que ya estaba en Room sigue sirviendo para buscar (D-46): reemplazar y sumar toman
  el nombre y el grupo de esa copia, así que funcionan sin conexión. Si el catálogo nunca se descargó, falla con
  `EjercicioNoEncontrado`. El catálogo es público y sobrevive al logout (D-57).
- Se descarga una vez por apertura del grafo del alumno, no en cada "Reintentar": el catálogo cambia poco y cada
  descarga recorre todas sus páginas.

**D-98 — Reemplazar o sumar ejercicios en la sesión: las pantallas y sus reglas de UX (parte 10d-2, D-37, D-96)**
- Estado: CERRADA (2026-10-28). Confirma como decisiones los siete puntos de `docs/diseno/entrenamiento.md` §13.15 y
  registra lo que la implementación resolvió.
- Confirmadas de la spec: (1) el reemplazo no hereda nota ni carga sugerida pero sí `pideRir`, y el extra no pide RIR;
  (2) un extra existe recién con su primera serie y un reemplazo con 0 series queda guardado en la sesión sin
  enviarse; (3) al cambiar, el chip de grupo viene con el del ejercicio que se cambia; (4) si falla escribir el
  reemplazo, `Snackbar` "No pudimos cambiar el ejercicio. Probá de nuevo." sin acción y el selector sigue abierto;
  (5) toda serie de un extra abre el Cronómetro con sus 90 s; (6) cambiar y registrar la primera serie son 4 toques en
  dos tareas, porque elegir al cambiar vuelve a Sesión; (7) el selector del alumno no muestra banner de sin conexión.
- **El extra se crea al guardar su primera serie, no al elegirlo.** Elegir un ejercicio al sumar abre
  `AlumnoRegistrarExtra(entrenamientoId, ejercicioId)` con el id del catálogo; `RegistrarSerieViewModel` toma el
  nombre y la última vez del catálogo en Room y recién al guardar crea el extra con su primera serie en una sola
  operación (`registrarSerieDeExtraNuevo`, D-100). Salir sin guardar no deja nada.
- **"Ya está en tu entrenamiento"** cuenta planificados, reemplazos y extras, en los dos modos. Un extra sin series ya
  no existe en la base (D-100: se borra al deshacer su única serie), así que no hace falta tratarlo aparte: lo que
  devuelve la sesión es lo que cuenta.
- **"Siguiente" del descanso (13.5).** `ProgresoDeSesion.siguienteTras` devuelve la serie siguiente del propio extra
  aunque falten planificados, y la spec pide el primer planificado incompleto. La regla de la spec vive en
  `siguienteDelDescanso` (`ui/SiguienteDelDescanso.kt`), que usan el Cronómetro y la tarjeta de Sesión; con un extra y
  nada pendiente, `SiguienteSerie.de` es `null` y el Cronómetro ofrece "Registrar serie {k} (extra)" o finalizar.
- Resumen cuenta reemplazos y extras con al menos una serie; Hoy pasa de "Hiciste {a} de {b} series" a "Hiciste {a}
  series" cuando `a > b`.
- Registrar serie: las repeticiones vacías dejaron de ser un error y pasaron a ser una ayuda ("Cargá las repeticiones
  para guardar."), porque un extra sin historial arranca con peso y repeticiones vacíos; fuera de 1 a 100 sigue siendo
  error y guardar sigue deshabilitado mientras falten.
- Pendiente para `android-data-sync` (sin tocar en esta parte): (a) y (b) quedaron resueltos en D-100 (el extra se
  crea y se borra junto con sus series; una serie por encima del objetivo con el día completo abre Cronómetro);
  (c) un `EjercicioRepository.ejercicio(id)` evitaría recorrer el catálogo para buscar el nombre del extra nuevo.

**D-99 — Selector de ejercicios del alumno: propio, atado a la sesión y sin esperar la red (parte 10d-2, D-46, D-97)**
- Estado: CERRADA (2026-10-28).
- No se reutiliza `SelectorEjerciciosScreen` del coach: su ViewModel vive en el grafo del constructor, sincroniza el
  catálogo al abrir, muestra banners de sin conexión y habla de "día". El del alumno
  (`SelectorDeEjercicioScreen`/`SelectorDeEjercicioViewModel`, en `feature/entrenamiento/ui`) copia su patrón (búsqueda
  sin acentos contra Room con 300 ms de espera, chips de selección única, anuncio de cantidad) con sus textos
  `entrenamiento_selector_*`.
- El ViewModel está atado a la entrada de Sesión del grafo, como `SesionViewModel`: el texto y el grupo de "Agregar un
  ejercicio" se recuerdan entre aperturas mientras dure la visita a la sesión y cada "Cambiar ejercicio" parte del
  grupo del original (se resuelve por nombre contra los grupos del catálogo). Se abre con `abrir(modo)`.
- Lee solo de Room. Con copia local no descarga nada; sin ella intenta `EjercicioRepository.sincronizar()` con un tope
  de 10 s, que se toma como sin conexión. "Reintentar" sin red avisa al instante con un `Snackbar` (consulta puntual a
  `Conectividad`, D-64) y con red descarga; mientras tanto el mensaje sigue a la vista y el botón pasa a cargando.
- El cambio del ejercicio se avisa a Sesión con `SesionViewModel.onEjercicioCambiado`, que lleva la lista a la
  tarjeta, le da el foco y anuncia "Cambiaste X por Y." una sola vez.
- Mantiene la pantalla encendida, como Sesión y Registrar serie: se elige en medio del entrenamiento (la spec 13.2
  no lo decía).
- `GlassTextButton` suma un `icon` opcional y decorativo (lo usa "Agregar un ejercicio" con `ic_plus`).

**D-100 — Un extra existe solo con series: se crea con su primera serie y se va con la última (parte 10d-2, D-96, D-98)**
- Estado: CERRADA (2026-10-28). Resuelve el pendiente de D-98 y reemplaza su punto "son dos escrituras separadas".
- `EntrenamientoRepository.agregarEjercicio` se reemplaza por `registrarSerieDeExtraNuevo(entrenamientoId, ejercicioId,
  peso, repeticiones, rir)`: en una sola transacción crea la fila del extra (UUID v4) y registra su primera serie
  (UUID v4, fila de la cola en la misma transacción, mismos chequeos que `registrarSerie` y que sumar un extra). Si
  algo falla no queda nada, así que el reintento de Registrar serie vuelve a pedir la operación entera y desaparece el
  caso "reutilizar el extra ya creado". No queda ningún llamador que cree un extra sin serie.
- `deshacerSerie` de la última serie de un extra borra su fila en la misma transacción
  (`EntrenamientoDao.borrarExtraSinSeries`, un solo `DELETE … NOT EXISTS`). Un reemplazo con 0 series se conserva (D-98).
- `reemplazarEjercicio` y `registrarSerieDeExtraNuevo` descartan un extra sin series del mismo ejercicio antes de
  chequear `EjercicioYaEnLaSesion`: cubre filas que hayan quedado de versiones anteriores. El esquema no cambia.
- Cronómetro (spec 13.5): `ProgresoDeSesion.siguienteTras`, si no queda nada pendiente y el ejercicio ya pasó su objetivo,
  devuelve su serie siguiente con `de = null`, como un extra; así una serie por encima del objetivo de un planificado
  descansa lo suyo aunque el día esté completo. Siguen sin cronómetro el descanso de 0 s y la serie que cumple el último
  objetivo pendiente.
- `EjercicioRepository.ejercicio(id)` lee un ejercicio del catálogo en Room; Registrar serie lo usa para el nombre del
  extra nuevo en vez de recorrer `buscar("")`.

**D-82 — Cronómetro de descanso: fin absoluto en Room, alarma del sistema y notificación, sin foreground service (cierra D-06, parte 10c)**
- Estado: CERRADA (2026-10-27). Decisión del usuario: alarma exacta más notificación, sin foreground service.
- Decisión: al guardar una serie se persiste el **instante absoluto de fin** del descanso (D-83), no un contador. La
  pantalla arma su propio tic y deriva el estado con funciones puras (`Descanso.estadoEn(ahora)`), así la cuenta
  atrás es fiel al reloj aunque la app se cierre, el sistema mate el proceso o la pantalla se bloquee. Para avisar
  con la app en segundo plano se programa una alarma de `AlarmManager` (D-84) que dispara un `BroadcastReceiver`, y
  este muestra una notificación con sonido y vibración cortos (D-85). No usa red ni la cola de salida.
- Reglas de dominio (`feature/entrenamiento/domain/Descanso.kt`, Kotlin puro, la hora por parámetro):
  - Fases `CORRIENDO` (más de 10 s), `POR_TERMINAR` (10 s o menos, sin llegar a 0) y `TERMINADO`. "Omitido" no es
    una fase: al omitir, el descanso deja de existir.
  - Restante en segundos enteros redondeado hacia arriba (00:00 solo al terminar), acotado entre 0 y el menor del
    total y 10:00, también si el reloj del teléfono se atrasa. Progreso = fracción transcurrida, de 0 a 1.
  - "+30 s" (`sumar30s`) corre el fin 30 s desde el restante actual (si ya terminó, quedan 30 s y vuelve a correr),
    suma 30 s al total y deja el aviso pendiente otra vez. Con 9:30 o más de restante está deshabilitado, así el
    restante nunca pasa de 10:00.
  - No hay cronómetro (`descansoTrasSerie` devuelve `null`) con descanso de 0 s, después de la última serie del día
    (`ProgresoDeSesion.indiceDelActual == null`) o con un ejercicio fuera de la copia del día. Un descanso cargado
    de más de 600 s se acota a 600.
  - La próxima serie sale de `ProgresoDeSesion.siguiente` (`SiguienteSerie`: ejercicio, número y total).
- Motivo: el descanso dura como máximo 10 minutos y la pantalla no necesita un proceso vivo para contar, porque
  calcula desde la hora. Una alarma sobrevive a que el sistema mate el proceso y no deja una notificación fija
  durante todo el descanso.
- Alternativa descartada: **foreground service**. Exige una notificación visible todo el descanso, los permisos
  `FOREGROUND_SERVICE` y el de su tipo (Android 14+: `shortService` corta a los 3 minutos y `specialUse` hay que
  justificarlo en Play), y desde Android 12 no se puede iniciar desde segundo plano. No da más precisión: la
  cuenta atrás ya sale del reloj, y el aviso lo cubre la alarma.
- Pendiente: D-06 pedía probarlo en un dispositivo real (pantalla bloqueada y Doze). En esta parte se verificó con
  tests unitarios e instrumentados de la capa de datos; la prueba manual queda para cuando exista la pantalla
  (10c, android-ui).

**D-83 — Tabla `descanso` (Room v6) y su limpieza al cerrar sesión (parte 10c)**
- Estado: CERRADA (2026-10-27).
- Tabla (migración `DE_5_A_6`, que solo crea la tabla vacía): `entrenamientoId` (clave primaria y clave foránea a
  `entrenamiento` sin cascada, como D-76), `alumnoId`, `serieId` (la serie que lo abrió, sin clave foránea),
  `finEn` (epoch millis, el instante absoluto de fin), `totalSegundos` (con cada "+30 s") y `avisado` (ya se avisó
  el fin; no se repite al reabrir). Una fila como máximo por sesión en curso, y como hay una sola sesión en curso por
  alumno, una por alumno: por eso no lleva índice por `alumnoId`.
- `avisado` se suma a las columnas pedidas: sin ella, al reabrir la app después del fin no se puede saber si el aviso
  ya se dio, y el receptor y la apertura podrían avisar dos veces. `DescansoDao.marcarAvisado` es un solo `UPDATE`
  (`avisado = 0 AND finEn <= ahora`) que devuelve las filas que cambió: quien obtiene 1 da el aviso.
- Aislamiento (regla 3): todas las consultas filtran por el `alumnoId` de la sesión, y las lecturas hacen join con
  `entrenamiento` y solo devuelven el descanso de una sesión `EN_CURSO`.
- Corte: `EntrenamientoRepository` borra el descanso en la misma transacción al registrar la serie siguiente, al
  deshacer la serie que lo abrió y al finalizar, y cancela la alarma al terminar la transacción. "Omitir" lo borra
  desde `DescansoRepository`. `DescansoRepository.iniciar` exige que la serie sea la última de la sesión en curso y,
  sin cronómetro, también borra el descanso anterior. Para calcular si hay cronómetro dentro de la transacción se
  sumó `EntrenamientoDao.seriesConEnvio` (la versión `suspend` de `observarSeriesConEnvio`).
- Logout (D-75, D-76): `descanso` va en `TABLAS_QUE_BORRA_EL_LOGOUT` y `DatosLocalesDeUsuarioRoom` la vacía entera,
  antes de las sesiones por la clave foránea, **también la de la sesión en curso que se conserva**. Motivo: un
  descanso dura como máximo 10 minutos y no sirve después de cerrar sesión: si el alumno vuelve, sigue la sesión y
  registra la serie siguiente, que no depende del descanso. Conservarlo dejaría en el celular metadatos del alumno
  anterior (horas y el id de su última serie) sin ningún uso. `LimpiezaAlCerrarSesion` cancela además la alarma y
  quita la notificación cuando borra (logout o refresh rechazado). El login llama al mismo borrado.

**D-84 — Alarma del descanso: exacta si hay permiso, inexacta si no, y sin `BOOT_COMPLETED` (parte 10c)**
- Estado: CERRADA (2026-10-27).
- `AlarmaDeDescanso` (interfaz) y `AlarmaDeDescansoAlarmManager` (Hilt): con `canScheduleExactAlarms()` (o Android
  menor a 12) usa `setExactAndAllowWhileIdle`; si no, `setAndAllowWhileIdle`, que el sistema puede demorar algunos
  minutos en reposo. Si el permiso se revoca entre la consulta y la llamada (`SecurityException`), cae a la
  inexacta. `RTC_WAKEUP`, porque el fin es un instante del reloj de pared, el mismo con que la pantalla calcula.
- Una sola alarma para la app (mismo receptor y código de `PendingIntent`, `FLAG_IMMUTABLE`): programar reemplaza la
  anterior y cancelar la encuentra. Se programa al iniciar y en "+30 s", y se cancela al omitir, al registrar la
  serie siguiente, al deshacer la serie que lo abrió, al finalizar y al cerrar sesión. Siempre al terminar la
  transacción, nunca dentro.
- Manifiesto: `SCHEDULE_EXACT_ALARM` y no `USE_EXACT_ALARM`, que Play reserva para apps de alarma y calendario. En
  Android 14+ `SCHEDULE_EXACT_ALARM` no se concede solo a las instalaciones nuevas: la app no lleva al usuario a los
  ajustes en esta parte, y sin él el aviso es inexacto. Ningún permiso de foreground service.
- Receptor `DescansoTerminadoReceiver`, no exportado. Usa `goAsync` y el alcance de la app, y obtiene sus
  dependencias con un `EntryPoint` de Hilt. La decisión está en `AvisoDeDescanso` (probado sin Android): sin sesión
  de alumno, sin descanso de esa cuenta en una sesión en curso, o ya avisado, no hace nada; si la alarma llegó antes
  del fin, la reprograma; si terminó, lo marca avisado y solo entonces se muestra la notificación. Una alarma que
  quedara de más (dos operaciones que se cruzan) no avisa de más, porque siempre se relee Room.
- Carrera con el logout (corrección de revisión): `AvisoDeDescanso` vuelve a leer la sesión antes de mostrar la
  notificación y después de publicarla; si ya no es la del alumno del descanso, la quita (`NotificacionDeDescanso`
  pasó a ser interfaz, con `mostrar()` y `quitar()`). Alcanza con eso porque `LimpiezaAlCerrarSesion` borra la
  sesión antes de quitar la notificación: una publicada después de esa limpieza ve la sesión cambiada.
- Fallas en el receptor (corrección de revisión): `atenderAlarma` captura cualquier `Exception` (Room, DataStore,
  el sistema de notificaciones), no avisa y no registra nada, porque el mensaje puede traer datos del alumno
  (regla 9); la `CancellationException` se propaga y `goAsync` se cierra siempre en el `finally`. Sin el aviso la
  cuenta atrás no se pierde: al volver, la pantalla muestra "Terminado".
- Pendiente de decisión del equipo: se pidió reemplazar la alarma por `AlarmManager.setAlarmClock` para tener
  exactitud sin permiso, y no se aplicó porque la premisa no se cumple: desde Android 12 (target 31+)
  `setAlarmClock` exige el mismo `SCHEDULE_EXACT_ALARM` (`@RequiresPermission` sin condición en el SDK 37) y sin él
  lanza `SecurityException`. No resuelve Android 14+, obligaría a conservar el permiso y el camino inexacto, y
  además deja el ícono de alarma en la barra de estado durante el descanso.
- **Sin `BOOT_COMPLETED`**: se acepta perder el aviso si el teléfono se reinicia (o el usuario fuerza la detención de
  la app) durante el descanso. Motivo: el descanso dura como máximo 10 minutos y un reinicio en ese intervalo es raro;
  la cuenta atrás no se pierde porque el fin está en Room, y al volver a la app `DescansoRepository.reabrir()`
  reprograma la alarma si todavía corre o lo muestra "Terminado" sin avisar. Escuchar el arranque sumaría el permiso
  `RECEIVE_BOOT_COMPLETED` y un receptor que despierta la app en cada encendido, para cubrir ese caso.

**D-85 — Notificación de fin del descanso y permiso `POST_NOTIFICATIONS` (parte 10c)**
- Estado: CERRADA (2026-10-27).
- Canal propio `descanso` ("Descanso entre series"), importancia alta (suena, vibra y aparece arriba aunque el alumno
  esté en otra app), vibración de dos pulsos cortos, el sonido de notificación del sistema y visibilidad privada en la
  pantalla de bloqueo. Título "Terminó el descanso" y texto "Tocá para seguir entrenando.": no dicen serie,
  ejercicio, peso ni nada de salud (regla 9). Ícono `ic_dumbbell`. Tocarla abre la app como el ícono del lanzador y
  se cierra sola; también se quita al cancelar la alarma.
- Con APIs de la plataforma (`Notification.Builder`, `NotificationChannel`): con minSdk 26 no hace falta
  `NotificationCompat` y no se agrega ninguna dependencia.
- Permiso: `POST_NOTIFICATIONS` en el manifiesto. En Android 13+ lo pide la pantalla (android-ui), una vez y antes
  del primer descanso; si el alumno lo niega no hay aviso fuera de la app, pero el cronómetro funciona igual y al
  volver figura "Terminado". La notificación verifica el permiso antes de publicar.
- Con la app a la vista la notificación también llega: su sonido y vibración son el aviso de fin que pide la spec
  (§7.6), y la háptica de confirmación en pantalla la agrega la UI. Se descartó silenciarla en primer plano: hace
  falta saber si la app está visible desde el receptor (`lifecycle-process`, otra dependencia) para evitar un sonido
  que la spec igual pide.

**D-86 — "Deshacer" con cronómetro: lo ofrece el Cronómetro durante la ventana real (parte 10c)**
- Estado: CERRADA (2026-10-27). Decisión del usuario.
- Decisión: cuando "Guardar serie" abre el Cronómetro, el aviso "Serie guardada · Deshacer" lo muestra el Cronómetro
  y no Sesión. Dura la ventana real de la serie, `realizadaEn + VENTANA_DESHACER` (10 s), no 10 s desde que se abre
  la pantalla: la cola retiene la fila 11 s (D-77) y el margen de 1 s no se ofrece. Deshacer llama a
  `EntrenamientoRepository.deshacerSerie`, que ya corta el descanso (D-83), y vuelve a Sesión sin cronómetro. Si
  ya no se puede, un `Snackbar` lo dice y el descanso sigue. El aviso se retira solo al vencer la ventana, aunque el
  descanso siga o haya terminado.
- Sesión **no** lo re-ofrece: `RegistrarSerieViewModel` abre el descanso (`DescansoRepository.iniciar`) al guardar y
  avisa `SerieGuardada(serieId, conDescanso)`. Con descanso, la navegación va al Cronómetro y no llama a
  `SesionViewModel.onSerieGuardada`; sin descanso (0 s, última serie del día, o `iniciar` falló) vuelve a Sesión
  como en la 10b. Así no hace falta acotar el `Snackbar` de Sesión: nunca se le ofrece una serie que viene de un
  Cronómetro. Si `iniciar` falla, la serie igual quedó guardada y se sigue sin cronómetro.
- Motivo: ofrecerlo en Sesión después de pasar por el Cronómetro daría una oferta que vence a los pocos segundos o
  una ventana que arranca de nuevo.
- Costo aceptado: al vencer el aviso la pantalla se reacomoda una vez (el botón del pie baja), igual que en Sesión.

**D-87 — Cronómetro: tic, háptica de fin y salida de la pantalla (parte 10c)**
- Estado: CERRADA (2026-10-27).
- El `CronometroViewModel` arma el estado con `Descanso.estadoEn(reloj())` y lo vuelve a armar justo cuando el
  número cambia de segundo (`milisHastaElProximoTic`) o vence la ventana de deshacer, no a un ritmo fijo; frena
  cuando nada va a cambiar solo. `stateIn` con `WhileSubscribed(5 s)`: en segundo plano deja de calcular y al volver
  la pantalla relee con `reabrir()` (que reprograma la alarma o marca avisado, D-84).
- Háptica de confirmación (`Confirm`) solo cuando el ViewModel ve pasar de CORRIENDO o POR_TERMINAR a TERMINADO
  dentro de una misma suscripción. No se usa `avisoDado` para decidirlo: con la app a la vista, el receptor de la
  alarma lo marca justo al fin y se perdería la háptica en el caso en vivo; abrir o volver ya en TERMINADO no la da
  porque no hay transición vista.
- La pantalla sale sola (evento `Volver`) cuando el descanso deja de existir, una sola vez y salvo que la salida
  la haya pedido una acción (omitir, registrar serie, deshacer). Atrás del sistema es el `popBackStack` por defecto:
  vuelve a Sesión sin detener el descanso.
- "Registrar serie {k}" hace `omitir()` y, aunque falle, abre Registrar serie: registrar la serie siguiente corta el
  descanso de todos modos. En la pila, Registrar serie reemplaza al Cronómetro y queda sobre Sesión.
- Pantalla encendida (`MantenerPantallaEncendida`) solo con el descanso corriendo, no en TERMINADO.
- Sesión (`SesionViewModel`) suma `DescansoRepository` para la tarjeta "Descanso mm:ss", que usa el mismo tic y solo
  se muestra con el descanso corriendo. "Continuar" en Hoy y Entrenar sigue abriendo Sesión (la tarjeta lleva al
  Cronómetro): la spec 10b decía que abriría el Cronómetro y se corrigió.

**D-88 — Permiso `POST_NOTIFICATIONS`: se pide al abrir Registrar serie, una vez y sin insistir (parte 10c)**
- Estado: CERRADA (2026-10-27). Cambiada por D-90: ahora se pide al abrir el Cronómetro y no en Registrar serie.
- Decisión: `PedirPermisoDeAvisos` lo pide en Android 13+ al abrir Registrar serie, antes del primer descanso, solo
  si no está concedido y si el sistema no informa un rechazo previo (`shouldShowRequestPermissionRationale`), así
  que como mucho aparece un diálogo del sistema en la vida de la instalación. No lleva diálogo propio de
  explicación ni guarda un "ya pedí" en DataStore. Rechazarlo no cambia nada: el cronómetro funciona y al volver
  figura "Terminado".
- Motivo: pedirlo al guardar la primera serie obligaba a esperar la respuesta antes de navegar y se perdía si se
  recreaba la actividad; pedirlo al abrir Registrar serie no bloquea nada. El diálogo del sistema se suma una vez a
  los toques de la primera serie y no cuenta como toque de Glasser.
- Límite: si el alumno cierra el diálogo sin responder, el sistema lo cuenta como rechazo y no se vuelve a pedir.

**D-89 — Cronómetro: composición de la pantalla (parte 10c)**
- Estado: CERRADA (2026-10-27).
- "+30 s", "Omitir descanso" y "Registrar serie {k}" van en el pie (mitad inferior, zona del pulgar), no entre el
  contenido: el contenido scrollea encima, así que con fuente al 200 % a 320 dp los controles quedan siempre a la
  vista. Los dos botones compactos van en un `FlowRow` con `weight(1f)`: pasan a dos filas si no entran.
- TalkBack: solo el texto de estado es región viva (Polite) y su `contentDescription` cambia por fase ("Descansá",
  "Quedan 10 segundos", "Descanso terminado, seguí con la serie {k}"). El tiempo se lee como duración al enfocarlo
  ("Tiempo de descanso restante: 1 minuto 12 segundos") y no es región viva.
- La tarjeta de Sesión usa `GlassCardVariant.Small` (48 dp mínimo), no `Normal` como decía el dibujo de 5.4.
- Cambios de la revisión UX (D-90 a D-95): el pie lleva las tres acciones solo con fuente normal (D-93), el estado
  "Ya casi" ya no es región viva y el tiempo se lee por decenas (D-92).

**D-90 — Permiso de notificaciones: se pide al abrir el Cronómetro (cambia D-88; parte 10c, revisión UX)**
- Estado: CERRADA (2026-10-27). Decisión del usuario, a partir de la revisión de `ux-ui`.
- Decisión: `rememberAvisosDelSistema` (reemplaza a `PedirPermisoDeAvisos`) pide `POST_NOTIFICATIONS` la primera
  vez que se abre el Cronómetro, con la misma lógica de D-88 (una sola vez, sin insistir, según
  `shouldShowRequestPermissionRationale`). Registrar serie ya no lo pide. Si queda denegado, el Cronómetro muestra
  una línea `bodySmall` no bloqueante: "Activá los avisos en Ajustes para enterarte cuando termine el descanso." Se
  vuelve a leer al volver a la pantalla (ON_RESUME): si lo activó en Ajustes, la línea desaparece.
- Motivo: el diálogo del sistema interrumpía el recorrido de la primera serie (ícono, "Empezá", "Guardar serie": 3
  toques) justo donde el alumno tiene que registrar rápido. En el Cronómetro ya vio lo que hace la app y el
  diálogo no está en el camino de la primera serie.
- Límite: el primer aviso de fin con la app en segundo plano depende de que el alumno acepte en ese primer
  Cronómetro. Si cierra el diálogo sin responder, el sistema lo cuenta como rechazo (igual que en D-88).

**D-91 — Aviso puntual: acción para activar la alarma exacta, sin diálogos ni bloqueos (parte 10c, revisión UX)**
- Estado: CERRADA (2026-10-27). Decisión del usuario.
- Contexto: `setAlarmClock` se descartó porque también exige `SCHEDULE_EXACT_ALARM`. `AlarmaDeDescanso` queda como
  está (D-84): exacta si hay permiso, inexacta si no. El permiso no se concede solo en Android 14 o más, así que sin
  una vía para pedirlo el aviso con pantalla bloqueada podía demorarse sin que el alumno lo supiera.
- Decisión: en Android 12 o más, si `AlarmManager.canScheduleExactAlarms()` es `false`, el Cronómetro muestra una
  línea `bodySmall` ("Con la pantalla bloqueada, el aviso puede demorarse.") con la acción "Activar aviso puntual",
  que abre `Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM` con el `Uri` del paquete. No hay diálogo propio ni se
  bloquea nada; se vuelve a consultar al volver (ON_RESUME) y la línea desaparece sola al concederlo. El manifest
  ya declaraba `SCHEDULE_EXACT_ALARM`; si el dispositivo no tiene esa pantalla de Ajustes, no pasa nada.

**D-92 — Cronómetro: TalkBack sin relecturas por segundo (parte 10c, revisión UX)**
- Estado: CERRADA (2026-10-27).
- La barra de progreso es decorativa (`GlassProgressBar` acepta `stateDescription = null` y sale del árbol de
  accesibilidad): el tiempo y el total ya dicen lo mismo y cambiaba por segundo.
- La descripción del número del Cronómetro y de la tarjeta de Sesión cambia solo cada 10 s: "Tiempo de descanso
  restante: unos 1 minuto 20 segundos" (decena hacia arriba, `segundosAproximados`); con 10 s o menos queda fija en
  "10 segundos o menos" y en 00:00 dice "0 segundos". El valor exacto está en la acción de accesibilidad "Escuchar
  el tiempo exacto", que lo anuncia al pedirlo. Se prefirió una acción a un `stateDescription` exacto porque
  cualquiera de los dos que cambie por segundo se vuelve a leer.
- "Ya casi": el nodo visible usa su texto natural, sin región viva ni descripción pisada. "Quedan 10 segundos" sale
  una sola vez como anuncio puntual (`announceForAccessibility`) al verlo pasar de "Descansá" a "Ya casi", no al
  abrir la pantalla ya en esa fase. "Descansá" y "Listo, seguí con la serie {k}" siguen siendo región viva.
- "+30 s": el nombre accesible empieza por el texto visible ("+30 s, sumar 30 segundos al descanso") y, con el tope,
  el `stateDescription` dice "Llegaste al máximo de 10 minutos".
- El bloque "Serie {k} registrada" suma la acción "Deshacer serie {k} de {ejercicio}" mientras dura la ventana,
  como la tarjeta de ejercicio en Sesión.

**D-93 — Cronómetro con fuente grande: lo secundario al final del scroll (parte 10c, revisión UX)**
- Estado: CERRADA (2026-10-27). Mismo criterio que D-69 y que Hoy, Registrar serie y Resumen.
- Con `fontScale >= 1,5` "+30 s" y "Omitir descanso" pasan al final del scroll del cuerpo y el pie queda con
  "Registrar serie {k}" y el aviso de Deshacer: con tres botones y el aviso el pie ocupaba más que el contenido en
  320 × 568 dp. Con fuente normal siguen en el pie (D-89). Preview a 320 × 568 dp, 200 %, con el aviso visible.
- "+30 s" y "Omitir descanso" se separan 12 dp en lugar de 8.
- Pendiente (BAJO): reservar la altura del aviso de Deshacer mientras dure el descanso para que el botón del pie no
  baje al vencer la ventana. Como la altura del aviso cambia con la fuente y el contenido, no es trivial; el costo
  de D-86 sigue aceptado.

**D-94 — "Siguiente" sigue al ejercicio de la serie que abrió el descanso (parte 10c, revisión UX)**
- Estado: CERRADA (2026-10-27).
- `ProgresoDeSesion.siguienteTras(ejercicioRutinaId)`: si el ejercicio de la serie que abrió el descanso sigue
  incompleto, "Siguiente" es la próxima serie de ese ejercicio; si no, el primero incompleto. Antes era siempre el
  primero incompleto, que mandaba a un ejercicio anterior si el alumno había saltado el orden de la rutina.
  El Cronómetro y la tarjeta de Sesión usan la misma regla. El botón del pie de Sesión no cambia: sigue en el
  primer ejercicio incompleto.

**D-95 — Tarjeta de descanso de Sesión: fija y hasta registrar o omitir (parte 10c, revisión UX)**
- Estado: CERRADA (2026-10-27).
- La tarjeta sale del `LazyColumn` y queda fija sobre la lista, así que no se va con el scroll. Al llegar a 00:00 no
  desaparece: pasa a "Listo, seguí con la serie {k}" y se queda hasta que se registre esa serie o se omita el
  descanso (el repositorio ya conservaba el descanso terminado, así que no hubo cambio en la capa de datos). El
  alto es el mismo en los dos estados (no hay saltos). `DescansoEnSesion` suma `siguienteNumero` y `terminado`.
- `CronometroViewModel` conserva el último `Contenido` mientras la pantalla se va por una acción propia (omitir,
  deshacer, registrar serie), sin pasar por `Cargando`.
- Pendiente (BAJO): separar en `SesionViewModel` el flujo del descanso (un estado por segundo) del de la lista, que
  hoy se vuelve a armar completa cada segundo con la tarjeta visible. Exige un segundo `StateFlow` y cambiar la
  firma de `SesionContent`; no es barato, queda anotado.

**D-06 — Implementación del cronómetro de descanso**
- Estado: CERRADA (2026-10-27) con D-82: alarma del sistema más notificación, sin foreground service. El texto de
  abajo es el original.
- Problema: el cronómetro tiene que seguir corriendo con la pantalla bloqueada y avisar con vibración. Las opciones son un foreground service (con el tipo de servicio que exijan las versiones nuevas de Android) o una alarma.
- Propuesta: se decide en la parte 10, con una prueba en un dispositivo real.

**D-76 — Modelo local del entrenamiento: sesión, series y limpieza parcial al cerrar sesión (Room v5, parte 10b)**
- Estado: CERRADA (2026-10-24). Decisión del usuario sobre la limpieza: al cerrar sesión se borran las sesiones
  finalizadas y ya enviadas, y se conservan la que está en curso y las que tienen filas en la cola.
- Tablas (Room v5, migración `DE_4_A_5`, que solo agrega tablas y no toca datos):
  - `entrenamiento`: `id` (UUID v4 del dispositivo, D-44), `alumnoId`, `diaRutinaId`, `versionRutina`, `diaOrden`
    (posición del día en la rutina, desde 0, para el día sugerido), `diaNombre`, `copiaDia`, `estado` `EN_CURSO` |
    `FINALIZADO`, `iniciadoEn` y `finalizadoEn` (null mientras está en curso) en epoch millis. Índice
    `(alumnoId, estado)`.
  - `serie`: `id` (UUID v4), `entrenamientoId` con clave foránea a `entrenamiento` sin cascada (hijos antes que
    padres, como D-38), `alumnoId`, `ejercicioId` del catálogo, `ejercicioRutinaId` (null para un ejercicio fuera del
    plan), `orden`, `pesoCentesimasKg`, `repeticiones`, `rir` y `realizadaEn`. Índice único `(entrenamientoId, orden)`
    (el mismo `UNIQUE` del backend, D-44) e índice por `alumnoId`.
  - Una sola sesión en curso por alumno: la garantiza el repositorio dentro de su transacción, porque Room no soporta
    índices parciales.
- `copiaDia` en JSON y no en una tabla hija: es la foto del día al empezar (ejercicios con id de rutina, id de
  catálogo, nombre, grupo muscular, series, rango de repeticiones, descanso, carga sugerida, RIR y nota), sin clave
  foránea a `ejercicio_rutina_vigente`, que se reemplaza entera en cada descarga y se borra en el logout. Siempre se
  escribe y se lee entera junto con su sesión y nunca se consulta por partes, así que una tabla hija solo sumaría
  inserts, borrados en orden y otra tabla para clasificar en el logout. Se guarda con un `TypeConverter`
  (`CopiaDiaConverter`, kotlinx.serialization con `ignoreUnknownKeys` para leer una copia de una versión más nueva).
- Peso en centésimas de kg como `Int` (0 a 99.999, o sea 0 a 999,99 kg, el rango del backend): sin errores de punto
  flotante al sumar, comparar o mostrar "La última vez". La conversión a kg es del mapper.
- RIR nullable y no bloqueante: `null` es "no lo anotó", no 0 (el backend acepta null o de 0 a 5, D-44).
- Aislamiento (regla 3): todas las consultas del `EntrenamientoDao` filtran por el `alumnoId` que el repositorio toma
  de la sesión, nunca por uno que mande la pantalla. El estado de envío de cada serie sale de un join con `outbox`
  por `entidadId` y `alumnoId`: sin fila es sincronizada, `PENDIENTE` (también mientras está retenida, D-77) es sin
  enviar y `ERROR` es rechazada; si hubiera las dos, gana `ERROR`. "La última vez" trae, por cada ejercicio pedido,
  las series de la última sesión finalizada que lo incluye, para no leer todo el historial local.
- Limpieza del logout (`DatosLocalesDeUsuarioRoom`, en la misma transacción que el resto): primero borra las series
  y después las sesiones FINALIZADAS que no tienen ninguna fila en la cola, ni por el `entidadId` de la sesión ni por
  el de alguna de sus series, en cualquier estado (incluido ERROR). Se conservan la sesión EN_CURSO y las que tienen
  filas en la cola, con todas sus series. La regla es la misma para todas las cuentas del dispositivo, y el login,
  que llama al mismo borrado, no toca la sesión en curso del alumno que vuelve. Precisa D-57: se suma una tercera
  clasificación de tablas, `TABLAS_QUE_SE_LIMPIAN_EN_PARTE` (`entrenamiento`, `serie`), en el test de D-75, que
  exige cargar en cada una una fila que se borra y una que se conserva.
- Consecuencia aceptada: "Te toca" y "La última vez" arrancan de cero después de un logout, hasta que exista la
  descarga del historial (parte 13).
- Riesgo aceptado (el de D-57, más ancho): después del logout quedan en Room, **sin cifrar**, la sesión en curso y las
  sesiones con filas en la cola, con todas sus series (peso, repeticiones, RIR, fechas y la copia del día). D-74 cifra
  solo el `payload` de la cola; acá además queda la serie como dato propio, y también las series ya enviadas de una
  sesión que conserva alguna fila. Se acota igual que D-57: la base está fuera del backup (D-23) y otra cuenta no las
  ve porque todo filtra por `alumnoId`. **No hay un límite de tiempo garantizado** (corregido por la revisión de
  seguridad del PR 1): una sesión en curso se conserva siempre, y no hay cierre automático (D-79); una sesión con
  alguna fila en ERROR se conserva con todas sus series hasta que exista la acción de descartar. En esos casos los
  datos del alumno anterior siguen en el archivo de la base de ese dispositivo hasta que ese mismo alumno vuelva a
  entrar y los cierre o descarte, y se ven con un volcado forense o un dispositivo rooteado. Tampoco hay una purga
  por antigüedad (`arquitectura.md` habla de 90 días): queda para la parte 13, junto con el historial. No son datos
  de salud (esos viven en las restricciones del alumno, RNF-14), pero sí datos personales de entrenamiento, y la
  `copiaDia` incluye la nota del coach por ejercicio, que es texto libre y podría tener contenido sensible (D-39).

**D-77 — Columna `outbox.elegibleDesde`: retención para deshacer una serie (Room v5, parte 10b)**
- Estado: CERRADA (2026-10-24). Decisión del usuario: "deshacer" una serie durante 10 s, aceptando que tarde más en
  llegar al backend (con el margen de abajo, hasta 11 s).
- Columna: `elegibleDesde INTEGER` nullable y sin default, en epoch millis. `NULL` es "elegible ya", así que la
  migración `DE_4_A_5` la agrega con `ALTER TABLE` sin recrear la tabla y las filas existentes (pendientes, en error y
  cifradas) quedan como estaban. La migración suma además el índice `index_outbox_entidadId`, que usan el estado de
  envío por serie y la limpieza del logout (D-76). `OutboxEntity.nueva(..., elegibleDesde)` la recibe; por defecto es
  `null`.
- Reglas (`core/sync/Retencion.kt`):
  - Ventana de deshacer `VENTANA_DESHACER` = 10 s y margen `MARGEN_DESHACER` = 1 s: una serie entra con
    `elegibleDesde = creadoEn + 11 s`. Se puede deshacer mientras falte más que el margen, y la cola no la envía antes
    de `elegibleDesde`. El margen separa los dos plazos para que un deshacer en el último instante no se cruce con un
    envío.
  - Tope contra relojes retrocedidos `RETENCION_MAXIMA` = 1 min: si a una fila le falta más que eso para ser
    elegible, el reloj del teléfono retrocedió (por ejemplo, una hora cambiada a mano) y la fila se trata como
    elegible y ya no se puede deshacer. Un reloj corrido no puede trabar la cola.
  - `OutboxEntity.estaRetenida(ahora)`, función pura: retenida si `0 < elegibleDesde - ahora <= RETENCION_MAXIMA`.
- FIFO: `primeraPendiente` no filtra por hora. Filtrar en el SQL saltearía la fila retenida y enviaría las siguientes
  antes que ella (por ejemplo, la finalización de la sesión antes que su última serie). Quien procesa la cola decide
  con `estaRetenida` si espera.
- Deshacer atómico: `OutboxDao.borrarRetenida(alumnoId, entidadId, ahora, margen, retencionMaxima)` es un solo
  `DELETE ... WHERE alumnoId AND entidadId AND estado = 'PENDIENTE' AND elegibleDesde IS NOT NULL AND ahora <
  elegibleDesde - margen AND elegibleDesde - ahora <= retencionMaxima` y devuelve cuántas filas borró. No hay ventana
  entre preguntar si se puede deshacer y borrar en la que la cola tome la fila: si devuelve 0, ya no se puede. Una
  fila en ERROR, de otro alumno, sin retención o fuera de la ventana no se borra.
- Conteo por tipo: `OutboxDao.observarConteoPorTipo(alumnoId)` agrupa por `(tipoOperacion, estado)`, para contar
  series aparte de las operaciones de la sesión y del consentimiento (spec de entrenamiento, 0.5).
- Envío (corrida B2):
  - `ProcesadorOutbox` toma la cabeza FIFO (`primeraPendiente`) y, si `estaRetenida(reloj())`, termina la pasada con
    `ResultadoProceso.Esperar(hasta = elegibleDesde)` sin enviarla, sin sumar intentos, sin tocar `ultimoError` y sin
    mirar las filas siguientes: la retenida las frena. `ResultadoProceso` pasó de enum a `sealed` (`Terminado`,
    `Reintentar`, `Esperar`). La hora es la del reloj inyectado (`RelojModule`).
  - `SyncWorker`, ante `Esperar`, llama a `ProgramadorSync.sincronizarEn(hasta - ahora)` (cero si ya pasó) y devuelve
    `success`: esperar no es un fallo y no consume el tope de 10 ejecuciones. `accionTrasProcesar` recibe la hora y
    devuelve `ProgramarEn(espera)`.
  - `sincronizarEn(espera)` encola el trabajo único `sync-diferido` con `initialDelay`, `NetworkType.CONNECTED`, el
    mismo backoff y `ExistingWorkPolicy.REPLACE`. Tiene nombre propio porque lo llama el worker que corre como `sync`:
    si se reemplazara a sí mismo, WorkManager lo cancelaría. Si lo llama el propio `sync-diferido` (otra serie quedó
    retenida detrás), el reemplazo cancela un trabajo cuya pasada ya terminó y el nuevo queda encolado igual.
    `cancelar()` (logout) cancela `sync`, `sync-diferido` y `sync-periodico`.
  - Muerte del proceso: todo el estado vive en Room (la fila con su `elegibleDesde`) y WorkManager persiste el trabajo
    diferido. Si el sistema mata la app antes, al volver a abrirla `MainActivity` llama a `sincronizarAhora()`, el
    worker ve la cabeza retenida o ya elegible y la envía o vuelve a programar; el periódico de 1 h también la retoma.
    No hay nada en memoria que se pierda.
  - Reloj: si el teléfono adelanta la hora, la fila se envía antes (no hay daño: ya no se puede deshacer). Si la
    atrasa más de `RETENCION_MAXIMA`, la fila cuenta como elegible y se envía; un atraso menor la retiene a lo sumo
    1 minuto más. La cola nunca queda trabada por la hora.
  - Los reintentos y el tope de 5xx de D-75 no cambian.
- Deshacer en el repositorio (`EntrenamientoRepository.deshacerSerie`): una transacción que vuelve a leer la sesión,
  busca la serie del alumno y exige que su sesión siga EN_CURSO, corre `ColaDeSalida.quitarRetenida` (que llama a
  `borrarRetenida` con el margen y la retención máxima) y, solo si borró la fila, borra la serie. Si no borró nada
  (pasó la ventana, ya se envió, está en ERROR, es de otro alumno o la sesión ya terminó), falla con `NoSePuedeDeshacer`
  y no toca nada. Deshacer no encola filas, así que no programa el envío. Como el orden es "máximo + 1", la serie
  siguiente reutiliza el orden de la deshecha, que nunca llegó al backend.

**D-78 — Entrenamiento en la cola de salida: rutas, payloads y contrato (parte 10b)**
- Estado: CERRADA (2026-10-24).
- API (`EntrenamientoApi`, cliente `@ClienteAutenticado`), contra `EntrenamientoAlumnoController` de la parte 9 (D-44):
  `POST api/alumno/entrenamientos`, `POST api/alumno/entrenamientos/{entrenamientoId}/series` y
  `POST api/alumno/entrenamientos/{entrenamientoId}/finalizar`. El alumnoId nunca viaja: sale del JWT.
- Los métodos devuelven `Unit` aunque los 2xx traen el recurso: Retrofit descarta el cuerpo. Si se parseara, una
  respuesta exitosa que no se pudiera leer (un campo nuevo con otro tipo, por ejemplo) caería en `SerializationException`
  y la cola dejaría la fila en ERROR aunque el backend la guardó. La cola solo necesita saber que fue 2xx.
- Tres tipos de operación, cada uno con su `ManejadorDeOperacion` (`@IntoSet` en `EntrenamientoDataModule`):
  - `ENTRENAMIENTO_INICIADO`: entidad `ENTRENAMIENTO`, `entidadId` = id de la sesión, payload `{id, diaRutinaId,
    iniciadoEn}` (el cuerpo del request; la versión la deriva el servidor del día).
  - `SERIE_REGISTRADA`: entidad `SERIE`, `entidadId` = id de la serie, payload `{entrenamientoId, serie: {id,
    ejercicioId, ejercicioRutinaId, orden, pesoKg, repeticiones, rir, realizadaEn}}`. Lleva el `entrenamientoId`
    porque va en la ruta y la cola no puede leerlo de la tabla `serie`: el payload no depende de otras tablas (D-55).
    Se encola retenida para deshacer (D-77).
  - `ENTRENAMIENTO_FINALIZADO`: entidad `ENTRENAMIENTO`, `entidadId` = id de la sesión (va en la ruta), payload
    `{finalizadoEn}`.
  - El FIFO ordena todo: la fila de la sesión siempre está antes que las de sus series y que su cierre.
- `yaAplicada` queda en `false` en los tres: las creaciones son idempotentes por el id del dispositivo y un reintento
  después de una respuesta perdida recibe `200`; `finalizar` también responde `200` si ya estaba finalizada. Ningún 4xx
  significa "ya estaba aplicada": un `409 ORDEN_REPETIDO`, `ENTRENAMIENTO_FINALIZADO` o `LIMITE_DE_ENTRENAMIENTOS` es un
  rechazo y la fila pasa a ERROR (D-55). El `409 CONFLICTO_CONCURRENCIA` se sigue reintentando.
- Formato: fechas como texto ISO-8601 (`Instant.toString()`), con la hora del dispositivo truncada a milisegundos, la
  misma que queda en Room. Los `null` (`rir`, `ejercicioRutinaId`) se mandan explícitos: los DTO no tienen valores por
  defecto. `pesoKg` se escribe desde las centésimas como número decimal exacto con 2 decimales
  (`CentesimasComoKgSerializer`, `BigDecimal.valueOf(centésimas, 2)` como literal JSON sin comillas), nunca a través de
  `Double`: un test recorre los 100.000 valores de 0 a 999,99 y verifica que el JSON es exactamente
  `BigDecimal(c).movePointLeft(2)`, con 3 enteros y 2 decimales como máximo (el `@Digits(3, 2)` del backend).
- Riesgo conocido, no se resuelve en esta parte: el backend rechaza con `400` una fecha más de 5 minutos en el futuro
  (D-44). Si el reloj del celular está adelantado más que eso, la fila (una serie, el inicio o el cierre) queda en
  ERROR; el alumno lo ve como la marca por serie y el conteo de rechazadas (D-79), y si es el inicio, sus series
  también terminan en ERROR por el `404`. No se corrige la hora en el cliente porque no hay una fuente confiable sin
  red; se puede revisar cuando exista la acción sobre las filas en ERROR.

**D-79 — Día sugerido, "La última vez", sesión abandonada y estado de envío (parte 10b)**
- Estado: CERRADA (2026-10-24). Decisiones del usuario: RIR no bloqueante; cerrar la sesión abandonada en la hora de
  su última serie si pasaron más de 3 h; el rechazo definitivo solo como conteo y marca por serie.
- Reglas como funciones puras de dominio (`ReglasDeEntrenamiento.kt`, Kotlin sin Android, la hora entra por
  parámetro):
  - `diaSugerido(rutina, posicionDelUltimoFinalizado)`: Día 1 sin historial; si no, la posición siguiente a la del
    último entrenamiento finalizado en la rutina vigente, y Día 1 si esa posición no existe (era el último día o la
    versión vigente tiene menos días). Se usa la posición aunque el último entrenamiento sea de otra versión (spec
    3.3). `null` sin rutina. La sesión en curso, si existe, la antepone la pantalla.
  - `ultimaVezPorEjercicio(series)`: por ejercicio del catálogo, las series de la última sesión finalizada que lo
    incluye (por inicio y, si empatan, por id, igual que la consulta de D-76), ordenadas. `UltimaVez.primera` es la del
    texto "Última vez" y `serieNumero(k)`, la del mismo número para precargar (spec 6.3). Un ejercicio que nunca hizo
    no aparece. La sesión en curso no cuenta.
  - `instanteDeCierre(iniciadoEn, ultimaSerieEn, ahora)`: la referencia es la última serie, o el inicio sin series. Si
    pasaron más de 3 h (`UMBRAL_SESION_ABANDONADA`; justo 3 h todavía no) se cierra en la referencia; si no, en
    `ahora`. Nunca antes de la referencia ni del inicio, aunque el reloj haya vuelto atrás, porque el backend rechaza un
    cierre anterior al inicio.
  - `validarSerie`: peso de 0 a 99.999 centésimas, repeticiones de 1 a 100 y RIR de 0 a 5 o `null`. El RIR no es
    obligatorio aunque el ejercicio lo pida (`pideRir` es solo una indicación, D-44).
  - `estadoDeEnvio(conteos)`: desde `observarConteoPorTipo` (D-77), series sin enviar (`SERIE_REGISTRADA`
    `PENDIENTE`, también las retenidas), si hay otras operaciones sin enviar (iniciar, finalizar o el consentimiento:
    "Hay datos sin enviar", spec 0.5) y series rechazadas (`SERIE_REGISTRADA` en ERROR).
- Sesión abandonada: no hay autocierre al abrir la app. Solo se cierra cuando el alumno toca "Finalizar", y ahí se
  aplica `instanteDeCierre`. Mientras tanto la sesión sigue en curso y bloquea empezar otra.
- `EntrenamientoRepository` (sin ningún parámetro `alumnoId`, siempre el de la sesión): `iniciar(diaRutinaId)` copia el
  día de la rutina propia guardada en Room (`RutinaDao.propia`, `coachId` nulo) con su versión y su posición, y exige
  que no haya otra en curso dentro de la misma transacción (D-76); `registrarSerie(entrenamientoId, serie)` toma el
  `ejercicioId` de la copia del día (los ejercicios extra de D-37 quedan para la 10d), usa `orden = máximo + 1` y
  falla con más de 200; `deshacerSerie(serieId)` (D-77); `finalizar(entrenamientoId)`, idempotente: sobre una sesión
  ya finalizada no encola nada. Cada escritura escribe la fila de la cola y el registro en una transacción que vuelve a
  leer la sesión, captura la falla del Keystore (`NoSePudoGuardar`, nada en claro) y, si encoló, programa el envío al
  terminar. Errores tipados en `ErrorDeEntrenamiento`, sin textos.
- Estado de envío por serie (`SerieRegistrada.envio`): `ENVIADA` (sin fila en la cola), `PENDIENTE` (incluida la
  ventana de deshacer) o `RECHAZADA` (fila en ERROR), sin textos de UI. El rechazo definitivo queda solo como esa marca
  y el conteo agregado: sin reintentar, descartar ni estado "revisado" (precisa la spec 0.6 y su punto 10.4, que pedía
  guardar "revisado" en Room).
- Peso en el dominio como centésimas `Int`, igual que en Room (D-76): la pantalla lo formatea con coma decimal.

**D-80 — Correcciones de la revisión de seguridad del PR 1 de la parte 10b**
- Estado: CERRADA (2026-10-26). Decisión del usuario: corregir todos los hallazgos; para el MEDIO, solo corregir el
  texto de D-76 (opción a), sin cambiar la limpieza ni la copia de la nota.
- Una fila sin el prefijo `v1:` ya no se lee (precisa D-74). Aceptar texto plano permitía que quien escribe la base
  inyectara una operación, por ejemplo una serie falsa, que se enviaría con el token del alumno. La app no está
  publicada: lo único que dejaba de leerse son consentimientos de builds de desarrollo anteriores a la 10b, que
  pasan a ERROR (`PAYLOAD_ILEGIBLE`).
- Falla al descifrar, permanente o pasajera (precisa D-74). Permanente (etiqueta GCM inválida, otra clave, otro
  `id` o `alumnoId`, base64 inválido, clave invalidada para siempre): ERROR `PAYLOAD_ILEGIBLE`, como antes.
  Pasajera (`ProviderException`, `KeyStoreException` u otra `InvalidKeyException`): `CifradorDeCola` lanza
  `ClaveDeColaNoDisponible` y el procesador deja la fila PENDIENTE (`CLAVE_NO_DISPONIBLE`), sin sumar intentos
  y deteniendo la cola (FIFO). Antes, un fallo del Keystore en una sola pasada mandaba a ERROR toda la cola del
  alumno, sin forma de reintentarla, aunque la sesión (otra clave) siguiera leyéndose.
- Deshacer contra el envío (precisa D-77). La condición de `borrarRetenida` dependía solo del reloj: si este
  retrocedía durante el envío, deshacer borraba la serie del celular aunque el backend ya la tuviera, y la
  siguiente serie reutilizaba su `orden` y recibía 409 `ORDEN_REPETIDO`. Ahora, antes de enviar una fila con
  `elegibleDesde`, el procesador la toma con `OutboxDao.liberarRetencion` (`elegibleDesde = NULL`), y
  `borrarRetenida` exige `elegibleDesde IS NOT NULL`. Si `liberarRetencion` devuelve 0, la fila se deshizo justo
  antes y no se envía.
- `ClaveKeystore.obtenerOCrear` convierte el `IOException` de `KeyStore.load` en `KeyStoreException`
  (`GeneralSecurityException`), que los llamadores sí atrapan, tanto la cola como la sesión. Es teórico con
  AndroidKeyStore, pero una excepción no atrapada cerraría la app.
- Carrera entre el logout y el trabajo diferido (D-77). Si la sesión cambió durante la pasada (logout o login de
  otra cuenta), `SyncWorker` no programa `sync-diferido`. No había filtración (el procesador vuelve a leer la
  sesión y envía solo filas de la cuenta actual), pero el trabajo programado no tenía que sobrevivir al logout.
- Fuera de alcance, documentado: la purga por antigüedad (90 días) de las sesiones locales queda para la parte 13;
  el texto de D-76 ahora dice que lo conservado no tiene un límite de tiempo garantizado.

**D-81 — Pantallas del entrenamiento del alumno: lectura del resumen, deshacer, versión y envío (parte 10b, PR 2)**
- Estado: CERRADA (2026-10-27). Decisiones del usuario: dos PRs (datos y UI), deshacer de 10 s, conteos del diálogo
  de cierre de sesión en 10b y rechazo definitivo sin acciones; el resto sale del diagnóstico del PR 2.
- `EntrenamientoRepository.observarSesion(entrenamientoId)`: Resumen necesitaba leer la sesión ya finalizada y
  `observarEnCurso()` emite `null` al finalizar. Filtra por el `alumnoId` de la sesión (`EntrenamientoDao.observarPorId`)
  y da `null` si la sesión es de otra cuenta. Sin migración.
- Deshacer (precisa D-77): al guardar, Sesión muestra un `Snackbar` "Serie guardada" con "Deshacer" durante
  `VENTANA_DESHACER` (10 s). Solo se deshace la última serie: cada guardado reemplaza el Snackbar, porque deshacer
  una anterior desordenaría los números de serie. La misma acción está en la tarjeta del ejercicio como acción
  personalizada de TalkBack. Pasada la ventana, el repositorio responde `NoSePuedeDeshacer` y se avisa "Ya no se
  puede deshacer esta serie.".
- La marca " · Sin enviar" aparece 5 s después de que la serie sale de la retención para deshacer, no 5 s después de
  guardarla: si no, con señal toda serie la mostraría durante la ventana. Se calcula con una función pura
  (`MarcaDeEnvio`) y un reloj inyectable.
- "Empezá" crea la sesión y abre Sesión con Registrar serie del primer ejercicio encima, así que atrás vuelve a
  Sesión. Atrás desde Sesión vuelve a Hoy sin finalizar. Finalizar lleva a Resumen sacando Sesión de la pila, y
  reabrir la app no vuelve al Resumen.
- Versión de la rutina con una sesión en curso: Hoy muestra siempre la sesión (manda la copia del día). Entrenar
  marca "En curso" el día de la misma posición solo si `versionRutina` coincide con la vigente; si no, ningún día se
  marca y todos los "Empezá" quedan deshabilitados con el aviso de la spec (§4.6).
- Estado de envío en Hoy y en el diálogo de cierre de sesión: sale de `observarEstadoDeEnvio()` (D-79), que cuenta
  series aparte de las otras operaciones. Se eliminan `SesionRepository.registrosSinSincronizar()`,
  `RegistrosSinSincronizar` y `OutboxDao.observarConteo`, que quedaron sin uso.
- Rechazo definitivo (precisa la spec §0.6): solo `GlassErrorBanner` con el conteo por serie (Hoy y Resumen) y la marca
  " · No se pudo enviar" por serie en Sesión. Sin "Ver detalle", reintentar ni descartar, así que el banner de Hoy no se
  cierra hasta que exista una acción para descartar.
- Pendientes: con el cronómetro de la 10c, "Guardar serie" ya no vuelve a Sesión y el Snackbar de deshacer queda sin
  lugar (spec §7.7); si se rechaza solo el "finalizar", las series llegaron y no hay banner; los pendientes dicen
  "registros" y los rechazados "series".

**D-74 — Cifrado de la columna `payload` de la cola de salida (parte 10b)**
- Estado: CERRADA (2026-10-23). Decisión del usuario: cifrarla al empezar la 10b, como pidió la revisión de seguridad
  de la 10a.
- Problema: desde la 10b el payload lleva series (peso, repeticiones, RIR) y puede quedar en el dispositivo después
  del logout (D-57). La base está fuera del backup (D-23), pero en claro la lee cualquiera con acceso al archivo
  (dispositivo rooteado, volcado forense).
- Clave: AES-256-GCM con `CifradorAesGcm` y una clave propia del Android Keystore, alias `glasser_outbox`.
  `ClaveKeystore.obtenerOCrear(alias)` recibe el alias y la sesión sigue con `glasser_sesion` (D-21): una clave por
  uso, no exportable. El cifrador de la cola lo arma `SyncModule`; el de la sesión, `DataStoreModule`.
- Datos asociados (AAD): `id` y `alumnoId` de la fila, separados por `|` (los dos son UUID, así que no hay
  ambigüedad). Un payload cifrado copiado a otra fila, o a la de otro alumno, no se descifra. `tipoOperacion` y
  `entidadId` no entran: quien puede escribir la base ya puede borrar o alterar la cola, y cambiarlos solo enviaría
  datos del mismo alumno con su propio token.
- Formato: `v1:` + base64 de `IV (12 bytes) || texto cifrado || tag (16 bytes)`. El prefijo versiona el formato.
- Escritura: un único punto, `ColaDeSalida.encolar(fila)` (`core/sync`), que cifra y llama a `OutboxDao.insertar`
  dentro de la transacción de la escritura local. `AlumnoRepositoryImpl.aceptarConsentimiento` ya pasa por ahí y
  escribe la cola antes que la marca local. Lectura: `ProcesadorOutbox` descifra con `CifradorDeCola.descifrar` y
  le pasa al `ManejadorDeOperacion` la fila con el payload en claro; los manejadores no cambian.
- Legado: una fila sin prefijo se leía como texto plano (solo existían en builds de desarrollo anteriores a la 10b: el
  consentimiento `{"acepto":true}` que pasó la migración 3→4). **Precisado por D-80:** ya no se lee, porque dejaba
  inyectar operaciones en claro. Esas filas, si quedaran, pasan a ERROR.
- Falla del Keystore:
  - Al cifrar: `GeneralSecurityException` (un `ProviderException` se unifica, como en la sesión). Nunca se guarda en
    claro: la transacción se revierte entera y el repositorio devuelve error (`Inesperado` en el consentimiento); el
    alumno ve el error y puede volver a intentar.
  - Al descifrar: una falla permanente (otra clave, otro `id` o `alumnoId`, dato alterado, base64 inválido, sin
    prefijo) deja la fila en ERROR con `PAYLOAD_ILEGIBLE`, sin reintento, sin guardar ni loguear el valor ni la
    causa, y la cola sigue con la siguiente. La fila no se borra. **Precisado por D-80:** una falla pasajera del
    Keystore ya no descarta la fila: la cola espera y reintenta.
- Riesgo aceptado:
  - Si la clave se pierde (Keystore borrado o invalidado), las filas pendientes ya no se pueden enviar y pasan a
    ERROR al procesarse: esos registros no llegan al backend. Es el mismo modo de falla que la sesión. (Una falla
    transitoria del Keystore ya se distingue de una clave perdida: D-80.)
  - Protege los datos en reposo, no frente a un atacante que controla la app en ejecución (con root puede usar la
    clave del Keystore a través de la app).
  - Quedan en claro los metadatos de la fila (`alumnoId`, `tipoOperacion`, `entidad`, `entidadId`, fechas,
    `intentos`, `ultimoError`), que no tienen datos de salud.

**D-75 — Tope de reintentos por 5xx, `codigoApi` validado y tablas clasificadas para el logout (parte 10b)**
- Estado: CERRADA (2026-10-23). Pedidos de la revisión de seguridad de la 10a.
- Tope de reintentos. Problema: una fila que el backend responde siempre con 5xx (por ejemplo, un bug que dispara
  ese payload) trababa la cola para siempre, porque una fila reintentable la detiene (D-55).
  - Una fila pasa a ERROR con `REINTENTOS_AGOTADOS` cuando un 5xx la lleva a `MAX_INTENTOS_5XX` (20) intentos o más
    **y** tiene al menos 24 horas desde `creadoEn` (`ANTIGUEDAD_MINIMA_PARA_AGOTAR`). La cola sigue con la siguiente.
  - Por qué 20: con el backoff del worker (10 ejecuciones en unas 4 horas, D-55) y el periódico de 1 hora, son del
    orden de medio día de fallos seguidos si nadie abre la app.
  - Por qué la antigüedad: cada registro dispara un envío (`REPLACE`), así que con el backend caído una hora durante
    un entrenamiento se llega a 20 en minutos. Sin la antigüedad, la sesión pasaría a ERROR y, detrás, todas sus
    series (el backend no encuentra la sesión). Con ella, una caída de menos de un día no deja nada en ERROR.
  - Solo cuentan los 5xx (y cualquier otro código no exitoso que no sea 4xx). No cuentan sin conexión
    (`IOException`), 408, 429, 401 ni 409 `CONFLICTO_CONCURRENCIA`: no son culpa de la fila.
  - Cambia el significado de `intentos` (precisa D-55): cuenta los 5xx más el envío que pasa la fila a ERROR. Las
    esperas que no cuentan guardan el motivo en `ultimoError` sin sumar (`OutboxDao.registrarEspera`). El esquema no
    cambia.
  - Efecto aceptado: si la fila agotada es un padre (un entrenamiento), sus hijas reciben 4xx y también pasan a
    ERROR. Quedan visibles en el aviso de errores (D-61) y conservan el payload para la acción de reintentar o
    descartar, que todavía no existe.
- `ultimoError`: el `codigo` del `ApiError` se usa solo si cumple `^[A-Z0-9_]{1,64}$`; si no, se guarda `HTTP <código>`.
  El mismo código validado es el que reciben `yaAplicada` y la regla del 409 de concurrencia. El mensaje del backend
  y el payload nunca se guardan (regla 9).
- Test de tablas: `DatosLocalesDeUsuarioTest` (instrumentado) lee las tablas de `sqlite_master` y falla si alguna no
  está en `TABLAS_QUE_BORRA_EL_LOGOUT` (las que vacía `DatosLocalesDeUsuarioRoom`), ni en `TABLAS_QUE_SE_CONSERVAN`
  (`outbox`, `consentimiento_local`, `grupo_muscular`, `ejercicio`), ni es interna (`sqlite_*`, `android_metadata`,
  `room_master_table`). El mensaje dice qué hacer. Otro test llena cada tabla de las dos listas y verifica que el
  logout vacíe las primeras y conserve las segundas, así la lista no puede quedar desactualizada respecto del código.
- Sumado (mismo criterio que D-65): `AlumnoRepository.alumno(id)` filtra por el `coachId` de la sesión
  (`AlumnoDao.observarPorId(id, coachId)`); un alumno de otro coach, o sin sesión de coach, emite `null`.
- El reloj inyectado (`() -> Instant`) pasó de `AlumnoDataModule` a `core/common/RelojModule`, porque ahora también lo
  usa `ProcesadorOutbox`.

**D-54 — WorkManager 2.12.0 con Hilt (`hilt-work` 1.4.0)**
- Estado: CERRADA (2026-10-23).
- Versiones (estables más nuevas en Google Maven al 2026-10-23): `androidx.work:work-runtime` 2.12.0, y
  `androidx.hilt:hilt-work` 1.4.0 con su procesador `androidx.hilt:hilt-compiler` 1.4.0 por KSP, que genera la
  fábrica de los workers anotados con `@HiltWorker` (sin él, Hilt no puede crear el worker). Se declara
  `work-runtime` y no `work-runtime-ktx`: desde la 2.9 las extensiones de Kotlin (`CoroutineWorker`, los builders)
  están en `work-runtime` y el `-ktx` solo depende de él. `work-runtime` trae Room 2.7.0 y coroutines 1.9.0 como
  transitivas; Gradle resuelve a las del proyecto (2.8.5 y 1.11.0, D-51).
- Inicialización: `GlasserApplication` implementa `Configuration.Provider` con la `HiltWorkerFactory`, y el manifiesto
  quita `androidx.work.WorkManagerInitializer` del `InitializationProvider` de App Startup (`tools:node="remove"`).
  WorkManager se inicializa a demanda, con la fábrica de Hilt.
- No se agrega `work-testing`: `TestListenableWorkerBuilder` y `WorkManagerTestInitHelper` necesitan un `Context` de
  Android (tests instrumentados o Robolectric, que el proyecto no usa). La lógica del envío vive en `ProcesadorOutbox`,
  Kotlin sin Android, y se prueba con tests unitarios y fakes (D-22); el worker solo traduce el resultado, con una
  función pura también testeada. Si hace falta probar la programación real (las políticas del trabajo único), se suma
  como test instrumentado.

**D-55 — Cola de salida genérica (`outbox`) y `SyncWorker`**
- Estado: CERRADA (2026-10-23).
- Tabla (Room v4): `seq` autoincremental (orden FIFO; `AUTOINCREMENT` para que no se reutilice después de borrar), `id`
  UUID v4 de la fila (único), `alumnoId`, `tipoOperacion`, `entidad`, `entidadId` (UUID del registro: la clave de
  idempotencia del backend, D-10), `payload` JSON, `creadoEn`, `intentos`, `ultimoError` y `estado` `PENDIENTE` |
  `ERROR`, con índice `(alumnoId, estado)`. La fila enviada se borra: la cola no tiene estado "sincronizada".
- Escritura: el repositorio inserta la fila en la misma transacción que la escritura local y llama a
  `ProgramadorSync.sincronizarAhora()` al terminar la transacción, nunca dentro (si se revierte, no hay nada que
  enviar). El payload lleva lo mínimo para armar el request y no depende de otras tablas, porque el logout borra todo
  menos la cola (D-57).
- Manejador por tipo: cada funcionalidad registra un `ManejadorDeOperacion` con `@IntoSet`: `tipoOperacion`,
  `enviar(fila)` y `yaAplicada(codigoHttp, codigoApi)` para los errores que, en ese tipo, significan que la operación
  ya estaba aplicada. `ProcesadorOutbox` elige por tipo, así los tipos del entrenamiento (parte 10b) se suman sin tocar
  el worker. Una fila de un tipo sin manejador pasa a ERROR (`TIPO_DESCONOCIDO`).
- Procesamiento: solo las filas del alumnoId de la sesión, porque el cliente manda el token vigente. Antes de cada
  fila se relee la sesión y, si cambió, se detiene. Un `Mutex` en el procesador (singleton) evita que el trabajo
  único y el periódico procesen la cola a la vez.
- Clasificación de la respuesta:
  - 2xx: se borra la fila.
  - `IOException`, 5xx, 408, 429 y 409 `CONFLICTO_CONCURRENCIA`: reintentable. Suma un intento y guarda el motivo; la
    fila queda PENDIENTE y la cola se detiene, porque la siguiente puede ser hija de esa y no puede llegar antes.
  - 401: solo llega si el refresh automático ya falló. No es culpa de la fila: no se marca ERROR, se trata como
    reintentable y la cola espera al próximo login.
  - Resto de los 4xx (400, 403, 404, 411, 413 y 409 con otro código): la fila pasa a ERROR con `ultimoError`, no se
    borra ni se reenvía, y la cola sigue con la siguiente.
  - Payload o respuesta ilegible (`SerializationException`) u otra excepción local: ERROR, para que un bug no trabe la
    cola para siempre.
  - El `codigo` se lee con `HttpException.apiError(json)`. `ultimoError` guarda un código técnico (`HTTP 409
    ORDEN_REPETIDO`, `SIN_CONEXION`), nunca el mensaje del backend ni el payload (regla 9).
  - Precisa el punto 5 de arquitectura §3 ("4xx: se marca ERROR"): 408, 429, 409 de concurrencia y 401 no son errores
    de la fila.
- Worker: `SyncWorker` (`@HiltWorker`, `CoroutineWorker`) devuelve `success` si la cola terminó y `retry` si quedó una
  fila reintentable, con backoff exponencial desde 30 s y hasta 10 ejecuciones seguidas (unas 4 horas). Después
  devuelve `failure` y la fila sigue PENDIENTE para el próximo disparador.
- Disparadores: el trabajo único `sync`, con `NetworkType.CONNECTED` y `ExistingWorkPolicy.REPLACE` (nunca hay dos;
  si esperaba un backoff, un registro nuevo lo adelanta; si estaba corriendo, se cancela y vuelve a empezar, y el envío
  interrumpido se repite sin duplicar), se encola al registrar, al iniciar sesión de alumno y al abrir la app. Este
  último lo dispara `MainActivity` y no `Application`: WorkManager también levanta el proceso para correr un
  reintento, y reemplazar ahí el trabajo reiniciaría el backoff en cada intento. Además hay un trabajo periódico
  `sync-periodico` cada 1 hora, con red y `ExistingPeriodicWorkPolicy.KEEP`. La vuelta de la conexión la cubre la
  restricción de red de los dos.
- Idempotencia: la fila se borra recién después del 2xx y nunca se regeneran ids, así un reintento tras una respuesta
  perdida reenvía el mismo `entidadId` y el backend no duplica (D-10, D-44).
- Riesgo aceptado: entre que el worker relee la sesión y manda la request, otra cuenta tendría que cerrar la sesión
  anterior e iniciar la suya para que una fila salga con un token ajeno. El logout cancela antes el trabajo y las
  requests en vuelo, y un login lleva al menos un viaje de red, así que la ventana es despreciable.

**D-56 — El consentimiento se envía por la cola genérica**
- Estado: CERRADA (2026-10-23). Decisión del usuario: unificar las dos colas.
- Tipo `CONSENTIMIENTO_ACEPTADO`, entidad `ALUMNO`, `entidadId` igual al alumnoId y payload `{"acepto":true}` (el
  cuerpo de `POST /api/alumno/consentimiento`, sin datos del alumno). `aceptarConsentimiento` ya no llama a la red:
  escribe la fila y la marca local `consentimiento_local` (D-63) en una transacción, programa el envío y devuelve
  éxito. Corrige D-29, que intentaba la red justo después de la transacción.
- Migración 3→4: las filas de `consentimiento_outbox` pasan a `outbox` como PENDIENTE, en orden de `creadoEn` y con su
  `id` y su `creadoEn`, y la tabla vieja se borra. Se pasan todas, aunque haya varias del mismo alumno: el código
  anterior nunca borraba la fila después de un envío exitoso, así que la mayoría ya está aplicada en el backend.
- 409 `CONSENTIMIENTO_YA_ACEPTADO` cuenta como enviada: el endpoint no recibe un id y trata el consentimiento como
  inmutable, así que un segundo envío responde 409. Para esta operación significa que ya está aplicada (reintento
  tras una respuesta perdida, filas migradas que ya se habían enviado o aceptación repetida) y la fila se borra.
  Cualquier otro 409 no.

**D-57 — Logout: se borran los datos locales de usuario, menos la cola de salida (cierra D-34)**
- Estado: CERRADA (2026-10-23). Decisión del usuario: los registros pendientes no se descartan al cerrar sesión.
- Logout, en este orden: cancela el trabajo único y el periódico, cancela las requests autenticadas, borra la sesión,
  borra de Room los datos de usuario en una transacción (`alumno`, `rutina_vigente`, `dia_rutina_vigente` y
  `ejercicio_rutina_vigente`, sea la copia del coach o la del alumno) y, por último, revoca el refresh como mejor
  esfuerzo. Se conservan la cola de salida (filas PENDIENTE y ERROR), la marca local del consentimiento (D-63) y el
  catálogo de ejercicios, que es público. No se usa `clearAllTables()`: `DatosLocalesDeUsuario` tiene la lista de tablas y cada tabla nueva con datos de usuario se
  suma ahí.
- La limpieza va después de borrar la sesión: un repositorio cuya respuesta llega tarde verifica la sesión dentro de
  su transacción y ya no escribe datos del usuario anterior. Lo hacen todos los que escriben datos de usuario después
  de una request (`RutinaAlumnoRepository` con el alumnoId; `AlumnoRepository` y `RutinaRepository` con el coachId,
  D-65): cancelar las requests en vuelo no alcanza, porque una respuesta que Retrofit ya leyó se escribiría igual.
- Una sesión que cierra un refresh rechazado pasa por la misma limpieza que el logout (D-65).
- Login: también borra los datos de usuario antes de guardar la sesión nueva, por si quedó algo. Si es un alumno,
  programa la sincronización y el trabajo periódico, que retoman sus filas pendientes.
- Aviso antes de salir: `SesionRepository.registrosSinSincronizar()` emite cuántas filas pendientes y con error tiene el
  alumno de la sesión, para que la UI le avise antes del logout con el texto de la spec. El logout no se bloquea.
- Otro alumno en el mismo dispositivo: las filas del anterior no se tocan ni se envían, porque el worker filtra por el
  alumnoId de la sesión (D-55), y no cuentan en su aviso. Se envían cuando su dueño vuelve a iniciar sesión. Una sesión
  de coach tampoco las envía.
- Riesgo aceptado: después del logout quedan en el dispositivo los payloads de la cola sin enviar, que pueden tener
  datos de entrenamiento o de salud. Se acota con el payload mínimo (solo el cuerpo del request), con la base fuera
  del backup (D-23) y porque la cola se vacía en cuanto el dueño vuelve a entrar con red. Las filas en ERROR quedan
  hasta que haya una acción para reintentarlas o descartarlas (fuera de esta parte). Si el dueño no vuelve, quedan:
  borrarlas sería perder registros que el alumno no sincronizó, que es justo lo que se decidió no hacer.
- Qué cambia respecto de D-34: D-34 dejaba Room sin limpiar en el logout y postergaba la limpieza completa a la parte
  10 "para no descartar registros sin sincronizar". Ahora el logout borra todos los datos de usuario, y los registros
  sin sincronizar no se pierden porque viven en la cola, que es lo único que se conserva. También resuelve el
  pendiente de D-47: las tablas de rutina entran en la limpieza.

**D-58 — Rutina del alumno en las tablas de D-47, con `coachId` nulo (Room v4)**
- Estado: CERRADA (2026-10-23).
- Decisión: la rutina vigente que baja el alumno (`GET /api/alumno/rutina`, con el mismo `RutinaResponse` que ve el
  coach) se guarda en `rutina_vigente`, `dia_rutina_vigente` y `ejercicio_rutina_vigente` con `coachId = null`. La
  columna pasa a admitir null; como SQLite no cambia un `NOT NULL` con `ALTER TABLE`, `DE_3_A_4` recrea
  `rutina_vigente` y copia sus filas (las tablas hijas la referencian por nombre y Room verifica las claves foráneas
  al terminar). El alumno lee `WHERE alumnoId = <sesión> AND coachId IS NULL`; el coach sigue filtrando por su coachId.
- Descartado: tablas propias del alumno. Serían tres entidades, un DAO y mappers idénticos para el mismo recurso del
  backend, y la sesión de entrenamiento (10b) va a referenciar los ids de día y de ejercicio de esa misma versión.
- `RutinaAlumnoRepository` (`feature/entrenamiento`): `observar()` lee de Room y `sincronizar()` reemplaza la copia
  entera en una transacción. 204 la borra (sin rutina, D-40); 404 la borra y falla con `CuentaNoDisponible` (D-41);
  sin red falla con `SinConexion`; cualquier otro caso con `Inesperado`. No se lee el cuerpo de los errores.
- Límite: la clave primaria sigue siendo `alumnoId`, así que en un mismo dispositivo la copia del alumno y la que cacheó
  su coach se pisan. Como el login y el logout borran todo (D-57), nunca conviven dos sesiones: en el peor caso la
  pantalla vuelve a pedir la rutina.

**D-59 — Hoy y Entrenar comparten un ViewModel por grafo del alumno (parte 10a)**
- Estado: CERRADA (2026-10-23).
- Decisión: `AlumnoGraph` (grafo anidado con `AlumnoHoy` y `AlumnoEntrenar`) tiene un único `InicioAlumnoViewModel`, que
  lee la rutina de Room con `RutinaAlumnoRepository.observar()`, llama a `sincronizar()` una sola vez al crearse y
  concentra el cierre de sesión provisorio. `AlumnoHoy` sigue siendo el destino al que navega el consentimiento.
  Entrenar se apila sobre Hoy (atrás vuelve a Hoy y desde Hoy se sale de la app); volver a Hoy desde la barra inferior
  hace `popBackStack` a Hoy, así que cambiar de pestaña no vuelve a descargar nada. Al cerrar sesión, el cambio de sesión
  lleva a Login, saca el grafo de la pila y el ViewModel se destruye: la rutina de un alumno nunca queda en memoria para
  el siguiente.
- Descartado: un ViewModel por pantalla. Cada pestaña descargaría de nuevo y las dos podrían mostrar estados distintos
  para el mismo dato.
- Estados de la rutina (`EstadoRutinaAlumno`): `Cargando` solo si no hay rutina en Room y todavía no terminó el primer
  intento; con rutina en Room no hay espera y un error de refresco no se muestra. La primera descarga tiene tope de 10 s
  (`withTimeoutOrNull`): pasa a error de descarga. "Volver a revisar" y "Reintentar" no vuelven al spinner: deshabilitan
  el botón mientras corren y, si fallan por falta de conexión, avisan con el `Snackbar` de la spec. Un `204` seguido de un
  intento sin conexión sigue mostrando "sin rutina" (el servidor ya lo dijo), no "todavía no bajamos tu rutina". Una
  rutina sin días (que el backend no devuelve) se trata como sin rutina para no romper la pantalla.
- Día que toca: sin historial de entrenamientos es el Día 1 (regla de la spec). La regla completa llega en 10b con las
  sesiones; `posicionDiaSugerido` es el único lugar que cambia y lo usan Hoy y Entrenar.

**D-60 — "Sin conexión" se deduce del último intento de sincronizar (parte 10a)**
- Estado: CERRADA (2026-10-23). Reabierta solo para el diálogo de cierre de sesión, que consulta la red en el momento
  (D-64). La fila de sincronización de Hoy sigue como dice esta decisión.
- Decisión: no hay un monitor de conectividad en el dominio. La app trata "sin conexión" como "el último intento de
  descargar la rutina falló sin red", que es lo mismo que sabe hacer sin agregar una dependencia ni un `Context` al
  ViewModel. Alimenta la fila de sincronización de Hoy y el párrafo "Estás sin conexión..." del cierre de sesión.
- Límite: se actualiza al abrir Hoy y al tocar "Volver a revisar" o "Reintentar". Si el celular recupera la red con la
  pantalla abierta, la fila sigue diciendo "Sin conexión" hasta el próximo intento (la cola de salida se envía igual,
  porque WorkManager reacciona a la red por su cuenta). Cuando haga falta una señal en vivo, se agrega una interfaz en
  `domain` con su implementación en `data` (`ConnectivityManager`) y el ViewModel la combina; el resto no cambia.

**D-61 — Indicador de sincronización y cierre de sesión con lo que la cola de salida sabe hoy (parte 10a)**
- Estado: CERRADA (2026-10-23). Los textos de la fila y del diálogo pasaron a la variante genérica sin número en D-67.
- Decisión: la cola informa cuántas filas hay pendientes y cuántas con error, sin distinguir su tipo. En 10a la unidad
  del contador es la fila de la cola (en la práctica, el consentimiento), no la serie que pide la spec (0.5); cuando 10b
  registre series, la capa de datos tiene que exponer el conteo por tipo y la fila pasa a decir "n registros" por series y
  "Hay datos sin enviar." si solo hay operaciones de la sesión. Hoy muestra "Todo sincronizado", "Sin conexión. Todo se
  guarda en tu celular.", "{n} registros sin enviar" y "Sin conexión. {n} registros sin enviar.".
- Las filas en ERROR se muestran como el `GlassErrorBanner` de la spec, sin "Ver detalle": todavía no existe la lista de
  rechazados ni el estado "revisado" ("Entendido"), y un botón sin acción sería un stub. Queda pendiente junto con la 10c.
- El cierre de sesión pregunta siempre (`GlassDialog`). El número del párrafo de pendientes es `pendientes` y no `total`:
  las filas en ERROR no se reenvían solas, así que decir que "se envían cuando vuelvas a entrar" sería falso para ellas. Los
  párrafos de "entrenamiento en curso" y de "solo operaciones de la sesión" llegan con 10b y 10c. No hay opción de
  descartar (decisión del usuario sobre D-34, cerrada en D-57).
- Pendiente de datos: el aviso neutro del Login por registros de otra cuenta (spec 0.7) no se puede hacer, porque
  `registrosSinSincronizar()` emite `NINGUNO` sin sesión.

**D-62 — `GlassBottomNav` y textos de botones de Hoy y Entrenar (parte 10a)**
- Estado: CERRADA (2026-10-23).
- Decisión: la navegación inferior recibe la lista de destinos y calcula "{etiqueta}, pestaña {i} de {n}" (`Role.Tab`, con
  `selected`: TalkBack agrega "seleccionada"). Su relleno se extiende por detrás de la barra de navegación del sistema
  (el contenedor `GlassScreen` ya reserva ese inset debajo de ella), para que no quede un hueco con el degradé; con
  fuente al 200 % los destinos crecen en alto y la etiqueta sigue en una línea. Los íconos `ic_house` e `ic_dumbbell` son
  de trazos rectos, estilo Lucide.
- Los textos de botón de estas pantallas llevan mayúscula inicial ("Cerrar sesión", "Cancelar", "Volver a revisar",
  "Reintentar"), como los escribe `docs/diseno/entrenamiento.md` y `rutinas.md`. Sigue abierta la pregunta 4 del sistema de
  diseño (minúscula en el Figma); cambiarlo es tocar `strings.xml`.
- El Figma (Hoy 3:222, Entrenar 3:499) no se pudo cotejar: esta parte se hizo siguiendo la spec 10.0.

**D-63 — Marca local del consentimiento en `consentimiento_local` (Room v4, parte 10a)**
- Estado: CERRADA (2026-10-23). Decisión del usuario: tabla Room propia.
- Problema: el alumno no tiene fila propia en `alumno`. Esa tabla es la copia que cachea el coach y exige `coachId`, que
  el alumno no conoce, y el backend no le expone un `GET` de su perfil ni si ya aceptó. Por eso `alumnoActual()` emitía
  siempre `null` para un alumno: después de aceptar la pantalla no navegaba a Hoy y, al reabrir la app, volvía a pedir
  el consentimiento. La actualización de `consentimientoEn` en `aceptarConsentimiento` tampoco encontraba la fila.
- Decisión: tabla `consentimiento_local` (`alumnoId` PK, `aceptadoEn` en epoch millis). `aceptarConsentimiento` la
  escribe en la misma transacción que la fila de la cola (regla 2) y programa el envío al terminarla, como antes. Si la
  fila ya existe no se pisa (`INSERT OR IGNORE`): queda la fecha de la primera aceptación.
- `AlumnoRepository.consentimientoAceptado(): Flow<Boolean>` reemplaza a `alumnoActual()`, que solo se usaba para esto.
  Observa la tabla para el alumnoId de la sesión y emite `false` sin sesión de alumno; el consentimiento de otro alumno
  no cuenta. `ConsentimientoViewModel` navega a Hoy una sola vez, la primera vez que el flujo emite `true`: cubre a la
  vez el "acabo de aceptar" y el "ya había aceptado" al reabrir, sin esperar a la red. Se borraron `alumnoActual()`,
  `AlumnoDao.obtenerPorId` y `ConsentimientoUiState.alumnoNombre`, que quedaban sin uso.
- Sobrevive al logout y al login, como la cola (D-57): no entra en `DatosLocalesDeUsuario`. Su único objetivo es que el
  mismo alumno no vuelva a ver el consentimiento cuando entra de nuevo en el mismo dispositivo, y borrarla en el logout
  lo traería de vuelta en cada inicio de sesión. Es un dato mínimo (el alumnoId y la fecha, nada de salud) y la base
  está fuera del backup (D-23). Otro alumno en el mismo dispositivo no la ve: se filtra por el alumnoId de la sesión.
- Migración: se agrega a `DE_3_A_4`, que todavía no está publicada, en vez de abrir una v5. Crea la tabla y la llena
  con una fila por alumno de `consentimiento_outbox` (su primer `creadoEn`) antes de borrar la tabla vieja: quien ya
  había aceptado con la v3 no vuelve a ver la pantalla. No se completa desde `alumno`: esas filas son del coach.
- Límite: la marca es por dispositivo. Un alumno que aceptó en otro celular ve el consentimiento una vez en este;
  aceptar de nuevo encola un envío que el backend responde con 409 `CONSENTIMIENTO_YA_ACEPTADO`, que la cola toma como
  enviado (D-56). Cerrarlo del todo necesita que el backend exponga si el alumno ya aceptó.
- Si el backend rechaza el consentimiento con otro 4xx, la marca local queda y la fila pasa a ERROR: se ve en el aviso
  de errores de sincronización (D-61), no volviendo a mostrar la pantalla.

**D-64 — Conectividad consultada al abrir el diálogo de cierre de sesión (parte 10a, reabre D-60 solo para eso)**
- Estado: CERRADA (2026-10-23).
- Problema: el párrafo "Estás sin conexión..." del diálogo de cierre de sesión salía del último intento de bajar la
  rutina (D-60), que se hace al crear el ViewModel. Si la red se cortó o volvió después, el diálogo mentía justo en el
  momento en que el alumno decide si sale con registros sin enviar.
- Decisión: interfaz `Conectividad` en `feature/auth/domain` con `fun hayConexion(): Boolean`, una consulta en el
  momento y no un `Flow`: el diálogo la pide al abrirse y no necesita seguir cambios mientras está abierto. La
  implementación (`ConectividadAndroid`, en `feature/auth/data`, provista por Hilt) toma la red activa de
  `ConnectivityManager` y cuenta como conexión solo si tiene `NET_CAPABILITY_INTERNET` y `NET_CAPABILITY_VALIDATED`
  (Android comprobó que llega a internet; un Wi-Fi con portal cautivo cuenta como sin conexión). Vive junto a la sesión
  porque su único uso es el cierre de sesión.
- Permiso: `ACCESS_NETWORK_STATE` ya llegaba al manifiesto fusionado por `work-runtime`; se declara explícito porque
  ahora lo usa el código de la app y no tiene que depender de una librería.
- Tests: `FakeConectividad` a mano (D-22). La implementación no tiene test local, porque `ConnectivityManager` necesita
  Android y el proyecto no usa Robolectric (D-54); su lógica es una sola condición.
- Límite: la fila de sincronización de Hoy sigue con D-60. Si más adelante necesita una señal en vivo, se suma un
  `Flow` a esta misma interfaz.

**D-65 — Limpieza al cerrar sesión, la cierre quien la cierre (parte 10a, revisión de seguridad)**
- Estado: CERRADA (2026-10-23). Decisión del usuario: corregir M1, M2 y M3 de la revisión dentro de la 10a.
- Logout que no se corta (M1): quien llama corre en el `viewModelScope` de una pantalla que se destruye apenas se borra
  la sesión, porque la navegación vuelve a Login. Antes, la parte sin cancelar empezaba después de `sesionLocal.borrar()`,
  que al volver de su `withContext` tiraba `CancellationException` si la pantalla ya se había destruido, y no se
  borraban los datos ni se revocaba el refresh. Ahora el cuerpo entero de `logout()` corre en
  `withContext(NonCancellable)`, con el orden de D-57. Se descartó lanzarlo en el alcance de la app: el logout seguiría
  sin terminar cuando vuelve, y quien lo llama no podría contar con que los datos ya no están.
- Escrituras tardías (M2): `AlumnoRepository` (sincronizar, alta, editar, pausar, reactivar, baja) y `RutinaRepository`
  (cargar, guardar y el borrado por 404) escriben solo si la sesión sigue siendo del coach que hizo la request,
  verificándolo dentro de la transacción, como `RutinaAlumnoRepository` con el alumnoId (D-57). Funciona porque las
  transacciones de Room son exclusivas y la limpieza corre después de borrar la sesión: o la escritura termina antes
  y la limpieza la borra, o empieza después y ve que no hay sesión. Si la sesión cambió, la acción devuelve
  `Inesperado` (la pantalla que la pidió ya no está).
- Cierre por refresh rechazado (M3): `RenovadorDeSesion` borra la sesión sin pasar por el logout, así que no se
  cancelaba la sincronización ni se borraban los datos (alumnos con restricciones de salud, rutinas) hasta el próximo
  login. `LimpiezaAlCerrarSesion` (`feature/auth/data`) observa la sesión desde que arranca la app (`GlasserApplication`,
  en el alcance de la app) y, cada vez que queda sin sesión, cancela la sincronización y borra los datos de usuario
  conservando la cola y el consentimiento (D-57, D-63). También reacciona al arrancar sin sesión, lo que completa una
  limpieza que un cierre del proceso dejó a medias. El logout llama a la misma función de borrado, así los dos cierres
  comparten el camino y el logout termina con los datos ya borrados; el observador vuelve a correr después y no
  encuentra nada.
- La limpieza que llega tarde no borra a la cuenta siguiente: el borrado verifica dentro de la transacción que siga
  sin haber sesión, y la cancelación de la sincronización también se saltea si ya entró otra cuenta.
- Descartado: limpiar desde `RenovadorDeSesion`. La capa de red pasaría a conocer Room y WorkManager, y quedarían dos
  caminos de limpieza (cualquier otra forma de perder la sesión, como una clave del Keystore que ya no descifra, seguiría
  sin cubrirse).

**D-66 — Hoy y Entrenar no pintan nada hasta que Room responde (parte 10a, revisión UX/UI)**
- Estado: CERRADA (2026-10-23). Decisión del usuario: corregir M3 de la revisión dentro de la 10a.
- Problema: el estado inicial de `InicioAlumnoViewModel` era `Cargando` con "Todo sincronizado": unos milisegundos con una
  pantalla falsa (spinner "Buscando tu rutina…") antes de que Room emitiera, contra la spec 3.6 ("con rutina en Room no
  hay spinner"). El arranque en frío encadenaba otro destello: Splash, ruteo, spinner "Un segundo…" del consentimiento,
  Hoy.
- Decisión: `EstadoRutinaAlumno.Inicializando` es el estado inicial. Dura hasta la primera emisión combinada (rutina,
  sesión, cola, sincronización) y las pantallas no dibujan nada: sin spinner, sin saludo y sin fila de sincronización,
  pero sí barras superior e inferior. `Cargando` queda para "Room respondió que no hay rutina y la descarga sigue".
  `ConsentimientoContent` hace lo mismo mientras `cargando`: un `GlassScreen` vacío, igual que Splash y el ruteo
  (mismo degradé, sin salto). Se borró el texto "Un segundo…", que dejó de usarse.
- Descartado: mostrar el spinner recién pasados ~300 ms. Resolvía el destello de Hoy pero no el encadenado, y agregaba un
  temporizador por una espera que Room resuelve sola.
- Límite: si Room tardara de más (no pasa con una consulta local) el alumno vería la pantalla vacía y no un spinner. El
  tope de 10 s sigue cubriendo solo la descarga.

**D-67 — Fila de sincronización y cierre de sesión sin contar registros mientras la cola no distinga tipos (parte 10a)**
- Estado: CERRADA (2026-10-23). Ajusta D-61 en el texto, no en el modelo de datos.
- Problema: D-61 contaba filas de la cola (en la práctica, el consentimiento) y las mostraba como "{n} registros sin
  enviar". El alumno no registró nada: un consentimiento sin enviar se leía como "1 registro".
- Decisión: la variante genérica de la spec 0.5. La fila dice "Hay datos sin enviar." (sin conexión: "Sin conexión. Hay
  datos sin enviar.") y el párrafo del diálogo "Tenés datos sin enviar. No se pierden: ...". Los textos con plural pasaron a
  `string` simples. `RegistrosSinSincronizar` sigue con `pendientes` y `conError`: el ViewModel y la fila solo miran si son
  mayores que cero.
- Pendiente para la 10b: pasar a "{n} registros" cuando la capa de datos exponga el conteo por tipo (series vs. sesión y
  consentimiento), como dice D-61. El banner de error sigue contando filas de la cola ("{n} registros no se pudieron
  enviar") por lo mismo: se corrige junto con la fila.

**D-68 — Estados sin rutina con botón primario, centrados y con spinner al revisar (parte 10a, revisión UX/UI)**
- Estado: CERRADA (2026-10-23). Decisión del usuario: corregir M5 y M6.
- Problema: "Volver a revisar" y "Reintentar" son la única salida de los estados sin rutina y de error, y eran
  `GlassTextButton` sin relleno, a media altura de la pantalla; mientras revisaba solo se ponían grises.
- Decisión: `GlassPrimaryButton` a ancho completo, con `loading = revisando` (acción de red, sistema 5.1). El bloque
  ocupa el resto de la pantalla con `weight(1f)` y va centrado con `Arrangement.Center`; si con fuente grande no entra,
  scrollea (el scroll va después del peso, así la columna recibe el alto disponible como mínimo). Para poder pesar, Hoy
  desactiva el scroll de `GlassScreen` cuando no hay rutina y lo hace el propio bloque; con rutina scrollea todo como antes.
  `EstadoSinRutina` pasó a ser una extensión de `ColumnScope` con un parámetro `alFinal` para lo que va debajo del botón.
- Efecto en tests: con `loading` el botón no tiene texto, solo `contentDescription`; el test de "revisando" busca por ahí.

**D-69 — "Cerrar sesión" con fuente grande, rechazos con contexto y espera anunciada (parte 10a, revisión UX/UI)**
- Estado: CERRADA (2026-10-23). Decisión del usuario: corregir A1, M7 y M8.
- "Cerrar sesión" (A1): con `LocalDensity.current.fontScale >= 1,5` sale de `GlassTopBar` y se dibuja al final del
  contenido como `GlassTextButton` (sin rutina, debajo del botón de reintento). `GlassTopBar` mide primero la acción y a
  "Hoy" a 200 % y 320 dp le quedaban ~44 dp de ~77 necesarios: se partía letra por letra. Con fuente normal no cambia.
  Verificado con dos previews a 320 dp y `fontScale = 2f` (compilan, no se corrieron: no hay emulador) y un test de Compose
  que mide las líneas del título (compila, no se corrió).
- Banner de rechazo (M7): sin botones (un botón sin acción sería un stub, D-61) pero con la frase honesta de la spec 0.6:
  "{n} registros no se pudieron enviar. Quedaron guardados en tu celular, pero tu coach no los va a ver." y su singular.
- Espera anunciada (M8): `liveRegion = Polite` con `mergeDescendants` sobre el "Buscando tu rutina…" de Hoy y
  Entrenar, puesto en `EstadoSinRutina` y no en `CargandoConTexto`: las pantallas del coach usan el mismo componente y no
  se cambia su comportamiento.

**D-70 — Conectividad al abrir el diálogo, cierre de sesión que falla y nombre en blanco (parte 10a, revisión UX/UI)**
- Estado: CERRADA (2026-10-23). Decisión del usuario: corregir A2, B11 y B12. Implementa D-64 en el ViewModel.
- Conectividad (A2): `InicioAlumnoViewModel` recibe `Conectividad` y la consulta en `onCerrarSesion` (al abrir el
  diálogo), no en `init`. El resultado queda en el estado del cierre (`Preguntando(sinConexion)`) y en
  `InicioAlumnoUiState.cierreSinConexion`: el párrafo ya no sale de `sinConexion`, que sigue alimentando solo la fila de
  Hoy (D-60). Un segundo pedido con el diálogo abierto no vuelve a consultar.
- Logout que falla (B12): si `logout()` lanza, el estado vuelve a "no pedido" (el botón deja de estar deshabilitado para
  siempre) y un `Snackbar` dice "No pudimos cerrar tu sesión. Probá de nuevo." La spec no tenía este caso: se agregó a 0.7.
  La `CancellationException` se relanza: si la pantalla se destruye porque la sesión ya se borró, no es un error.
- Nombre en blanco (B11): `primerNombre()` devuelve `null` si queda vacío; Hoy omite el saludo, igual que mientras no
  llega la sesión, en vez de mostrar "Hola, .".
- Fuera de alcance: `ConsentimientoViewModel.onCerrarSesion` tiene el mismo patrón (si `logout()` lanza, no navega); no se
  tocó.

**D-73 — Plan de alimentación: cálculo de macros y totales, y peor caso del cuerpo**
- Estado: CERRADA (2026-10-23).
- Decisión: el macro de un alimento planificado es `cantidad × macros de la porción`, redondeado a 2 decimales (HALF_UP) y calculado al leer; no se guarda. El total de un día es la **suma de esos valores ya redondeados**, así lo que ve el alumno suma exactamente el total que ve. Lo único que se persiste son los 4 totales de cada `dia_plan` (`NUMERIC(14,2)`, `NOT NULL`, `CHECK >= 0`), calculados por el service con `BigDecimal` al guardar. Un día sin comidas (descanso) tiene los 4 totales en `0.00`, nunca `null`; no hay total de versión. El plan no tiene comidas LIBRE (esas son del registro del alumno, regla 5), así que los macros del plan nunca son `null`.
- Los límites dan un peor caso finito: 7 días × 8 comidas × 20 alimentos = 1.120 alimentos planificados; con `cantidad` hasta 9999,99 y macros de porción hasta 10.000, un día no pasa de 1,6 × 10^10, que entra en `NUMERIC(14,2)`.
- Tamaño del cuerpo (D-43): el peor caso (1.120 alimentos con ids y cantidad máxima, 56 nombres de 60 caracteres) pesa unos 140 KB, por debajo de los 256 KB de `LimiteDeCuerpoFilter`; un test lo arma y lo envía. No hace falta cambiar el tope.
- Motivo: coherente con D-52 (macros solo en la porción) y con que las pantallas muestren totales por día sin recalcular cada vez.
- Restricción: las porciones no se editan (un trigger de `V8` rechaza cambiar sus gramos o macros); modificar un alimento implica crear una porción nueva. Es necesario porque los macros por alimento se recalculan al leer y una versión cerrada dejaría de sumar su total guardado (regla 4).

**D-72 — Alimentos permitidos en el plan y porción del alimento**
- Estado: CERRADA (2026-10-23).
- Decisión: un plan solo puede usar alimentos globales (`CURADURIA`, `OPEN_FOOD_FACTS`) o `MANUAL` cuyo creador sea el **usuario del coach autenticado** (`sub` del token; el `creador_id` de D-52 es un id de usuario, no el `coachId`). Un alimento inexistente y uno `MANUAL` de otro usuario (incluido uno cargado por un alumno) responden el mismo `400` `VALIDACION` con el mismo mensaje, así no se revela que existe. La consulta (`findVisiblesConPorcionesByIdIn`) ya filtra por visibilidad en la base. No se lee ninguna restricción de salud del alumno; el cruce queda fuera de esta parte.
- La porción tiene que ser del alimento: `V8` agrega `UNIQUE (id, alimento_id)` a `porcion_alimento` (sobre columnas ya únicas, no toca filas) y `alimento_planificado_comida` tiene un FK compuesto `(porcion_id, alimento_id)` hacia ahí, además de la validación del service (`400` `VALIDACION`). Un alimento no se repite dentro de una comida (`UNIQUE (comida, alimento)`); sí puede estar en otras comidas.
- Motivo: el plan lo arma el coach con la misma regla de privacidad de D-52, y el FK compuesto evita en la base que una porción de otro alimento falsee los macros.

**D-71 — Plan de alimentación versionado, con comidas por cada día de la semana**
- Estado: CERRADA (2026-10-23).
- Cambio de alcance respecto de la preentrega: el plan **no es un día único**; el coach arma las comidas de cada día de la semana por separado (lunes a domingo pueden ser distintos). Un día de la semana puede quedar sin comidas (descanso) o no incluirse; tiene que haber al menos un día con al menos una comida, y un día de la semana no puede repetirse en el plan (`400` `VALIDACION`).
- Modelo (`V8__plan_alimentacion.sql`), igual que las rutinas (D-38): `plan_alimentacion` (1:1 con `alumno`, `alumno_id` UNIQUE) → `version_plan` (`numero`, `fecha_inicio`, `fecha_fin` null en la vigente, `UNIQUE (plan_id, numero)` e índice único parcial de una sola vigente) → `dia_plan` (`dia_semana` `LUNES`..`DOMINGO` con CHECK, único por versión, 4 totales) → `comida_planificada` (`nombre`, `orden`) → `alimento_planificado_comida` (`alimento_id`, `porcion_id`, `cantidad`, `orden`). Sin `ON DELETE CASCADE`; triggers que rechazan todo `UPDATE`/`DELETE` sobre días, comidas y alimentos, y en `version_plan` solo admiten cerrar una vez (reusan `rechazar_cambio_de_historico()` de `V5`). Los días se devuelven siempre en orden de semana, sin importar el orden del request; no se guarda `orden` del día.
- Endpoints: `GET` y `PUT /api/alumnos/{alumnoId}/plan-alimentacion` (COACH) y `GET /api/alumno/plan-alimentacion` (ALUMNO). El `PUT` recibe el plan completo, cierra la vigente (`fecha_fin = clock.instant()`) y crea la versión `numero + 1` con filas nuevas en la misma transacción; la cerrada no cambia. Los ids de día, comida y alimento planificado son estables dentro de la versión y se devuelven, junto con el id de la versión, para que el registro de comidas (parte siguiente) apunte a ellos. Sin plan: `204` (como D-40). Alumno ajeno, inexistente o en `BAJA`: `404` `NO_ENCONTRADO` con el mismo mensaje (como D-41); INVITADO, ACTIVO y PAUSADO tienen plan.
- Concurrencia: lock pesimista sobre la fila de `plan_alimentacion` con espera máxima de 3 s; si no se obtiene, o si dos guardados crean el plan de un alumno nuevo a la vez, `409` `CONFLICTO_CONCURRENCIA` (D-42).
- Límites: de 1 a 7 días; hasta 8 comidas por día (0 en un día de descanso); de 1 a 20 alimentos por comida; nombre de comida de 1 a 60 caracteres, sin caracteres de control ni de formato, único dentro del día sin distinguir mayúsculas ni espacios sobrantes (se guarda sin ellos; índice único `(dia, lower(btrim(nombre)))` como última barrera, porque Java y PostgreSQL no pasan a minúscula igual); `cantidad` mayor a 0, hasta 9999,99 y con 2 decimales. Los nombres de comida se pueden repetir entre días distintos.
- Textos: sin datos de salud en mensajes ni logs; los nombres de comida son texto libre del coach y no pasan por el consentimiento (igual que la nota de la rutina, D-39).
- Fuera de esta parte: registro de comidas, historial de versiones, cruce con restricciones de salud, Android y rate limiting (D-20).
- Motivo: las rutinas ya probaron este esquema de versiones inmutables; copiarlo mantiene una sola forma de versionar (regla 4), y los días por separado reflejan cómo un coach arma de verdad un plan semanal.

**D-53 — Open Food Facts: consulta desde el backend, host fijo y toda falla es "no encontrado"**
- Estado: CERRADA (2026-10-23).
- Decisión: `GET /api/alimentos/codigo-barras/{codigo}` busca primero en la base local; si no está, el backend consulta `GET {base-url}/api/v2/product/{codigo}.json?fields=product_name,brands,nutriments`. El host sale de `glasser.open-food-facts.base-url` (`OPEN_FOOD_FACTS_BASE_URL`, por defecto `https://world.openfoodfacts.org`) y nunca de una URL del cliente; el código tiene que ser solo dígitos (8 a 14), así que no puede alterar la ruta. Conexión y lectura con timeout de 3 segundos (`OPEN_FOOD_FACTS_TIMEOUT_MS`), sin seguir redirecciones. Si Open Food Facts no responde, responde con error, no conoce el producto o le faltan nombre, kcal, proteínas, carbohidratos o grasas por 100 g, la respuesta es 404 como si no existiera (la app ofrece la carga manual); nunca un 500. El cliente es una interfaz (`OpenFoodFactsClient`) para poder simularla en los tests, y el test del cliente real usa un servidor HTTP local, nunca la red.
- Lo que devuelve Open Food Facts es contenido de terceros: se recortan nombre (150) y marca (100, la primera de la lista), se reemplazan los caracteres de control y se descarta todo valor que no sea un número de 0 a 10.000. Se guarda como `OPEN_FOOD_FACTS` con una porción base "100 g" con los macros por 100 g (redondeados a 2 decimales). Si dos pedidos guardan el mismo código a la vez, gana el índice único y el segundo devuelve el alimento ya guardado.
- El service no abre transacción mientras espera a Open Food Facts, para no retener una conexión de la base.
- Frenos mientras no exista el rate limiting general (D-20): la respuesta de Open Food Facts se lee con un tope de 256 KB; como mucho 5 consultas en simultáneo (si no hay cupo se responde "no encontrado" sin consultar ni recordar el código); y un código que no devolvió nada no se vuelve a consultar por 5 minutos (memoria acotada a 10.000 códigos, se pierde al reiniciar). Efecto aceptado: si Open Food Facts cae un momento, el código fallido queda como "no encontrado" hasta 5 minutos y el cliente ofrece la carga manual. Open Food Facts limita el uso por IP, y bloquearla dejaría sin escaneo a todos.
- Los macros llegan como número o como texto decimal simple (sin exponente); cualquier otra forma se descarta. Los caracteres de control y de formato Unicode (como el que invierte el texto) se reemplazan por espacios. `OPEN_FOOD_FACTS_BASE_URL` tiene que ser `https` (`http` solo para localhost, que usan los tests).
- La migración `V7` crea la extensión `pg_trgm` (de las "trusted" desde PostgreSQL 13): el usuario de Flyway en producción necesita el privilegio `CREATE` sobre la base, o la app no arranca.
- Se loguea solo la clase de la falla (nunca la URL, el cuerpo ni el código).
- Motivo: el escaneo tiene que funcionar sin que la app conozca al servicio externo ni su formato, y una falla de un tercero no puede romper el flujo del usuario.

**D-52 — Alimentos: fuente MANUAL privada, macros solo en la porción y código de barras único por ámbito**
- Estado: CERRADA (2026-10-23).
- Modelo (`V7__alimentos.sql`): `fuente_alimento` (`CURADURIA`, `OPEN_FOOD_FACTS`, `MANUAL`), `alimento` (nombre, marca opcional, código de barras opcional, fuente, `creador_id` solo en MANUAL, nombre normalizado generado por la base sobre nombre y marca) y `porcion_alimento` (descripción, gramos, kcal, proteínas, carbohidratos, grasas y `es_base`, exactamente una por alimento). Los macros están solo en la porción: el total de una cantidad es `cantidad × macros de la porción` y no se guardan totales por alimento. Rangos como CHECK: gramos mayores a 0 y hasta 10.000; kcal y macros de 0 a 10.000. Sin datos de semilla: la planilla curada (D-02) se carga con otra migración.
- Los alimentos `CURADURIA` y `OPEN_FOOD_FACTS` son globales. Un `MANUAL` es **privado de quien lo crea**: el `creador_id` es el `sub` del access token (nunca un id del cliente), lo pueden crear el coach y el alumno, y la búsqueda y la consulta por código de barras solo lo devuelven a su creador. Para cualquier otro usuario no existe: responde igual que un código desconocido, sin revelar que existe. Un CHECK obliga a que todo MANUAL tenga creador y ningún global lo tenga.
- Código de barras único: un índice único parcial entre los globales y otro por (creador, código) entre los MANUAL. Así un usuario no puede bloquear ni espiar los códigos de otro. Si hay un global y un MANUAL propio con el mismo código, la consulta devuelve el global. Repetir el propio código en un MANUAL responde 400 `VALIDACION`.
- Búsqueda: `GET /api/alimentos?q=&pagina=`, sin mayúsculas ni acentos (misma función `normalizar_busqueda` que el catálogo de ejercicios, D-31) sobre nombre y marca, 50 por página fijos, `pagina` de 0 a 1000, texto de hasta 100 caracteres. Los `%`, `_` y `!` del texto se escapan para que sean literales. Índice GIN trigram (extensión `pg_trgm`) sobre el nombre normalizado.
- El `POST` es en línea (no es una creación offline del alumno), así que el id lo genera el servidor y no aplica la idempotencia de D-10.
- Motivo: un alimento cargado a mano puede tener datos de salud o simplemente ser incorrecto; mantenerlo privado evita que un usuario contamine la base de los demás hasta que exista un flujo de curaduría.

**D-44 — Entrenamientos: creación idempotente, versión derivada del día y fechas del cliente**
- Estado: CERRADA (2026-10-21).
- Modelo (`V6__entrenamientos.sql`): `entrenamiento_realizado` (`id` UUID que genera el cliente, `alumno_id`,
  `version_rutina_id`, `dia_rutina_id`, `estado` `EN_CURSO` | `FINALIZADO`, `iniciado_en`, `finalizado_en` null
  mientras está EN_CURSO, `creado_en` con el reloj del servidor) y `serie_realizada` (`id` del cliente,
  `entrenamiento_id`, `ejercicio_id` del catálogo con lo que realmente se hizo, `ejercicio_rutina_id` null si es un
  ejercicio extra (D-37), `orden`, `peso_kg`, `repeticiones`, `rir` null o de 0 a 5, `realizada_en`, `creado_en`).
  Ninguna FK usa `ON DELETE CASCADE` (D-38). La base tiene los CHECK de todo lo que valida la API (estado, `finalizado_en`
  null si y solo si EN_CURSO, `finalizado_en >= iniciado_en`, peso de 0 a 999,99, repeticiones de 1 a 100, RIR de 0
  a 5, orden de 1 a 200) y `UNIQUE (entrenamiento_id, orden)`. Un FK compuesto `(dia_rutina_id, version_rutina_id)`
  contra `dia_rutina (id, version_rutina_id)` impide que una sesión apunte a una versión que no es la de su día; para
  eso la migración agrega `UNIQUE (id, version_rutina_id)` a `dia_rutina`, sin tocar ninguna fila.
- Idempotencia (D-10): `POST /api/alumno/entrenamientos` y `POST .../{entrenamientoId}/series` responden `201` la
  primera vez y `200` con el recurso existente si el `id` ya existe para ese alumno (la serie, en ese entrenamiento).
  El reintento no duplica ni modifica nada y se ignora el resto del cuerpo. Un `id` que existe pero es de otro alumno
  (o una serie que está en otro entrenamiento) responde `404` `NO_ENCONTRADO` como si no existiera. Reintentar una
  serie ya guardada en una sesión FINALIZADA también da `200`: se resuelve antes de mirar el estado. `finalizar` es
  idempotente: sobre una sesión ya FINALIZADA devuelve `200` con la existente y no cambia `finalizado_en`.
- Carrera de dos `POST` con el mismo id de entrenamiento: la sesión se inserta con `INSERT ... ON CONFLICT (id) DO
  NOTHING` y no con `save` (con un id asignado `save` hace un merge y pisaría la sesión de otro) ni capturando la
  violación de la PK: en PostgreSQL esa violación deja la transacción abortada y no se podría releer el existente.
  Si no se insertó ninguna fila, se relee: del alumno es la sesión del otro pedido (`200`); si no, es de otro alumno
  (`404`). Dentro de una misma sesión, las series no tienen carrera de id porque el registro toma antes el lock de
  la sesión (abajo). Entre sesiones distintas sí puede haberla, porque el lock es por sesión y la PK de
  `serie_realizada` es global: si el mismo id llega a la vez a dos sesiones, el pedido que pierde recibe la violación
  de `serie_realizada_pkey` al guardar y responde `404`, igual que si la serie ya estuviera en otra sesión. Ahí sí
  se captura la violación (patrón de `RutinaService`), porque no hace falta releer nada.
- Ids del cliente (supuesto de seguridad): la PK es global y el id lo elige el dispositivo, así que un `404` ante un
  id ya usado por otro alumno no revela nada solo si los ids no se pueden adivinar. Android tiene que generarlos con
  `UUID.randomUUID()` (versión 4, con `SecureRandom`), nunca con UUID por tiempo (v1, v7) ni con un generador no
  criptográfico; si no, otro alumno podría ocupar de antemano los ids de una sesión ajena y su cola recibiría `404`.
- Lock: registrar una serie y finalizar toman un lock pesimista sobre la fila del entrenamiento, con el mismo tope de
  3 s que las rutinas (`jakarta.persistence.lock.timeout`). Así una serie no puede entrar después de que otro request
  finalizó la sesión, y si el lock no se obtiene la API responde `409` `CONFLICTO_CONCURRENCIA`. Una serie que recibe
  `201` siempre figura en la respuesta de `finalizar`; una que llega tarde recibe `409` `ENTRENAMIENTO_FINALIZADO`.
- Versión derivada del día (regla 4): el cliente manda `diaRutinaId` y el servidor deriva la versión. El día puede
  ser de la versión vigente o de una ya cerrada, porque una sesión hecha sin conexión con la versión anterior tiene que
  poder sincronizarse; queda apuntando a esa versión y el historial la muestra con su número. Un día inexistente, de
  otro alumno o sin rutina responde `404` con el mismo mensaje. Una `ejercicioRutinaId` que no es del día del
  entrenamiento, o un `ejercicioId` que no está en el catálogo, responden `400` `VALIDACION`.
- Estados del alumno: INVITADO, ACTIVO y PAUSADO entrenan; un alumno en BAJA recibe `404` como si no existiera (D-41).
  No se exige consentimiento para entrenar: los datos de salud están segregados en las restricciones del alumno
  (RNF-14) y una serie no los incluye.
- Fechas del cliente (`iniciadoEn`, `realizadaEn`, `finalizadoEn`): no pueden estar más de 5 minutos en el futuro
  (tolerancia para relojes de teléfono desfasados), no pueden ser anteriores al 1 de enero de 2020 y
  `finalizadoEn >= iniciadoEn`. El piso es fijo y lejano, porque una sesión offline se sincroniza días después, y
  evita que una fecha absurda (antes del rango de `timestamptz`) llegue a la base y responda `500`. Se validan con el `Clock` inyectado y se truncan a microsegundos, la
  precisión de la base, para que la respuesta de un reintento sea idéntica a la original.
- `orden` y tope de series: lo manda el cliente, de 1 a 200, y es único dentro del entrenamiento; el tope de `orden` es
  también el tope de 200 series por sesión. Un `orden` repetido con otro `id` de serie responde `409` con el código
  nuevo `ORDEN_REPETIDO` y no `400`: el cuerpo es válido por sí solo y el choque es con lo que ya guardó el servidor, así
  Android lo distingue de un error de validación. No se reintenta: es un `4xx` y la cola lo marca como error. La
  serie nueva sobre una sesión finalizada responde `409` con el código nuevo `ENTRENAMIENTO_FINALIZADO`.
- Tope de sesiones: una sesión nueva responde `409` `LIMITE_DE_ENTRENAMIENTOS` si el alumno ya tiene 20 que empiezan
  a menos de 24 horas de ella (por `iniciado_en`, con el índice por alumno e inicio). Cuenta por la fecha de inicio y
  no por la de llegada, así que sincronizar semanas sin conexión no lo alcanza, y un reintento de una sesión ya creada
  sigue dando `200`. Es un tope blando (dos pedidos simultáneos pueden pasarlo por uno) y no reemplaza el rate
  limiting (D-20): solo acota cuántas filas puede crear una cuenta, junto con el piso de fechas y las 200 series por
  sesión.
- RIR: solo se valida el rango (0 a 5, opcional). No se rechaza si el ejercicio planificado no lo pide (`pide_rir`
  es una indicación para la pantalla, no una regla del servidor), y `null` y `0` se guardan distinto.
- Peso: de 0 a 999,99 kg con hasta 2 decimales; 0 es válido (ejercicios con el peso corporal) y se devuelve con 2 decimales.
- Historial: `GET /api/alumno/entrenamientos?page&size` devuelve las sesiones con `iniciado_en` de los últimos 90 días
  (la misma ventana que el alumno conserva sin conexión), de la más reciente a la más vieja (desempata por `id`), con las
  series de cada una ordenadas por `orden`. Las series se traen con una segunda consulta por los ids de la página, sin
  N+1. `size` de 1 a 50 (20 por defecto) y `page` de 0 a 1000, igual que el catálogo (D-32).
- Fuera de esta parte: editar o borrar series y borrar sesiones. El rate limiting de estos `POST` queda en D-20.
- Motivo: el alumno registra sin conexión (regla 2) y la cola reintenta, así que cada paso tiene que poder repetirse sin
  efectos; y lo ejecutado apunta a la versión con la que se hizo aunque el coach haya guardado otra mientras tanto.

**D-101 — Registro de comidas del alumno: creación idempotente, macros calculados y comparativo del día (parte 12)**
- Estado: CERRADA (2026-10-28). Usa D-101 y no D-100 porque la parte 10d ya ocupó D-100 en `main`.
- Modelo (`V9__registro_comidas.sql`): `registro_comida` (`id` UUID que genera el cliente, `alumno_id`,
  `comida_planificada_id`, `fecha` DATE, `modalidad` `PLAN_COMPLETO` | `EDITADO` | `REEMPLAZADO` | `LIBRE`, `creado_en`
  con el reloj del servidor), `alimento_consumido` (alimentos de un EDITADO o REEMPLAZADO: `alimento_id`, `porcion_id`,
  `cantidad`, `orden`) y `registro_libre_comida` (el texto de un LIBRE, 1 a 300 caracteres). `UNIQUE (alumno_id,
  comida_planificada_id, fecha)` impide registrar dos veces la misma comida el mismo día; un FK compuesto
  `(porcion_id, alimento_id)` impide una porción que no es del alimento; CHECK de modalidad, de `fecha >= 2020-01-01`,
  de `cantidad > 0` y de la descripción no vacía. Ninguna FK usa `ON DELETE CASCADE` (D-38).
- Macros (regla 5): no se guardan. Se calculan al leer como `cantidad × macros de la porción` (`CalculoDeMacros`, que
  ahora comparte el plan de alimentación). En un LIBRE `consumido` es `null`, no 0, y no suma al comparativo. En
  PLAN_COMPLETO tampoco se copian alimentos: lo consumido es lo planificado, que es inmutable (V8).
- Modalidades: PLAN_COMPLETO ("Comí lo asignado", 1 toque) lleva solo ids, fecha y modalidad. EDITADO lleva solo
  alimentos de la comida del plan y tiene que cambiar algo (una cantidad, una porción o un alimento menos). REEMPLAZADO
  lleva al menos un alimento que no es de la comida. LIBRE lleva solo una descripción. Una combinación que no corresponde
  responde `400` `VALIDACION` con el motivo (por ejemplo, un EDITADO idéntico al plan se pide como PLAN_COMPLETO). Los
  alimentos son globales, MANUAL del propio alumno o los que el plan ya asigna a esa comida; cualquier otro responde
  `400` igual que en el plan.
- Idempotencia (D-10, D-44): `POST /api/alumno/registros-comida` responde `201` la primera vez y `200` con el registro
  existente si el `id` ya es del alumno, sin crear ni modificar nada. Un `id` de otro alumno responde `404`. El INSERT es
  `ON CONFLICT DO NOTHING` sin objetivo, así cubre a la vez la PK y el `UNIQUE` de comida y fecha sin abortar la
  transacción: sin fila insertada se relee; si el registro es del alumno lo ganó otro pedido igual (`200`), si existe otro
  registro de esa comida y fecha es un conflicto y si no, el id es de otro alumno (`404`). Dos pedidos con ids
  distintos para la misma comida y fecha dejan un registro y responden `409` `COMIDA_YA_REGISTRADA` al resto.
- Comida del alumno y versión (regla 4): la comida tiene que ser de su plan, de la versión vigente o de una cerrada
  (un registro hecho sin conexión con la versión anterior se sincroniza igual); de otro alumno, inexistente o con
  el alumno dado de baja, `404` con el mismo mensaje. La `fecha` tiene que caer en el día de la semana de esa comida
  (`400` si no).
- Fecha y vigencia de la versión: la `fecha` se valida contra el día de la semana de la comida y contra una ventana de
  90 días hacia atrás (`DIAS_DE_PASADO_MAX`, la antigüedad que guarda la caché del dispositivo), pero no contra la
  vigencia exacta de su versión: un registro hecho sin conexión se sincroniza días después y la versión pudo cerrarse
  en el medio. La ventana acota las fechas distintas por cuenta (revisión de seguridad, MEDIO); el comparativo usa la
  versión más nueva entre las comidas registradas.
- Existencia de un UUID ajeno: el `201` de un `id` libre contra el `404` de un `id` de otro alumno deja saber si ese
  UUID existe. Se acepta porque hay que conocer un UUID v4 (no se adivina) y porque es el mismo criterio que en
  entrenamientos (D-44).
- Alimentos de la comida: además de los visibles para el alumno (globales y MANUAL propios), un EDITADO o REEMPLAZADO
  acepta los alimentos planificados en esa misma comida, que el coach dueño del plan ya autorizó (incluido un MANUAL del
  coach). Un MANUAL de otro usuario que no está en la comida sigue respondiendo `400`.
- Defensa en la base (V9): triggers `BEFORE UPDATE OR DELETE` hacen inmutables `registro_comida`, `alimento_consumido`
  y `registro_libre_comida` (reusan `rechazar_cambio_de_historico()` de V5; ni el `ON CONFLICT DO NOTHING` ni el
  `TRUNCATE` los disparan; no se bloquea el `TRUNCATE` a propósito, igual que en V5 y V8, porque la eliminación de datos
  del alumno (RNF-29) todavía no está definida y solo un rol de base con privilegios puede ejecutarlo) y un trigger `BEFORE INSERT` impide que un registro tenga a la vez alimentos consumidos y
  texto libre.
- Fechas del cliente: la `fecha` es la del dispositivo; no puede ir más de un día adelante de la del servidor en UTC
  (cubre las zonas horarias al este de UTC) ni más de 90 días atrás en el `POST`; la consulta y el CHECK de la base
  conservan el piso del 1 de enero de 2020 (mismo piso que D-44).
- Topes de filas: hasta 20 alimentos por registro (como una comida del plan, D-43; el peor caso pesa menos de 10 KB
  contra los 256 KB de `LimiteDeCuerpoFilter`) y hasta 16 registros por alumno y fecha (`409`
  `LIMITE_DE_REGISTROS_DE_COMIDA`: 8 comidas por día de plan por 2 por las versiones que comparten día). Es un tope
  exacto: el `POST` toma un lock de escritura sobre la fila del alumno (espera máxima de 3 s, `409` si vence), así dos
  registros simultáneos no pasan el tope. Con la ventana de 90 días acota las filas por cuenta (hasta unos 1.440
  registros), pero no reemplaza el rate limiting de D-20.
- Consulta: `GET /api/alumno/registros-comida?fecha=AAAA-MM-DD` devuelve los registros del día en el orden del plan, cada
  uno con `asignado` (lo que el plan daba a esa comida) y `consumido`, y el `comparativo` del día: `asignado` son los
  totales del día del plan (kcal, proteínas, carbohidratos y grasas) y `consumido` la suma de las comidas registradas.
  El día del plan es el de la versión más nueva entre las comidas registradas; sin registros, el de la última versión
  que empezó antes del fin de esa fecha (UTC); `asignado` es `null` si el plan no tiene ese día o todavía no existía.
  Muestra lo registrado: no calcula comidas pendientes.
- Fuera de esta parte: editar o borrar un registro, historial de varios días, racha y Android. El rate limiting del
  `POST` queda en D-20.
- Motivo: el alumno registra sin conexión (regla 2) y la cola reintenta, así que el alta tiene que poder repetirse sin
  efectos; y el comparativo tiene que ser siempre consistente con las porciones, que son el único lugar con macros.

**D-113 — Subida de fotos: tope propio de 5 MB solo en esa ruta (parte 13a)**
- Estado: CERRADA (2026-10-30). Cierra la nota "a futuro" de D-43.
- Decisión: `LimiteDeCuerpoFilter` conserva los 256 KB para toda la API y exceptúa solo `PUT
  /api/alumno/fotos-progreso/{uuid}`, que acepta hasta 5 MB de foto más 64 KB de sobrecosto del multipart
  (`MAX_BYTES_FOTO`). Otro método, otra ruta o un id que no es UUID siguen con 256 KB. Un cuerpo sin `Content-Length`
  (chunked) sigue respondiendo `411` también en esa ruta, y uno que pasa el tope, `413` `CUERPO_DEMASIADO_GRANDE`. El
  service rechaza además una foto de más de 5 MB con `413` `FOTO_DEMASIADO_GRANDE`.
- Multipart de Spring: `max-file-size` y `max-request-size` quedan en 6 MB (por encima de los topes propios, así los
  errores salen siempre en formato `ApiError`) y `file-size-threshold` en 6 MB: la foto, un dato de salud, se lee en
  memoria y no pasa por un archivo temporal sin cifrar.
- Motivo: la foto no entra en 256 KB, pero relajar el filtro para toda la API reabriría el problema que D-43 cerró.

**D-114 — Peso corporal: un peso por día, última escritura gana (parte 13a)**
- Estado: CERRADA (2026-10-30).
- Modelo (`V10__progreso.sql`): `registro_peso` (`id` UUID del cliente, `alumno_id`, `fecha` DATE, `kg` `NUMERIC(4,1)`,
  `creado_en`, `actualizado_en`). `UNIQUE (alumno_id, fecha)`, `CHECK (kg BETWEEN 20 AND 500)`, `CHECK (fecha >=
  2020-01-01)`. Sin triggers de inmutabilidad: el peso se reemplaza y se borra (D-121), a diferencia de lo ejecutado.
- Contrato: `PUT /api/alumno/registros-peso/{fecha}` con `{id, kg}`. `kg` entero o con 1 decimal (72 o 72,5; 72.50 vale,
  72.55 responde `400`, nunca se redondea en silencio) y la respuesta lo devuelve siempre con 1 decimal.
- Idempotencia (D-10): un solo `INSERT ... ON CONFLICT (alumno_id, fecha) DO UPDATE`, así dos pedidos simultáneos no
  se pisan. Responde `201` si ese día no tenía peso y `200` si ya lo tenía, ya sea el mismo `id` repetido o un `id`
  distinto que lo reemplaza; en ese caso la fila pasa a llevar el `id` del último pedido, de modo que la respuesta siempre
  coincide con lo que mandó el dispositivo. Un `id` que ya es del peso de otro alumno responde `404` (D-101) y uno que ya
  es de otra fecha del mismo alumno, `400` `VALIDACION`.
- Restricción: como gana la última escritura que llega, un reintento tardío con un `id` viejo pisaría un valor más
  reciente. La cola de Android tiene que enviar en orden (FIFO por fecha de registro) o reintentar solo con el `id`
  vigente; la parte 13b lo verifica.
- Rango del listado: `GET /api/alumno/registros-peso?desde=&hasta=` ordena por fecha y por defecto devuelve los últimos
  90 días hasta hoy (UTC). Un rango explícito no puede pasar de 366 días (`400`), lo que acota la respuesta.

**D-115 — Fecha del peso: hoy en UTC hasta 7 días atrás (parte 13a)**
- Estado: CERRADA (2026-10-30).
- Decisión: la fecha de un peso no puede ser futura, con la tolerancia de reloj de entrenamiento (5 minutos,
  `LimitesEntrenamiento.TOLERANCIA_FUTURO`, aplicada sobre el instante del servidor antes de pasarlo a fecha UTC), ni de
  más de 7 días atrás respecto de hoy en UTC. Borrar y listar no tienen esa ventana.
- Efecto aceptado: un dispositivo al este de UTC que ya está en el día siguiente recibe `400`; a diferencia de D-101 no se
  da un día de margen porque el usuario cerró "no futura". Argentina (UTC-3) nunca está adelantada.
- Pendiente para Android: calcular la fecha con la zona del dispositivo y, si el servidor la rechaza por futura, no
  reintentar.

**D-116 — Fotos de progreso: modelo, idempotencia y límites (parte 13a)**
- Estado: CERRADA (2026-10-30).
- Modelo: `foto_progreso` (`id` UUID del cliente, `alumno_id`, `fecha`, `archivo` UUID único del servidor, `bytes`
  del JPEG ya re-codificado, `creado_en`). `CHECK (bytes BETWEEN 1 AND 5242880)` y de fecha. Fotos libres: sin tipos.
- Subida: `PUT /api/alumno/fotos-progreso/{id}`, multipart con la parte `archivo` y el campo `fecha`. Si el `id` ya es del
  alumno responde `200` con los metadatos sin procesar ni guardar el archivo otra vez; de otro alumno, `404`. El alta usa
  `INSERT ... ON CONFLICT (id) DO NOTHING`: dos pedidos simultáneos dejan una foto y el perdedor borra su archivo.
- Listado: `GET /api/alumno/fotos-progreso` devuelve solo `id`, `fecha` y `creadoEn`, sin rutas ni nombres, la más
  reciente primero; el archivo se baja por `GET .../{id}/archivo`.
- Límites: 5 MB por foto y 100 por alumno (`409` `LIMITE_DE_FOTOS`). El tope de 100 es blando, como en D-44 y D-101: dos
  subidas simultáneas pueden pasarlo por una foto y no reemplaza el rate limiting de D-20.

**D-117 — Validación y re-codificación de la imagen (parte 13a)**
- Estado: CERRADA (2026-10-30).
- Decisión: `ProcesadorDeImagen` no mira el `Content-Type` ni el nombre del cliente. Comprueba la firma de los bytes
  (JPEG o PNG), lee las dimensiones del encabezado con ImageIO antes de reservar memoria y rechaza más de 4000 píxeles por
  lado (`400`), decodifica y siempre re-codifica a JPEG calidad 0,85 sin metadatos: se pierden EXIF y GPS. Lo transparente
  se pinta sobre blanco. Todo se hace con streams en memoria, sin archivos temporales. Cualquier fallo de decodificación
  (truncado, corrupto, CMYK) responde `400` con un mensaje genérico.
- Formatos: JPEG y PNG. WebP y HEIC no se aceptan porque ImageIO del JDK no los lee y sumar una librería no se justifica:
  el cliente ya comprime a JPEG antes de subir.
- Orientación: al descartar el EXIF también se pierde la etiqueta de orientación. El cliente tiene que mandar los píxeles
  ya girados (lo hace al comprimir).
- Sin dependencias nuevas.

**D-118 — Almacenamiento de archivos detrás de una interfaz (parte 13a)**
- Estado: CERRADA (2026-10-30).
- Decisión: `AlmacenDeArchivos` (`guardar`, `leer`, `borrar`) con una implementación en disco local, `AlmacenEnDisco`, en
  el directorio `glasser.progreso.directorio` (variable `PROGRESO_DIRECTORIO`, por defecto `./datos/fotos-progreso`, que
  se agrega al `.gitignore`). El nombre es `<uuid>.jpg` generado por el servidor; la ruta se normaliza y se comprueba que
  quede dentro del directorio base. La escritura es atómica: archivo temporal en el mismo directorio y movimiento
  atómico. Sin S3.
- Consistencia: se guarda primero el archivo y después la fila. Si la base falla se borra el archivo; si el archivo falla
  no se inserta nada. Para borrar, primero se borra la fila y después el archivo: si el archivo no se puede borrar se
  revierte la fila, así nunca queda un archivo sin dueño. Un commit que falle justo después de guardar la fila puede dejar
  un archivo huérfano, sin datos asociados.
- Despliegue: el directorio tiene que ser un volumen persistente. `docker-compose.yml` solo levanta la base y no tiene un
  servicio del backend, por eso no se agregó un volumen allí.
- Huérfanos: si la transacción del INSERT termina en rollback (incluido un fallo en el commit) se borra el archivo
  (`afterCompletion`). Los mensajes de error del almacén no llevan el nombre ni la ruta del archivo y la causa no se
  encadena, para que el log de errores no los vuelque.
- Barrido de huérfanos resuelto en D-185. Pendiente: copia de seguridad del directorio.

**D-119 — Consentimiento requerido para guardar peso y fotos (parte 13a)**
- Estado: CERRADA (2026-10-30).
- Decisión: guardar un peso o subir una foto exige `alumno.consentimiento_en` no nulo (RNF-27); si falta responde `409`
  `CONSENTIMIENTO_REQUERIDO` y no se escribe nada. Leer y borrar no lo exigen (RNF-29: el alumno siempre puede borrar lo suyo).
- Desvío: el pedido decía reutilizar el chequeo que ya usa `entrenamiento`, pero ni entrenamientos ni registro de comidas
  validan el consentimiento en el backend (hoy solo lo aplica la app). Se agregó el chequeo directo en el service de
  progreso, sin infraestructura nueva. Queda pendiente decidir si entrenamientos y comidas también lo exigen.
- `409` y no `403` para que un cliente no lo confunda con un token inválido.

**D-120 — Visibilidad: el coach lee el peso, las fotos son solo del alumno (parte 13a)**
- Estado: CERRADA (2026-10-30).
- Decisión: `GET /api/alumnos/{alumnoId}/registros-peso` para el coach, con el aislamiento de la parte 6
  (`findByIdAndCoachId`): un alumno de otro coach o inexistente responde `404`. Las fotos no tienen ruta de coach.
- Descarga: `GET /api/alumno/fotos-progreso/{id}/archivo` responde siempre `Content-Type: image/jpeg`, `Cache-Control:
  no-store, private` y `X-Content-Type-Options: nosniff`, y solo si la foto es del alumno autenticado (`404` si no, igual que
  una inexistente o con el archivo faltante).

**D-121 — Borrado de peso y de fotos (parte 13a)**
- Estado: CERRADA (2026-10-30).
- Decisión (RNF-29): `DELETE /api/alumno/registros-peso/{fecha}` y `DELETE /api/alumno/fotos-progreso/{id}` responden `204`.
  La foto se borra con su archivo (D-118). Un recurso que no existe o es de otro alumno responde `404`: un reintento de un
  borrado que ya se hizo también recibe `404` y el cliente lo tiene que tratar como hecho.
- Sin triggers de inmutabilidad en estas tablas, a diferencia de D-101.

**D-122 — Qué queda fuera de la parte 13a**
- Estado: CERRADA (2026-10-30).
- Fuera: el rate limiting de estos endpoints (D-20), el barrido de archivos huérfanos (D-118), la pantalla del coach y
  Android.
- Pendientes: exigir el consentimiento (RNF-27) en `entrenamiento` y en el registro de comidas (parte propia; no se toca
  la parte 12 desde acá); el barrido de huérfanos y de `subida-*.tmp` (D-118); un test multipart con Tomcat real
  (`RANDOM_PORT`) para comprobar de punta a punta el `411` y el `413`.

**D-123 — La foto se procesa fuera de la transacción y con cupo (parte 13a)**
- Estado: CERRADA (2026-10-30).
- Decisión: `subir` no es transaccional. Una transacción corta valida consentimiento, idempotencia y el tope de 100;
  después se normaliza y se guarda el archivo sin conexión de base tomada; otra transacción corta hace el INSERT
  (`ON CONFLICT DO NOTHING`, D-10). Así un pico de subidas no agota el pool de Hikari mientras se decodifica.
- Defensa de memoria: `ProcesadorDeImagen` rechaza antes de decodificar si `ancho × alto × 4` pasa de 48 MB (12 MP) y
  deja entrar como máximo 2 normalizaciones a la vez (`Semaphore`, espera de 2 s). Sin lugar responde `503`
  `SERVIDOR_OCUPADO` con `Retry-After`; el cliente reintenta con el mismo `id` (idempotente). Un `OutOfMemoryError` no se
  captura: el presupuesto y el cupo son la defensa.

**D-106 — El plan de alimentación trae los macros de una porción entera (parte 12)**
- Estado: CERRADA (2026-10-30).
- Decisión: cada alimento planificado de `GET /api/alumno/plan-alimentacion` (y del plan del coach) suma `macrosPorcion`
  (kcal, proteínas, carbohidratos y grasas de la porción con cantidad 1, 2 decimales), además de `macros`
  (`cantidad × porción`).
- Motivo (regla 5): el celular guarda los macros solo en la porción. Sin este dato, un registro EDITADO que cambia la
  cantidad o la porción de un alimento del plan que el celular nunca buscó (por ejemplo, un MANUAL del coach, que el
  alumno no ve en su catálogo) no podía calcular sus macros y fallaba con `AlimentoNoDisponible` (D-102). Es un campo
  nuevo y no cambia los existentes.

**D-128 — Progreso en Room v10: `registro_peso` y `foto_progreso`, estado de envío derivado de la cola (parte 13b)**
- Estado: CERRADA (2026-10-31).
- Tablas (migración `DE_9_A_10`, que solo agrega tablas vacías): `registro_peso` (`id` UUID, `alumnoId`, `fecha` ISO,
  `decimasKg` entero; único por `(alumnoId, fecha)` como el `UNIQUE` del backend, D-114) y `foto_progreso` (`id` UUID,
  `alumnoId`, `fecha`, `creadoEnMillis`, `bytesLocal` nullable). El `alumnoId` sale siempre de la sesión.
- Desvío del pedido: ninguna tabla tiene columna de estado. El estado (peso `ENVIADO`/`PENDIENTE`/`ERROR`; foto
  `SUBIDA`/`PENDIENTE_DE_SUBIDA`/`ERROR`) sale de la fila de la cola con el mismo `entidadId`, como las series y las
  comidas (D-76, D-105): quien pasa una fila a ERROR es `ProcesadorOutbox`, que no conoce las tablas de cada funcionalidad,
  así que una columna propia se desincronizaría.
- Desvío del pedido: no se guarda la ruta del archivo. El archivo se llama `<uuid>.jpg` y la ruta se arma con el id
  (`AlmacenDeFotos`); `bytesLocal` en `null` significa "solo en el backend". Una ruta absoluta de `filesDir` puede cambiar
  si la app se mueve de almacenamiento.
- No se sumó una rama en `OperacionEnCola` (`EntrenamientoMappers`): las filas de peso y foto cuentan como `OTRA`, así Hoy
  sigue diciendo "Hay datos sin enviar", y el estado por ítem que necesita Progreso sale de sus propios flujos.

**D-129 — Cola `PESO_REGISTRADO`: el reemplazo del mismo día retira el envío anterior (parte 13b, verifica D-114)**
- Estado: CERRADA (2026-10-31).
- Payload cifrado (D-74): `{fecha, cuerpo: {id, kg}}` con kg exacto con 1 decimal (`DecimasKgSerializer`, sin `Double`).
  Sin retención ni deshacer (spec de Progreso, "A confirmar" 6, queda para la 13c si se pide).
- `registrarPeso(fecha, kg)` valida antes de escribir (20 a 500, máximo 1 decimal, fecha de hoy en el celular a 7 días
  atrás medido también en UTC, D-115). En una transacción: si el día ya tenía peso, borra la fila y **retira de la cola
  todas sus filas** (`ColaDeSalida.retirar`, `OutboxDao.borrarDeEntidad`), y escribe el peso nuevo con un UUID nuevo y su
  fila. Verificación de D-114: como la cola es FIFO y un solo procesador (mutex), nunca sale un id viejo después del
  nuevo; si el viejo estaba en vuelo, termina antes y el nuevo sale después y gana (tests de reemplazo en vuelo y después
  de un envío fallido).

**D-130 — Fotos: compresión en el celular, archivo privado y cola `FOTO_SUBIDA` (parte 13b)**
- Estado: CERRADA (2026-10-31).
- `CompresorDeFotosAndroid`: decodifica muestreada, aplica la orientación EXIF a los píxeles (el backend la pierde,
  D-117), escala el lado mayor a 1600 px, pinta lo transparente sobre blanco y codifica JPEG 85 (baja a 75, 60, 45 si no
  entra en 5 MB). `Bitmap.compress` no escribe EXIF: no sale ubicación. Sin dependencias nuevas (`android.media.ExifInterface`,
  minSdk 26).
- El JPEG se guarda atómico en `filesDir/progreso/<uuid>.jpg` antes de la transacción que encola; si algo falla se borra.
  El payload lleva solo `{id, fecha}` y `ManejadorFotoSubida` lee el archivo al enviar: si no está, tira
  `ArchivoDeFotoNoDisponible` y la fila queda en ERROR (`ERROR_LOCAL ArchivoDeFotoNoDisponible`, sin ruta). El multipart
  (`archivo` image/jpeg con nombre fijo `foto.jpg` y `fecha` text/plain) sale con `Content-Length` (test con MockWebServer).
- Tope local de 100 fotos y fecha de 2020 a hoy, para no encolar lo que el backend rechazaría.
- Riesgo aceptado: los JPEG quedan sin cifrar en el almacenamiento privado de la app (como D-104 con los registros).

**D-131 — Clasificación de las respuestas de peso y foto (parte 13b)**
- Estado: CERRADA (2026-10-31). `clasificarHttp` no cambió.
- 2xx (201 o 200 por id repetido): enviada. Definitivos (ERROR, la cola sigue): 400 `VALIDACION` (incluida la fecha
  fuera de ventana tras más de 7 días sin red, D-115), 404, 409 `LIMITE_DE_FOTOS`, 411, 413. Reintentables: red, 401, 408,
  429 sin sumar al tope; 5xx, incluido 503 `SERVIDOR_OCUPADO`, sumando al tope de D-75. `Retry-After` no se lee: espera el
  backoff exponencial de WorkManager.
- 409 `CONSENTIMIENTO_REQUERIDO` es **definitivo**: la fila `CONSENTIMIENTO_ACEPTADO` va antes en la cola FIFO, así que si
  el backend igual lo pide, reintentar no lo arregla, y una fila reintentable trabaría series y comidas que vienen detrás.

**D-132 — Borrar peso y foto: llamada directa con la cola quieta (parte 13b, D-121)**
- Estado: CERRADA (2026-10-31).
- Como no hay cola de borrado diferido, borrar es una llamada en línea sin outbox: sin red falla al instante con
  `ErrorDeProgreso.SinConexion` y no toca nada. 204 y 404 son éxito (D-121); después, en una transacción, se borran la fila
  local y sus filas de la cola, y el archivo de la foto. Otro código: `Inesperado` sin tocar nada.
- Corre dentro de `ProcesadorOutbox.conLaColaQuieta` (el mutex del procesador): un PUT en vuelo del mismo registro nunca
  llega al backend después del DELETE.
- Peso y foto **siempre** van al backend, también una foto que todavía figura como pendiente: una subida cortada a mitad
  (logout, red, proceso muerto) puede haber llegado aunque la fila no lo sepa, y borrarla solo en el celular la dejaría en
  el servidor (revisión de seguridad, MEDIO; decisión del usuario). Sin red no se borra nada, ni local. El peso tampoco
  puede saltear la red: el backend puede tener un valor anterior de ese día.
- Desvío de la spec de Progreso ("una ya subida emite un borrado offline, outbox"): queda como llamada directa.

**D-133 — Refresco del historial y descarga bajo demanda (parte 13b)**
- Estado: CERRADA (2026-10-31).
- `refrescar()` (lo dispara la 13c al abrir Progreso) trae los pesos de hoy − 90 a hoy + 1 (UTC puede ir adelantado) y los
  metadatos de las fotos, con la cola quieta, y en una transacción que vuelve a leer la sesión: borra los pesos del rango sin
  fila en la cola e inserta los del backend salvo en los días con un peso con fila; borra las fotos subidas que ya no están
  y suma las nuevas sin archivo. Los archivos los barre después (D-135). Lo que tiene fila en la cola (pendiente o ERROR) no se pisa. Un id que no
  es UUID o una fecha inválida descartan el refresco entero.
- `descargarFoto(id)` baja el JPEG solo cuando la foto no tiene archivo en el celular, con tope de 5 MB y escritura atómica,
  y anota `bytesLocal`; si la foto se borró mientras bajaba, borra el archivo.
- Limitación: la "variación desde el inicio" es contra el primer peso guardado en el celular (los 90 días del refresco más
  lo registrado acá), no contra el primero de la cuenta.

**D-134 — Progreso en el logout (parte 13b, D-57)**
- Estado: CERRADA (2026-10-31).
- `DatosLocalesDeUsuarioRoom` borra los pesos y las fotos sin fila en la cola y conserva los que tienen fila en cualquier
  estado, con su archivo, para enviarlos cuando esa cuenta vuelva. Después barre `filesDir/progreso/`: borra todo archivo
  que no sea de una foto que quedó en Room (también temporales de una escritura cortada). Las dos tablas están clasificadas
  en `DatosLocalesDeUsuarioTest` como "se limpian en parte".

**D-135 — El refresco también barre los archivos huérfanos, sin cruzarse con una foto que se guarda (parte 13b, revisión)**
- Estado: CERRADA (2026-10-31).
- Al final de `refrescar`, `AlmacenDeFotos.conservarSolo` con los ids de **todas** las fotos de Room (el directorio es
  compartido por las cuentas del celular): se van los archivos de las fotos que el backend ya no tiene y los huérfanos que
  dejó un cierre a mitad de una escritura, sin esperar a un logout.
- `guardarFoto` escribe el JPEG antes que su fila. Para que el barrido no lo borre en ese medio, la escritura del archivo
  con su transacción y el barrido comparten un `Mutex` del repositorio (que es `@Singleton`). La compresión queda afuera.

**D-136 — `borrarPeso` solo borra el peso que vio antes del DELETE (parte 13b, revisión)**
- Estado: CERRADA (2026-10-31).
- Con la cola quieta se toma el id del peso del día antes de llamar al DELETE. Al volver, la transacción borra la fila y
  retira su envío solo si el día sigue teniendo ese id. Si mientras tanto el alumno registró otro peso (registrar no espera a
  la cola), ese queda en Room con su fila pendiente: lo cargó después de pedir el borrado y se envía normalmente.

**D-137 — Las fotos solo se leen de un `content://` y una imagen que no entra en memoria es ilegible (parte 13b, revisión)**
- Estado: CERRADA (2026-10-31).
- `guardarFoto` rechaza todo URI que no sea `content://` con `ErrorDeProgreso.OrigenNoPermitido`, sin comprimir nada, y
  `CompresorDeFotosAndroid` lo vuelve a comprobar: un `file://` (o una ruta) podría hacer que la app lea y suba sus propios
  archivos privados (la base, el DataStore de la sesión). El selector de fotos y MediaStore entregan `content://`; la cámara
  de la 13c tiene que guardar por MediaStore o por un `FileProvider`.
- `preparar` captura `OutOfMemoryError` y devuelve `Ilegible`: una imagen que ni muestreada entra en memoria no cierra la
  app. La compresión con archivos de prueba usa `prepararDesde` (interno).

**D-138 — La descarga solo guarda un `image/jpeg` y cierra el cuerpo de un error (parte 13b, revisión)**
- Estado: CERRADA (2026-10-31).
- `descargarFoto` cierra `errorBody()` ante un código no exitoso (404 → `NoEncontrado`, otro → `Inesperado`) y, con un 2xx,
  rechaza con `Inesperado` cualquier `Content-Type` que no sea `image/jpeg` (el backend siempre responde así, D-120) antes de
  escribir nada. Junto con el tope de 5 MB, nada que no sea una foto termina en `filesDir/progreso/`.

**D-139 — Coil para mostrar las fotos de progreso (parte 13c)**
- Estado: CERRADA (2026-11-01).
- Se suma `io.coil-kt.coil3:coil-compose` 3.3.0 al catálogo. El encargo y la lista del stack daban a Coil por incluido, pero no estaba
  en `libs.versions.toml` ni en el `build.gradle.kts`. Se justifica: carga archivos y `content://` con muestreo al tamaño de la celda y
  respeta la rotación EXIF, que a mano habría que reescribir (bitmaps, caché, hilos) para una grilla de hasta 100 fotos. Solo
  se usa para mostrar (`GlassPhotoThumb`, vista previa, foto ampliada); no baja nada de la red (la descarga es `descargarFoto`).

**D-140 — La foto de la cámara va a un archivo temporal del caché con un `FileProvider` no exportado (parte 13c, D-137)**
- Estado: CERRADA (2026-11-01).
- Es un dato de salud: no se guarda en MediaStore ni en la galería. CameraX (`LifecycleCameraController`, solo `IMAGE_CAPTURE`) escribe en
  `cache/progreso_camara/` y `guardarFoto` recibe la URI de un `FileProvider` con `exported=false`, `grantUriPermissions=true` (obligatorio, ver D-149) y
  `cache-path` limitado a ese subdirectorio (`res/xml/progreso_file_paths.xml`). La pantalla borra el temporal al guardar, al
  "Sacar otra", al salir (no al girar la pantalla, por eso el nombre del archivo va en `rememberSaveable`, D-149) y al abrir sin vista previa (barre lo que
  dejó un cierre brusco). La galería usa el Photo Picker (`content://` propio, sin permiso); cancelarlo no muestra nada.
- El permiso se pide en Nueva foto, con una pantalla previa; "Abrir ajustes" aparece solo si el sistema ya no deja preguntar
  (`shouldShowRequestPermissionRationale` en falso tras negarlo) y siempre queda la galería. La pantalla sigue encendida solo con la
  cámara abierta y el disparador suena con `MediaActionSound` (respeta el obturador obligado de cada país).

**D-141 — Sin "Deshacer" al guardar el peso; el aviso vuelve a Progreso por el `SavedStateHandle` (parte 13c)**
- Estado: CERRADA (2026-11-01).
- La cola no retiene un peso para deshacerlo (la ventana de 5 s es de las series), así que se saca de la spec: el aviso es "Peso guardado"
  o "Peso guardado. Se sube cuando vuelva la conexión" (según `Conectividad.hayConexion()` al guardar). Para corregir un peso se usa
  "Cambiar peso" en la fila del historial, que reemplaza el del día. Lo mismo vale para las fotos, que se borran desde la ampliada.
- Registrar peso y Nueva foto le dejan el aviso a Progreso con `previousBackStackEntry.savedStateHandle` (enum `AvisoDeProgreso`) y
  Progreso lo muestra en su `Snackbar` y lo borra: así sobrevive a la navegación y no hay un singleton de avisos.

**D-142 — Orden de la barra inferior del alumno: Hoy, Entrenar, Nutrición, Progreso (parte 13c)**
- Estado: CERRADA (2026-11-01).
- Con Nutrición ya en la barra (12b), Progreso queda 4.º, como en la preentrega; "Perfil" cerrará los 5. `DestinoAlumno.PROGRESO` y la
  pestaña `ic_chart` ("Progreso, pestaña 4 de 4"). Progreso se apila sobre Hoy como Entrenar y Nutrición (las pestañas no se acumulan).

**D-143 — Fila de sincronización de Progreso sin antirrebote y "sin conexión" tomado del refresco (parte 13c)**
- Estado: CERRADA (2026-11-01).
- Desvío de entrenamiento.md 0.5: no hay antirrebote de 5 s para "Sin enviar" ni la cuenta por registros de la cola; la fila cuenta los
  pesos y fotos en estado pendiente que ya expone `ProgresoRepository`, y las marcas por fila salen del estado. Con señal, un peso
  recién guardado puede mostrarse "Sin enviar" un instante. "Sin conexión" es que el último `refrescar()` falló con `SinConexion`:
  no hay un flujo de conectividad en vivo. Un rechazo definitivo (4xx) reemplaza la fila por un banner por fotos y otro por pesos.
- El aviso de datos de salud queda sin "se guardan cifrados": no está confirmado con backend (spec, "A confirmar" 5).

**D-144 — "Ver todas" y foto ampliada con una lista compartida; fecha de la foto = hoy; selector de 7 días (parte 13c)**
- Estado: CERRADA (2026-11-01).
- Progreso muestra las 6 fotos más recientes y, si hay más, "Ver todas" abre una grilla perezosa con todas (hasta 100 sin armar 100 celdas
  de golpe). La ampliada pagina la misma lista (deslizar o botones), sin zoom, y se cierra sola al borrar la última. Un borrado sin red
  deja la foto donde estaba (D-132). Una foto sin archivo se baja al abrirla, sin repetir el pedido mientras se baja.
- La foto se guarda con la fecha de hoy: la spec no pide elegirla. El selector de "Otro día" ofrece hoy y los 6 anteriores (7 filas):
  el repositorio acepta hasta 7 días atrás, pero el backend mide la ventana en UTC y el octavo día puede rechazarse (D-115).

**D-145 — Controles de la cámara: franja negra al 50 % y tokens propios (parte 13c)**
- Estado: CERRADA (2026-11-01).
- La spec pedía una franja negra al 40 % detrás de los controles "sin verificar". Con una vista previa blanca, el 40 % deja el ícono del botón
  en 2,5:1 y no llega a 3:1; al 50 % da 3,3:1 (`ContrastTest`). Quedan los tokens `photoStrip` (negro 60 %, fecha de la miniatura sobre
  cualquier foto, 5,7:1 sobre blanco) y `cameraScrim` (negro 50 %) en `GlassColors`.

**D-146 — Sin consentimiento: error tipado, marca local y tarjeta en lugar de las fotos (parte 13c, revisión)**
- Estado: CERRADA (2026-11-01).
- `ErrorDeProgreso.SinConsentimiento`: `ProgresoRepositoryImpl` mapea el `409` `CONSENTIMIENTO_REQUERIDO` de las llamadas en línea (refrescar, borrar peso y foto, descargar). `registrarPeso` y `guardarFoto` no tocan la red: un `409` al enviar lo ve la cola como rechazo definitivo (D-131) y la fila queda en ERROR. Otro `409` sigue siendo `Inesperado`.
- Para saberlo antes de intentar, `ProgresoRepository.observarConsentimiento()` lee la marca local `consentimiento_local` (D-63) del alumno de la sesión por el `ConsentimientoLocalDao`. La pantalla pide consentimiento si la marca falta o si el último intento devolvió `SinConsentimiento` (un refresco bueno lo limpia; uno sin red no lo toca).
- Progreso reemplaza la sección Fotos (y "Sacá una foto") por la tarjeta "Necesitamos tu consentimiento" con "Revisar consentimiento" (va a `Consentimiento`); el peso sigue disponible. Nueva foto no abre cámara ni galería sin consentimiento: muestra la misma tarjeta. Tras aceptar, la pantalla de consentimiento lleva a Hoy.

**D-147 — "Sin conexión" se vuelve a revisar al volver a la pantalla; borrar peso avisa y no responde (parte 13c, revisión)**
- Estado: CERRADA (2026-11-01).
- No existe un monitor de red en vivo: Hoy y Entrenar también toman "sin conexión" del resultado de su refresco. Progreso hace lo mismo y suma un refresco en cada `ON_RESUME` (la primera vez no repite el de la apertura). No hay refresco al volver la red sin salir de la pantalla: haría falta un `NetworkCallback` en la capa de datos (pendiente; Hoy lo resuelve en D-186).
- Mientras se borra un peso las filas no responden y una barra lo dice; con `sinConexion` el diálogo de borrar muestra "Para borrar necesitás conexión." antes de confirmar. El botón sigue habilitado: el aviso puede estar viejo y el repositorio falla al instante si todavía no hay red.

**D-148 — Antirrebote de "Sin enviar", esqueleto de carga e historial de 30 filas (parte 13c, revisión)**
- Estado: CERRADA (2026-11-01).
- "Sin enviar" espera los 5 s de `ANTIRREBOTE_SIN_ENVIAR` (el de Hoy). Los pesos no traen fecha de guardado: cuentan desde que el ViewModel los ve pendientes; una foto cuenta desde su `creadaEn`. El ViewModel se vuelve a armar justo cuando alguno madura. La fila de sync y las marcas usan ese conjunto; lo rechazado (4xx) se ve al instante. Los banners de rechazo quedan arriba y la fila debajo (sin fila si no hay nada más que decir).
- Esqueleto de tres bloques solo con Room vacío y la primera respuesta de la red pendiente, con tope de 10 s; nunca bloquea.
- El historial muestra los últimos 30 pesos y "Ver todos (n)" los despliega en el lugar, "Ver menos" los vuelve a plegar. El gráfico usa todos.

**D-149 — Seguridad de las fotos temporales y de la pantalla (parte 13c, revisión de seguridad)**
- Estado: CERRADA (2026-11-01).
- `grantUriPermissions` queda en `"true"`: el `FileProvider` de AndroidX lo exige y con `"false"` lanza `SecurityException: Provider must grant uri permissions` al instalarse el proveedor, lo que tira abajo toda la app al arrancar (lo detectó la corrida instrumentada en el emulador; la revisión de seguridad había sugerido `"false"`). La exposición sigue cerrada: el proveedor no está exportado y el código nunca concede el permiso a otra app (no hay `Intent` con `FLAG_GRANT_*`). Si alguien lo vuelve a poner en `"false"`, la app no arranca y toda la suite instrumentada falla de entrada. El nombre del temporal (no su ruta absoluta) es lo que guarda `rememberSaveable`, y se resuelve siempre contra `cache/progreso_camara/`.
- Una captura que termina cuando la pantalla ya no está activa borra el archivo en vez de publicarlo; el obturador suena recién al guardarse.
- El cierre de sesión (`DatosLocalesDeUsuario`, también el login) barre los temporales y vacía la caché de memoria de Coil (`LimpiadorDeFotosEnCache`). No se barre al iniciar la app: Nueva foto ya limpia al abrirse sin vista previa.
- `FLAG_SECURE` mientras están visibles Nueva foto y la foto ampliada, y `setRecentsScreenshotEnabled(false)` desde Android 13 (`PantallaProtegida`, con cuenta de pantallas): bloquea las capturas de pantalla de esas dos pantallas, los diálogos son otra ventana y quedan afuera.

**D-150 — Detalles de UX de la revisión de la parte 13c**
- Estado: CERRADA (2026-11-01).
- La háptica `Confirm` es solo la de Progreso al mostrar el aviso de guardado (Registrar peso y Nueva foto no la repiten; `Reject` sigue en Registrar peso). El obturador suena al guardarse la captura.
- "Registrá tu peso" del estado vacío va en el pie fijo (en la tarjeta con la fuente grande). El selector de "Otro día" usa `selectable(RadioButton)` con una tilde. La foto ampliada sin red ni archivo dice "Para ver esta foto necesitás conexión." con "Reintentar". "Ver todas" sin fotos dice "Todavía no tenés fotos". Una miniatura sin imagen muestra el ícono de imagen.
- A verificar en dispositivo: el foco inicial de TalkBack en "Cancelar" de los diálogos de borrado.


**D-151 — Constructor del plan de alimentación del coach: pantallas y flujo (parte 14)**
- Estado: CERRADA (2026-11-02).
- El coach arma el plan en línea, sin Room ni cola: Días del plan → Comidas del día → Alimentos de la comida (pantalla propia, se abre al tocar la tarjeta de la comida, que lleva un chevron) → selector de alimentos → hoja de parámetros (`GlassBottomSheet`, componente nuevo sobre `ModalBottomSheet`). "Armar plan" o "Editar plan" en el detalle del alumno según el `GET` del plan vigente (204 = sin plan). "Copiar día a…" reemplaza un día ocupado sin diálogo, con aviso y "Deshacer". El selector exige conexión. Spec en `docs/diseno/plan-alimentacion.md`, tomada del Figma (node `98:32938`).
- Motivo: es el mismo patrón que el constructor de rutinas (parte 8) y evita una tabla nueva y una limpieza del logout para datos que el coach solo edita con conexión.

**D-152 — Capa de datos del constructor del coach (parte 14a)**
- Estado: CERRADA (2026-11-02).
- Decimales en centésimas `Long` con `CalculoDeMacros` (redondea cada alimento a 2 decimales, como el backend, D-73), en lugar del `BigDecimal` que mencionaba la spec, para seguir el código de la 12a. `BorradorPlan` es inmutable; los días se identifican por `DiaDeLaSemana` y las comidas y alimentos por una clave `Long` que genera el borrador (las copias reciben claves nuevas). "Hay cambios" compara lo que se mandaría (nombre sin espacios en los extremos).
- `PlanAlimentacionCoachRepository` suma `buscarAlimentos` porque el `AlimentoRepository` del alumno guarda su caché por alumno; reutiliza `AlimentoApi.buscar` y no guarda nada. De un alimento precargado solo se conoce la porción elegida (D-106): para ofrecer otra, la UI vuelve a elegirlo en el buscador.

**D-153 — Reglas del backend que la UI del coach replica**
- Estado: CERRADA (2026-11-02).
- El backend rechaza con 400 un plan sin comidas en ningún día, dos comidas con el mismo nombre en un día (sin distinguir mayúsculas) y el mismo alimento repetido en una comida. El borrador del coach las valida antes de llamar a la red, y la spec y el Figma se ajustan (los ejemplos con 4 Desayunos y 20 yogures son solo datos de prueba). No se cambia el backend.
- Motivo: el backend ya está cerrado y probado (parte 11b); relajar esas reglas sería otra parte, con migración y tests, y para el coach alcanza con avisarlas antes de guardar.

**D-154 — Pantallas del constructor del plan de alimentación del coach (parte 14b)**
- Estado: CERRADA (2026-11-02).
- Un ViewModel del constructor (`ConstructorPlanViewModel`) scopeado al grafo `PlanAlimentacionGraph` guarda el borrador; el selector de alimentos tiene el suyo en el mismo grafo, así que el texto y los resultados sobreviven mientras dure el borrador. Al guardar, `PlanGuardado` reemplaza a `PlanDias` en la pila y "Volver al perfil" saca todo el grafo. Un 404 en la precarga o al guardar va a "Alumno no disponible" y el borrador se pierde; si "Recargar" (409) falla, se conservan el borrador y el conflicto.
- Al confirmar con Done el nombre de una comida recién creada se abren directo sus alimentos (un toque menos hasta el primer alimento).
- Paso de los botones − y + de la cantidad: 0,5. La hoja de un alimento ya guardado muestra solo su porción (D-152): para otra, hay que quitarlo y volver a elegirlo, y queda al final de la comida. Cambiar la porción en el lugar necesita un `GET /api/alimentos/{id}` en el backend (otra parte).
- Tests de ViewModel con fakes de `testutil`, sin MockK: no está en `libs.versions.toml` y todo el repo usa fakes (se mantiene Turbine). Los tests de Compose solo compilan; falta correrlos en emulador.

**D-155 — Accesibilidad del constructor del coach (parte 14b)**
- Estado: CERRADA (2026-11-02).
- `GlassBottomSheet` es el componente de hoja inferior del sistema (sobre `ModalBottomSheet`): foco inicial en el título y devolución del foco al elemento que la abrió. `GlassErrorBanner`, `GlassTextField` y `GlassNumericField` suman un parámetro opcional (`assertive` / `assertiveError`, por defecto falso) para que el error de un campo se anuncie Assertive sin mover el foco; el resto de la app no cambia. `GlassTextField` suma `ImeAction.Search`.
- "Deshacer" de copiar día dura 5 s, y 10 s con la exploración táctil activa. La cantidad de la hoja no limita la escala de la fuente y se apila en vertical. `colorScheme.error` como texto sobre la tarjeta da 3,70:1 y no cumple AA: los errores van en banners (`onErrorContainer` sobre `errorContainer`).
- Sin verificar en dispositivo: el foco inicial y su retorno con TalkBack, el stepper a 200 % y 320 dp, y la lectura de "Guardar plan" bloqueado.

**D-156 — Eventos de actividad de solo alta y zona horaria por alumno (parte 15a-1)**
- Estado: CERRADA (2026-10-30).
- Decisión: `evento_actividad` (V11) registra `ENTRENAMIENTO_FINALIZADO`, `COMIDA_REGISTRADA` y `PESO_REGISTRADO`, con
  `referencia_id` (el registro de origen), `ocurrido_en` y `fecha_local`. `UNIQUE (tipo, referencia_id)` da la idempotencia
  (`INSERT ... ON CONFLICT DO NOTHING`, D-10) y el trigger `rechazar_cambio_de_historico` (V5) impide `UPDATE` y `DELETE`.
  Sin backfill: los eventos arrancan vacíos.
- `fecha_local` se calcula al emitir con la zona del alumno en ese momento y no se recalcula: cambiar la zona
  (`PUT /api/alumno/zona-horaria`, zona de `ZoneId.getAvailableZoneIds()`, si no `400`) vale hacia adelante.
  `alumno.zona_horaria` es `NOT NULL` con default `America/Argentina/Buenos_Aires`.
- Entrenamiento: el día sale de `finalizadoEn` (hora real del dispositivo) en la zona del alumno. Comida y peso: el día es
  la fecha que informa el dispositivo, así una sincronización tardía no corre la actividad al día de la sincronización.
- El evento se emite en la misma transacción del registro. Un reintento que responde `200` no emite; guardar de nuevo el peso
  del mismo día tampoco (solo emite cuando el peso es nuevo, `201`).
- Reloj: `ClockConfig` sigue en UTC; el servicio de racha usa `clock.withZone(zona del alumno)` para "hoy" y para el lunes
  de la semana (la semana empieza el lunes).
- Zona siempre válida: la única escritura de `alumno.zona_horaria` es `PUT /api/alumno/zona-horaria`, que valida contra
  `ZoneId.getAvailableZoneIds()` (y `@Size(max = 64)`, el largo de la columna) antes de persistir; el default de V11 es una zona
  real y el `CHECK` rechaza vacíos. Por eso `ZoneId.of` en el tablero no tiene respaldo: no hay camino que deje una zona inválida.
- Supresión de cuenta (RNF-29): la FK de `evento_actividad` no tiene `ON DELETE` y el trigger de solo alta bloquea el `DELETE`,
  igual que las tablas de V5, V8 y V9. Cuando se implemente la baja definitiva, los históricos se suprimirán en la misma
  transacción deshabilitando el trigger para esa sentencia (o con una función `SECURITY DEFINER` dedicada) y borrando por
  `alumno_id` antes que el alumno. Hoy el `DELETE` de alumno no existe en la API (la baja es lógica, `BAJA`).

**D-157 — La racha se deriva de los eventos, sin tabla propia (parte 15a-1)**
- Estado: CERRADA (2026-10-30).
- Decisión: la racha actual y la máxima se calculan al consultar (`GET /api/alumno/engagement/racha`) sobre los días
  distintos con entrenamiento o comida (el peso no cuenta). Son unos cientos de días por alumno y año, leídos con el índice
  `(alumno_id, fecha_local)`, y como los eventos son inmutables la máxima histórica siempre se puede recalcular. Una tabla de
  racha obligaría a mantener un contador consistente con reintentos y cambios de zona, con más riesgo y sin ganancia medible.
- Reglas: la racha cuenta días con actividad; entre dos de ellos puede haber un día vacío (día de gracia, no suma) y con dos
  vacíos seguidos se corta. La racha vigente existe si la última actividad es de hoy, ayer o anteayer. `enRiesgoHoy`: hay
  racha vigente y todavía no hubo actividad hoy. La respuesta incluye `diasActivosEstaSemana` (del lunes a hoy).
- Si el volumen lo pidiera, se puede cachear la máxima en una tabla sin cambiar el contrato.

**D-158 — Alertas de inactividad: tabla, tipos y umbrales (parte 15a-2)**
- Estado: CERRADA (2026-10-30).
- Decisión: `alerta_inactividad` (V12) guarda una alerta por `(alumno, tipo, semana_inicio)` (`UNIQUE`), con `estado`
  `ABIERTA|VISTA` (CHECK), `creada_en`, `vista_en` (obligatorio si y solo si está `VISTA`), `valor` y `notificada_en`
  (reservado para el push, D-05: hoy nadie lo escribe). `semana_inicio` es el lunes de la semana en la zona del alumno.
- Tipos y umbrales: `INACTIVIDAD` (3 o más días sin entrenamiento ni comida; si nunca hubo actividad, se cuenta desde que
  aceptó el consentimiento), `SIN_ENTRENAR` (0 entrenamientos finalizados en la semana en curso, desde el jueves) y
  `RACHA_PERDIDA` (D-160). El peso sin cargar no genera alerta. `valor` lleva los días sin actividad (`INACTIVIDAD`) o los
  días de la racha perdida (`RACHA_PERDIDA`); es `null` en `SIN_ENTRENAR`.
- Una alerta `VISTA` sigue ocupando su clave: no se regenera esa semana; la semana siguiente es otra clave y puede nacer una
  nueva. Las alertas ya creadas no se modifican salvo para pasarlas a `VISTA`.
- Solo cuentan los alumnos `ACTIVO` con consentimiento aceptado: pausados, dados de baja, invitados y sin consentimiento no
  generan alertas ni aparecen en el tablero.
- Los criterios viven en `ReglasDeAlertas`, una función pura como `CalculadoraDeRacha`.

**D-159 — El tablero genera las alertas al leerse, con consultas agregadas (parte 15a-2)**
- Estado: CERRADA (2026-10-30).
- Decisión: sin job `@Scheduled`: `GET /api/coach/tablero` evalúa a los alumnos y crea las alertas que falten con un solo
  `INSERT ... ON CONFLICT (alumno_id, tipo, semana_inicio) DO NOTHING` (idempotente y seguro con lecturas concurrentes). Por eso
  el método es `@Transactional` de escritura. Las alertas se materializan recién cuando el coach abre el tablero: sin push
  (D-05) no hay nadie a quien avisar antes, y la parte de push podrá generarlas también desde un job sin cambiar la tabla.
- Rendimiento: 5 consultas para todos los alumnos, no una por alumno (alumnos con su usuario, actividad agrupada por alumno,
  tipo y día, comidas del plan vigente por día de la semana, alta de alertas, alertas abiertas). Hay un test con 30 alumnos
  que verifica la cantidad de consultas y no el tiempo. El tablero reutiliza
  `CalculadoraDeRacha` sobre los días ya agrupados.
- Adherencia alimentaria: comidas registradas de lunes a hoy (cualquier modalidad; la `LIBRE` cuenta) sobre las comidas que el
  plan vigente asigna en esos mismos días, con tope 1 y dos decimales; `null` si no hay plan vigente o el plan no asigna
  comidas en esos días. Se mide con los eventos `COMIDA_REGISTRADA` (D-156), así que no incluye lo registrado antes de V11.
  Es un conteo de comidas, no de macros: el tablero no calcula macros.
- El tablero no incluye peso ni otros datos de salud. Los alumnos se ordenan por nombre y las alertas abiertas de cada uno van
  de la más nueva a la más vieja. La semana y "hoy" se cortan con la zona de cada alumno.

**D-160 — Criterio de `RACHA_PERDIDA` (parte 15a-2)**
- Estado: CERRADA (2026-10-30).
- Decisión: se genera si la última racha del alumno (la corrida que termina en su última actividad) sumó al menos 3 días con
  actividad, ya se cortó (3 o más días sin actividad, el mismo corte de D-157) y la última actividad fue hace 14 días o menos.
  Su clave `semana_inicio` es el lunes de la semana de la última actividad, no el de la semana en curso: una racha cortada es
  un solo hecho, aunque se vea en dos semanas, y una vez vista no vuelve a aparecer; si el alumno entrena de nuevo y pierde otra
  racha en otra semana, nace otra alerta.
- Límite conocido: el corte de la racha y el umbral de `INACTIVIDAD` son el mismo (3 días), así que `RACHA_PERDIDA` siempre
  llega acompañada de `INACTIVIDAD`. Lo que las distingue es que `RACHA_PERDIDA` solo existe si hubo una racha de al menos 3
  días, trae su largo en `valor`, es única por racha (no se repite cada semana) y deja de generarse a los 14 días. Si el
  equipo prefiere otro criterio, es un cambio en `ReglasDeAlertas` sin migración.

**D-161 — Listado y marca de vista de las alertas del coach (parte 15a-2)**
- Estado: CERRADA (2026-10-30).
- Decisión: `GET /api/alumnos/{alumnoId}/alertas` devuelve las últimas 100 del alumno (cualquier estado), y no genera alertas.
  `POST /api/alumnos/{alumnoId}/alertas/{alertaId}/vista` es idempotente: responde `200` con la alerta y no cambia `vista_en` si
  ya estaba vista; `vista_en` se guarda a microsegundos, igual que la base. Un alumno o una alerta de otro coach, o una alerta
  que no es de ese alumno, responden `404 NO_ENCONTRADO`, resuelto en la consulta por `alumno.coach_id` del token.
- Fuera de esta parte: el push (D-05) y el rate limiting de los endpoints nuevos (`/api/coach/tablero` y las alertas), que
  queda en D-20 junto con el resto de las lecturas autenticadas.

**D-162 — Ventana de 400 días en el tablero y escrituras sin carrera de la 15a (revisión de seguridad)**
- Estado: CERRADA (2026-11-02).
- Tablero: `resumenPorDia` agrega solo los eventos con `fecha_local >= hoy (UTC) - 400 días`, así que leer el tablero no
  crece con el historial. 400 días cubre el año de racha que se muestra y el margen de un día entre UTC y cualquier zona.
  Consecuencia: la racha y la última actividad del tablero se miden solo dentro de esa ventana (una racha de más de 400
  días se ve como de 400). `GET /api/alumno/engagement/racha` no cambia y sigue leyendo todo el historial. El rate limiting
  de `/api/coach/tablero` queda en D-20.
- Alertas: `POST .../alertas/{id}/vista` usa `UPDATE ... WHERE estado = 'ABIERTA'`: con dos pedidos simultáneos solo uno
  escribe `vista_en`; el otro responde `200` con la alerta ya vista, sin pisarlo.
- Peso: `RegistroPesoService.guardar` toma el lock de escritura del alumno (como `RegistroComidaService`, D-10): serializa
  sus guardados y "creado" y el evento salen de lo que realmente pasó, sin dos eventos por un mismo peso y día. Un lock vencido
  responde `409`.

**D-163 — Resumen semanal como foto de una semana cerrada (parte 15a-3)**
- Estado: CERRADA (2026-11-02).
- Decisión: `GET /api/alumno/engagement/resumen-semanal?semana=AAAA-MM-DD` (ALUMNO) y
  `GET /api/alumnos/{alumnoId}/resumen-semanal?semana=...` (COACH) devuelven la foto de una semana cerrada (lunes a domingo
  en la zona del alumno, D-156). Una semana está cerrada si su lunes es anterior al lunes actual en esa zona. Sin `semana`
  devuelve la última cerrada. `semana` con formato inválido o que no es lunes responde `400 VALIDACION`. Una semana en curso o
  futura, anterior a la semana del consentimiento o de hace más de 12 semanas responde `204` sin cuerpo.
- Foto (ajustada tras la revisión de seguridad; reemplaza lo dicho en el diagnóstico, "se guarda en la primera lectura"):
  una semana cerrada se calcula en cada lectura, sin guardarla, hasta que pasan 2 días completos desde el cierre; con eso lo
  que el alumno registró sin conexión el domingo y que WorkManager sube el lunes o el martes entra en el resumen. Desde el
  miércoles siguiente (`hoy >= semanaInicio + 9 días`, en la zona del alumno) la primera lectura guarda la fila de
  `resumen_semanal` (V13) con `INSERT ... ON CONFLICT (alumno_id, semana_inicio) DO NOTHING` y después la lee, así que es
  idempotente y segura con lecturas concurrentes (una sola fila, todas devuelven la ganadora). De ahí en adelante no se
  recalcula, aunque lleguen datos más tarde (las comidas pueden sincronizar hasta 90 días después). Antes de guardarse,
  `calculadoEn` es el instante de la lectura. El trigger `rechazar_cambio_de_historico` (V5) impide `UPDATE` y `DELETE`. Una
  semana sin actividad se guarda con ceros.
- El peso no se guarda: `variacionPesoKg` es un dato de salud derivado, y en una fila inmutable sobreviviría al borrado del
  peso por el alumno y chocaría con la supresión de datos (RNF-29). La tabla no tiene la columna y la variación se calcula en
  cada lectura, también en las semanas ya congeladas, así que refleja los pesos actuales; el resto de la foto no cambia.
- Contenido: `entrenamientos` y `series` salen de los entrenamientos cuyo evento `ENTRENAMIENTO_FINALIZADO` cae en la semana
  (día local del evento); `volumenKg` es la suma de `peso_kg x repeticiones` de esas series; `comidasRegistradas` cuenta los
  eventos `COMIDA_REGISTRADA` de la semana; `comidasAsignadas` son las comidas del plan vigente en el momento de calcular, en
  los 7 días (0 sin plan; si el plan cambió después de la semana, la foto usa el de ese momento); `adherenciaAlimentaria`
  usa la fórmula de D-159 (`Adherencia`, compartida con el tablero), `null` si no hay asignadas; `rachaAlCierre` es la
  `CalculadoraDeRacha` evaluada al domingo; `variacionPesoKg` (calculada al leer) es el último peso de la semana menos el
  último anterior, sin límite de antigüedad, `null` si falta alguno de los dos.
- Salud y acceso: incluye la variación de peso, así que no se loguea y se exige el consentimiento. El alumno sin consentimiento recibe `409
  CONSENTIMIENTO_REQUERIDO`, igual que en la 13a; uno dado de baja, `404`. El coach ve solo alumnos ACTIVOS con consentimiento
  (los del tablero): uno ajeno, inexistente, pausado o sin consentimiento responde `404`, resuelto en la consulta por
  `alumno.coach_id` del token.
- Fuera de esta parte: el rate limiting de ambos endpoints queda en D-20 junto con el resto de las lecturas autenticadas.

**D-43 — Tope de 256 KB para el cuerpo de toda request**
- Estado: CERRADA (2026-10-21).
- Decisión: `LimiteDeCuerpoFilter` corre antes que la cadena de seguridad y responde `413`
  `CUERPO_DEMASIADO_GRANDE` si el `Content-Length` pasa de 256 KB, y `411` `LARGO_REQUERIDO` si el cuerpo viene
  chunked sin `Content-Length`, porque su tamaño no se puede conocer antes de leerlo. Retrofit y OkHttp siempre
  mandan el largo para cuerpos JSON. Aplica a toda la API.
- Motivo: el registro de coach es público, así que cualquiera puede llegar a un endpoint autenticado. Ni Tomcat
  ni Jackson limitan el tamaño de un cuerpo JSON, y las validaciones de tamaño de listas corren recién después de
  deserializarlo completo en memoria. La rutina más grande posible (7 días × 20 ejercicios con notas de 200
  caracteres) pesa unos 55 KB, y menos de 200 KB aun si el cliente escapara cada carácter de las notas como
  `\uXXXX`, así que el tope no recorta ningún request válido.
- Cerrado en la parte 13a: la subida de fotos de progreso tiene su propio tope de 5 MB solo en su ruta (D-113); el resto de la API conserva los 256 KB.

**D-38 — Rutinas versionadas: una versión nueva completa por guardado, cerrada inmutable, FK sin cascada**
- Estado: CERRADA (2026-10-21).
- Decisión: `rutina` es el contenedor 1:1 del alumno (`alumno_id` UNIQUE) y cuelga `version_rutina` con
  `numero`, `fecha_inicio` y `fecha_fin` (la vigente tiene `fecha_fin` en null). Cada `PUT` recibe la rutina
  completa, cierra la vigente (`fecha_fin = clock.instant()`) y crea la versión `numero + 1` con filas nuevas de
  `dia_rutina` y `ejercicio_rutina` (ids nuevos), todo en la misma transacción. Una versión cerrada nunca se
  modifica: lo único que cambia es que se le setea `fecha_fin` una vez (la entidad no deja cerrarla dos veces) y
  `DiaRutina` y `EjercicioRutina` no tienen setters. Los ids de `EjercicioRutina` son estables dentro de su
  versión y se devuelven en la respuesta, para que la parte 9 los referencie desde las series (D-37). No hay
  endpoint para editar ni borrar versiones. Ninguna FK usa `ON DELETE CASCADE`: borrar un padre con hijos falla.
- Concurrencia: `UNIQUE (rutina_id, numero)` y un índice único parcial `(rutina_id) WHERE fecha_fin IS NULL`
  garantizan una sola vigente aun con dos guardados a la vez; además el service toma un lock pesimista sobre la
  fila de `rutina`, así el segundo guardado cierra la versión que dejó el primero. Si dos guardados crean la
  rutina de un alumno nuevo al mismo tiempo, el perdedor choca con `uq_rutina_alumno` y recibe `409`
  `CONFLICTO_CONCURRENCIA` (no hay fila que bloquear todavía); el cliente reintenta. La espera del lock tiene un
  tope de 3 s (`jakarta.persistence.lock.timeout`): si no se obtiene, también responde `409`, así muchos
  guardados en fila no retienen conexiones del pool sin límite.
- Inmutabilidad también en la base: además de la aplicación, triggers de `V5__rutinas.sql` rechazan (con
  `restrict_violation`) todo `UPDATE` o `DELETE` sobre `dia_rutina` y `ejercicio_rutina`, y en `version_rutina`
  solo admiten cerrar una vez (`fecha_fin` de null a una fecha, sin tocar otra columna). Así un bug futuro o una
  migración no pueden alterar en silencio lo que los entrenamientos referencian. `TRUNCATE` no dispara los
  triggers (lo usan los tests para limpiar).
- Eliminación de datos (RNF-29): sin cascada y con estos triggers, borrar los datos de un alumno necesita un
  camino explícito: borrar en orden ejercicios, días, versiones y rutina, con una excepción controlada a los
  triggers que se define en la parte que implemente RNF-29.
- Motivo: copiar la versión completa cuesta poco (a lo sumo 7 días × 20 ejercicios) y deja cada versión
  autocontenida, sin joins contra versiones anteriores ni filas compartidas que haya que proteger. Sin cascada, el
  histórico no se pierde por un borrado accidental. Listar el historial o pedir una versión por id queda fuera de
  esta parte.
- Nota para el catálogo: como las versiones referencian los ejercicios por FK (`ejercicio_rutina.ejercicio_id`),
  una migración futura del catálogo no debe renombrar ni borrar ejercicios que alguna versión referencia, para no
  alterar el histórico. Un ejercicio nuevo es una migración nueva; uno que hay que retirar se marca, no se borra.

**D-39 — Parámetros de cada ejercicio de la rutina**
- Estado: CERRADA (2026-10-21).
- Decisión: los define el coach por ejercicio. `series` de 1 a 10; `repeticionesMin` y `repeticionesMax` de 1 a
  100 con `min <= max` (un número fijo de repeticiones se carga con `min = max`, no hay un campo aparte);
  `descansoSegundos` de 0 a 600; `cargaSugeridaKg` mayor o igual a 0, hasta 999,99 y con 2 decimales, o `null`
  cuando no se sugiere carga (`null` y `0` no significan lo mismo, igual que los macros de una comida LIBRE);
  `pideRir` por ejercicio (el alumno registra el RIR solo donde el coach lo pidió); `nota` opcional de hasta 200
  caracteres, que se guarda trimmeada y vacía o en blanco queda `null`. Límites de la rutina: de 1 a 7 días, de 1
  a 20 ejercicios por día, nombre de día de hasta 60 caracteres y único dentro de la versión sin distinguir
  mayúsculas. El orden de los días y de los ejercicios es el de las listas del request.
- Validación: anotaciones en el request (primera barrera, con el campo en `detalles`), las mismas reglas de nuevo en
  el service (donde se aplican las reglas de negocio) y `CHECK` en la base. Un `ejercicioId` que no está en el
  catálogo responde `400` `VALIDACION`. El nombre del día no admite caracteres de control y la nota solo admite
  saltos de línea (PostgreSQL rechaza el NUL, que antes llegaba a la base y daba `500`). Java y PostgreSQL no
  pasan a minúscula exactamente igual (por ejemplo, la sigma final griega), así que el índice único
  `(version, lower(nombre))` queda como última barrera: los días se guardan con flush y su violación se responde
  como `400` `VALIDACION`, no `500`.
- Nota y datos de salud: la nota es texto libre del coach y no pasa por el consentimiento (RNF-14). Los datos de
  salud van en las restricciones del alumno. La descripción del campo en OpenAPI lo aclara y el constructor de
  rutinas (parte 8) muestra debajo del campo el texto de ayuda "No cargues datos de salud acá: van en las
  restricciones del alumno".
- Motivo: el rango de repeticiones es la forma habitual de planificar (por ejemplo 8 a 12) y cubre también el
  número fijo; pedir el RIR por ejercicio evita pedírselo al alumno en los ejercicios donde no aporta.

**D-40 — Alumno sin rutina: 204, distinto del 404; textos de las pantallas**
- Estado: CERRADA (2026-10-21).
- Decisión: `GET /api/alumnos/{alumnoId}/rutina` (coach) y `GET /api/alumno/rutina` (alumno) responden `204 No
  Content` sin cuerpo cuando el alumno existe, es del coach y todavía no tiene rutina. El `404` queda para el
  recurso ajeno, inexistente o dado de baja, y no se confunde con "no tiene rutina": así Android muestra el
  estado vacío sin tratarlo como error. Textos: en la app del alumno (parte 10) "Tu coach todavía no te asignó
  una rutina"; en la del coach (parte 8) "Sin rutina asignada" con la acción "Armá la rutina".
- Motivo: un alumno recién invitado todavía no tiene rutina y es un estado normal; un 404 lo haría pasar por
  un error y, además, no permitiría distinguirlo de un alumno ajeno.

**D-41 — Rutinas según el estado del alumno**
- Estado: CERRADA (2026-10-21).
- Decisión: el coach puede cargar y leer la rutina de un alumno INVITADO, ACTIVO o PAUSADO. Un alumno en BAJA se
  trata como inexistente: `404` `NO_ENCONTRADO` con el mismo mensaje que un alumno ajeno, tanto para el coach como
  para el propio alumno si todavía tuviera un access token vigente. La rutina de un alumno en BAJA no se borra.
- Motivo: coherente con la baja lógica (D-26): el dato se conserva pero deja de ser accesible por la API.

**D-42 — Errores nuevos de las rutinas y claims ausentes en los controllers nuevos**
- Estado: CERRADA (2026-10-21).
- Decisión: `ValidacionException` (`400` `VALIDACION`, para reglas de negocio que no son de un solo campo, como un
  día sin ejercicios o un ejercicio inexistente) y `ConflictoDeConcurrenciaException` (`409`
  `CONFLICTO_CONCURRENCIA`). `GlobalExceptionHandler` también atiende `AccessDeniedException` con el mismo cuerpo
  `SIN_PERMISO` del filtro de seguridad: sin ese handler, una excepción de acceso lanzada desde un controller la
  atrapa el handler genérico y responde `500`. Los controllers de rutina leen los ids con `IdentidadDelToken`: un
  claim `coachId` o `alumnoId` ausente o que no es un UUID da `403`, no `500`.
- Relación con D-36: solo cubre los controllers nuevos. `AlumnoController` y `ConsentimientoController` siguen con
  el `UUID.fromString` sin chequeo y D-36 queda abierta; cuando se cierre pueden usar el mismo helper.

**D-36 — Hallazgos BAJO de la revisión de seguridad de la parte 6 (backend)**
- Estado: ABIERTA. Son los tres hallazgos BAJO que quedaron sin resolver; los ALTO y MEDIO ya se corrigieron.
- Listado con el mismo DTO que el detalle: `GET` del listado de alumnos devuelve `AlumnoResponse`, que incluye
  `restriccionesSalud`. Propuesta: un DTO de listado sin restricciones, y que solo el detalle las exponga
  (menos datos de salud en cada respuesta, regla 9).
- Claims según el rol: `coachId` y `alumnoId` se derivan con una consulta al repositorio al emitir el token
  (`AuthService`) y los controladores los leen del JWT. Propuesta: decidir si alcanza con confiar en el claim
  firmado o si el servicio tiene que validar que el rol y el id coincidan.
- Claim ausente: `AlumnoController` y `ConsentimientoController` hacen `UUID.fromString(jwt.getClaimAsString(...))`
  sin chequear el valor; si falta el claim, la request falla con un error 500 en vez de un 401/403. Propuesta:
  tratar el claim ausente como acceso denegado.
- Motivo de dejarlos abiertos: la revisión los clasificó BAJO y no bloquean la parte 7b. Hay que decidir y
  cerrarlos antes de la revisión de seguridad final (parte 16).

**D-37 — El alumno puede reemplazar o agregar ejercicios en una sesión sin modificar la rutina**
- Estado: CERRADA (2026-10-21). Se implementa en las partes 9 y 10; la 7b solo tiene que dejarle el terreno
  preparado.
- Decisión: la sesión arranca con los ejercicios planificados del día, tomados de la versión vigente de la
  rutina. Cada serie registrada guarda el ejercicio del catálogo que se hizo realmente y, si reemplaza o
  corresponde a uno planificado, a cuál (`EjercicioRutina`); si es un ejercicio extra, ese dato queda `null`.
  Un ejercicio planificado que no se hizo no tiene series, sin marca de "salteado". La rutina del coach nunca
  se modifica desde el entrenamiento, y la sesión siguiente vuelve a partir de ella.
- Motivo: el alumno no siempre hace lo planificado (equipo ocupado, molestia, falta de tiempo) y el registro
  tiene que reflejar lo que hizo. Es compatible con el offline first (regla 2): cada serie lleva su UUID y
  ya incluye el ejercicio realizado y el planificado, sin nada más que sincronizar.
- Para la parte 7b: cada `EjercicioRutina` necesita un id estable dentro de su versión, y una versión cerrada
  no se modifica (regla 4), para que la parte 9 pueda referenciarlo.
- Complementa a RF-01, que no contempla el reemplazo.

**D-30 — Catálogo de ejercicios: seed por migración Flyway, solo lectura y legible por ambos roles**
- Estado: CERRADA (2026-10-20).
- Decisión: los 8 grupos musculares (Pecho, Espalda, Hombros, Bíceps, Tríceps, Piernas, Glúteos y Core) y los 40 ejercicios (5 por grupo) se cargan con la migración `V4__catalogo_ejercicios.sql`, con ids generados en SQL (`gen_random_uuid()`). La API es de solo lectura (`GET /api/grupos-musculares` y `GET /api/ejercicios`) y los dos `GET` los leen tanto el COACH como el ALUMNO (`SecurityConfig`). Agregar o cambiar un ejercicio es una migración nueva, no un endpoint. Como el catálogo es igual para todos, el servicio no valida dueño.
- Motivo: el catálogo es curaduría editorial (producto.md §3), no un dato que cargue el usuario. Una migración lo versiona junto con el esquema y garantiza el mismo catálogo en todos los entornos. El alumno también lo necesita (ver el nombre del ejercicio de su rutina), por eso no se restringe a COACH. El `UNIQUE` en `nombre` de ambas tablas evita duplicados en futuras migraciones.

**D-31 — Búsqueda de ejercicios sin mayúsculas ni acentos**
- Estado: CERRADA (2026-10-20).
- Decisión: la migración define la función `normalizar_busqueda(texto)` (`IMMUTABLE`: reemplaza las vocales con tilde, la diéresis y la ñ por su letra base y pasa a minúscula) y la columna generada `ejercicio.nombre_busqueda`, que la base mantiene sola. La consulta compara `normalizar_busqueda(<texto del usuario>)` contra esa columna con `locate`, así que "PRESS" y "biceps" encuentran "Press de banca..." y "Curl de bíceps...". El texto se compara literal: `%` y `_` no actúan como comodines.
- Descartadas: la extensión `unaccent`, porque no es `IMMUTABLE` y habría que envolverla en otra función (más piezas y dependencia de un módulo `contrib` del servidor) para cubrir lo mismo que `translate` en un catálogo en español; y normalizar en Java con `Normalizer`, porque duplicaría la regla fuera de la base y habría que mantener una columna aparte.
- Límite: solo cubre las letras del español. Si el catálogo suma otros idiomas, se amplía la lista de `translate` con una migración que reemplace la función. La búsqueda es por subcadena sin índice: con unas pocas decenas de ejercicios no hace falta; si el catálogo crece a miles, se agrega un índice trigram.

**D-32 — Paginación del catálogo y límite de `size`**
- Estado: CERRADA (2026-10-20).
- Decisión: `GET /api/ejercicios` pagina con `page` (de 0 a 1000, default 0) y `size` (default 20, mínimo 1, máximo 50). Un `size` mayor a 50, un `page` negativo o mayor a 1000, un `q` de más de 100 caracteres o un `grupoMuscularId` que no es UUID responden 400 (no se acotan en silencio). El orden es siempre por nombre. La respuesta es un DTO propio (`contenido`, `pagina`, `tamanio`, `totalElementos`, `totalPaginas`), no el `Page` de Spring. Un `grupoMuscularId` inexistente devuelve una página vacía con 200: no es un recurso ajeno ni hay dato que proteger, y así el filtro no obliga a Android a distinguir casos.
- Motivo: rechazar en lugar de acotar hace que el cliente se entere si pide más de lo permitido, en lugar de recibir menos de lo que espera. El tope de `page` evita que `page × size` desborde el offset `int` de Spring Data, que sin él terminaba en un 500; 1000 páginas de 50 cubren 50.000 ejercicios, muy por encima del catálogo. Serializar `Page` expondría la estructura interna de Spring en el contrato que lee Android.

**D-21 — Cifrado de la sesión en Android: Android Keystore directo, sin librería**
- Estado: CERRADA (2026-10-19).
- Decisión: la sesión (tokens y datos del usuario) se guarda en Preferences DataStore como **un único valor** cifrado con AES-256-GCM. La clave es una clave AES no exportable generada en el Android Keystore (alias `glasser_sesion`) y se usa solo con APIs de la plataforma (`javax.crypto` + `AndroidKeyStore`): `ClaveKeystore` y `CifradorAesGcm` en `core/datastore`. El IV es aleatorio en cada escritura y el nombre de la preferencia va como dato asociado. Si el valor no se puede descifrar (clave perdida al reinstalar o al restaurar en otro equipo, dato alterado), la app lo trata como "sin sesión" y pide login. No se agrega ninguna dependencia para cifrar.
- Descartadas: `androidx.security:security-crypto`, porque en 1.1.0 (la última estable en Google Maven) **todas sus APIs están deprecadas** "in favour of existing platform APIs and direct use of Android Keystore" (notas de versión en developer.android.com/jetpack/androidx/releases/security, consultadas el 2026-10-19), y además `EncryptedSharedPreferences` no se integra con DataStore. Tink (`tink-android` 1.24.0) resuelve lo mismo, pero suma una dependencia y guarda su keyset en SharedPreferences envuelto por una clave del Keystore, así que la clave de datos se descifra en la memoria de la app. Con el Keystore directo, el material de la clave no sale nunca del Keystore.
- Costo: cada lectura descifra con una llamada al Keystore. La sesión pesa menos de 1 KB, así que es aceptable aunque se lea en cada request autenticada. En los tests locales el cifrador recibe una clave AES de la JVM, porque el Keystore no existe fuera del dispositivo. La obtención de la clave del Keystore queda para un test instrumentado.

**D-22 — Cliente HTTP, renovación de la sesión y versiones de red y persistencia**
- Estado: CERRADA (2026-10-19).
- Versiones (estables más nuevas al 2026-10-19, verificadas en Maven Central y Google Maven): Retrofit 3.0.0 con su converter oficial `converter-kotlinx-serialization` 3.0.0, OkHttp 5.5.0 (declarado explícito: Retrofit 3.0.0 trae 4.12 de forma transitiva), `kotlinx-serialization-json` 1.12.0 con el plugin `org.jetbrains.kotlin.plugin.serialization` de la misma versión que Kotlin, y `androidx.datastore:datastore-preferences` 1.2.1. Para la navegación, `androidx.navigation:navigation-compose` 2.10.2 y `androidx.hilt:hilt-lifecycle-viewmodel-compose` 1.4.0 (desde Hilt 1.3.0, `hiltViewModel()` vive en ese artefacto y el de `hilt-navigation-compose` quedó deprecado). Para tests: `kotlinx-coroutines-test` 1.11.0, Turbine 1.2.1 y `mockwebserver3` 5.5.0. No se agrega MockK: las APIs se reemplazan con fakes escritos a mano.
- Dos clientes OkHttp: uno **público** para login y refresh, sin token, y uno **autenticado** con `AuthInterceptor` (agrega `Authorization: Bearer`) y `TokenAuthenticator`. El autenticado tiene su propio `Dispatcher`: una request que espera el refresh en el Authenticator ocupa un lugar del dispatcher (5 por host), y si el refresh saliera por el mismo dispatcher se podría trabar todo. Hay un test que lo cubre con 8 requests simultáneas.
- Renovación: ante un 401, `RenovadorDeSesion` (singleton con `Mutex`) renueva una sola vez para todas las requests concurrentes. Las demás reintentan con el token nuevo **solo si viene de rotar el que les rechazaron** (se recuerda la última rotación); si el token guardado es otro, puede ser la sesión de otro usuario que entró después de un logout, y no se reintenta. Cada request se reintenta como máximo una vez. Si el refresh responde 400 o 401 (`SESION_INVALIDA`), se borra la sesión y el 401 llega a quien llamó. Con cualquier otro código (5xx, un 429 futuro) o sin red, la sesión **se conserva**, porque la app es offline first. El refresh nuevo se guarda solo si el que se usó sigue vigente, para que un refresh que termina tarde no reviva una sesión cerrada con logout.
- Robustez de la sesión local: un archivo de DataStore corrupto se reemplaza por uno vacío y un error de disco o del Keystore al leer se trata como "sin sesión", en lugar de cerrar la app en cada arranque. Si el Keystore falla al guardar en el login, el usuario ve el error genérico.
- Los errores se traducen por código HTTP, sin leer el cuerpo: en cada endpoint de auth el código determina el `ApiError.codigo`, y ningún texto del backend llega al dominio (RNF-13).
- URL base por build type, desde `BuildConfig.API_BASE_URL`. En debug es `http://10.0.2.2:8080/`, con un `network_security_config` que existe solo en `src/debug` y permite http únicamente hacia `10.0.2.2`. En release sale de la propiedad Gradle `glasser.apiBaseUrl.release`, que no se versiona, y la tarea `verificarApiBaseUrlRelease` corta el build de release si la URL no es `https://` (RNF-12).
- No se usa `HttpLoggingInterceptor`, ni siquiera en debug: los cuerpos de login y refresh llevan la contraseña y los tokens (CLAUDE.md, regla 9). Los DTOs y el modelo guardado que tienen tokens o contraseña redefinen `toString`.
- El logout se describe en D-23. Cuando haya Room, también tiene que borrar la base local.

**D-23 — Logout, rutas sin datos y backup**
- Estado: CERRADA (2026-10-19).
- Backend: `POST /api/auth/logout` con `{refreshToken}`, público como `refresh` (se tiene que poder cerrar sesión con el access token vencido). Revoca solo ese refresh: las sesiones de otros dispositivos siguen. Responde `204` aunque el token no exista o ya estuviera revocado, así que no revela nada, y un token ya revocado **no** dispara la revocación de la familia, porque cerrar sesión con un token viejo no es señal de robo.
- Android: el logout cancela las requests del cliente autenticado que estén en curso o encoladas (para que no salgan con el token de la próxima sesión), borra la sesión local y después llama al endpoint como mejor esfuerzo, en `NonCancellable`. Sin red o con 5xx la sesión local se borra igual y el refresh vence solo en el backend.
- Rutas: ninguna ruta de navegación lleva datos del usuario ni ids. Una ruta se puede abrir con un Intent armado desde otra app (`MainActivity` es exportada), así que las pantallas leen la sesión local y nunca autorizan ni filtran con argumentos. La galería del sistema de diseño se registra en el grafo solo en debug.
- Al abrirse la pantalla post-login se llama a `sincronizarUsuario()` sin bloquear: valida la sesión contra el servidor (si la revocaron, se cierra y se vuelve a Login) y actualiza nombre y rol. La actualización solo se aplica si la sesión guardada sigue siendo del mismo usuario.
- Backup: además de `allowBackup="false"`, `dataExtractionRules` (Android 12+, cubre también la transferencia entre dispositivos) y `fullBackupContent` (Android 8 a 11) excluyen todos los dominios. Hoy la sesión ya viajaría cifrada con una clave que no se migra, pero cuando haya Room con datos de salud la base se copiaría en claro.
- Descartado por ahora: un período de gracia en el backend para un refresh recién rotado cuya respuesta se perdió (hoy el cliente queda con un refresh revocado y el próximo intento revoca todas las sesiones del usuario). Un período de gracia que no revoque la familia también deja pasar a un atacante que reuse el token dentro de esa ventana, y sin guardar el par nuevo en claro no se puede devolver la misma respuesta. Es un problema de disponibilidad, no de filtración; se revisa en la parte 16 si aparece en las pruebas con red móvil.

**D-24 — Alta e invitación de alumnos sin email**
- Estado: CERRADA (2026-10-19).
- Decisión: el coach da de alta a un alumno con nombre y email. El backend genera una contraseña
  provisoria aleatoria (`SecureRandom`, 16 caracteres en base64url) y la hashea con el mismo
  `PasswordEncoder` (BCrypt factor 12) que usa `AuthService` para `registrarCoach`. Esa contraseña se
  devuelve en claro una única vez, en la respuesta del alta (`AltaAlumnoResponse`); no se vuelve a
  poder leer ni se loguea en ningún lado. No hay envío de email en el MVP (D-20) ni endpoint de
  cambio de contraseña todavía.
- Riesgo aceptado: el coach tiene que pasarle la contraseña provisoria al alumno por fuera de la app
  (mensaje, papel, etc.) y el alumno no tiene forma de cambiarla hasta que exista ese endpoint. Mismo
  estilo de riesgo aceptado que D-20.
- Motivo: cumple RF del alta e invitación sin requerir todavía un proveedor de email (D-20) ni OTP,
  que quedan fuera de esta parte.

**D-25 — Restricciones de salud: persistencia inmediata, exposición recién con consentimiento**
- Estado: CERRADA (2026-10-19).
- Decisión: las restricciones de salud viven en `restriccion_alumno`, tabla separada de `alumno`
  (RNF-14), con a lo sumo una fila vigente por alumno (editar reemplaza el texto, no se historiza).
  El coach las puede cargar en el alta o en la edición, como antes, y se persisten ahí mismo. Pero
  ninguna respuesta de la API (`detalle`, `listar`, `editar`) las incluye mientras
  `consentimientoEn` sea `null`: hasta que el alumno acepte el consentimiento, el campo
  `restriccionesSalud` viaja siempre en `null`, aunque el dato ya esté guardado.
- Motivo: resuelve el punto 0.5 que había dejado abierto `docs/diseno/alumnos.md` (RNF-27 exige
  consentimiento inmutable *antes* de recolectar datos de salud, pero el alta necesita poder
  cargarlos antes de que el alumno exista como cuenta activa). Guardarlos ya mismo evita que el coach
  pierda el dato si lo carga antes de la invitación; no exponerlos por API hasta el consentimiento
  evita que el backend sea el que filtra datos de salud sin que el alumno haya aceptado nada
  todavía.
- Riesgo aceptado: la pantalla de detalle (3) de `docs/diseno/alumnos.md` asumía que el campo de
  restricciones se ve siempre, con el estado del consentimiento al lado; con esta decisión, mientras
  no haya consentimiento esa pantalla recibe `null` del backend y tiene que mostrarlo como "no
  disponible todavía" en vez del texto cargado. Ajuste de UX pendiente para cuando se implemente la
  pantalla (fuera de esta corrección, que es solo de backend).

**D-26 — Baja revoca sesión, pausa no restringe acceso**
- Estado: CERRADA (2026-10-21).
- Decisión: dar de baja a un alumno (`AlumnoService.baja`) revoca todos sus refresh tokens
  (`RefreshTokenRepository.revocarTodosDelUsuario`) y además `AuthService` rechaza explícitamente el
  login y el refresh de un alumno en estado `BAJA`, con el mismo error genérico que ya usa cada
  camino (`CredencialesInvalidasException` en login, `SesionInvalidaException` en refresh) para no
  revelar que la cuenta existe pero está dada de baja. Pausar a un alumno no revoca nada ni bloquea
  el login: es una pausa temporal (lesión, vacaciones) y el alumno sigue pudiendo loguearse y usar la
  app con normalidad mientras dure.
- Motivo: sin el rechazo explícito en `AuthService`, un alumno dado de baja que ya tuviera un access
  token vigente podía seguir usándolo hasta que expirara por su cuenta (hasta 15 minutos, D-19), y la
  revocación de refresh tokens por sí sola no alcanza para bloquear un login nuevo con la misma
  contraseña. Pausado es a propósito menos restrictivo que baja: tratarlo igual rompería el caso de
  uso real (el alumno vuelve de una lesión y sigue teniendo acceso a su cuenta).
- Riesgo aceptado: ninguno nuevo; es la continuación directa de D-24/D-25 para la parte 6.

**D-27 — Room 2.8.5 como persistencia local de Android, con esquema versionado**
- Estado: CERRADA (2026-10-21).
- Decisión: la capa de datos de Android usa Room 2.8.5 (última estable verificada en Google Maven al
  2026-10-21), con el compilador por KSP (ya configurado en el proyecto). El esquema se exporta con
  `room.schemaLocation` a `android/app/schemas/` y se versiona en git. La base nace en la versión 1,
  sin migraciones; cuando el esquema cambie se subirá la versión con una `Migration` explícita y su
  test. No se usa `fallbackToDestructiveMigration`: borraría lo que el alumno todavía no sincronizó.
  Las fechas se guardan como epoch millis `Long` (sin `TypeConverter` de `Instant`) y el parseo/formato
  ISO-8601 vive en los mappers.
- Motivo: Room es el stack definido en CLAUDE.md y es la fuente única de verdad que lee la UI (regla
  1). Exportar el esquema desde la primera versión deja la base lista para testear migraciones sin
  tener que reconstruir el historial después.

**D-28 — Seams de transacción y de sesión para poder testear el repositorio sin instrumentación**
- Estado: CERRADA (2026-10-21).
- Decisión: `AlumnoRepositoryImpl` no depende de la clase concreta `GlasserDatabase` ni de
  `SessionDataStore`, sino de dos interfaces finas: `TransactionRunner` (corre un bloque dentro de
  `RoomDatabase.withTransaction`, impl `RoomTransactionRunner`) y `SesionActual` (expone solo el
  `coachId`/`alumnoId` de la sesión, impl `SesionActualDataStore` que delega en `SessionDataStore`).
  Así los tests del repositorio usan DAOs y seams falsos en memoria, sin tocar Room ni DataStore.
- Motivo: `RoomDatabase.withTransaction` y `SessionDataStore` solo funcionan con instrumentación o con
  disco real; en Windows el DataStore real además falla por un rename no atómico en los tests JVM. Los
  seams dejan el repositorio cubierto por tests unitarios deterministas (éxito, 409, 404, sin conexión,
  sincronización vacía y con datos) y, de paso, el repositorio solo pide lo que necesita de la sesión.

**D-29 — `aceptarConsentimiento` escribe en Room antes de la red (offline first del alumno)**
- Estado: CERRADA (2026-10-21).
- Decisión: aceptar el consentimiento escribe primero, en una sola transacción Room, la fila de
  `consentimiento_outbox` (con UUID generado en el dispositivo) y el `consentimientoEn` del alumno, y
  recién después intenta el `POST /api/alumno/consentimiento`. Si la red falla, la escritura local ya
  quedó hecha y el `Result` devuelve el error de red igual (la UI puede mostrar "pendiente"); la fila
  de outbox queda para que WorkManager la envíe en la parte 10. Las acciones del coach (alta, editar,
  pausar, reactivar, baja), en cambio, van primero a la red y solo tocan Room si la red responde OK.
- Motivo: la regla 2 de CLAUDE.md exige que lo que registra el alumno funcione sin conexión; la
  planificación/gestión del coach no es offline (arquitectura §3). El alta arma la fila local con
  `creadoEn = reloj()` porque el backend no devuelve fechas en `AltaAlumnoResponse`; el valor exacto
  del backend llega en la próxima sincronización. WorkManager y el envío real de la outbox quedan para
  la parte 10.

**D-33 — Portapapeles de la contraseña provisoria: sin mitigación en API < 33**
- Estado: CERRADA (2026-10-21).
- Decisión: al copiar la contraseña provisoria, en Android 13 o superior (API 33) el clip se marca con
  `ClipDescription.EXTRA_IS_SENSITIVE` para que el sistema no muestre su vista previa. En versiones
  anteriores (minSdk 26) no hay mecanismo equivalente y el clip se copia sin marca.
- Motivo: no existe una alternativa de plataforma para ocultar el contenido en API < 33.
- Riesgo aceptado: en esas versiones la contraseña puede verse en la vista previa del portapapeles.
  Es de un solo uso y el alumno debe cambiarla en el primer ingreso (D-24).

**D-34 — Room no se limpia al cerrar sesión (por ahora)**
- Estado: CERRADA (2026-10-23) con el diseño de D-57: el logout borra los datos de usuario y conserva solo la cola de
  salida. El texto de abajo es el original.
- Decisión: el logout borra la sesión pero no las tablas de Room. Los alumnos de un coach anterior no
  se muestran porque las consultas filtran por `coachId` de la sesión actual y los ids son UUID, pero
  los datos siguen en el dispositivo hasta la próxima sincronización. La limpieza completa se hace
  junto con WorkManager y la outbox en la parte 10, para no descartar registros sin sincronizar.
- Riesgo aceptado: brecha de privacidad de baja urgencia (datos de alumnos persisten en un dispositivo
  compartido tras el logout, aunque no son visibles en la app).

**D-35 — Contraseña provisoria compartida por `ACTION_SEND` en texto plano**
- Estado: CERRADA (2026-10-21).
- Decisión: la pantalla de confirmación del alta ofrece compartir el mensaje de invitación, con la
  contraseña provisoria incluida, mediante `Intent.ACTION_SEND` y el selector del sistema. Es lo que
  pide la spec (`docs/diseno/alumnos.md` §4.7) porque el alta no usa email (D-24).
- Motivo: es el canal que el coach ya usa para avisarle al alumno (mensajería). La contraseña es de un
  solo uso y se cambia en el primer ingreso.
- Riesgo aceptado (hallazgo MEDIO de `security-reviewer`): el texto viaja en claro a la app que el coach
  elija en el selector, sin marca de sensibilidad. El coach es quien decide el destino.

**D-46 — Catálogo de ejercicios cacheado completo en Room (`GlasserDatabase` v2)**
- Estado: CERRADA (2026-10-21).
- Decisión: Android guarda el catálogo entero en las tablas `grupo_muscular` y `ejercicio` (clave
  foránea al grupo, con índice), y la búsqueda y el filtro del constructor de rutinas corren contra
  Room, no contra `GET /api/ejercicios`. `EjercicioRepository.sincronizar()` trae
  `GET /api/grupos-musculares` y recorre todas las páginas de `GET /api/ejercicios` con `size=50`
  (el máximo, D-32), sin pasar de la página 1000. Después reemplaza la copia local en una sola
  transacción (borra y vuelve a insertar). Si la red falla en cualquier página, la copia local no se
  toca. Los grupos se completan con los que vienen dentro de cada ejercicio, así la clave foránea se
  cumple aunque el catálogo cambie entre las dos llamadas. Para buscar sin mayúsculas ni acentos se
  guarda la columna `nombreBusqueda`, que el mapper calcula con la misma regla que
  `normalizar_busqueda` del backend (D-31). El texto que escribe el usuario se normaliza igual y se
  compara con `instr`, no con `LIKE`, así `%` y `_` se buscan literales. El esquema pasa a v2 con la
  migración explícita `Migraciones.DE_1_A_2` (solo crea tablas), y `2.json` queda exportado en
  `android/app/schemas`.
- Motivo: la UI lee de Room (regla 1). Con 40 ejercicios, bajar el catálogo completo cuesta menos
  que paginar contra la red en cada tecla, y el buscador funciona sin conexión y sin demora. Un
  `LIKE` de SQLite solo ignora mayúsculas en ASCII y no ignora acentos, por eso se usa la columna
  normalizada.
- Test de migración: `MigracionesTest` usa `MigrationTestHelper` (`androidx.room:room-testing`) y
  valida el esquema migrado contra `2.json`. Es **instrumentado**, porque la variante Android de
  `room-testing` necesita `Instrumentation` y el proyecto no usa Robolectric. Para eso los esquemas
  se agregan a los assets de `androidTest`. Lo mismo vale para `EjercicioDaoTest`.
- Límite: el reemplazo completo (borrar e insertar) asume que ninguna otra tabla local referencia
  `ejercicio` con clave foránea. Si la parte 8b o la 10 guardan rutinas que apunten al ejercicio, el
  reemplazo pasa a ser upsert más borrado de los que ya no están, o esas tablas guardan el id sin
  clave foránea.

**D-45 — Borrador de rutina en un ViewModel de grafo y "Día N" con el primer número libre**
- Estado: CERRADA (2026-10-21).
- Decisión: el borrador de la rutina vive solo en memoria, en un `ConstructorRutinaViewModel` atado al
  grafo de navegación `RutinaGraph`. Sobrevive a la rotación y se descarta al salir del grafo (con
  diálogo de descarte si hay cambios). Los días nuevos se llaman "Día N" con el primer N libre. El
  dominio exige nombre de día, así que la UI lo completa antes de validar. `GlassScreen` suma
  `scrollable` (el selector aloja un `LazyColumn`) y `GlassStepper` suma `valueFormatter` (el
  descanso se muestra como "1 min 30 s").
- Motivo: hasta la parte 8b no hay dónde guardar la rutina, y un borrador persistido en Room sin
  contrato de backend sería adelantar código de otra parte.
- Riesgo aceptado: si el proceso muere con la app en segundo plano, se pierde el borrador.

**D-47 — Caché local de la rutina vigente por alumno (Room v3) y mapeo de errores**
- Estado: CERRADA (2026-10-21).
- Decisión: Room v3 guarda solo la versión vigente de cada alumno en `rutina_vigente`,
  `dia_rutina_vigente` y `ejercicio_rutina_vigente`, con `coachId` para filtrar por la sesión (igual
  que D-34). Cada `cargar` o `guardar` exitoso la reemplaza entera en una transacción, porque los ids
  cambian en cada versión. El 204 y el 404 borran la caché de ese alumno. Los ejercicios guardan
  nombre y grupo sin clave foránea al catálogo, así el reemplazo de D-46 no falla.
- Errores: se mapean por código HTTP. 400 `VALIDACION` → `Validacion`, con el mensaje del backend y
  los detalles ubicados por índice de día y ejercicio. 404 → `AlumnoNoEncontrado`. 409 →
  `ConflictoDeConcurrencia`. Sin red → `SinConexion`. Cualquier otro (otro 400, 413, 5xx o respuesta
  ilegible) → `Inesperado`.
- Pendiente: cuando se cierre D-34 (parte 10), la limpieza del logout tiene que incluir estas tres
  tablas.

**D-48 — Identidad del borrador por posición, sin claves locales**
- Estado: CERRADA (2026-10-21).
- Decisión: el `BorradorRutina` de dominio no tiene ids. Las marcas de los días que rechazó el
  servidor (spec 7.3) se guardan como posiciones; se reasignan al mover un día y se borran al
  editarlo, quitarlo o deshacer. La spec 0.2 pedía claves locales: se evita meter ids de UI en el
  dominio. Las marcas son solo a nivel día; el detalle por ejercicio llega en el banner.

**D-49 — Nombres de día resueltos en el cliente**
- Estado: CERRADA (2026-10-21).
- Decisión: un "Día N" se trata como "sin nombre" y toma la posición actual. La comparación de
  cambios, la unicidad y el envío usan ese nombre resuelto. Al precargar, un nombre igual a "Día
  {posición}" (sin distinguir mayúsculas) pasa a ser "sin nombre", así que mover días con nombre por
  defecto no cuenta como cambio.

**D-50 — Precarga obligatoria con topes de espera**
- Estado: CERRADA (2026-10-21).
- Decisión: el constructor no se edita hasta que llega la versión vigente (tope de 10 s; el guardado,
  15 s). Un fallo de carga muestra error con "reintentar" y nunca un borrador en blanco. Si la
  rutina referencia ejercicios que faltan en el catálogo local, se llama a `sincronizar()` y se
  reintenta una vez.

**D-51 — Versiones alineadas para los tests instrumentados**
- Estado: CERRADA (2026-10-22).
- Decisión: `kotlinx-coroutines-android` pasa a ser dependencia directa de la app, en la misma versión
  que `coroutines-test`; y `espresso-core` 3.7.0 se declara para los tests instrumentados.
- Motivo: sin eso el core de coroutines resolvía en 1.9.0 (el de androidx) y `coroutines-test` 1.11.0
  fallaba con `NoSuchMethodError` en el dispositivo; y Espresso 3.5.0, que arrastra Compose, usa
  `InputManager.getInstance`, que Android 17 ya no tiene. Los tests unitarios corren en la JVM y no lo
  notaban, por eso recién apareció al correr `connectedDebugAndroidTest`.

**D-17 — Librería JWT y claims**
- Estado: CERRADA (2026-10-19).
- Decisión: `spring-boot-starter-security` y `spring-boot-starter-security-oauth2-resource-server` (Nimbus JOSE, nombre verificado para Boot 4.1.1 en Maven Central). El access token es un JWT HS256 firmado con `JWT_SECRET` (mínimo 32 caracteres, sin default: sin secreto la app no arranca) y lleva `sub` (id del usuario), `rol`, `coachId` (solo si es coach), `iat` y `exp`. El claim `alumnoId` (solo si es alumno) se agregó en la parte 6, análogo a `coachId`. El rol sale del claim `rol` como authority `ROLE_<rol>`.
- Motivo: es el soporte JWT nativo de Spring Security, sin dependencias de terceros. HS256 alcanza con un solo servicio que firma y valida; si hubiera más servicios habría que pasar a claves asimétricas.

**D-18 — Refresh token rotativo, con hash y detección de reuso**
- Estado: CERRADA (2026-10-19).
- Decisión: el refresh es opaco (32 bytes de `SecureRandom` en base64url). En la base solo se guarda su SHA-256 (hex). Cada `POST /api/auth/refresh` revoca el token usado y emite un par nuevo. Si llega uno ya revocado se asume robo: se revocan todos los refresh del usuario y se responde 401. Un token inexistente, vencido o reutilizado da el mismo 401 (`SESION_INVALIDA`). La consulta usa lock de escritura para que dos refresh simultáneos con el mismo token no pasen los dos.
- Motivo: SHA-256 alcanza porque el token es aleatorio de alta entropía (no necesita BCrypt); la rotación con detección de reuso acota el daño de un token robado.

**D-19 — Tiempos de vida y política de contraseña**
- Estado: CERRADA (2026-10-19).
- Decisión: access token de 15 minutos (`JWT_ACCESS_TTL_MINUTES`) y refresh de 30 días (`JWT_REFRESH_TTL_DAYS`). Contraseña de 8 a 72 caracteres, sin reglas de composición (guía NIST 800-63B), y además de hasta 72 bytes en UTF-8 porque BCrypt ignora lo que pasa de ahí. BCrypt con factor 12. El email se compara sin distinguir mayúsculas (columna `citext`).
- Motivo: un access corto limita el uso de un token filtrado y un refresh largo evita pedir login seguido en el celular. Las reglas de composición empeoran las contraseñas sin mejorar la seguridad.

**D-16 — Tipografía Inter, íconos propios y tema oscuro único**
- Estado: CERRADA (2026-10-19).
- Decisión: la app usa un solo tema, oscuro, con la paleta del Figma ajustada por accesibilidad (ver `docs/diseno/sistema-de-diseno.md`) y sin color dinámico. La tipografía es Inter (pesos 400, 500, 600 y 700) empaquetada en `res/font`, en subset latino, con su licencia OFL en `assets/licenses/Inter-OFL.txt`; no se usan fuentes descargables de Google Play Services. Los íconos son `VectorDrawable` propios en `res/drawable`, estilo Lucide (trazo de 2, extremos redondeados), y solo los que usa la app; no hay librería de íconos (ni `material-icons-extended`). El ícono de launcher es un adaptativo mínimo con los colores de la marca hasta que haya logo.
- Motivo: empaquetar la fuente evita depender de GMS y de la red; los vectores propios no agregan peso al APK ni una dependencia, y se reemplazan cuando exista el set de íconos y el logo. Un tema único oscuro es lo que define el Figma y reduce la superficie de contraste a verificar.

**D-15 — Versiones de la toolchain Android**
- Estado: CERRADA (2026-10-19).
- Decisión: versiones estables más nuevas al 2026-10-19, verificadas en el índice de cada repositorio: Gradle 9.6.1 (`services.gradle.org/versions/all`, la última 9.6.x; AGP 9.4 exige como mínimo Gradle 9.6.0 según developer.android.com/build/releases/about-agp), Android Gradle Plugin 9.4.1 (Google Maven), Kotlin 2.4.21 con el plugin de Compose Compiler de la misma versión (Maven Central), KSP 2.3.12 (Maven Central), Compose BOM 2026.09.00 (Google Maven), Hilt 2.60.1 (Maven Central), activity-compose 1.13.0 (Google Maven), JUnit 4.13.2 y androidx.test.ext:junit 1.3.0. JDK 21, minSdk 26. El wrapper de Gradle fija `distributionSha256Sum`.
- Motivo: partir de lo vigente evita migrar después. AGP 9 trae Kotlin integrado, por eso no se aplica `org.jetbrains.kotlin.android`. No se agrega `hilt-navigation-compose` ni lifecycle: todavía no hay navegación ni ViewModels.

**D-04 — compileSdk y targetSdk**
- Estado: CERRADA (2026-10-19).
- Decisión: `targetSdk = 36` (Android 16) y `compileSdk = 37` (plataforma instalada `android-37.0`). Compose 1.12 (BOM 2026.09.00) exige compilar contra la API 37 o superior; compileSdk no cambia el comportamiento en runtime, que lo fija targetSdk.
- Motivo: Google Play exige que las apps nuevas y las actualizaciones apunten a la API 36 o superior desde el 31 de agosto de 2026 (developer.android.com/google/play/requirements/target-api-level, consultado el 2026-10-19). Corresponde actualizar el RNF-20 de la preentrega, que decía API 35.

**D-12 — Versiones del backend**
- Estado: CERRADA (2026-10-14).
- Decisión: Spring Boot 4.1.1 (última 4.x estable verificada en Maven Central) y springdoc-openapi 3.1.1 (la línea 3.x es la que soporta Boot 4; está construida sobre Boot 4.1). Java 21.
- Motivo: partir de la versión vigente evita una migración mayor más adelante. Boot 4 modularizó los starters, por eso se usan `spring-boot-starter-flyway` y `spring-boot-starter-webmvc-test`.

**D-13 — Tests de integración con Testcontainers**
- Estado: CERRADA (2026-10-14).
- Decisión: los tests de integración corren contra PostgreSQL real con Testcontainers y `@ServiceConnection`, con la misma versión de imagen que `docker-compose.yml`. No se usa H2.
- Motivo: Flyway, `ddl-auto=validate` y los constraints (`UNIQUE`, `CHECK`) tienen que probarse contra el motor de producción. Requiere Docker abierto para correr los tests.

**D-14 — Configuración por variables de entorno, sin perfiles**
- Estado: CERRADA (2026-10-14).
- Decisión: un único `application.yml`. Lo que depende del entorno se lee de variables de entorno (`DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`, `SERVER_PORT`) con defaults de desarrollo. No hay perfiles dev/test ni secretos reales en el repo; `.env` está ignorado y `.env.example` documenta las variables.
- Motivo: una sola fuente de configuración, igual en local, tests y despliegue.

**D-11 — Nombres de paquete**
- Estado: CERRADA (2026-10-14).
- Decisión: todo pasa a `com.glasser.*`. El backend usa el paquete `com.glasser` (groupId `com.glasser`, artifactId `glasser-backend`) y la app Android va a usar `com.glasser.android` (se aplica en la parte 3), en lugar del `com.gimapp.android` de la preentrega.
- Motivo: coincide con el nombre del producto y del repo, y había que fijarlo antes de la parte 2 porque cambiarlo después cuesta.

**D-07 — Monorepo**
- Estado: CERRADA (2026-10-07).
- Decisión: un solo repo `LucianoFrasca/Glasser` con `android/`, `backend/` y `docs/`.
- Motivo: un cambio de contrato de la API y su uso en la app viajan en el mismo PR.

**D-08 — Backend desde cero**
- Estado: CERRADA (2026-10-07).
- Decisión: el backend se escribe nuevo para este proyecto, por partes, siguiendo la preentrega. No se copia código de proyectos anteriores.

**D-09 — Un solo módulo Gradle en Android**
- Estado: CERRADA (2026-10-07).
- Decisión: un módulo `app` organizado en paquetes `core/` y `feature/` (ver [arquitectura.md](arquitectura.md)).
- Motivo: cumple el RNF-23 (organización por funcionalidad) sin el costo de configurar varios módulos. Se revisa si los tiempos de build lo justifican.

**D-10 — Idempotencia desde el diseño**
- Estado: CERRADA (2026-10-07).
- Decisión: todo recurso que el alumno puede crear sin conexión acepta un `id` UUID generado en el cliente. Si el backend recibe un id que ya existe, devuelve el recurso existente y no lo duplica.
- Motivo: lo exigen el RNF-07 y la §14.4 de la preentrega.

**D-02 — Fuentes de alimentos: curaduría por planilla, Open Food Facts y carga manual (sin USDA)**
- Estado: CERRADA (2026-10-23).
- Decisión: la base de alimentos tiene tres fuentes: curaduría editorial cargada desde una planilla de más de 5.000 productos (por una migración posterior), Open Food Facts consultado por código de barras (D-53) y carga manual del usuario, privada de quien la crea (D-52). USDA queda fuera del MVP y se saca de §5.2 de la preentrega.
- Motivo: §8.1 y §15.3 solo nombraban Open Food Facts y curaduría, y la carga manual cubre los productos locales que ninguna de las dos conoce.

**D-164 — Navegación del coach: Tablero como inicio y Rutinas y Planes desde el alumno (parte 15)**
- Estado: CERRADA (2026-11-03).
- Decisión: el Tablero es la pantalla inicial del coach y la barra inferior tiene dos destinos, Tablero y Alumnos
  (`GlassBottomNav`, sin cambios en el componente). Rutinas y Planes de alimentación se abren solo desde el detalle del alumno,
  donde ya se arman hoy: la rutina y el plan son 1:1 con el alumno (D-38 y D-71), así que no existe una lista general que
  mostrar. Se oculta la barra en el detalle del alumno y en lo que cuelga de él.
- Se aparta de la preentrega, que decía "Dashboard con Alumnos, Rutinas, Planes y Tablero". Se acepta porque el inicio
  útil del coach es saber a quién mirar hoy, y porque un acceso general a Rutinas o Planes obligaría al coach a elegir al
  alumno igual. Si más adelante hubiera plantillas reutilizables, se suma un destino.
- Detalle de pantallas, estados y textos: `docs/diseno/engagement.md`.

**D-165 — Caché del engagement en Room v11 (parte 15b)**
- Estado: CERRADA (2026-11-03).
- Decisión: la migración `DE_10_A_11` solo agrega 7 tablas vacías: `racha_alumno` (una fila por alumno), `tablero_coach`
  (marca de descarga por coach), `tablero_alumno` y `tablero_alerta` (filas y alertas abiertas del tablero, clave con el
  coachId), `alertas_descargadas` y `alerta_alumno` (las últimas 100 alertas de un alumno para su coach) y `resumen_semanal`
  (clave `(alumnoId, semanaInicio)`). Los decimales van en centésimas `Long` (volumen, variación de peso y la adherencia de
  0 a 100), nunca en `Double`, y cada fila guarda cuándo se bajó (`actualizadoEnMillis`, engagement.md 0.4).
- Las marcas de descarga distinguen "nunca se bajó" (`null`) de "vacío" (tablero sin alumnos, alumno sin alertas), que la UI
  muestra distinto. El tablero se lee en una sola consulta `@Transaction` con `@Relation` (marca, filas y alertas), así nunca
  se ve una mezcla de dos descargas; como la relación de alertas es por alumnoId, el mapper descarta las de otro coach.
- Lo que llega del backend se valida al mapear (UUID, fechas, enums conocidos, `vistaEn` si y solo si `VISTA`, semana de lunes
  a domingo, adherencia de 0 a 1 con 2 decimales como máximo): un valor inválido descarta la descarga entera sin tocar Room.
  También un alumnoId o un id de alerta repetido en la respuesta (comparados ya canónicos): se rechaza con `require` antes de
  la transacción, así termina en `Inesperado` y no en una `SQLiteConstraintException` de los `@Insert` que llegaría a la UI.

**D-166 — Repositorios del engagement: Room como fuente y errores tipados (parte 15b)**
- Estado: CERRADA (2026-11-03).
- Decisión: `EngagementAlumnoRepository` (racha, zona horaria y resumen propio) y `EngagementCoachRepository` (tablero,
  alertas, marcar vista y resumen de un alumno). Exponen `Flow` desde Room y `refrescar*` desde la red, que escribe en una
  transacción que vuelve a leer la sesión (una respuesta tardía tras un logout no se escribe). Los fallos son
  `ErrorDeEngagement`: `SinSesion`, `SinConexion`, `NoEncontrado` (404), `SinConsentimiento` (409
  `CONSENTIMIENTO_REQUERIDO`) e `Inesperado`. Un fallo nunca toca la copia local.
- Resumen: el `204` es `DescargaDeResumen.SinResumen`, no un error. Si se pidió una semana, se borra su copia (el backend ya no
  la muestra); sin `semana` no se borra nada. Una respuesta de otra semana que la pedida se descarta. La UI lee una semana con
  cualquier día de ella (`lunesDe`) y, sin red, usa `ultimaSemanaCerrada(hoy)` para mostrar la que el backend devuelve sin
  `semana`. La variación de peso se guarda como vino y se reemplaza en cada refresco (el backend la recalcula al leer, D-163).
  Un `409` `CONSENTIMIENTO_REQUERIDO` del resumen propio borra todos los resúmenes cacheados del alumno: llevan el peso, que
  sin consentimiento el backend ya no muestra (RNF-27).
- Coach: un `404` del alumno (ajeno, pausado, dado de baja o sin consentimiento) borra sus alertas y resúmenes cacheados, para
  que no sigan a la vista sin red. Un alumnoId o alertaId que no es UUID responde `NoEncontrado` sin llamar a la red.
- Tests con fakes en memoria, como el resto del proyecto: MockK no está en el version catalog y no se agrega.

**D-167 — "Marcar vista" en línea, sin cola (parte 15b)**
- Estado: CERRADA (2026-11-03).
- Decisión: `marcarVista(alumnoId, alertaId)` llama al `POST` directamente. Sin red (`Conectividad`) falla al instante con
  `SinConexion` sin tocar Room. Con `200` (idempotente, D-161) anota el estado y `vistaEn` en `alerta_alumno` y saca la alerta
  de `tablero_alerta`, en una transacción; con cualquier fallo Room no cambia. No hay actualización optimista: la outbox es solo
  para los registros del alumno (regla 2) y una alerta no se puede reabrir.

**D-168 — El logout borra toda la caché del engagement (parte 15b)**
- Estado: CERRADA (2026-11-03).
- Decisión: las 7 tablas de D-165 van en `TABLAS_QUE_BORRA_EL_LOGOUT`: son caché del backend, sin filas en la cola ni
  registros del alumno, y se vuelven a bajar. `DatosLocalesDeUsuarioRoom` las vacía en su transacción (no tienen claves
  foráneas) y, después, olvida las zonas horarias informadas (D-169); si ese borrado de DataStore falla, no hace fallar el logout.

**D-169 — Zona horaria informada por mejor esfuerzo (parte 15b)**
- Estado: CERRADA (2026-11-03).
- Decisión: `informarZonaHoraria()` manda `TimeZone.getDefault().id` con `PUT /api/alumno/zona-horaria` solo si difiere de la
  última informada por ese alumno, guardada en un Preferences DataStore propio (`engagement`) con una clave por alumnoId. No va
  cifrado: es una zona IANA, ni un token ni un dato de salud. Se anota recién con el `204`; si falla (sin red, `400`) no se anota
  y se reintenta la próxima vez. Un mutex evita dos envíos por aperturas seguidas. La llama Hoy al abrirse (parte de UI).
- Riesgo aceptado: si `olvidarTodas` falla en el logout, o un logout cae entre el chequeo de sesión y `guardar`, queda una
  clave `zona_<alumnoId>` con su zona IANA en texto plano. No se agrega un lock compartido con el logout: es un dato poco
  sensible, la app tiene `allowBackup="false"` y reglas de extracción que lo dejan fuera del backup, y el próximo login lo
  borra (`SesionRepositoryImpl` llama a `DatosLocalesDeUsuario.borrar()` antes de guardar la sesión nueva).

**D-170 — La racha se refresca cuando la cola queda vacía (parte 15b)**
- Estado: CERRADA (2026-11-03).
- Decisión: `core/sync` define `AlVaciarLaCola`, un multibinding (`@Multibinds`, puede quedar vacío) que `SyncWorker` avisa
  cuando una pasada termina con `ResultadoProceso.Terminado` y la misma sesión. El engagement registra
  `RefrescarRachaAlVaciarLaCola`, que pide la racha: lo que se acaba de enviar puede haberla movido (engagement.md 0.2). Un
  oyente que falla no frena a los demás ni cambia el resultado del worker. Como `Terminado` también sale con la cola ya vacía
  (por ejemplo, el trabajo periódico), puede haber un GET de más; se acepta antes que cambiar el contrato de `ResultadoProceso`.

**D-171 — El tablero acota lo que el coach ve sin red (parte 15b)**
- Estado: CERRADA (2026-11-03).
- Decisión: `refrescarTablero` borra, en la misma transacción que reemplaza el tablero, las alertas, sus marcas y los
  resúmenes de todo alumno con caché (filas del tablero, alertas de ese coach o resúmenes) que no viene en la respuesta:
  pausado, reasignado o sin consentimiento. Así, cuando un alumno revoca el consentimiento, el coach no sigue viendo sin red su
  variación de peso. Los resúmenes se borran sin filtrar por coach porque la tabla no tiene coachId y, con el logout que borra
  todo (D-168), en una sesión de coach todos son caché de ese coach.
- La lectura del resumen del coach (`observarDelTablero`) hace un JOIN con `tablero_alumno` del coach de la sesión: solo
  devuelve el de un alumno de su tablero cacheado. Es la misma condición del backend (alumno ACTIVO y con consentimiento,
  como en el tablero). Consecuencia: la UI del coach llega al resumen desde el tablero, que tiene que estar bajado; un
  resumen descargado de un alumno fuera del tablero no se muestra y se limpia en el próximo refresco del tablero.

**D-172 — Tarjeta de racha en Hoy: lugar, refresco y estados (parte 15c-1)**
- Estado: CERRADA (2026-11-03).
- Decisión: `StreakCard` (composición de `GlassCard Small`, sin estilo nuevo) va al final del contenido de Hoy, debajo de "Te toca" y de "Tus comidas de hoy" (la spec la pone debajo de "Te toca"; se la deja después de las comidas para no empujar "Comí lo asignado", una acción diaria de 1 toque), fuera del pie: "Empezá" no se mueve. Sin rutina, va dentro del bloque que scrollea.
- La racha vive en `InicioAlumnoViewModel` (`InicioAlumnoUiState.racha`). Al abrir Hoy (`ON_RESUME`) llama a `informarZonaHoraria()` y a `refrescarRacha()` con antirrebote de 60 s medido con el reloj inyectado; "Reintentar" (sin copia) no espera. El pedido tiene el tope de 10 s de la rutina: pasado, sin copia pasa a "No pudimos mostrar tu racha." (con "Sin conexión." si no había red). La capa de datos ya refresca al vaciarse la cola.
- Sin contador optimista. La línea de "registros sin enviar" reemplaza a la de riesgo y usa el mismo retraso de 5 s que la fila de sincronización de Hoy. "Actualizado hace X" solo con dato viejo (sin red o último intento fallido) y se calcula al componer (ayer = entre 24 y 48 h). `enRiesgoHoy` sin color ni ícono de alerta. `diasActivosEstaSemana` se acota a 0..7.
- Alternativa descartada: un `RachaViewModel` aparte. Hoy ya tiene el estado de envío y el ViewModel del grafo se comparte con Entrenar.

**D-173 — "Tu semana": navegación, límites y estados (parte 15c-1)**
- Estado: CERRADA (2026-11-03).
- Decisión: pantalla `AlumnoTuSemana` en el grafo del alumno, solo desde la tarjeta de racha, sin barra inferior; atrás vuelve a Hoy. `TuSemanaViewModel` arranca en `ultimaSemanaCerrada(hoy)` y siempre lee de Room (`observarResumen`); pide la semana vista con `refrescarResumen(semana)` (tope 10 s), también la primera, sin depender de que la API sin `semana` devuelva la última cerrada.
- Límites: "Semana siguiente" deshabilitada en la última cerrada; "Semana anterior" a las 12 semanas de la última cerrada (`SEMANAS_HACIA_ATRAS`) o al recibir `SinResumen`. Un `SinResumen` en la última cerrada es el vacío total (sin botones); en una anterior, "No hay resumen de esa semana." con "Volver a la semana siguiente". Un `SinConsentimiento` muestra su propio texto sin botones. Cada botón deshabilitado dice el motivo con texto.
- Comidas: con `comidasAsignadas = 0` va "No tenías comidas asignadas esta semana."; con adherencia `null` no hay barra ni porcentaje (se omite "Sin comidas asignadas esta semana." porque diría lo mismo). Peso `null`, igual que sin consentimiento: "Sin datos de peso esta semana.".
- La línea de "registros sin enviar" solo en la última cerrada (usa `observarEstadoDeEnvio`). La foto muestra siempre "Calculado el…".

**D-174 — Íconos y accesibilidad de las pantallas del alumno de engagement (parte 15c-1)**
- Estado: CERRADA (2026-11-03).
- Íconos Lucide nuevos: `ic_flame` (racha) e `ic_calendar` (vacío de "Tu semana"). `ic_chevron_left` de la spec 0.8 no se agrega: los botones de semana no llevan ícono porque `GlassCompactButton` no tiene ranura, y se suma cuando una pantalla lo use.
- La barra de días activos y la de adherencia usan `GlassProgressBar` (rango 0..1) con `stateDescription` ("4 de 7 días activos esta semana", "81 por ciento de adherencia"); el texto visible equivalente se oculta a TalkBack para no leerlo dos veces. No se usa `progressBarRangeInfo` 0..7 (la spec lo proponía) para no crear una variante de la barra.
- Con fuente >= 150 % los botones de semana se apilan y pasan dentro del scroll; las filas clave/valor pasan a dos líneas. `WeekSummaryContent` es la base que el coach va a reutilizar con otros textos en 15c-2.

**D-175 — Ajustes de la revisión UX de las pantallas del alumno de engagement (parte 15c-1)**
- Estado: CERRADA (2026-11-03).
- Con fuente grande, en Hoy "Empezá" va antes de la tarjeta de racha (orden: Te toca, Comidas, Empezá, Racha, Cerrar sesión), porque la tarjeta a 200 % mide unos 400 dp y lo empujaba una pantalla abajo. Con fuente normal no cambia nada: el pie sigue fijo.
- Los botones de semana tienen `contentDescription` que empieza con el texto visible ("Semana anterior, del 12 de octubre al 18 de octubre", WCAG 2.5.3). El motivo de un límite se lee una vez: texto visible debajo, sin `stateDescription` en el botón. Se apilan desde fuente 1,15 o con menos de 300 dp de ancho útil (a 320 dp lado a lado medían unos 136 dp y "Semana siguiente" envolvía); el pie sigue fijo hasta la escala grande.
- `SinConsentimiento` en Tu semana dice "Para ver tu resumen necesitás aceptar el uso de tus datos de salud." y ofrece "Revisar consentimiento", que abre la pantalla de consentimiento del alumno (la misma ruta que usa Progreso). Reemplaza el texto anterior de D-173.
- La tarjeta de racha deja 8 dp (`GlassSpacing.s`, como pide la spec §9) antes de "Ver tu semana" y "Reintentar". El lint no marca nada en `feature/engagement`: la advertencia extra es de otro lado.

**D-176 — Tablero del coach: grupos, destacado de inactivo y vacío (parte 15c-2)**
- Estado: CERRADA (2026-11-03).
- Decisión: el tablero se agrupa en "Para mirar (n)" (inactivos o con alguna alerta abierta) y "Al día (n)", ordenado en el cliente con un `partition` que conserva el orden por nombre con el que viene la API (D-159). Si todos están al día no se dibuja "Para mirar" y se dice "Todos tus alumnos están al día.". Cada fila es `StudentOverviewCard`: una tarjeta clickeable, un solo foco de TalkBack ("Julia Pérez, Sin actividad, 2 alertas abiertas, ..."), sin botones adentro; tocarla abre el detalle del alumno.
- El inactivo se destaca con `GlassStatusChip` `Info` (violeta) con `ic_alert` y el texto "Sin actividad": no se agrega un tono de advertencia al sistema de diseño y nada depende solo del color. Las alertas abiertas llevan un chip `Neutral` ("2 alertas"). Adherencia `null` dice "Sin plan de alimentación" (nunca 0 %) y `ultimaActividad = null`, "Sin actividad todavía". El tablero no muestra peso ni datos de salud (el peso solo está en el resumen semanal).
- Vacío: el tablero solo trae alumnos activos con consentimiento, así que "Agregá a tu primer alumno" de la spec sería falso para un coach con alumnos invitados. El texto es "Todavía no tenés alumnos activos con consentimiento" y la acción es "Ver alumnos" (lleva a la pestaña Alumnos), no "Agregar alumno".
- La pantalla refresca el tablero cada vez que se abre (`ON_RESUME`), sin antirrebote, salvo que ya haya un pedido en curso: leerlo es lo que genera las alertas (D-159) y volver del detalle tiene que reflejar lo que se marcó. Sin pull-to-refresh: "Reintentar" es la alternativa visible en los estados de aviso y de error. Con copia en Room se ve la lista al instante y "Actualizado hace X" solo si el dato es viejo (más de 1 min mientras refresca) o el último intento falló (engagement.md 0.4).
- Alternativas descartadas: lista única por nombre (RF-04 solo pide "destacados"), un color de advertencia nuevo.

**D-177 — Resumen semanal del alumno visto por el coach: una sola pantalla con otra vista (parte 15c-2)**
- Estado: CERRADA (2026-11-03).
- Decisión: la pantalla de "Tu semana" se generaliza en `SemanaContent`, que recibe un `VistaDeResumen` (`Alumno` o `Coach(nombre)`); `WeekSummaryContent` recibe lo mismo. El coach ve el nombre del alumno como título con el encabezado "Resumen semanal", textos en tercera persona ("Entrenó 4 veces", "17 de 21 comidas asignadas registradas", "Bajó 0,8 kg") y sin acciones del alumno (ni "Revisar consentimiento" ni la línea de registros sin enviar). Un `409` dice "{nombre} todavía no aceptó el uso de sus datos de salud." sin acción. No hay una pantalla duplicada; la navegación semana anterior/siguiente, los límites (12 semanas, `204`) y la foto "Calculado el…" son los de D-173.
- `ResumenDeAlumnoViewModel` lee de Room (`EngagementCoachRepository.observarResumen`) y toma el nombre del tablero cacheado. Se suma `ContenidoDeSemana.NoDisponible` (solo lo produce el coach): un `404`, o un resumen que bajó bien pero Room no muestra porque el alumno ya no está en el tablero (D-171), dice "No encontramos a este alumno." con "Volver". El peso aparece solo acá (sin consentimiento llega `null` y se ve igual que sin datos).
- El alumno se fija con `iniciar(id)` desde la ruta, que lee el alumno seleccionado del NavHost (las rutas no llevan ids).

**D-178 — Alertas del coach: una tarjeta por aviso, "Marcar vista" en línea (parte 15c-2)**
- Estado: CERRADA (2026-11-03).
- Decisión: la pantalla muestra las últimas 100 alertas del alumno, abiertas arriba y vistas abajo (`Pending`, sin botón). D-160 hace que `RACHA_PERDIDA` venga junto con `INACTIVIDAD` de la misma semana: se agrupan en una sola tarjeta (mismo `semanaInicio` y mismo estado) con el largo de la racha como dato extra, y "Marcar vista" marca las dos alertas (una llamada por alerta, en orden; si la segunda falla, la lista las separa y se ve la que quedó abierta). Lenguaje neutro para el coach ("No registra actividad hace 5 días", "Tuvo una racha de 7 días que se cortó"); nunca "abandonó", "faltó" ni "incumplió".
- "Marcar vista" es una llamada en línea sin actualización optimista ni "Deshacer": la tarjeta pasa a "Vistas" cuando Room cambia con el dato del servidor; mientras responde, el botón de esa tarjeta dice "Marcando…" y queda deshabilitado (las demás siguen disponibles; `GlassCompactButton` no tiene variante `loading`). Sin red el botón queda deshabilitado y la tarjeta dice por qué. Un `404` al marcar muestra "Esta alerta ya no está disponible." y vuelve a bajar la lista; si el alumno ya no está, la pantalla pasa a "No encontramos a este alumno." con "Volver". Snackbar y háptica `Confirm` al marcar, `Reject` al fallar, por un `Channel`.
- Entrada desde el detalle: dos tarjetas "Alertas" (con chip "n abiertas", que sale del tablero cacheado vía `EntradaEngagementViewModel`: sin llamada extra y sin chip si el alumno no está) y "Resumen semanal". Se muestran solo para alumnos ACTIVO, que son los únicos que están en el tablero: con un alumno invitado, pausado o de baja las dos pantallas responderían "no disponible" (la spec decía "siempre").

**D-179 — Tono del coach y datos de salud en el tablero (parte 15c-2)**
- Estado: CERRADA (2026-11-03).
- Decisión: al coach se le informan hechos, no reproches (engagement.md 0.1): ningún texto del coach usa "abandonó", "faltó", "fallaste", "incumplió" ni "alerta roja". La alerta es un aviso para mirar: chip `Info` violeta con `ic_alert`; el rojo (`GlassErrorBanner`) queda para errores del sistema (red, servidor). El tablero y las alertas no muestran peso, fotos ni restricciones (RNF-14, RNF-27); lo prueba un test de UI.

**D-180 — Íconos de la barra del coach y vuelta al origen desde el detalle (parte 15c-2)**
- Estado: CERRADA (2026-11-03).
- Decisión: se suman `ic_layout_dashboard` e `ic_users` (Lucide, trazo 2) para la barra de 2 destinos del coach (D-164), que arma `BarraDeNavegacionCoach` en `navigation/` y se pasa a `TableroScreen` y `ListadoAlumnosScreen` por un parámetro `barraInferior` (el componente `GlassBottomNav` no cambia). `ic_chevron_left` y `ic_flame` siguen como en D-174. Alumnos se apila sobre el Tablero (atrás vuelve al Tablero); el detalle, las alertas, el resumen y los constructores van sin barra.
- Como el detalle del alumno ahora se abre desde el Tablero o desde Alumnos, `onVolverAAlumnos` de los constructores de rutina y de plan (`popBackStack(ListadoAlumnos)`) pasa a `popBackStack(DetalleAlumno, inclusive = true)`: vuelve al origen del detalle y no falla cuando Alumnos no está en la pila. El fallback de `ConfirmacionAlta` y `PostLogin` del coach van a `CoachTablero`.

**D-181 — Ajustes de la revisión del Tablero, Alertas y Resumen del coach (parte 15c-2)**
- Estado: CERRADA (2026-11-03).
- Refresco del tablero (corrige D-176): se refresca al abrir y al volver a primer plano, pero con un antirrebote de 60 s desde que terminó el último pedido (el backend genera alertas al leerlo, D-159). Lo saltean "Reintentar" y la vuelta desde Alertas (Alertas le deja la marca `CLAVE_TABLERO_DESACTUALIZADO` al Tablero al salir, porque ahí pudo cambiar algo). Mientras vuelve a pedir se conserva el último resultado (aviso "sin conexión", banner de error o pantalla de error) hasta que llega el nuevo: no parpadea. No hay pull-to-refresh (ninguna pantalla del repo usa `PullToRefreshBox`): el coach refresca al volver pasados 60 s o con "Reintentar".
- Alertas: el motivo de "Marcar vista" deshabilitado se dice una vez, bajo el aviso de arriba, y no en cada tarjeta. El botón "Marcando…" lo anuncia por `stateDescription` (el `contentDescription` tapaba el texto). Con fuente >= 150 % el nombre del alumno baja del título de la barra (que corta a 2 líneas) al contenido, para que nunca se trunque.
- Tablero: la fila lleva la etiqueta de toque "Ver detalle de {nombre}" y "Todavía no entrenó" reemplaza a "Sin actividad todavía" para que no se lea seguido del chip "Sin actividad". "Volver a mis alumnos" de Rutinas y Plan pasa a "Volver": desde el Tablero el detalle vuelve al Tablero.
- Sin alumno seleccionado (por ejemplo tras la muerte del proceso) Alertas y Resumen muestran "No encontramos a este alumno." con "Volver" en vez de quedar cargando. En el Resumen, un pedido que baja bien pero deja la copia en `null` (alumno fuera del tablero o sin tablero cacheado, D-171) es "no disponible" también sin tablero.
- Sin `FLAG_SECURE` en el Resumen del coach: decisión del usuario. El peso del propio alumno tampoco lo lleva; la protección se limita a Nueva foto y Foto ampliada. El peso del resumen solo se ve con consentimiento y sin captura impedida por el sistema.

**D-182 — Rate limiting en memoria y Dockerfile del backend (parte 16a)**
- Estado: CERRADA (2026-11-03). Cierra el rate limiting pendiente de D-20.
- `RateLimitFilter` corre en la cadena de seguridad, justo después de leer el JWT, y cuenta con Bucket4j (buckets en un cache de Caffeine con tope de 100.000 claves y expiración a los 10 minutos sin uso, así la memoria no crece con claves nuevas). Al pasar un límite responde `429` con `Retry-After` y `ApiError` `DEMASIADOS_PEDIDOS`. Dependencias nuevas: `bucket4j_jdk17-core` (los buckets) y `caffeine` (versión que maneja Spring Boot).
- Grupos y límites por minuto (propiedades `glasser.rate-limit.*`): login 10, registro-coach 5 y refresh 20, por IP y por ruta; escrituras autenticadas (`POST`, `PUT`, `DELETE` en `/api/**`) 120 sostenidas con ráfaga de 300, por `sub`; `GET /api/alimentos/codigo-barras/{codigo}` 30, por `sub` y en un bucket aparte para que escanear no gaste el cupo de escrituras.
- Por qué esos números: un alumno legítimo no llega a 10 logins por minuto y los 5 registros cubren a un coach que se equivoca; la ráfaga de 300 absorbe una cola offline acumulada (series, comidas y pesos de varios días) y los 120 por minuto siguen siendo 2 por segundo sostenidos, muy por encima de lo que registra una persona, pero acotan un script. Subidas de foto y guardados de rutina o plan usan el mismo cupo de escrituras.
- La IP es `getRemoteAddr()`. `X-Forwarded-For` se lee solo si la conexión viene de una IP o rango CIDR de `glasser.rate-limit.proxies-de-confianza` (vacío por defecto; ver D-185), y se toma la última dirección que no sea de un proxy de confianza: lo que antepone el cliente no sirve para falsear la clave. Si no se configura detrás de un proxy, todos comparten la IP del proxy: configurarlo es parte del despliegue.
- La ruta se normaliza (minúsculas y sin barras finales) antes de comparar, para que `/API/AUTH/LOGIN` o `/api/auth/login/` no esquiven el límite. Una escritura sin token válido no se cuenta: la rechaza la cadena con 401. No se loguea nada del pedido.
- `backend/Dockerfile` multi-stage: JDK 21 compila con el wrapper (sin tests) y JRE 21 corre con un usuario sin privilegios. No trae secretos; `PROGRESO_DIRECTORIO` apunta a `/data/fotos-progreso` (volumen) y `OPENAPI_ENABLED=false`. Las variables están en `backend/README.md`.
- Android: si la cola de salida recibe `429`, tiene que tratarlo como reintento con espera (respetando `Retry-After`) y no como error definitivo; se revisa en la parte 16.

**D-183 — `glassSmall` pasa a `#080347` al 30 % (contraste AA de la tarjeta de racha).**
- `textSecondary` sobre la tarjeta Small daba 3,93:1 en el tope del degradé (blanco 8 % lo aclaraba), por debajo del 4,5:1 de RNF-17. Ahora la tarjeta oscurece en lugar de aclarar, igual que `glassNormal`: 6,33:1 en el tope, 7,83:1 a media altura y 12,12:1 al pie. Se mantiene la identidad violeta y lima; el borde sube de blanco 14 % a 22 % (igual que `glassNormalBorder`) porque en el tramo medio y bajo la tarjeta casi no se distingue del fondo. Con 22 % el contorno da 1,26:1 (tope) a 1,87:1 (pie) contra el degradé, por debajo del 3:1 de WCAG 1.4.11: llegar exigiría ~56 % en el tope y ~35 % al pie. Queda como borde decorativo, la tarjeta se identifica por su texto.
- `ContrastTest` cubre el par en los tres puntos del degradé. La hoja inferior y la miniatura de foto, que también usan `glassSmall`, siguen en AA (9,00:1 el texto secundario sobre la hoja).

**D-184 — Release con R8 sin reglas propias.**
- `isMinifyEnabled` e `isShrinkResources` ya estaban activos. Con solo `proguard-android-optimize.txt`, `assembleRelease` y `bundleRelease` compilan sin advertencias de clases faltantes (no hay `missing_rules.txt`): kotlinx.serialization, Retrofit, Room, Hilt, WorkManager y ML Kit traen sus reglas de consumo, visibles en `configuration.txt`. Por eso no se crea `proguard-rules.pro`; una regla nueva solo se agrega con evidencia (un fallo de R8 o un crash del release).
- Sin logs en el código y `usesCleartextTraffic="false"` en el manifest; `verificarApiBaseUrlRelease` (D-22) no se tocó.
- Tamaños con URL de prueba: APK sin firmar 25,6 MB (24,4 MiB, incluye todas las ABI por las librerías nativas de ML Kit y CameraX) y AAB 19,0 MB. RNF-22 queda al límite en el APK universal; lo que baja Play es el APK por ABI. Sin baseline profile ni macrobenchmark: no hay medición que lo justifique.

**D-185 — Correcciones de la revisión de seguridad de la parte 16a**
- Estado: CERRADA (2026-11-03). Ajusta D-182, D-118 y D-119 y deja abierto TRUNCATE (abajo).
- Consentimiento (RNF-27): registrar comidas (`POST /api/alumno/registros-comida`) y entrenamientos (`POST /api/alumno/entrenamientos`, `.../series` y `.../finalizar`) exige el consentimiento, con el mismo mecanismo de peso y fotos: `409` `CONSENTIMIENTO_REQUERIDO` antes de leer el pedido. Cambia D-41 en un punto: un alumno INVITADO (sin consentimiento) ya no entrena ni registra comidas; el historial y la lectura del día siguen sin exigirlo. El mensaje pasó a ser genérico ("Para guardar tus datos de salud, primero aceptá el consentimiento."). Para la cola de salida de Android un `409` con ese código cae en "rechazada" (4xx que no es el conflicto de concurrencia), no en reintento infinito; la app tiene que pedir el consentimiento antes de dejar registrar.
- Proxies de confianza: IP exacta o rango CIDR (`IpAddressMatcher`). Un valor que no sea IP ni CIDR (también un nombre de host, que se resolvería por DNS) impide arrancar. Detrás de un proxy es obligatorio configurarlo, si no todos los clientes comparten una IP. Documentado en README y `.env.example`.
- Login: además del contador por IP hay uno por cuenta (30 por minuto por defecto, `RATE_LIMIT_LOGIN_POR_CUENTA_POR_MINUTO`), con clave SHA-256 del email en minúsculas y sin espacios; el email nunca se guarda ni se loguea. Se lee del cuerpo con un wrapper que lo vuelve a ofrecer a Jackson (`CuerpoCacheado`); es seguro porque `LimiteDeCuerpoFilter` corre antes y limita el cuerpo a 256 KB. Si el cuerpo no es un JSON legible solo cuenta la IP. Costo asumido: quien conozca un email puede gastar su cupo de 30 por minuto y demorar un login legítimo; por eso es más alto que el de IP y se recarga de forma continua, sin bloqueos largos. Las IPv6 cuentan por su prefijo /64. `POST /api/auth/logout` entra al grupo público por IP (20 por minuto, `RATE_LIMIT_LOGOUT_POR_MINUTO`).
- Segunda revisión de seguridad (2026-11-03), todo corregido: el cuerpo del login se lee con el charset del pedido, como Spring (con otro charset el contador por cuenta se esquivaba); el cuerpo se lee solo si el pedido ya pasó el contador por IP; `X-Forwarded-For` junta todas las líneas del header, descarta el puerto de origen y, si la entrada elegida no es una IP literal, cae a la IP de la conexión; y un login correcto (respuesta menor a 400) devuelve su pedido al contador por cuenta, así quien conoce un email solo lo frena con intentos fallidos (reemplaza el costo asumido de arriba para las sesiones propias del dueño). `PATCH` cuenta como escritura y la ruta se compara decodificada (`%6C` no esquiva el límite).
- Dockerfile: las dos imágenes base fijadas por digest del índice multi-arquitectura; cómo actualizarlas está en el README.
- Fotos huérfanas (cierra el pendiente de D-118): `BarridoDeFotosHuerfanas` corre un minuto después de arrancar y cada 6 horas (`PROGRESO_HUERFANOS_BARRIDO_MINUTOS`). Borra los `subida-*.tmp` y los `<uuid>.jpg` sin fila en `foto_progreso` que tengan más de 60 minutos (`PROGRESO_HUERFANOS_ANTIGUEDAD_MINUTOS`, mínimo 5): una subida en curso guarda el archivo segundos antes de la fila, así que nunca se tocan los recientes. Los archivos con fila y los que no tienen nombre de foto no se borran. Solo se loguea la cantidad.
- TRUNCATE (RNF-29) no se bloquea. Un trigger `BEFORE TRUNCATE` obligaría a cambiar los 9 tests de integración que limpian con `TRUNCATE` (no hay otro modo de vaciar tablas con triggers de inmutabilidad) y el dueño de las tablas puede desactivarlo igual. La defensa es de privilegios: en producción la app tiene que conectarse con un rol que no sea dueño de las tablas y sin `TRUNCATE` (el rol de migraciones de Flyway, aparte). Pendiente para el despliegue.

**D-186 — Conectividad en vivo para el aviso de sin conexión de Hoy (extiende D-64; cierra el pendiente de D-147)**
- Estado: CERRADA (2026-11-23).
- Problema: el aviso "Sin conexión. Todo se guarda en tu celular." de Hoy salía solo del resultado del último intento de bajar la rutina, que se hace al crear el ViewModel. Con la red de vuelta seguía igual hasta reabrir la app, aunque los registros ya se hubieran enviado por la cola de salida.
- Decisión: `Conectividad` suma `observarConexion(): Flow<Boolean>` y mantiene `hayConexion()`, que el diálogo de cierre de sesión sigue usando (D-64). `ConectividadAndroid` la implementa con `callbackFlow` y `ConnectivityManager.registerDefaultNetworkCallback` (API 24, minSdk 26): manda el estado inicial, después cada `onCapabilitiesChanged` y `onLost`, con el mismo criterio `INTERNET` + `VALIDATED`, y desregistra el callback al dejar de recolectar. No agrega dependencias ni permisos (`ACCESS_NETWORK_STATE` ya está, D-64).
- En `InicioAlumnoViewModel` el aviso es `!hayRed || ultimo intento = SIN_CONEXION`: aparece al perder la red sin esperar a un intento, y con red pero sin llegar al servidor se queda hasta que un intento salga bien. La señal se comparte con `shareIn(replay = 1)` para registrar un solo callback sin perder cambios.
- Al pasar de sin red a con red: si el último intento fue sin conexión, o hay uno en curso, se cancela y se vuelve a sincronizar la rutina (un intento que arrancó sin red terminaría marcando sin conexión con la red ya de vuelta); y si el refresco de la racha estaba en curso o falló por falta de conexión, se vuelve a pedir. Con red desde el arranque, o con un intento que ya salió bien, no se repite nada. Los registros del alumno no cambian: los envía la cola de salida con WorkManager.
- Alcance: solo Hoy. Entrenar, Progreso y las pantallas del coach siguen sin monitor en vivo (D-147, `engagement.md` 0.2, `progreso.md` 6.1); pueden pasar a usar `observarConexion` más adelante si hace falta.
- Sin test automático de `ConectividadAndroid`: es un adaptador fino del framework. La lógica que decide qué hacer con cada cambio está cubierta en `InicioAlumnoViewModelTest` e `InicioAlumnoRachaTest` con `FakeConectividad`.

**D-187 — El APK de release incluye solo las ABI de celulares reales (cumple RNF-22; ajusta D-184)**
- Estado: CERRADA (2026-11-23).
- Problema: el APK universal sin firmar pesaba 25.643.571 bytes (25,6 MB) y RNF-22 pide menos de 25 MB. Casi todo el peso eran las librerías nativas de ML Kit y CameraX, que se empaquetan una vez por cada ABI.
- Decisión: el tipo `release` filtra con `ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }`. Se quitan `x86` y `x86_64`, que solo existen en emuladores. El build `debug` conserva todas las ABI.
- Medición con la misma URL de prueba: **13.386.074 bytes (13,4 MB)**; `unzip -l` muestra solo `lib/arm64-v8a` y `lib/armeabi-v7a`. Verificado con `assembleRelease`; no se probó la instalación del release en un dispositivo.
- Costo asumido: un emulador x86 o x86_64 no corre el release. Se prueba con `debug`, y los emuladores de Mac con Apple Silicon y los de Google actuales son arm64. El AAB para Play no cambia de criterio: Play ya entrega por ABI.

**D-188 — Exportar y eliminar los datos del alumno (RNF-29)**
- Estado: CERRADA y VERIFICADA contra PostgreSQL (implementada y verificada el 2026-11-23; ver "Verificación" al final). Resuelve los pendientes de D-156 (eventos, línea "Supresión de cuenta") y de D-38 (rutinas, "excepción controlada a los triggers") sobre cómo borrar históricos inmutables.
- Decisiones del usuario: eliminar la cuenta borra todo lo del alumno y los archivos de fotos del disco (sin anonimizar ni conservar agregados); exportar entrega un JSON legible con todas las tablas y las fotos solo como lista de nombres de archivo.
- **Eliminar (`DELETE /api/alumno/cuenta`, 204; 404 si ya no existe).** La migración `V14__eliminacion_alumno.sql` agrega la función `eliminar_datos_alumno(p_alumno_id)`, `SECURITY DEFINER` con `search_path` fijado y `REVOKE ALL ... FROM PUBLIC`. Deshabilita solo los 12 triggers de inmutabilidad de V5, V8, V9, V11 y V13, borra por `alumno_id` de hijos a padres (incluye los alimentos manuales del alumno, que son privados; los globales no se tocan) y los vuelve a habilitar. Es atómica: el DDL de PostgreSQL es transaccional, así que si falla se revierte todo, también los `DISABLE`. No se modificó ninguna migración ni trigger anterior: el `DELETE` directo sigue rechazado. Descartados `session_replication_role = replica` (exige superusuario y apaga también las claves foráneas) y un parámetro de sesión leído por los triggers (cualquier conexión podría fijarlo y obligaba a reescribir las funciones de trigger).
- **Exportar (`GET /api/alumno/exportacion`, 200 JSON indentado).** Una transacción de solo lectura con todo lo del alumno: sin hash de contraseña ni refresh tokens, con los macros en `null` en las comidas libres (regla 5) y las fotos como nombres. `Cache-Control: no-store` y `Content-Disposition: attachment`. Se arma en memoria.
- Ambos endpoints salen del JWT (nunca un id del cliente), exigen rol ALUMNO y no exigen consentimiento: el alumno siempre puede exportar y borrar lo suyo. No se pide contraseña para eliminar: un diálogo de confirmación fuerte alcanza para este alcance, y una contraseña mal ingresada complica el 401 del interceptor.
- **Archivos de fotos.** Se borran después del commit (`afterCommit`). Si el commit falla no se borra ninguno; si un archivo falla no se deshace la cuenta (solo se loguea la cantidad) y `BarridoDeFotosHuerfanas` lo limpia (D-185): un archivo huérfano puede quedar hasta el siguiente barrido.
- **`BAJA` y eliminación son cosas distintas.** `BAJA` es la baja lógica que decide el coach: el alumno no entra más (D-26) y los datos se conservan. La eliminación la pide el propio alumno y no deja filas. El consentimiento (RNF-27) es una columna de `alumno`: se borra con la fila y no hay un `DELETE` por API. Un alumno en `BAJA` no puede loguearse, así que no puede usar estas acciones desde la app: ese caso se atiende fuera de la app. Si su token todavía es válido, exportar responde 404 y eliminar funciona. No queda registro de que la cuenta existió.
- **Android.** Nuevo destino Perfil, 5.º en la barra (`ic_user`), con Exportar, Eliminar y Cerrar sesión (movido desde Hoy; spec en `docs/diseno/perfil.md`). Ambas son operaciones en línea y no pasan por la outbox: sin red o con un error no se borra nada local ni se cierra la sesión. Exportar baja el JSON tal cual a `cacheDir/exportaciones/` (el `FileProvider` suma solo esa carpeta) y lo comparte con `ACTION_SEND`. Eliminar trata el 404 como éxito (el `DELETE` llegó y se perdió la respuesta), no trata el 401 como éxito (puede ser solo una sesión vencida) y, al confirmar el servidor, borra en una sola transacción la outbox del alumno, `consentimiento_local`, los datos locales, el entrenamiento en curso y los temporales; cancela WorkManager y la sesión. Es la excepción a D-57 y D-63: esa cuenta ya no existe, así que no tiene sentido guardar su cola ni su consentimiento. El aviso "Eliminamos tu cuenta y tus datos." viaja a Login por `AvisoDeCuentaEliminada` (singleton); lo emite el repositorio antes de cerrar la sesión, porque después la navegación cancela el ViewModel.
- El diálogo avisa cuántos registros sin enviar se pierden. `registrosSinEnviar` cuenta solo series y comidas; con 0 y otras operaciones pendientes usa un texto genérico.
- **Riesgos conocidos, aceptados por ahora (revisión de seguridad):**
  1. `DISABLE TRIGGER` toma un lock `SHARE ROW EXCLUSIVE` en las 12 tablas hasta el commit y la función borra hijos antes que padres, al revés que un coach que edita un plan o rutina. Si coinciden puede darse un deadlock que aborta una de las dos transacciones. Mitigaciones posibles: `SET LOCAL lock_timeout` y deshabilitar los triggers padre primero. Con la escala del proyecto es poco probable.
  2. Si el `DELETE` llega al backend pero se pierde la respuesta y después la sesión vence (el refresh falla con 401), se corre el cierre de sesión normal, que conserva la outbox y el consentimiento local (D-57) y no borra el archivo exportado. Hace falta una marca persistida de "eliminación pendiente" para completar la limpieza.
  3. La exportación se arma completa en memoria y no tiene un límite por usuario.
  4. No hay reautenticación: un celular desbloqueado puede eliminar la cuenta con una sola confirmación.
- **Verificación (2026-11-23).** Los 6 tests de integración con Testcontainers corrieron contra PostgreSQL con Docker y pasaron, según los reportes de `backend/target/surefire-reports/`: `com.glasser.domain.cuenta.controller.CuentaIntegrationTests` (3 tests, 0 fallos, 0 errores, 0 omitidos) y `com.glasser.domain.cuenta.repository.EliminarDatosAlumnoFuncionIntegrationTests` (3 tests, 0 fallos, 0 errores, 0 omitidos). El resto de la suite del backend también pasó (48 reportes, sin fallos ni errores). El PR #38 se mergeó antes de esta verificación, así que la condición "la V14 no se mergea hasta que corran" se cumplió después y no antes. Sigue sin probarse en un dispositivo la hoja de compartir ni el aviso en Login, y no se corrió `connectedDebugAndroidTest`.
