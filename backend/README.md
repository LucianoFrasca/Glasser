# Glasser backend

API REST de Glasser. Java 21, Spring Boot 4.1, PostgreSQL, Flyway.

## Requisitos
- Java 21
- Docker (para la base local y para los tests de integración, que usan Testcontainers)

## Levantar la base
```bash
docker compose up -d
```
Usa los valores por defecto de desarrollo. Para cambiarlos, copiá `.env.example` como `.env`.

## Variables de entorno
Spring Boot no lee `.env`: exportá las variables en la terminal antes de correr la app (la lista completa está en `.env.example`).

| Variable | Obligatoria | Default | Para qué |
|---|---|---|---|
| `JWT_SECRET` | Sí | — | Clave HS256 que firma los access tokens. Mínimo 32 caracteres. Si falta, la app no arranca. |
| `JWT_ACCESS_TTL_MINUTES` | No | 15 | Vida del access token. |
| `JWT_REFRESH_TTL_DAYS` | No | 30 | Vida del refresh token. |
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD` | No | valores de `docker-compose.yml` | Conexión a PostgreSQL. |
| `SERVER_PORT` | No | 8080 | Puerto HTTP. |
| `OPEN_FOOD_FACTS_BASE_URL` | No | `https://world.openfoodfacts.org` | Host de Open Food Facts para la búsqueda por código de barras. Tiene que ser `https` (`http` solo para localhost). |
| `OPEN_FOOD_FACTS_TIMEOUT_MS` | No | 3000 | Timeout de conexión y de lectura de esa consulta. |
| `PROGRESO_DIRECTORIO` | No | `./datos/fotos-progreso` | Carpeta de las fotos de progreso (datos de salud). En el despliegue, un volumen persistente. |
| `OPENAPI_ENABLED` | No | `true` | `false` apaga Swagger UI y `/v3/api-docs`. La imagen Docker lo trae en `false`. |
| `RATE_LIMIT_LOGIN_POR_MINUTO` | No | 10 | Intentos de `POST /api/auth/login` por minuto y por IP (las IPv6 cuentan por su prefijo /64). |
| `RATE_LIMIT_LOGIN_POR_CUENTA_POR_MINUTO` | No | 30 | Intentos de login por minuto y por cuenta (email normalizado, guardado como hash), sin importar la IP. |
| `RATE_LIMIT_REGISTRO_COACH_POR_MINUTO` | No | 5 | Pedidos de `POST /api/auth/registro-coach` por minuto y por IP. |
| `RATE_LIMIT_REFRESH_POR_MINUTO` | No | 20 | Pedidos de `POST /api/auth/refresh` por minuto y por IP. |
| `RATE_LIMIT_LOGOUT_POR_MINUTO` | No | 20 | Pedidos de `POST /api/auth/logout` por minuto y por IP. |
| `RATE_LIMIT_ESCRITURAS_POR_MINUTO` | No | 120 | Ritmo sostenido de `POST`, `PUT` y `DELETE` autenticados por usuario. |
| `RATE_LIMIT_ESCRITURAS_RAFAGA` | No | 300 | Escrituras que un usuario puede acumular y mandar de golpe (sincronización de la cola offline). |
| `RATE_LIMIT_CODIGO_BARRAS_POR_MINUTO` | No | 30 | Consultas por código de barras por minuto y por usuario (cada una puede salir a Open Food Facts). |
| `RATE_LIMIT_EXPIRACION_MINUTOS`, `RATE_LIMIT_MAX_CONTADORES` | No | 10 y 100000 | Un contador sin uso se descarta a los N minutos y hay un tope de contadores en memoria. |
| `RATE_LIMIT_PROXIES_DE_CONFIANZA` | **Sí, detrás de un proxy** | vacío | IPs o rangos CIDR (`10.0.0.0/8`, `fd00::/8`) de tus proxies, separados por coma. Solo desde ellas se lee `X-Forwarded-For`; si queda vacío se ignora (si no, la IP se podría falsear). Sin configurarlo detrás de un proxy, todos los clientes comparten la IP del proxy y se bloquean entre sí. Un valor que no sea IP ni CIDR impide arrancar. |
| `PROGRESO_HUERFANOS_ANTIGUEDAD_MINUTOS`, `PROGRESO_HUERFANOS_BARRIDO_MINUTOS` | No | 60 y 360 | Barrido de archivos de fotos sin fila en la base: solo se borran los de más de N minutos; corre un minuto después de arrancar y cada M minutos. |

