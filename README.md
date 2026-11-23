# Glasser

App donde el **coach** arma el plan (rutinas y alimentación) y el **alumno** lo ejecuta y registra, incluso sin conexión. Trabajo Práctico Obligatorio de Desarrollo de Aplicaciones I (UADE), pensado como producto real.

- Repositorio: <https://github.com/LucianoFrasca/Glasser>
- Estado por partes: [docs/ESTADO.md](docs/ESTADO.md)

## Qué problema resuelve

Un entrenador independiente tiene entre 5 y 30 alumnos y hoy les pasa la rutina y el plan de alimentación por chat o planilla. No ve qué ejecutaron, y el alumno, entre serie y serie, de pie, con una mano y muchas veces sin señal, no puede registrar sin fricción.

Glasser conecta las dos puntas:

- **Alumno:** abre la app, ve lo que le toca hoy y registra cada serie y cada comida en pocos toques, con o sin conexión.
- **Coach:** diseña rutinas y planes, y ve en un tablero quién entrenó, quién registró comidas y a quién conviene mirar.

El detalle de usuarios, contexto de uso y requisitos está en [docs/producto.md](docs/producto.md).

### Por qué es una app móvil y no un sitio web

El alumno la usa en el gimnasio, en ratos de 60 a 180 segundos, con una sola mano y con conectividad pobre o nula. Eso exige guardado local inmediato de cada serie (Room y cola de salida), cronómetro de descanso con vibración y pantalla encendida, y cámara para escanear códigos de barras y sacar fotos de progreso. Nada de eso se resuelve bien en un sitio web.

## Funcionalidades implementadas

**Alumno**
- **Hoy:** rutina del día, racha y estado de sincronización.
- **Entrenar:** sesión ligada a la versión vigente de la rutina, registro de peso, repeticiones y RIR (como máximo 3 toques por serie), cronómetro de descanso con vibración y sonido, reemplazo o suma de ejercicios y resumen final.
- **Nutrición:** plan del día, registro de comidas en 4 modalidades (plan completo, editado, reemplazado y libre), búsqueda de alimentos, escaneo de código de barras con carga manual como alternativa y comparativa de macros.
- **Progreso:** peso corporal y fotos, con subida diferida cuando vuelve la red.
- **Consentimiento** previo a guardar datos de salud.
- **Perfil:** exportar mis datos (JSON), eliminar mi cuenta con todos sus datos y cerrar sesión (RNF-29).

**Coach**
- **Tablero y alertas:** adherencia, racha y última actividad de cada alumno, con tres tipos de alerta (sin actividad, sin entrenar y racha cortada). Cada tipo se distingue por texto e ícono propios, para no leer la falta de registros como incumplimiento.
- **Alumnos:** alta, invitación, pausa, baja y restricciones de salud.
- **Rutinas y planes de alimentación:** versionados. Editar uno nunca modifica el pasado.

### Requisitos funcionales

| RF | Qué es | Estado |
|---|---|---|
| RF-01 | Sesión de entrenamiento del alumno, con registro offline | Cumplido |
| RF-02 | Crear y versionar una rutina (coach) | Cumplido |
| RF-03 | Registro de comidas y macros (alumno) | Cumplido |
| RF-04 | Tablero y alertas del coach | Parcial: no hay notificación push (ver limitaciones) |

Los criterios de aceptación de cada uno están en [docs/producto.md](docs/producto.md).

## Arquitectura

```
Android (Compose · ViewModel · Room · WorkManager)
        │  HTTPS · JSON · JWT
        ▼
Backend Spring Boot (monolito modular) ──► Open Food Facts (solo el backend la consulta)
        │
        ▼
PostgreSQL  +  almacenamiento de archivos (fotos de progreso)
```

- **Android:** MVVM con `ui → domain (Kotlin puro) ← data`, organizado por funcionalidad. **La UI lee siempre de Room**, nunca directo de la red. La red actualiza Room y Room notifica a la UI.
- **Offline first:** cada registro del alumno se escribe en Room y en la cola de salida (outbox) dentro de la misma transacción. WorkManager la sincroniza en orden y con reintentos exponenciales. Cada registro lleva un UUID generado en el dispositivo, que el backend usa como clave de idempotencia, así que reintentar nunca duplica.
- **Backend:** `controller (DTO) → service (reglas + autorización) → repository → entity`. Nunca se exponen entidades. El aislamiento coach↔alumno se valida en el servicio con los ids del JWT, y un recurso ajeno responde 404.
- **Versionado:** lo ejecutado apunta a la versión de la rutina o del plan con la que se hizo.
- **Macros:** se guardan en la porción del alimento y el resto se calcula. En una comida libre los macros son `null`, no `0`.

