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

Para generar un secreto: `openssl rand -base64 48`. Nunca lo commitees. En los tests no hace falta: la suite trae el suyo en `src/test/resources`.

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
La base arranca vacía y no hay usuarios de prueba. Por ahora solo se registran coaches (los alumnos llegan en la parte 6):
1. Con la app corriendo, abrí Swagger UI y ejecutá `POST /api/auth/registro-coach` con `{"nombre": "...", "email": "...", "password": "..."}` (contraseña de 8 a 72 caracteres). Si responde `201`, el usuario quedó creado.
2. Corré la app Android en el **emulador** e iniciá sesión con ese email y contraseña. El build debug apunta a `http://10.0.2.2:8080/`, que es esta PC vista desde el emulador; desde un celular físico esa dirección no llega.
