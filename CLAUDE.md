# Glasser

App donde el **coach** arma el plan (rutinas y alimentación) y el **alumno** lo ejecuta y registra, incluso sin conexión. TPO de Desarrollo de Aplicaciones 1 (UADE), pensado como producto real.

Contexto (leé solo la sección que necesites, no todo de entrada):
- Producto, requisitos RF/RNF y terminología: [docs/producto.md](docs/producto.md)
- Arquitectura de la app y del backend, offline first y sincronización: [docs/arquitectura.md](docs/arquitectura.md)
- Estado del proyecto y parte en curso: [docs/ESTADO.md](docs/ESTADO.md)
- Decisiones tomadas y abiertas: [docs/decisiones.md](docs/decisiones.md)

## Estructura del repo

```
android/   App Android (Kotlin + Jetpack Compose)
backend/   API REST (Java 21 + Spring Boot), escrita desde cero para este proyecto
docs/      Documentación viva del proyecto
```

## Forma de trabajo: por partes y con calidad de entrega

Es un proyecto que evalúa la cátedra, así que todo lo que entra al repo tiene que poder defenderse.

- **Avanzamos por partes chicas.** Cada parte es una porción vertical que compila, tiene tests y se puede revisar en un PR. No se adelanta código de partes futuras.
- **Nada de relleno:** sin código muerto, stubs que simulan funcionalidad, TODOs vacíos, dependencias sin usar ni archivos generados "por las dudas".
- **Antes de escribir código se muestra el plan** de la parte (archivos a crear o tocar y por qué) y se espera el OK.
- Cada decisión técnica que no esté en la preentrega se registra en [docs/decisiones.md](docs/decisiones.md).
- Al cerrar una parte, se actualiza [docs/ESTADO.md](docs/ESTADO.md).

## Stack

- **Android:** Kotlin, Jetpack Compose + Material 3, Navigation Compose, ViewModel + StateFlow, Corrutinas + Flow, Room, DataStore, Retrofit + OkHttp + kotlinx.serialization, WorkManager, Hilt, CameraX + ML Kit Barcode, Coil. Tests con JUnit + MockK + Turbine y Compose UI Test. Gradle Kotlin DSL + version catalog. minSdk 26.
- **Backend:** Java 21, Spring Boot, Spring Security + JWT, Spring Data JPA, PostgreSQL, Flyway, Maven (wrapper), OpenAPI/Swagger, JUnit 5 + Mockito, Docker.

## Reglas que no se negocian

1. **La UI lee siempre de Room**, nunca directo de la red. La red actualiza Room y Room notifica a la UI.
2. **Todo lo que registra el alumno funciona sin conexión:** se escribe en Room y en la cola de salida (outbox) dentro de la misma transacción, y WorkManager sincroniza. Cada registro lleva un UUID generado en el dispositivo, que el backend usa como clave de idempotencia.
3. **Aislamiento de datos:** un coach solo ve a sus alumnos y un alumno solo sus propios datos. Lo valida el backend en la capa de servicio con los ids del JWT, nunca con un id que mande el cliente. Un recurso ajeno responde 404.
4. **Versionado:** editar una rutina o un plan nunca modifica el pasado. Lo ejecutado apunta a la versión.
5. **Macros:** se guardan solo en la porción del alimento y en el resto se calculan como `cantidad × macros de la porción`. En una comida LIBRE los macros son `null`, no `0`.
6. **Capas:** Android `ui → domain (Kotlin puro) ← data`; backend `controller (DTO) → service (reglas + autorización) → repository → entity`. Nunca se exponen entidades en la API. El código se organiza por funcionalidad o dominio.
7. **Textos** en español rioplatense con voseo ("Registrá", "Empezá"). Prohibido usar "dieta", "tratamiento" y "prescripción".
8. **Accesibilidad:** áreas táctiles ≥ 48 dp y contraste WCAG AA. Registrar una serie lleva como máximo 3 toques; "comí lo asignado", 1.
9. Nunca se loguean tokens, contraseñas ni datos de salud.

## Comandos

```bash
# Android (desde android/; en PowerShell: .\gradlew.bat ...)
./gradlew assembleDebug
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew connectedDebugAndroidTest   # con emulador abierto

# Backend (desde backend/; en PowerShell: .\mvnw.cmd ...)
./mvnw clean test
```

## Claude: skill y agentes

- Para desarrollar una parte, usá **`/feature <qué querés hacer>`**. Primero corre el agente `diagnostico`, que decide qué agentes hacen falta, en qué orden y con qué instrucciones. Después se aprueba el plan, se ejecuta y se verifica.
- Agentes en `.claude/agents/`:
  - Ruteo: `diagnostico`.
  - Implementación: `backend-spring`, `android-data-sync`, `android-ui` y `test-writer`.
  - Diseño y revisión: `ux-ui` y `security-reviewer`.
- Las tareas chicas (un archivo, un fix evidente) se hacen directo, sin diagnóstico ni agentes: cada agente arranca sin contexto y consume tokens.

## Git

Rama `main` estable. Ramas `feature/...` y `fix/...`, Conventional Commits (`feat:`, `fix:`, `docs:`, `test:`, `refactor:`, `chore:`) y PR revisado por un integrante distinto del autor.