Detalle completo, incluido el modelo de datos de 32 entidades: [docs/arquitectura.md](docs/arquitectura.md).

## Tecnologías y por qué

| Tecnología | Para qué |
|---|---|
| Kotlin, Jetpack Compose y Material 3 | UI declarativa con tema oscuro propio y accesibilidad |
| Navigation Compose, ViewModel y StateFlow | Navegación y estado unidireccional |
| Corrutinas y Flow | Asincronía y observación de Room |
| Room | Fuente única de verdad local y cola de salida |
| WorkManager | Sincronización que sobrevive al cierre de la app |
| Retrofit, OkHttp y kotlinx.serialization | Cliente de la API, con refresh de token |
| DataStore | Sesión cifrada con el Android Keystore y preferencias |
| Hilt | Inyección de dependencias |
| CameraX y ML Kit Barcode | Escaneo de códigos de barras de alimentos |
| Java 21 y Spring Boot 4.1 | API REST |
| Spring Security y JWT | Autenticación con access token corto y refresh rotativo |
| Spring Data JPA, PostgreSQL y Flyway | Persistencia y migraciones |
| Docker y Testcontainers | Despliegue y tests de integración contra una base real |

La justificación de cada decisión, y las que se tomaron después de la preentrega, están en [docs/decisiones.md](docs/decisiones.md).

## Decisiones relevantes

| ID | Decisión | Motivo |
|---|---|---|
| D-10 y D-55 | Offline first: lo que registra el alumno se guarda en Room y en una cola de salida (outbox), y cada registro lleva un UUID generado en el dispositivo que el backend usa como clave de idempotencia | Lo exigen el RNF-07 y la §14.4 de la preentrega |
| D-38 y D-71 | Las rutinas y los planes de alimentación se versionan: cada guardado crea una versión nueva completa y la anterior queda cerrada, sin modificarse | Copiar la versión completa cuesta poco y deja cada versión autocontenida, y sin cascada el histórico no se pierde por un borrado accidental (D-38); los planes copian ese esquema para tener una sola forma de versionar (D-71) |
| D-186 | El aviso "Sin conexión" de Hoy sigue la red en vivo con `ConnectivityManager`; el resto de las pantallas lo revisa al abrirse | Con la red de vuelta el aviso seguía hasta reabrir la app, aunque los registros ya se hubieran enviado |
| D-188 | Eliminar la cuenta borra todo lo del alumno con una función SQL (`SECURITY DEFINER`) que deshabilita solo los triggers de inmutabilidad, sin tocar las migraciones anteriores | Resuelve cómo borrar históricos inmutables (D-38, D-156) y el alumno siempre puede exportar y borrar lo suyo (RNF-29) |

## Cómo ejecutarla

### Requisitos
- JDK 21 para el backend y Android Studio con un SDK que incluya la plataforma API 37 para la app.
- Docker, para la base local y para los tests de integración del backend.

### 1. Backend
```bash
cd backend
docker compose up -d                    # PostgreSQL local
export JWT_SECRET="$(openssl rand -base64 48)"
./mvnw spring-boot:run                  # PowerShell: .\mvnw.cmd spring-boot:run
```
Queda en `http://localhost:8080`; Swagger UI en `/swagger-ui/index.html`. Todas las variables de entorno están en [backend/README.md](backend/README.md).

La base arranca vacía. Para entrar a la app, registrá un coach con `POST /api/auth/registro-coach` desde Swagger UI.

### 2. App Android
Abrí la carpeta `android/` en Android Studio y corré el build `debug` en un **emulador**: apunta a `http://10.0.2.2:8080/`, que es la PC vista desde el emulador. Desde un celular físico esa dirección no llega.

