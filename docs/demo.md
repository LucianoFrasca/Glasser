# Datos de la demo

Pasos para dejar el backend con un coach, un alumno, una rutina y un plan de alimentación usando solo la API. Se puede hacer desde Swagger UI (`http://localhost:8080/swagger-ui/index.html`) o con `curl`.

Verificado el 2026-11-23 contra una base vacía con las migraciones V1 a V14. Los ids, los tokens y las contraseñas de este documento son placeholders: reemplazalos por los de tu corrida.

## Antes de empezar

1. Levantá la base y el backend como dice el [README](../README.md#1-backend):

   ```bash
   cd backend
   docker compose up -d                    # PostgreSQL local
   export JWT_SECRET="$(openssl rand -base64 48)"
   ./mvnw spring-boot:run                  # PowerShell: .\mvnw.cmd spring-boot:run
   ```

   Cuando en el log aparece `Started GlasserApplication`, el backend ya responde en `http://localhost:8080`.
2. Si ya tenés un PostgreSQL local en el puerto 5432, el compose no puede usar ese puerto: cambialo con `DB_PORT` (por ejemplo `5433`) tanto para `docker compose up -d` como para `./mvnw spring-boot:run` (PowerShell: `$env:DB_PORT = "5433"`).
3. Si ya levantaste este compose antes, la base conserva los datos de esa corrida (el volumen de Docker no se borra al apagar el contenedor), así que no arranca vacía. Si querés empezar con una base vacía, hacé primero "Empezar de cero" (al final de este documento), que borra esos datos.
4. Con `curl`, mandá siempre la cabecera `Content-Type: application/json` y el cuerpo desde un archivo UTF-8 con `--data-binary @archivo.json`:

   ```bash
   # Rutas públicas (pasos 1, 2 y 7)
   curl -X POST http://localhost:8080/api/auth/login \
     -H "Content-Type: application/json" \
     --data-binary @login.json

   # Rutas protegidas (el resto)
   curl -X POST http://localhost:8080/api/alumnos \
     -H "Authorization: Bearer <TOKEN_COACH>" \
     -H "Content-Type: application/json" \
     --data-binary @alumno.json
   ```

   Sin la cabecera `Content-Type`, el backend responde `500 ERROR_INTERNO`. Con `-d` en la línea de comandos de Windows, un nombre con tilde ("Lucía") llega mal codificado y responde `400 JSON_INVALIDO`: por eso el cuerpo va en un archivo.
5. Los endpoints protegidos llevan `Authorization: Bearer <accessToken>`. El token dura 15 minutos (`expiraEnSegundos: 900`): si vence, volvé a hacer login.

Variables que usan los pasos:

| Placeholder | De dónde sale |
|---|---|
| `<PASSWORD_COACH>` | La elegís vos al registrar al coach (entre 8 y 72 caracteres). |
| `<TOKEN_COACH>` | `accessToken` del login del coach. |
| `<ALUMNO_ID>` | `id` de la respuesta del alta del alumno (paso 3). |
| `<PASSWORD_PROVISORIA>` | `passwordProvisoria` de la respuesta del alta. Se muestra una sola vez. |
| `<TOKEN_ALUMNO>` | `accessToken` del login del alumno. |

## 1. Registrar un coach

`POST /api/auth/registro-coach` (público)

```json
{
  "nombre": "Lucía Fernández",
  "email": "coach.demo@ejemplo.com",
  "password": "<PASSWORD_COACH>"
}
```

Respuesta esperada: `201` con `accessToken`, `refreshToken`, `tipo: "Bearer"`, `expiraEnSegundos: 900` y `usuario` con `rol: "COACH"`, `coachId` y `alumnoId: null`. Un email repetido responde `409 EMAIL_EN_USO`. El registro tiene rate limiting (5 por minuto por IP).

## 2. Hacer login con el coach

`POST /api/auth/login` (público)

```json
{
  "email": "coach.demo@ejemplo.com",
  "password": "<PASSWORD_COACH>"
}
```

Respuesta esperada: `200` con la misma forma que el registro. Guardá el `accessToken` como `<TOKEN_COACH>`. Con `GET /api/me` se comprueba el rol. Credenciales incorrectas responden `401 CREDENCIALES_INVALIDAS`.

## 3. Dar de alta e invitar a un alumno

`POST /api/alumnos` (rol COACH)

```json
{
  "nombre": "Juan Pérez",
  "email": "alumno.demo@ejemplo.com",
  "restriccionesSalud": "Hernia de disco L4-L5"
}
```

`restriccionesSalud` es opcional.

Respuesta esperada: `201`.

```json
{
  "id": "<ALUMNO_ID>",
  "nombre": "Juan Pérez",
  "email": "alumno.demo@ejemplo.com",
  "estado": "INVITADO",
  "passwordProvisoria": "<PASSWORD_PROVISORIA>"
}
```

La invitación no manda un email: el coach le pasa al alumno la contraseña provisoria (D-24). Se muestra una única vez en esta respuesta. El backend no tiene un endpoint para cambiarla.

## 4. Cargar los alimentos del plan

El catálogo de alimentos arranca **vacío**: las migraciones cargan 40 ejercicios, pero ningún alimento. Para armar un plan hay que crear antes los alimentos que lleva (o buscarlos en Open Food Facts por código de barras, que necesita internet).

`POST /api/alimentos` (rol COACH). Cada alimento es privado de quien lo crea.

```json
{
  "nombre": "Pechuga de pollo grillada",
  "marca": null,
  "codigoBarras": null,
  "porcion": {
    "descripcion": "1 filet (150 g)",
    "gramos": 150,
    "kcal": 248,
    "proteinas": 46.5,
    "carbohidratos": 0,
    "grasas": 5.4
  }
}
```

Los macros son los de la porción entera, no por 100 g. Repetí el paso con un segundo alimento, por ejemplo "Arroz integral cocido", porción "1 taza (180 g)", 216 kcal, 5 g de proteínas, 44,8 g de carbohidratos y 1,8 g de grasas.

Respuesta esperada: `201` con `fuente: "MANUAL"` y una lista `porciones` con el `id` de la porción. De cada alimento anotá su `id` y el `id` de su porción, con estos nombres (los usa el paso 6):

| Alimento | Su `id` | El `id` de su porción |
|---|---|---|
| Pechuga de pollo grillada | `<ALIMENTO_ID_POLLO>` | `<PORCION_ID_POLLO>` |
| Arroz integral cocido | `<ALIMENTO_ID_ARROZ>` | `<PORCION_ID_ARROZ>` |

## 5. Crear la rutina

Los ejercicios salen del catálogo cargado por la migración V4. Buscá cada id con `GET /api/ejercicios?q=<texto>` (paginado; también `grupoMuscularId`, `page` y `size`). La búsqueda devuelve todos los ejercicios cuyo nombre contiene el texto, así que **elegí el resultado por el nombre exacto**:

| Búsqueda | Resultados | Elegí | Anotalo como |
|---|---|---|---|
| `q=press` | 4 | "Press de banca plano con barra" | `<ID_PRESS_DE_BANCA>` |
| `q=remo` | 3 | "Remo a un brazo con mancuerna" | `<ID_REMO_A_UN_BRAZO>` |
| `q=sentadilla` | 1 | "Sentadilla libre con barra" | `<ID_SENTADILLA>` |

`PUT /api/alumnos/<ALUMNO_ID>/rutina` (rol COACH)

```json
{
  "dias": [
    {
      "nombre": "Día 1 - Pecho y espalda",
      "ejercicios": [
        {
          "ejercicioId": "<ID_PRESS_DE_BANCA>",
          "series": 4,
          "repeticionesMin": 8,
          "repeticionesMax": 12,
          "descansoSegundos": 90,
          "cargaSugeridaKg": 40,
          "pideRir": true,
          "nota": "Pausa de un segundo abajo"
        },
        {
          "ejercicioId": "<ID_REMO_A_UN_BRAZO>",
          "series": 3,
          "repeticionesMin": 10,
          "repeticionesMax": 12,
          "descansoSegundos": 60,
          "cargaSugeridaKg": null,
          "pideRir": false,
          "nota": null
        }
      ]
    },
    {
      "nombre": "Día 2 - Piernas",
      "ejercicios": [
        {
          "ejercicioId": "<ID_SENTADILLA>",
          "series": 4,
          "repeticionesMin": 6,
          "repeticionesMax": 8,
          "descansoSegundos": 120,
          "cargaSugeridaKg": 60,
          "pideRir": true,
          "nota": null
        }
      ]
    }
  ]
}
```

Respuesta esperada: `200` con `version: 1`, `fechaInicio` y los días con los ejercicios (cada uno con su `id` estable dentro de la versión). Un segundo `PUT` crea la versión 2 y deja cerrada la 1 (D-38).

## 6. Crear el plan de alimentación

`PUT /api/alumnos/<ALUMNO_ID>/plan-alimentacion` (rol COACH)

```json
{
  "dias": [
    {
      "diaSemana": "LUNES",
      "comidas": [
        {
          "nombre": "Almuerzo",
          "alimentos": [
            { "alimentoId": "<ALIMENTO_ID_POLLO>", "porcionId": "<PORCION_ID_POLLO>", "cantidad": 1 },
            { "alimentoId": "<ALIMENTO_ID_ARROZ>", "porcionId": "<PORCION_ID_ARROZ>", "cantidad": 1.5 }
          ]
        }
      ]
    },
    { "diaSemana": "MARTES", "comidas": [] }
  ]
}
```

Un día con `comidas: []` queda como descanso. Tiene que haber al menos un día con al menos una comida.

Respuesta esperada: `200` con `version: 1` y, por día, `totales` calculados como cantidad por macros de la porción. Con los datos de este ejemplo, el lunes da 572 kcal (248 + 1,5 × 216), 54 g de proteínas, 67,2 g de carbohidratos y 8,1 g de grasas.

## 7. Hacer login con el alumno

`POST /api/auth/login` (público)

```json
{
  "email": "alumno.demo@ejemplo.com",
  "password": "<PASSWORD_PROVISORIA>"
}
```

Respuesta esperada: `200` con `usuario.rol: "ALUMNO"`, `coachId: null` y el `alumnoId`. Guardá el `accessToken` como `<TOKEN_ALUMNO>`.

## 8. Aceptar el consentimiento

`POST /api/alumno/consentimiento` (rol ALUMNO)

```json
{ "acepto": true }
```

Respuesta esperada: `200` con el alumno en `estado: "ACTIVO"` y `consentimientoEn`. En la app, el destino que sigue al login del alumno es la pantalla de Consentimiento (`GlasserNavHost.kt:129`, `Rol.ALUMNO -> Consentimiento`). Cuando el alumno acepta, el consentimiento habilita que su coach vea las restricciones de salud (D-25).

## 9. Comprobar lo asignado, como alumno

Con `<TOKEN_ALUMNO>`:

| Llamada | Respuesta esperada |
|---|---|
| `GET /api/alumno/rutina` | `200` con la versión 1 de la rutina |
| `GET /api/alumno/plan-alimentacion` | `200` con la versión 1 del plan |

En la corrida de verificación, la rutina se pudo leer antes de aceptar el consentimiento (el plan se leyó después de aceptarlo).

## Comprobaciones de aislamiento

Útiles si en la demo te preguntan por la seguridad de los datos.

Para las dos últimas filas hace falta un segundo coach: repetí el paso 1 con otro email (por ejemplo `otro.coach@ejemplo.com`) y el paso 2 con ese email. Su `accessToken` es `<TOKEN_OTRO_COACH>`.

| Quién | Llamada | Respuesta |
|---|---|---|
| Sin token | `GET /api/alumnos` | `401` |
| Alumno (`<TOKEN_ALUMNO>`) | `GET /api/alumnos/<ALUMNO_ID>/rutina` (ruta de coach) | `403` |
| Otro coach (`<TOKEN_OTRO_COACH>`) | `GET /api/alumnos/<ALUMNO_ID>/rutina` | `404 NO_ENCONTRADO` |
| Otro coach (`<TOKEN_OTRO_COACH>`) | `GET /api/alumnos/<ALUMNO_ID>` | `404 NO_ENCONTRADO` |

## Empezar de cero

Para repetir la demo con una base vacía, parar el backend (Ctrl+C) y borrar el volumen de la base, desde `backend/`:

```bash
docker compose down -v
```

`-v` borra el contenedor y el volumen de la base y con él **todos los datos** del compose, incluido lo que hayas cargado antes. No lo uses si tenés datos que quieras conservar. Después volvé al paso 1 de "Antes de empezar".
