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
- `POST /api/auth/registro-coach`, `POST /api/auth/login` y `POST /api/auth/refresh` son públicos; todo lo demás exige `Authorization: Bearer <accessToken>`.
- El access token dura 15 minutos. El refresh token dura 30 días, sirve una sola vez y cada `refresh` devuelve un par nuevo. Si se reenvía uno ya usado, se revocan todos los del usuario.
- `GET /api/me` devuelve el usuario del token.