Por consola, desde `android/`:
```bash
./gradlew assembleDebug                 # PowerShell: .\gradlew.bat assembleDebug
```
Si Gradle no encuentra el SDK, definí `ANDROID_HOME` o creá `android/local.properties` con `sdk.dir=<ruta al SDK>`. El build `release` exige pasar la URL HTTPS del backend con `-Pglasser.apiBaseUrl.release=https://...` (D-22).

### 3. Tests
```bash
cd backend && ./mvnw clean test                       # necesita Docker abierto
cd android && ./gradlew testDebugUnitTest lintDebug   # unitarios y lint
cd android && ./gradlew connectedDebugAndroidTest     # con emulador abierto
```

## Calidad y seguridad

- Tests unitarios en Android con JUnit, MockK y Turbine, tests de UI con Compose UI Test y tests de servicios e integración en el backend con JUnit 5, Mockito y Testcontainers.
- Revisiones de seguridad por parte, y rate limiting en login, refresh y escrituras (D-182 y D-185).
- Nunca se loguean tokens, contraseñas ni datos de salud.
- Accesibilidad: las áreas táctiles de al menos 48 dp y el escalado de fuente al 200 % están verificados con tests de Compose, y el contraste WCAG AA con un test unitario sobre los colores del tema. La compatibilidad con TalkBack es un criterio de diseño, sin probar en dispositivo (D-151 a D-155).
- Textos en español rioplatense con voseo.

## Limitaciones conocidas

Están registradas y justificadas en [docs/decisiones.md](docs/decisiones.md). Las dejamos a la vista:

- **Sin notificaciones push (D-05).** RF-04 pide avisar al coach cuando aparece una alerta nueva. Hoy la alerta se ve al abrir el tablero. Un push requiere un servicio externo (por ejemplo FCM) que no estaba en la preentrega.
- **Eliminación de cuenta sin reautenticación y exportación sin tope de memoria (RNF-29, D-188).** La V14 y los endpoints de exportar y eliminar los datos están verificados con tests de integración contra PostgreSQL. Eliminar la cuenta no pide la contraseña (alcanza una confirmación en pantalla) y la exportación se arma completa en memoria, sin un límite por usuario.
- **Sin emuladores x86 en release (D-187).** El APK de release lleva solo arm64 y armeabi-v7a para cumplir RNF-22 (13,4 MB); los emuladores x86 usan el build debug.
- **Rendimiento sin medir.** No hay macrobenchmark: el arranque en frío (RNF-01) no está medido.
- **Aviso de red en vivo solo en Hoy (D-186).** Entrenar, Progreso y el coach revisan la conectividad al abrir la pantalla.
- **Rate limiting en memoria (D-182).** Los contadores viven en cada instancia del backend.
- **Despliegue pendiente.** Falta configurar un rol de base de datos sin `TRUNCATE` y sin ser dueño de las tablas (D-185).
- **Fotos en disco local.** Las fotos de progreso se guardan en el sistema de archivos del backend, que en el despliegue tiene que ser un volumen persistente.

## Documentación

| Documento | Contenido |
|---|---|
| [docs/producto.md](docs/producto.md) | Usuarios, alcance, requisitos funcionales y no funcionales |
| [docs/arquitectura.md](docs/arquitectura.md) | Capas, offline first, backend y modelo de datos |
| [docs/decisiones.md](docs/decisiones.md) | Decisiones técnicas con su justificación |
| [docs/diseno/](docs/diseno) | Especificación de UX y accesibilidad de cada pantalla |
| [docs/ESTADO.md](docs/ESTADO.md) | Avance por partes |

El diseño en Figma, los diagramas de flujo de pantallas y de infraestructura y los datos de la preentrega están en el documento de preentrega entregado a la cátedra, que no vive en este repositorio.

## Equipo

| Integrante | Rol principal |
|---|---|
| Matías Amistadi | Backend y arquitectura: API, modelo de datos, JWT, migraciones, despliegue y contrato OpenAPI |
| Manuel Oliver | Android, datos y sincronización: Room, Retrofit, repositorios, outbox, WorkManager y tests de dominio y datos |
| Luciano Frasca | Android, UI y UX: Compose, sistema de diseño, navegación, ViewModels, cámara y tests instrumentados |

**Forma de trabajo:** `main` estable, ramas `feature/...` y `fix/...`, commits con Conventional Commits y todo cambio entra por pull request. El desarrollo avanza por partes chicas que compilan, tienen tests y se pueden revisar.
