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
- Estado: ABIERTA.
- Problema: el RF-04 pide notificar al coach cuando aparece una alerta nueva, y eso requiere un servicio de push. La preentrega no lo nombra.
- Propuesta: Firebase Cloud Messaging (FCM). Se define en la parte 15.

**D-06 — Implementación del cronómetro de descanso**
- Estado: ABIERTA.
- Problema: el cronómetro tiene que seguir corriendo con la pantalla bloqueada y avisar con vibración. Las opciones son un foreground service (con el tipo de servicio que exijan las versiones nuevas de Android) o una alarma.
- Propuesta: se decide en la parte 10, con una prueba en un dispositivo real.

**D-20 — Pendientes de auth (fuera de la parte 4)**
- Estado: ABIERTA.
- Pendientes: HTTPS obligatorio en el despliegue (el backend no termina TLS; lo hace el proxy o la plataforma); recuperación de contraseña; rate limiting en `/api/auth/**`, incluido `registro-coach` (hoy un atacante puede probar contraseñas sin límite). El logout se resolvió en la parte 5 (D-23).
- Riesgo aceptado: `POST /api/auth/registro-coach` responde `409 EMAIL_EN_USO` para un email ya registrado y no calcula BCrypt en ese camino, así que es más rápido que un `201`. Sin rate limiting, eso permite armar una lista de coaches registrados probando emails. No hay forma de evitarlo sin enviar un email de confirmación en todos los casos (fuera del MVP). Lo acota el rate limiting pendiente.
- Propuesta: rate limiting antes de la parte 16 (revisión de seguridad), cubriendo explícitamente `registro-coach` y `login`; recuperación de contraseña cuando se defina el envío de emails.
- Sumado en la parte 7b: el rate limiting también tiene que cubrir las escrituras autenticadas, empezando por `PUT /api/alumnos/{alumnoId}/rutina` (cada llamada agrega hasta 148 filas y no hay tope de versiones). El tamaño de cada request ya está acotado (D-43).
- Sumado en la parte 9: el rate limiting también tiene que cubrir los `POST` de entrenamientos (`POST /api/alumno/entrenamientos`, `.../series` y `.../finalizar`): cada uno escribe filas con ids que elige el cliente. Mientras tanto, D-44 acota las filas por cuenta (20 sesiones cada 24 horas de inicio, 200 series por sesión y fechas desde 2020), pero no la frecuencia de los pedidos.
- Sumado en la parte 11a: el rate limiting también tiene que cubrir `POST /api/alimentos` (cada llamada escribe un alimento y una porción, y no hay tope por usuario) y `GET /api/alimentos/codigo-barras/{codigo}` (un código desconocido dispara una consulta saliente a Open Food Facts y, si lo conoce, una escritura). Mientras tanto, el servidor espera como máximo `OPEN_FOOD_FACTS_TIMEOUT_MS` (3 segundos) por consulta y guarda cada código una sola vez.
- Sumado en la parte 11b: el rate limiting también tiene que cubrir `PUT /api/alumnos/{alumnoId}/plan-alimentacion` (cada llamada agrega hasta 1.120 alimentos planificados más sus comidas y días, y no hay tope de versiones). El tamaño de cada request ya está acotado (D-43, ver D-56) y el lock del plan serializa los guardados de un mismo alumno (3 s de espera máxima).

## Cerradas

**D-56 — Plan de alimentación: cálculo de macros y totales, y peor caso del cuerpo**
- Estado: CERRADA (2026-10-23).
- Decisión: el macro de un alimento planificado es `cantidad × macros de la porción`, redondeado a 2 decimales (HALF_UP) y calculado al leer; no se guarda. El total de un día es la **suma de esos valores ya redondeados**, así lo que ve el alumno suma exactamente el total que ve. Lo único que se persiste son los 4 totales de cada `dia_plan` (`NUMERIC(14,2)`, `NOT NULL`, `CHECK >= 0`), calculados por el service con `BigDecimal` al guardar. Un día sin comidas (descanso) tiene los 4 totales en `0.00`, nunca `null`; no hay total de versión. El plan no tiene comidas LIBRE (esas son del registro del alumno, regla 5), así que los macros del plan nunca son `null`.
- Los límites dan un peor caso finito: 7 días × 8 comidas × 20 alimentos = 1.120 alimentos planificados; con `cantidad` hasta 9999,99 y macros de porción hasta 10.000, un día no pasa de 1,6 × 10^10, que entra en `NUMERIC(14,2)`.
- Tamaño del cuerpo (D-43): el peor caso (1.120 alimentos con ids y cantidad máxima, 56 nombres de 60 caracteres) pesa unos 140 KB, por debajo de los 256 KB de `LimiteDeCuerpoFilter`; un test lo arma y lo envía. No hace falta cambiar el tope.
- Motivo: coherente con D-52 (macros solo en la porción) y con que las pantallas muestren totales por día sin recalcular cada vez.
- Restricción: las porciones no se editan (un trigger de `V8` rechaza cambiar sus gramos o macros); modificar un alimento implica crear una porción nueva. Es necesario porque los macros por alimento se recalculan al leer y una versión cerrada dejaría de sumar su total guardado (regla 4).

**D-55 — Alimentos permitidos en el plan y porción del alimento**
- Estado: CERRADA (2026-10-23).
- Decisión: un plan solo puede usar alimentos globales (`CURADURIA`, `OPEN_FOOD_FACTS`) o `MANUAL` cuyo creador sea el **usuario del coach autenticado** (`sub` del token; el `creador_id` de D-52 es un id de usuario, no el `coachId`). Un alimento inexistente y uno `MANUAL` de otro usuario (incluido uno cargado por un alumno) responden el mismo `400` `VALIDACION` con el mismo mensaje, así no se revela que existe. La consulta (`findVisiblesConPorcionesByIdIn`) ya filtra por visibilidad en la base. No se lee ninguna restricción de salud del alumno; el cruce queda fuera de esta parte.
- La porción tiene que ser del alimento: `V8` agrega `UNIQUE (id, alimento_id)` a `porcion_alimento` (sobre columnas ya únicas, no toca filas) y `alimento_planificado_comida` tiene un FK compuesto `(porcion_id, alimento_id)` hacia ahí, además de la validación del service (`400` `VALIDACION`). Un alimento no se repite dentro de una comida (`UNIQUE (comida, alimento)`); sí puede estar en otras comidas.
- Motivo: el plan lo arma el coach con la misma regla de privacidad de D-52, y el FK compuesto evita en la base que una porción de otro alimento falsee los macros.

**D-54 — Plan de alimentación versionado, con comidas por cada día de la semana**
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
- A futuro: la subida de fotos de progreso (parte 13) va a necesitar un tope propio para su endpoint.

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
- Estado: ABIERTA (se resuelve en la parte 10).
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
