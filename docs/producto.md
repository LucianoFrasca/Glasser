# Glasser — Producto y requisitos

Resumen operativo de la preentrega (`Preentrega — Desarrollo de Aplicaciones I (UADE).docx`). Si hay diferencias, manda la preentrega, salvo lo que esté registrado en [decisiones.md](decisiones.md).

## 1. Usuarios

**Coach (rol COACH).** Entrenador independiente de 25 a 45 años con 5 a 30 alumnos. Alfabetización digital media; rechaza configuraciones complejas. Planifica en sesiones largas, con conexión, y consulta el tablero en ratos cortos.

**Alumno (rol ALUMNO).** Persona de 18 a 50 años que entrena de 3 a 5 veces por semana. Cero tolerancia a la fricción: si algo lleva más de dos toques, lo abandona. Hace consultas de menos de 30 s varias veces al día.

Relación: un coach tiene N alumnos y cada alumno tiene un único coach. El aislamiento de datos entre coaches no se negocia.

## 2. Contexto crítico: el alumno en el gimnasio

- Está de pie, entre series, con 60 a 180 s de descanso.
- Tiene una sola mano libre, así que los controles tienen que quedar al alcance del pulgar.
- La **conectividad es pobre o nula** (subsuelos, hormigón).
- Manos húmedas, pantalla transpirada, iluminación variable y música fuerte: el audio no sirve como interfaz.
- Su atención está fragmentada; la app tiene que pasar desapercibida.

Implicancias: áreas táctiles grandes, alto contraste, cronómetro de descanso automático con vibración y sonido, pantalla siempre encendida durante la sesión y persistencia local inmediata de cada serie.

## 3. Alcance

**Dentro:**
- Auth y roles.
- Gestión de alumnos: alta, invitación, edición, pausa, baja, restricciones de salud y consentimiento.
- Catálogo de ejercicios, de solo lectura.
- Rutinas versionadas.
- Ejecución del entrenamiento con cronómetro.
- Base nutricional: Open Food Facts + curaduría argentina, con búsqueda.
- Plan de alimentación versionado.
- Registro de comidas en 4 modalidades y comparativa de macros.
- Peso corporal y fotos de progreso.
- Engagement: pantalla Hoy, racha, inactividad y recordatorios.
- Tablero del coach y alertas.
- Funcionamiento sin conexión.

**Fuera:** chat (ver D-01), OCR de etiquetas, pagos, marketplace, multi-coach o gimnasios, wearables, IA o recomendaciones automáticas, fotos de comidas, rankings, branding personalizado, reportes PDF y videos de ejercicios.

## 4. Requisitos funcionales centrales

### RF-01 — Sesión de entrenamiento (alumno)
**Flujo:**
1. El alumno entra a Entrenar y elige el día.
2. Se crea la sesión EN_CURSO, ligada a la **versión vigente** de la rutina.
3. Para cada ejercicio se muestran las series objetivo y la carga de la última vez.
4. El alumno registra peso, repeticiones y RIR (0 a 5, solo si el coach lo habilitó).
5. La serie se persiste localmente y arranca el cronómetro, que avisa con vibración y sonido al llegar a cero.
6. Al finalizar se muestra un resumen con volumen total, series y duración.

**Criterios:**
- Registrar una serie lleva ≤ 3 toques.
- El cronómetro arranca solo y sigue corriendo con la pantalla bloqueada.
- En modo avión, la sesión completa queda registrada como pendiente de sincronización.
- Al volver la red se sincroniza sola, sin duplicarse.
- Cerrar la app no pierde series.

### RF-02 — Crear y versionar una rutina (coach)
**Flujo:**
1. El coach elige un alumno y entra a su rutina.
2. Agrega días.
3. Agrega ejercicios del catálogo, con buscador y filtro por grupo muscular.
4. Define series, repeticiones, descanso, carga sugerida y si pide RIR.
5. Guarda. Si la rutina es nueva se crea la v1; si no, se cierra la vigente y se crea la siguiente.

**Criterios:**
- Guardar incrementa la versión y cierra la anterior con fecha de fin.
- Los entrenamientos previos siguen apuntando a la versión previa.
- La rutina de un alumno ajeno devuelve "no encontrado".
- No se puede guardar un día sin ejercicios ni con parámetros inválidos.

### RF-03 — Registro de comidas y macros (alumno)
**Modalidades:**
- **a. Plan completo:** confirma lo asignado en 1 toque.
- **b. Editado:** ajusta cantidades.
- **c. Reemplazado:** elige otros alimentos, por búsqueda o código de barras.
- **d. Libre:** describe en texto lo que comió, sin macros.

**Criterios:**
- "Comí lo asignado" lleva 1 toque.
- Una comida libre cuenta como registrada pero no suma macros.
- Un código de barras conocido precarga el alimento; uno desconocido ofrece la carga manual.
- No hay duplicados para la misma comida y fecha.
- El comparativo muestra kcal, proteínas, carbohidratos y grasas, asignados contra consumidos.

