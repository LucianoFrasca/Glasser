# Glasser — Arquitectura

Fuente: preentrega, secciones 13, 14 y 15. Este documento describe **cómo tiene que quedar el sistema**. Se construye por partes (ver [ESTADO.md](ESTADO.md)), así que puede haber secciones que todavía no tengan código.

## 1. Vista general

```
Android (Compose · ViewModel · Room · WorkManager)
        │  HTTPS · JSON · JWT
        ▼
Backend Spring Boot (monolito modular) ──► Open Food Facts (solo el backend la consulta)
        │
        ▼
PostgreSQL  +  almacenamiento de archivos (fotos de progreso)
```

La app **no consume servicios externos directamente**: toda integración de terceros pasa por el backend, que cachea y normaliza las respuestas. ML Kit corre en el dispositivo y devuelve solo el número de código de barras.

## 2. App Android (`android/`)

### Capas (MVVM + arquitectura limpia)

| Capa | Responsabilidad | Contiene |
|---|---|---|
| `ui` | Dibujar la pantalla y manejar los eventos | Composables, `ViewModel`, `UiState` inmutable expuesto como `StateFlow` |
| `domain` | Reglas de negocio, en Kotlin puro sin imports de Android | Modelos, casos de uso e interfaces de repositorio |
| `data` | Obtener y persistir; decidir entre local y remoto | Implementaciones de repositorio, DAOs y entidades de Room, APIs y DTOs de Retrofit, mappers |

Principios:
- **Flujo unidireccional:** el estado baja del ViewModel a la UI y los eventos suben de la UI al ViewModel.
- **Fuente única de verdad local:** la UI lee de Room. Ningún ViewModel llama a Retrofit.
- **Inversión de dependencias:** `domain` define las interfaces, `data` las implementa y Hilt las inyecta.
- **Organización por funcionalidad**, no por tipo técnico.

### Paquetes (`com.glasser.android`)

```
core/
  designsystem/   tema, colores, tipografía, componentes base
  database/       GlasserDatabase (Room), migraciones
  network/        Retrofit, OkHttp, interceptor JWT, Authenticator de refresh
  datastore/      sesión (tokens cifrados), preferencias
  sync/           outbox, SyncWorker, programación con WorkManager
  common/         utilidades (Result, dispatchers, reloj inyectable)
feature/
  auth/  hoy/  entrenamiento/  nutricion/  progreso/  perfil/
  coach/alumnos/  coach/rutinas/  coach/planes/  coach/tablero/
    └── cada una con ui/  domain/  data/
```

Arrancamos con **un solo módulo Gradle** (`app`), separado en paquetes. Partirlo en módulos solo se justifica si los tiempos de build lo piden (ver D-09).

### Navegación
- Un grafo raíz que, después del login, bifurca según el rol: `AlumnoNavGraph` o `CoachNavGraph`.
- Alumno: barra inferior con Hoy, Entrenar, Nutrición, Progreso y Perfil.
- Coach: Dashboard → Alumnos / Rutinas / Planes / Tablero.

## 3. Offline first y sincronización

### Qué funciona sin conexión
- **Escritura completa:** entrenamiento con sus series, registro de comidas y peso corporal.
- **Lectura completa:** rutina vigente y plan vigente.
- **Escritura diferida:** las fotos de progreso se suben cuando vuelve la red.
- **Lectura parcial:** historial (últimos 90 días) y alimentos usados recientemente.
- **Sin conexión no funciona:** escaneo de código de barras (se ofrece la carga manual) y planificación del coach.

### Mecanismo: cola de salida (outbox)
1. La acción del usuario escribe la entidad en Room con `syncState = PENDIENTE` y su `id` (UUID generado en el dispositivo con `UUID.randomUUID()`: versión 4 y aleatorio, para que no se pueda adivinar; ver D-44).
2. **En la misma transacción** se inserta una fila en `outbox` con: `seq` (orden FIFO), `id`, `alumnoId`, `tipoOperacion`, `entidad`, `entidadId`, `payload` (JSON mínimo), `creadoEn`, `intentos`, `ultimoError` y `estado` (`PENDIENTE` | `ERROR`). Ver D-55.
3. Al terminar la transacción se encola trabajo único de WorkManager (`sync`) con la restricción `NetworkType.CONNECTED`. Sobrevive al cierre de la app y al reinicio.
4. El worker procesa la outbox **en orden FIFO**, solo las filas del alumno de la sesión. Una operación hija (una serie) nunca se envía antes que su padre (el entrenamiento).
5. Según la respuesta:
   - **2xx:** se marca `SINCRONIZADO` y se borra la fila de la outbox.
   - **Error de red, 5xx, 408, 429, 409 `CONFLICTO_CONCURRENCIA` o 401 tras el refresh fallido:** se reintenta con backoff exponencial. La cola se detiene en esa fila para respetar el orden.
   - **Resto de los 4xx:** se marca `ERROR` y se avisa al usuario. No se reintenta y la cola sigue.
6. Además de la cola, la sincronización se dispara al abrir la app, al recuperar conectividad y periódicamente.
7. Al cerrar sesión se borran los datos locales de usuario, pero no la outbox: lo pendiente se envía cuando ese alumno vuelve a entrar (D-57). Tampoco se borra la marca local del consentimiento (`consentimiento_local`: solo alumnoId y fecha), para que ese alumno no lo vuelva a ver al entrar (D-63).
8. Al **eliminar la cuenta** (RNF-29, D-188) pasa lo contrario: esa cuenta ya no existe, así que se borran también la outbox del alumno, `consentimiento_local` y el entrenamiento en curso, y se cancela WorkManager. Solo ocurre después de que el backend confirma el borrado; sin conexión o con un error no se toca nada local.

