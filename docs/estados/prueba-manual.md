# Prueba manual de los estados de UI

Recorrido en el emulador de los estados relevados en [README.md](README.md), para comprobar que lo que se ve coincide con lo que dice el código.

- **Fecha:** 2026-11-23.
- **Build:** `debug` de `main` (`c472b4e`).
- **Emulador:** AVD `Medium_Phone` (API 36), arrancado en frío.
- **Backend:** local, con PostgreSQL de `docker compose`.
- **Datos:** solo cuentas ficticias creadas por la API para esta prueba (`@ejemplo.com`), con la rutina y el plan de `docs/demo.md`:
  - un coach con un alumno con rutina y plan;
  - un alumno sin nada asignado (al final se eliminó su cuenta);
  - un coach sin alumnos.
- **Cómo se provocó cada estado:** modo avión (`adb shell cmd connectivity airplane-mode enable`), backend detenido con la red encendida, base de datos detenida con el backend encendido y cuentas sin datos.
- **Capturas:** en [capturas/](capturas/), reducidas a 540 × 1200. En las de Perfil, la franja del nombre y el email está tapada. No hay pantallas con contraseñas: el login solo se capturó con los campos vacíos.

## Resultado por estado

"Coincide" quiere decir que el texto y la acción que se vieron son los de la tabla del README.

