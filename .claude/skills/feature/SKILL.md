---
name: feature
description: Orquesta el desarrollo de una parte o funcionalidad de Glasser. Usa el agente diagnostico para decidir qué agentes llamar (android-ui, android-data-sync, backend-spring, ux-ui, security-reviewer, test-writer) y con qué instrucciones, presenta el plan para aprobar, ejecuta, verifica con build y tests y deja actualizado docs/ESTADO.md. Usala cuando el usuario pida desarrollar, implementar, agregar o continuar una funcionalidad, pantalla, endpoint o parte del plan de Glasser.
argument-hint: <qué desarrollar, p. ej. "parte 4" o "pantalla Hoy del alumno">
---

# /feature — Orquestador de Glasser

Pedido: **$ARGUMENTS**

La sesión principal ejecuta y el agente `diagnostico` decide. Los subagentes no pueden lanzar otros agentes, así que el diagnóstico devuelve el plan con los prompts y vos lanzás a los agentes. El objetivo es una parte **correcta, chica y defendible**, con la menor cantidad de agentes y tokens.

## Paso 1 — Triage rápido (vos, sin leer docs)
- Si el pedido es **S** (un archivo, un fix evidente, un texto o un ajuste puntual que ya ubicás): **hacelo directo, sin diagnóstico ni agentes**, y saltá al paso 5.
- En cualquier otro caso, o si dudás, seguí al paso 2. No leas `docs/producto.md` ni `docs/arquitectura.md` vos: esa lectura es del diagnóstico.

## Paso 2 — Diagnóstico
Lanzá el agente **`diagnostico`** con:
- El pedido textual del usuario.
- Cualquier contexto de esta conversación que no esté en el repo (por ejemplo: "el usuario ya decidió X" o "esto es la continuación de Y").

Va a devolver: tamaño, RF que cubre, lo que ya existe, bloqueos, ruteo (quién sí, quién no y en qué orden), lo que queda fuera de alcance, los prompts listos para cada agente y la verificación final.

Revisá críticamente lo que devuelve:
- Si recomienda más de 3 implementadores, o agentes cuyo "por qué" no te convence, recortalo.
- Si la parte es solo Android y no toca Room, Retrofit ni sync, tiene que ser **un solo implementador**. Si recomienda varios, fusionalos.
- Cada prompt tiene que traer el extracto de RF, spec o contrato y las rutas exactas, para que el agente no relea los docs. Si falta, completalo vos antes de lanzarlo.
- Si encontró **bloqueos o preguntas**, frená y llevá esas preguntas al usuario antes de seguir.

## Paso 3 — Plan y aprobación
Mostrale al usuario un resumen del diagnóstico. Mostrá esto, no los prompts completos:
- El objetivo y el RF que cubre.
- Los agentes que se van a usar y en qué orden, y cuáles no se usan y por qué.
- Los archivos o áreas que se tocan.
- Lo que queda fuera.
- Cómo se verifica.

**Esperá el OK.** Si el usuario corrige algo, ajustá el plan y los prompts. No hace falta volver a correr el diagnóstico salvo que el pedido cambie de fondo.

## Paso 4 — Ejecutar
- Lanzá a los agentes en el orden del ruteo, usando **los prompts del diagnóstico** (ajustados si el usuario cambió algo). En paralelo, solo los que el diagnóstico marcó como independientes.
- Antes de lanzar a cada agente, agregale a su prompt lo que produjo el anterior: el contrato de API, las interfaces de repositorio expuestas y las rutas creadas.
- Si un agente devuelve algo que no compila o se sale del alcance, corregilo vos si es chico. Si no, relanzalo con instrucciones más precisas. No sigas con el siguiente agente sobre una base rota.

## Paso 5 — Verificar (vos, siempre)
- Los agentes solo corren compilación y los tests de sus propias clases. **El build completo, el lint y la suite entera los corrés vos, una sola vez, acá.** No alcanza con que el agente diga que pasaron.
  - Android: `./gradlew assembleDebug testDebugUnitTest lintDebug` (desde `android/`).
  - Backend: `./mvnw clean test` (desde `backend/`).
- Recorré los criterios de aceptación de la "Verificación final" del diagnóstico, uno por uno.
- Revisá el `git diff` completo buscando relleno: código muerto, TODOs, stubs, dependencias sin usar o archivos ajenos a la parte.

## Paso 6 — Revisión (solo la prevista y la que el diff justifique)
- Corré la revisión que el diagnóstico dejó prevista. Confirmala contra el diff real: si el diff tocó auth, tokens, `SecurityConfig`, un endpoint con dueño, salud o consentimiento, red, almacenamiento sensible, permisos o archivos, va **`security-reviewer`** aunque no estuviera previsto. Si el diff tocó una pantalla del alumno o el recorrido crítico, va **`ux-ui` en modo REVISAR**.
- Pasales **el diff mismo** (`git diff -U3 -- <archivos de la parte>`, sin incluir `docs/`, `strings.xml` ni archivos generados salvo que importen), no solo la lista de archivos. Así no releen archivos enteros.
- Corregí los hallazgos BLOQUEANTE, CRÍTICO y ALTO. Los MEDIO y BAJO se los mostrás al usuario para que decida.

## Paso 7 — Cerrar
1. Actualizá `docs/ESTADO.md`: estado de la parte y una línea en el Registro con la fecha y lo hecho.
2. Si hubo una decisión técnica nueva, agregala en `docs/decisiones.md`.
3. Proponé la rama (`feature/...`) y el mensaje de commit en Conventional Commits. **No commitees ni pushees sin que el usuario lo pida.**
4. Resumile al usuario:
   - Qué se hizo.
   - Qué se verificó, con los comandos y su resultado.
   - Qué agentes se usaron.
   - Hallazgos pendientes.
   - Qué sigue.

## Reglas de economía
- Las tareas S van sin diagnóstico ni agentes. El diagnóstico es para M y L.
- Máximo **3 implementadores** por parte. Si hacen falta más, la parte es demasiado grande: partila.
- No relances el diagnóstico para cambios chicos de plan: ajustá vos.
- No llames a un agente para buscar algo que se resuelve con un `grep`.
- No relances un agente por un error chico: corregilo vos.
- Menos agentes, no más: cada uno paga su arranque. Una parte solo Android va con un implementador.
- Los agentes no releen docs que el prompt ya trae, no corren build ni lint completos y responden en 25 a 30 líneas como máximo.