### RF-04 — Tablero y alertas (coach)
**Flujo:**
- El tablero lista a cada alumno con sus entrenamientos de la semana, adherencia alimentaria, racha y última actividad.
- Los alumnos inactivos aparecen destacados.
- Desde el tablero se entra al detalle del alumno: historial, peso y macros.
- El coach puede marcar una alerta como vista; esa alerta no se regenera en la misma semana.
- El coach recibe una notificación cuando aparece una alerta nueva.

**Criterios:**
- El tablero carga en < 2 s con 30 alumnos.
- Nunca se ven datos de otro coach.

## 5. Requisitos no funcionales

**Rendimiento**
- RNF-01: arranque en frío ≤ 2 s.
- RNF-02: las interacciones de la sesión responden en < 100 ms (todo contra la base local).
- RNF-03: las pantallas con datos remotos cargan en < 2 s sobre 4G y mientras tanto muestran los datos locales.
- RNF-04: 60 fps, sin bloquear el hilo principal.

**Tolerancia a fallos**
- RNF-05: la rutina del día y el registro del entrenamiento funcionan sin conexión.
- RNF-06: ninguna acción se pierde por cierre de la app, pérdida de red o reinicio.
- RNF-07: los reintentos usan backoff exponencial y no generan duplicados.
- RNF-08: ante un error del servidor, la app lo informa y conserva el trabajo local.

**Seguridad**
- RNF-09: JWT de vida corta + refresh token, ambos guardados cifrados.
- RNF-10: BCrypt con factor ≥ 12; la contraseña nunca se devuelve.
- RNF-11: el rol y el aislamiento se verifican en el servidor con los ids del token.
- RNF-12: solo HTTPS, sin tráfico en texto plano.
- RNF-13: los errores de autenticación son genéricos.
- RNF-14: los datos de salud se guardan segregados y con consentimiento.

**Usabilidad**
- RNF-15: uso con una mano, dentro de la zona del pulgar.
- RNF-16: áreas táctiles de 48 × 48 dp.
- RNF-17: contraste ≥ 4.5:1.
- RNF-18: compatible con TalkBack y con el escalado de fuente del sistema.
- RNF-19: español rioplatense y terminología permitida (ver §6).

**Compatibilidad**
- RNF-20: minSdk 26 (para el targetSdk, ver D-04).
- RNF-21: de 320 a 600 dp, orientación vertical y modo oscuro.
- RNF-22: APK/AAB de menos de 25 MB.

**Mantenibilidad**
- RNF-23: capas UI, dominio y datos, organizadas por funcionalidad.
- RNF-24: Git con ramas por funcionalidad y PR.
- RNF-25: la API solo expone DTOs validados.

**Legal**
- RNF-26: cumplimiento de la Ley 25.326.
- RNF-27: consentimiento inmutable antes de recolectar datos de salud o alimentación.
- RNF-28: disclaimer permanente en Nutrición ("orientativo, no reemplaza la consulta profesional").
- RNF-29: el usuario puede exportar y eliminar sus datos.

## 6. Terminología

- **Se usa:** plan de alimentación, comida, porción, macros, rutina, día, serie, repeticiones, RIR, carga, descanso, racha, adherencia, alumno, coach.
- **Prohibido:** dieta, tratamiento, prescripción y sus derivados.
- **Voseo** en todos los textos: "Registrá la serie", "Empezá el entrenamiento".

## 7. Diseño

- **Base:** Material 3 sobre Compose. **Tema oscuro único**: fondo con degradé vertical violeta a azul marino y acento verde lima, según el Figma de la preentrega (pantallas de color). Tokens, contrastes y componentes en [docs/diseno/sistema-de-diseno.md](diseno/sistema-de-diseno.md).
- **Tipografía:** Inter (licencia OFL) empaquetada en `res/font`, pesos 400, 500, 600 y 700; pesos fuertes para títulos y números.
- **Navegación del alumno:** barra inferior con Hoy, Entrenar, Nutrición, Progreso y Perfil.
- **Navegación del coach:** listas y detalle. Desde el Dashboard se accede a Alumnos, Rutinas, Planes y Tablero, con buscador de alumnos.
- **Jerarquía:** el dato del momento (carga actual, cuenta regresiva, macros restantes) va en tamaño prominente.
- **Componentes:** botones redondeados con área táctil amplia, tarjetas, campos numéricos con teclado numérico y controles de incremento rápido.
- **Recorrido crítico:** Login → Hoy → Entrenar → Sesión → Registrar serie → Cronómetro → Resumen. El objetivo es llegar del ícono a la primera serie en menos de 4 toques y sin red.
- **Figma:** el link está en la preentrega, sección 11.

## 8. Roles del equipo

- **Matías Amistadi**, backend y arquitectura: API, modelo de datos, JWT, migraciones, deploy y contrato OpenAPI.
- **Manuel Oliver**, Android, datos y sincronización: Room, Retrofit, repositorios, outbox, WorkManager y tests de dominio y datos.
- **Luciano Frasca**, Android, UI y UX: Compose, sistema de diseño, navegación, ViewModels, cámara (código de barras y fotos) y tests instrumentados.
