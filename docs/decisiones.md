# Glasser — Decisiones

Registro de las decisiones técnicas y de producto que no están en la preentrega o que la corrigen. Una decisión **abierta** no se implementa hasta que el equipo la cierra.

Formato: `D-NN — Título` · Estado · Decisión o propuesta · Motivo.

## Abiertas

**D-01 — Chat coach↔alumno**
- Estado: ABIERTA.
- Problema: la preentrega lo describe como funcionalidad (§5.1 y §5.2) y a la vez lo deja fuera de alcance (§8.2).
- Propuesta: dejarlo **fuera del MVP** y corregir §5 en la entrega final.
- Motivo: requiere tiempo real, moderación y notificaciones; §8.2 ya lo justifica.

**D-02 — Fuente USDA**
- Estado: ABIERTA.
- Problema: §5.2 nombra USDA, pero §8.1 y §15.3 solo nombran Open Food Facts y curaduría editorial.
- Propuesta: el MVP usa Open Food Facts + curaduría y se saca USDA de §5.2.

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
- Pendientes: HTTPS obligatorio en el despliegue (el backend no termina TLS; lo hace el proxy o la plataforma); logout (revocar el refresh token de la sesión actual); recuperación de contraseña; rate limiting en `/api/auth/**`, incluido `registro-coach` (hoy un atacante puede probar contraseñas sin límite).
- Riesgo aceptado: `POST /api/auth/registro-coach` responde `409 EMAIL_EN_USO` para un email ya registrado y no calcula BCrypt en ese camino, así que es más rápido que un `201`. Sin rate limiting, eso permite armar una lista de coaches registrados probando emails. No hay forma de evitarlo sin enviar un email de confirmación en todos los casos (fuera del MVP). Lo acota el rate limiting pendiente.
- Propuesta: logout y rate limiting antes de la parte 16 (revisión de seguridad), cubriendo explícitamente `registro-coach` y `login`; recuperación de contraseña cuando se defina el envío de emails.

## Cerradas

**D-17 — Librería JWT y claims**
- Estado: CERRADA (2026-10-19).
- Decisión: `spring-boot-starter-security` y `spring-boot-starter-security-oauth2-resource-server` (Nimbus JOSE, nombre verificado para Boot 4.1.1 en Maven Central). El access token es un JWT HS256 firmado con `JWT_SECRET` (mínimo 32 caracteres, sin default: sin secreto la app no arranca) y lleva `sub` (id del usuario), `rol`, `coachId` (solo si es coach), `iat` y `exp`. El claim `alumnoId` se agrega en la parte 6. El rol sale del claim `rol` como authority `ROLE_<rol>`.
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