Al pasar un límite la API responde `429` con `Retry-After` (segundos) y el `ApiError` `DEMASIADOS_PEDIDOS`. Los contadores viven en memoria de cada instancia (D-182).

Para generar un secreto: `openssl rand -base64 48`. Nunca lo commitees. En los tests no hace falta: la suite trae el suyo en `src/test/resources`.

## Imagen Docker
```bash
docker build -t glasser-backend .      # desde backend/; compila con el wrapper, no corre los tests
docker run --rm -p 8080:8080   -e JWT_SECRET="<tu secreto>"   -e DB_HOST=<host> -e DB_NAME=<base> -e DB_USER=<usuario> -e DB_PASSWORD="<clave>"   -v glasser-fotos:/data/fotos-progreso glasser-backend
```
Las imágenes base están fijadas por digest (`FROM imagen:tag@sha256:...`), así un build no cambia si alguien republica el tag. Para actualizarlas: `docker buildx imagetools inspect eclipse-temurin:21-jdk` (y `21-jre`), copiá el `Digest:` del encabezado (el del índice multi-arquitectura) al `FROM` correspondiente de `Dockerfile` y volvé a correr `docker build`. Revisalo cada tanto para recibir parches de seguridad.

La imagen corre con un usuario sin privilegios y no trae secretos: todo llega por variables de entorno. Termina HTTP, no TLS: poné HTTPS en el proxy o la plataforma.

## Correr la app
```bash
export JWT_SECRET="<tu secreto>"       # PowerShell: $env:JWT_SECRET = "<tu secreto>"
./mvnw spring-boot:run                 # PowerShell: .\mvnw.cmd spring-boot:run
```
Flyway aplica las migraciones al arrancar. La app queda en `http://localhost:8080`.

## Tests
```bash
./mvnw clean test             # PowerShell: .\mvnw.cmd clean test
```
Con Docker abierto: los tests de integración levantan su propio PostgreSQL.

## Documentación de la API
- Swagger UI: `http://localhost:8080/swagger-ui/index.html`
- OpenAPI (contrato con Android): `http://localhost:8080/v3/api-docs`

## Autenticación
- `POST /api/auth/registro-coach`, `POST /api/auth/login`, `POST /api/auth/refresh` y `POST /api/auth/logout` son públicos; todo lo demás exige `Authorization: Bearer <accessToken>`.
- El access token dura 15 minutos. El refresh token dura 30 días, sirve una sola vez y cada `refresh` devuelve un par nuevo. Si se reenvía uno ya usado, se revocan todos los del usuario.
- `POST /api/auth/logout` revoca el refresh token enviado (solo la sesión de ese dispositivo) y responde `204` siempre.
- `GET /api/me` devuelve el usuario del token.

## Probar el login desde la app
La base arranca vacía y no hay usuarios de prueba. Los coaches se registran por la API; los alumnos los da de alta un coach desde la app:
1. Con la app corriendo, abrí Swagger UI y ejecutá `POST /api/auth/registro-coach` con `{"nombre": "...", "email": "...", "password": "..."}` (contraseña de 8 a 72 caracteres). Si responde `201`, el usuario quedó creado.
2. Corré la app Android en el **emulador** e iniciá sesión con ese email y contraseña. El build debug apunta a `http://10.0.2.2:8080/`, que es esta PC vista desde el emulador; desde un celular físico esa dirección no llega.