| Pantalla | Estado | Cómo se provocó | Resultado | Captura |
|---|---|---|---|---|
| Hoy | Con rutina, sincronizado | Alumno con rutina, con red | Coincide ("Todo sincronizado") | `hoy-sincronizado.png` |
| Hoy | Sin conexión, con rutina | Modo avión con Hoy abierta | Coincide. Cambia en vivo, sin salir de la pantalla | `hoy-offline.png` |
| Hoy | Sin conexión con pendientes | Serie registrada en modo avión | Coincide ("Sin conexión. 1 registro sin enviar.") | `hoy-offline-pendientes.png` |
| Hoy | Sin conexión, rutina nunca descargada | Consentimiento aceptado en modo avión | Coincide ("Todavía no bajamos tu rutina" + "Reintentar"). Además se ve "Sin conexión. Hay datos sin enviar.": el consentimiento quedó en la cola | `hoy-sin-rutina-offline.png` |
| Hoy | Reintentar sin conexión | Tocar "Reintentar" en modo avión | Coincide (snackbar "Sin conexión. No pudimos revisar tu rutina.") | `hoy-reintentar-offline.png` |
| Hoy | Vacío (sin rutina) | Alumno sin rutina, con red | Coincide. Se actualizó solo al volver la red | `hoy-sin-rutina.png` |
| Entrenar | Sin conexión, con rutina | Modo avión | Coincide con "no implementado": no hay ningún aviso | `entrenar-offline.png` |
| Sesión | Sin conexión + serie guardada | Serie registrada en modo avión | Coincide (fila "Sin conexión. Todo se guarda en tu celular." y snackbar "Serie guardada" con "Deshacer") | `sesion-serie-guardada-offline.png` |
| Sesión | Serie pendiente | Esperar unos 16 s después de guardar | Coincide ("Serie 1 · 40 kg × 8 · Sin enviar") | `sesion-offline.png` |
| Sesión | Confirmar finalizar | "Finalizar entrenamiento" con series pendientes | Coincide ("¿Finalizar el entrenamiento?", "Seguir entrenando" / "Finalizar") | `sesion-confirmar-finalizar.png` |
| Resumen | Sin conexión | Finalizar en modo avión | Coincide ("Guardado en tu celular. Se envía cuando haya conexión." + "Listo") | `resumen-offline.png` |
| Nutrición | Sin conexión, con plan | Modo avión | Coincide con "no implementado": se ve el plan sin ningún aviso | `nutricion-offline-con-plan.png` |
| Nutrición | Registrar sin conexión | "Comí lo asignado" en modo avión | Coincide (snackbar "Registraste el almuerzo" + "Deshacer"; después, "572 kcal · Sin enviar") | `nutricion-registrada-offline.png` |
| Nutrición | Sin conexión, plan nunca descargado | Alumno sin plan, en modo avión | Coincide ("Todavía no bajamos tu plan" + "Reintentar") | `nutricion-sin-plan-offline.png` |
| Nutrición | Vuelve la red | Desactivar el modo avión | Sigue diciendo "Todavía no bajamos tu plan" hasta tocar "Reintentar". Es lo esperado (D-186: solo Hoy sigue la red en vivo) | `nutricion-sigue-sin-conexion-con-red.png` |
| Nutrición | Vacío (sin plan) | "Reintentar" con red | Coincide ("Tu coach todavía no te asignó un plan de alimentación" + "Volver a revisar") | `nutricion-sin-plan.png` |
| Progreso | Vacío, sin conexión | Alumno sin pesos, en modo avión | Coincide con el vacío. No muestra la fila de sin conexión: esa fila solo aparece cuando hay datos | `progreso-offline.png`, `progreso-vacio-offline.png` |
| Progreso | Sin conexión con pendiente | Peso registrado en modo avión | Coincide ("Sin conexión. 1 registro sin enviar." y la fila "Hoy, 70,5 kilos, sin enviar") | `progreso-offline-pendiente.png` |
| Perfil | Exportar sin conexión | Modo avión | Coincide (banner "Necesitás conexión para exportar tus datos…" + "Reintentar") | `perfil-exportar-offline.png` |
| Perfil | Exportar con el backend apagado | Red encendida, backend detenido | El mismo banner de sin conexión. Coincide con el hueco 1 del README | `perfil-exportar-backend-apagado.png` |
| Perfil | Diálogo de eliminar, sin conexión | Abrir el diálogo en modo avión | Coincide (lista, "Tenés 2 registros sin enviar…", "Estás sin conexión. Para eliminar tu cuenta necesitás conexión.") | `perfil-eliminar-dialogo-offline.png` |
| Perfil | Confirmar eliminar sin conexión | "Eliminar mi cuenta" en modo avión | Coincide (banner "Sin conexión no podemos eliminar tu cuenta. No se borró nada…"; el diálogo sigue abierto) | `perfil-eliminar-sin-conexion.png` |
| Perfil | Eliminando | Confirmar con red | Coincide (spinner "Eliminando tu cuenta…" y botones deshabilitados) | `perfil-eliminando.png` |
| Perfil | Eliminando, con el aviso viejo | Abrir el diálogo sin red, activar la red y confirmar | Se ve "Eliminando tu cuenta…" junto a "Estás sin conexión…". Coincide con el hueco 9 | `perfil-eliminando-aviso-viejo.png` |
| Perfil | Error del servidor al eliminar | Red encendida, PostgreSQL detenido | **Diferencia:** se esperaba "No pudimos eliminar tu cuenta…" y se vio "Sin conexión no podemos eliminar tu cuenta…" (ver abajo) | `perfil-eliminar-base-caida.png` |
| Perfil | Cuenta eliminada | Confirmar con red y el backend sano | Coincide: vuelve a Login con los campos vacíos y el snackbar "Eliminamos tu cuenta y tus datos." | `perfil-eliminar-dialogo.png`, `login-cuenta-eliminada.png` |
| Tablero | Vacío | Coach sin alumnos | Coincide ("Todavía no tenés alumnos activos con consentimiento" + "Ver alumnos") | `tablero-vacio.png` |
| Tablero | Vacío, sin conexión | El mismo coach, en modo avión | Se ve el vacío, sin banner de sin conexión | `tablero-offline-vacio.png` |
| Tablero | Con datos | Coach con un alumno activo | Coincide ("Todos tus alumnos están al día.") | `tablero-con-datos.png` |
| Tablero | Sin conexión, con copia | Modo avión, pasado el antirrebote de 60 s | Coincide ("Actualizado hace 2 min", banner "Estás sin conexión. Mostrando los últimos datos." + "Reintentar"). Antes de los 60 s no aparece | `tablero-offline-con-copia.png` |
| Alertas | Sin conexión, sin copia | Modo avión, primera apertura | Coincide ("Sin conexión. No pudimos traer las alertas." + "Reintentar") | `alertas-offline-sin-copia.png` |
| Alertas | Vacío | Con red, alumno sin alertas | Coincide ("No hay alertas de Alumno Prueba") | `alertas-vacio.png` |
| Alumnos | Vacío | Coach sin alumnos | Coincide ("Todavía no tenés alumnos" + "agregar alumno") | `alumnos-vacio.png` |
| Alumnos | Sin conexión | Modo avión, salir y volver a entrar | Coincide (banner, sin botón). No aparece hasta volver a entrar a la pestaña | `alumnos-offline.png` |
| Alumnos | Filtro sin resultados | Filtro "Pausados" sin alumnos pausados | Coincide con "no implementado": lista vacía, sin mensaje | `alumnos-filtro-sin-resultados.png` |
| Rutinas | Sin conexión al cargar | Abrir la rutina en modo avión | Coincide ("Estás sin conexión. Conectate para armar la rutina de Alumno Prueba." + "Reintentar") | `rutina-offline-al-cargar.png` |

