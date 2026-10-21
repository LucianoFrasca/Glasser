# Glasser — Estado del proyecto

Avanzamos por partes. Cada parte es un PR que compila, tiene tests y se puede defender. Al cerrar una parte se marca acá, con fecha y una línea de qué quedó hecho.

Leyenda: ⬜ pendiente · 🔄 en curso · ✅ terminada

## Plan de partes

| # | Parte | Área | Estado |
|---|---|---|---|
| 1 | Configuración de Claude (skill, agentes) y documentación de contexto | docs | ✅ |
| 2 | Esqueleto del backend: Spring Boot + PostgreSQL (docker compose) + Flyway + manejo de errores + OpenAPI, compilando y con test de contexto | backend | ✅ |
| 3 | Esqueleto Android: proyecto, version catalog, Hilt, sistema de diseño (tema oscuro violeta + lima según el Figma, tipografía Inter, componentes base) | android | ✅ |
| 4 | Auth backend: registro de coach, login, refresh rotativo, `/me`, roles, BCrypt, JWT | backend | ✅ |
| 5 | Auth Android: login, sesión cifrada, interceptor + refresh, navegación por rol | android | ✅ |
| 6 | Alumnos: alta e invitación, consentimiento, restricciones de salud (backend + pantallas del coach) | full | ✅ |
| 7 | Catálogo de ejercicios + rutinas versionadas (backend). Se parte en 7a (catálogo) y 7b (rutinas, espera la tabla `alumno` de la parte 6) | backend | 🔄 |
| 8 | Constructor de rutinas del coach (Android) | android | ⬜ |
| 9 | Entrenamientos con creación idempotente (backend) | backend | ⬜ |
| 10 | **Recorrido crítico offline:** Hoy → Entrenar → Sesión → Serie → Cronómetro → Resumen, con Room + outbox + WorkManager | android | ⬜ |
| 11 | Base nutricional + Open Food Facts + plan de alimentación versionado (backend) | backend | ⬜ |
| 12 | Nutrición Android: plan del día, 4 modalidades, búsqueda, escaneo, comparativa de macros | android | ⬜ |
| 13 | Progreso: peso corporal y fotos (subida diferida) | full | ⬜ |
| 14 | Constructor de plan de alimentación del coach | android | ⬜ |
| 15 | Engagement: eventos, racha, alertas, resumen semanal, tablero del coach, notificaciones | full | ⬜ |
| 16 | Cierre: revisión de seguridad, accesibilidad, rendimiento, pruebas instrumentadas, release | full | ⬜ |

El orden puede cambiar, pero respetando una regla: **el backend de una funcionalidad va antes que su pantalla**, porque Android consume el contrato OpenAPI.

## Registro