### Decisiones
- **Idempotencia:** el UUID del cliente es la clave. Si el backend recibe un id que ya existe, responde OK con el recurso existente y no duplica nada.
- **Conflictos:** lo que registra el alumno solo lo edita él, así que se resuelve con última escritura. Lo que define el coach es de solo lectura para el alumno: el servidor manda y la copia local se reemplaza.
- **Versionado como aliado:** una sesión registrada offline sigue apuntando a la versión de rutina con la que se ejecutó, aunque el coach la haya cambiado mientras tanto.
- **Visibilidad:** un indicador discreto muestra el estado (sincronizado, pendiente o error). La app nunca bloquea al usuario esperando la red.
- **Caché:** los datos del coach se refrescan al abrir la app y cada 24 h. Los datos propios se conservan 90 días.

### Qué se guarda y qué no
- **DataStore:** sesión cifrada con una clave del Android Keystore (tokens y datos del usuario: id, nombre, email, rol y coachId; ver D-21), preferencias y marca de la última sincronización.
- **Nunca se guarda:** la contraseña, el catálogo nutricional completo ni datos de otros alumnos.

## 4. Backend (`backend/`)

### Monolito modular
Dominios: `auth`, `alumno`, `ejercicio`, `rutina`, `entrenamiento`, `alimentacion`, `plan`, `registro`, `progreso` y `engagement`.

Cada dominio tiene la misma estructura:

```
domain/<dominio>/
  controller/   recibe y devuelve DTOs validados (@Valid). Sin lógica.
  dto/          records de request/response
  service/      reglas de negocio + autorización/aislamiento
  repository/   Spring Data JPA
  entity/       entidades JPA (nunca salen por la API)
shared/         seguridad (JWT), manejo global de errores, utilidades
config/         SecurityConfig, OpenAPI, etc.
```

### Convenciones de API
- Prefijo `/api`. Los endpoints del alumno van bajo `/api/alumno/...` **sin id en la URL**: el alumno sale del JWT. Los del coach, bajo `/api/alumnos/{alumnoId}/...`, y el servicio valida que ese alumno sea del coach del token.
- **Recurso ajeno o inexistente → 404**, con el mismo mensaje en los dos casos.
- Los errores van en un formato único (`ApiError`: código, mensaje, detalles de validación) y los genera un `@RestControllerAdvice`.
- **Creación idempotente:** todo lo que el alumno puede crear offline acepta `id` UUID en el request.
- La paginación usa `page`/`size`.
- OpenAPI en `/v3/api-docs` es el **contrato con Android**. Si cambia un endpoint, cambia el contrato en el mismo PR.

### Seguridad
- JWT de vida corta (claims: `sub`, `rol`, `coachId` o `alumnoId`) + refresh token rotativo, persistido y revocable.
- BCrypt con factor ≥ 12. Errores de login genéricos.
- Autorización por rol en `SecurityConfig` **y** verificación de pertenencia en el servicio.
- Las restricciones de salud van en una tabla separada y se leen solo con consentimiento. Las tablas `ConsentimientoUsuario` y `EventoActividad` son de **solo alta**.

### Persistencia
- PostgreSQL. El esquema **solo se cambia con migraciones Flyway** (`V{n}__descripcion.sql`). Una migración ya aplicada nunca se edita.
- `spring.jpa.hibernate.ddl-auto=validate`.

## 5. Modelo de datos (28 entidades, 5 dominios)

- **Usuarios:** `Rol`, `Usuario`, `Coach` (1:1 con Usuario), `Alumno` (1:1 con Usuario, N:1 con Coach), `RestriccionAlumno`, `InvitacionAlumno`, `ConsentimientoUsuario` (solo alta), `CoachAlumno` (auditoría del vínculo).
- **Entrenamiento:** `GrupoMuscular`, `Ejercicio` (catálogo), `Rutina` (contenedor 1:1 con Alumno), `VersionRutina` (la vigente es la que tiene `fecha_fin` en null), `DiaRutina`, `EjercicioRutina`, `EntrenamientoRealizado` (apunta a la **versión**), `SerieRealizada` (peso, repeticiones, RIR 0 a 5 opcional).
- **Alimentación:** `FuenteAlimento`, `Alimento` (código de barras único opcional, búsqueda full-text), `PorcionAlimento` (macros acá, exactamente una base), `PlanAlimentacion` (contenedor), `VersionPlan`, `DiaPlan` (día de la semana, totales precalculados), `ComidaPlanificada`, `AlimentoPlanificadoComida`, `RegistroComida` (única por comida y fecha; macros null en LIBRE), `AlimentoConsumido`, `RegistroLibreComida`.
- **Progreso:** `RegistroPeso` (uno por día), `FotoProgreso` (metadatos; el archivo va al storage).
- **Engagement:** `EventoActividad` (solo alta), `RachaCumplimiento`, `AlertaInactividad` (única por alumno, tipo y semana), `ResumenSemanal`.

Reglas estructurales:
- Todo cuelga del alumno y el alumno cuelga de un coach, así que el aislamiento se valida con una sola comparación.
- El contenedor y la versión están separados.
- Lo ejecutado apunta a la versión.
- Los macros viven solo en `PorcionAlimento`.