## Diferencias y hallazgos

1. **Error del servidor al eliminar la cuenta se muestra como "sin conexión".** Con PostgreSQL detenido, el backend respondió `500` recién a los 30 s: el log dice "Connection is not available, request timed out after 30001ms". Para entonces la app ya había mostrado "Sin conexión no podemos eliminar tu cuenta…". La causa probable es que el cliente HTTP no configura timeouts: no hay `readTimeout` ni `callTimeout` en `android/`, así que rige el de 10 s de OkHttp. Ese timeout es una `IOException` y `PerfilRepositoryImpl.kt:70-71` la traduce a `SinConexion`. No se pudo provocar un 5xx rápido, así que el texto `perfil_eliminar_error` no se vio en el emulador.
2. **El diálogo de eliminar subestima lo que se pierde.** Decía "Tenés 2 registros sin enviar" cuando había una serie, una comida y un peso sin enviar. El conteo es `seriesSinEnviar + comidasSinEnviar` (`feature/entrenamiento/domain/Entrenamiento.kt:115`) y no incluye pesos ni fotos, que la misma lista del diálogo nombra ("Tu peso y tus fotos de progreso").
3. **El Tablero vacío no avisa que no hay conexión**, aunque los datos que se ven pueden estar viejos.
4. **Progreso vacío no avisa que no hay conexión.** La fila de sincronización solo aparece cuando hay datos.
5. **Registrar peso:** el campo muestra "72" como placeholder y debajo el selector dice "70". Con el campo sin tocar, "Guardar peso" está deshabilitado (`puedeGuardar`, `RegistrarPesoScreen.kt:128`) y no hay un texto que lo explique: el toque no hace nada visible.
6. **Nombres repetidos en los datos de prueba:** "Día 1 · Día 1 - Pecho y espalda" se ve así porque el nombre del día de `docs/demo.md` ya empieza con "Día 1". No es un problema de la app, pero conviene cambiarlo en la demo para el deck.

## No probado

- **Estados que necesitan una respuesta 4xx o 5xx rápida del backend:**
  - el banner de rechazados en Hoy, Resumen, Nutrición y Progreso;
  - el error del Tablero y de las Alertas;
  - `perfil_eliminar_error` y `perfil_exportar_error`;
  - el error al guardar la rutina.

  No se provocan desde la UI y no se cambió el backend para forzarlos.
- **Estados de carga breves:** "Buscando tu rutina…", "Buscando tu plan…" y los esqueletos. Con el backend local responden en milisegundos.
- **Exportar con éxito** (hoja de compartir del sistema) y **marcar una alerta como vista**: no había alertas en los datos de prueba.