- 2026-10-07 — Parte 1 en curso: `CLAUDE.md`, `docs/` y `.claude/` (agentes y skill `/feature`). Se agrega el agente `diagnostico`, que decide qué agentes llamar en cada pedido.
- 2026-10-14 — Parte 1 terminada. Se cierra D-11: paquetes `com.glasser.*`.
- 2026-10-19 — Parte 2 terminada. Backend con Spring Boot 4.1.1 + PostgreSQL por docker compose + Flyway (migración `v1 - base`) + OpenAPI. Verificado: la app arranca contra la base y `clean test` pasa. Decisiones: D-12, D-13 y D-14.
- 2026-10-19 — Parte 3 terminada. Proyecto Android en `android/` (AGP 9.4.1, Kotlin 2.4.21, Compose BOM 2026.09.00, Hilt, compileSdk 37 / targetSdk 36) con sistema de diseño según el Figma: tema oscuro único, Inter empaquetada, 13 componentes base y galería en `MainActivity`. Spec en `docs/diseno/sistema-de-diseno.md`. Verificado: `assembleDebug`, `testDebugUnitTest` (7 tests, incluye contraste AA), `lintDebug` y `assembleDebugAndroidTest` pasan; los tests instrumentados solo se compilaron (sin emulador). Decisiones: D-04 (cerrada), D-15 y D-16.
- 2026-10-19 — Parte 4 terminada. Auth backend en `com.glasser.domain.auth`: registro de coach, login, refresh rotativo con detección de reuso, `GET /api/me`, JWT HS256 de 15 min, BCrypt 12 y migración `V2__auth.sql`. Verificado: `clean test` con 43 tests en verde (Testcontainers). Decisiones: D-17, D-18 y D-19 (cerradas) y D-20 (pendientes: HTTPS, logout, recuperación de contraseña, rate limiting).
- 2026-10-19 — Parte 5 terminada. Auth Android: pantalla de login, sesión en DataStore cifrada con AES-256-GCM y clave del Android Keystore, cliente autenticado con interceptor y refresh single-flight, navegación raíz según la sesión y pantalla post-login provisoria (spec en `docs/diseno/auth.md`). Por la revisión de seguridad se sumó en el backend `POST /api/auth/logout`, que revoca el refresh del dispositivo. La galería del sistema de diseño queda solo en debug (toque largo en el título de Login). Verificado: Android `assembleDebug`, `assembleRelease`, `testDebugUnitTest` (80 tests) y `lintDebug` sin warnings nuevos; backend `clean test` (56 tests). Prueba manual en el emulador contra el backend local: login con un coach creado en Swagger, pantalla post-login y cierre de sesión (cubre también la clave real del Keystore). En un celular físico todavía no se puede probar, porque el build debug apunta a `10.0.2.2`. Decisiones: D-21, D-22 y D-23 (cerradas); D-20 sigue abierta sin el logout.
- 2026-10-20 — Parte 7a terminada (la 7 sigue en curso). Catálogo de ejercicios de solo lectura en `com.glasser.domain.ejercicio`: migración `V4__catalogo_ejercicios.sql` con 8 grupos musculares y 40 ejercicios, `GET /api/grupos-musculares` y `GET /api/ejercicios` con búsqueda sin mayúsculas ni acentos, filtro por grupo y paginación (máximo 50), legibles por COACH y ALUMNO. Se hizo en paralelo con la parte 6: `V3` y D-24 a D-29 quedan reservadas para ella. Verificado: backend `clean test` (79 tests) y revisión de seguridad sin hallazgos altos. Decisiones: D-30, D-31 y D-32. La 7b (rutinas versionadas) espera la tabla `alumno` de la parte 6.
- 2026-10-21 — Parte 6 en curso (solo backend + spec de diseño; el lado Android queda para una próxima vuelta ahora que la parte 5 ya está mergeada). Dominio `alumno` en `com.glasser.domain.alumno`: alta e invitación con contraseña provisoria, listado/detalle/edición, pausa/reactivar/baja con transiciones validadas, consentimiento inmutable (UPDATE condicional a nivel de base) y restricciones de salud en tabla separada (`restriccion_alumno`) no expuestas hasta que hay consentimiento. Dar de baja revoca la sesión del alumno (reutiliza el logout de la parte 5); pausarlo no restringe el acceso. Claim `alumnoId` agregado al JWT (cierra nota de D-17). Spec de pantallas del coach y de consentimiento en `docs/diseno/alumnos.md`. Verificado: `clean test` con 93 tests en verde (Testcontainers), incluidos tests de integración de aislamiento coach↔alumno. Revisión de seguridad (`security-reviewer`): 2 ALTO y 3 MEDIO corregidos; quedan BAJO pendientes de decisión del usuario (DTO de listado sin restricciones, claims derivados por rol, manejo de claim ausente). Decisiones: D-17 (nota cerrada), D-24, D-25 y D-26.
- 2026-10-21 — Parte 6 terminada (Android). Room introducido por primera vez (`GlasserDatabase` v1, `AlumnoEntity`, `ConsentimientoOutboxEntity`), capa de datos de alumnos completa (`AlumnoRepositoryImpl`, `AlumnoApi`, mappers, outbox offline), `UsuarioGuardado.alumnoId`, 5 pantallas del coach y alumno (`ListadoAlumnos`, `AltaAlumno`, `ConfirmacionAlta`, `DetalleAlumno`, `Consentimiento`), 2 componentes nuevos del sistema de diseño (`GlassDestructiveButton`, `GlassDialog`), 6 íconos Lucide, 40 tests unitarios nuevos (29 de UI + 11 de data). `PostLogin` pasa a ser routing hub: COACH → `ListadoAlumnos`, ALUMNO → `Consentimiento` (auto-redirige si ya aceptó). Contraseña provisoria marcada como sensible en portapapeles (API ≥ 33). Verificado: `assembleDebug`, `lintDebug` en verde; 40 tests nuevos en verde; 22 fallos pre-existentes (DataStore/Windows, no introducidos). Revisión de seguridad: sin hallazgos BLOQUEANTE/CRÍTICO/ALTO. Decisiones: D-27, D-28, D-29. Se suman D-33 (portapapeles API < 33), D-34 (Room al logout, abierta hasta la parte 10) y D-35 (contraseña por `ACTION_SEND`, hallazgo MEDIO aceptado).
