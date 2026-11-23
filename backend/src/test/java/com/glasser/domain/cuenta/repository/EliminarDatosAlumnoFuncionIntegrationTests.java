package com.glasser.domain.cuenta.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.glasser.TestcontainersConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * La función SQL {@code eliminar_datos_alumno} (V14) contra PostgreSQL real: un alumno con filas en todas las
 * tablas queda sin ninguna, otro alumno y el catálogo global quedan intactos, y los triggers de inmutabilidad
 * siguen rechazando el DELETE después de usarla.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class EliminarDatosAlumnoFuncionIntegrationTests {

	private static final List<String> TABLAS = List.of("usuario", "coach", "alumno", "refresh_token",
			"restriccion_alumno", "rutina", "version_rutina", "dia_rutina", "ejercicio_rutina",
			"entrenamiento_realizado", "serie_realizada", "plan_alimentacion", "version_plan", "dia_plan",
			"comida_planificada", "alimento_planificado_comida", "registro_comida", "alimento_consumido",
			"registro_libre_comida", "evento_actividad", "alerta_inactividad", "resumen_semanal", "registro_peso",
			"foto_progreso", "alimento", "porcion_alimento", "ejercicio", "grupo_muscular", "fuente_alimento");

	private static final List<String> TRIGGERS_DE_INMUTABILIDAD = List.of("tg_dia_rutina_inmutable",
			"tg_ejercicio_rutina_inmutable", "tg_version_rutina_solo_cerrar", "tg_dia_plan_inmutable",
			"tg_comida_planificada_inmutable", "tg_alimento_planificado_comida_inmutable",
			"tg_version_plan_solo_cerrar", "tg_registro_comida_inmutable", "tg_alimento_consumido_inmutable",
			"tg_registro_libre_comida_inmutable", "tg_evento_actividad_inmutable", "tg_resumen_semanal_inmutable");

	@Autowired
	private JdbcTemplate jdbc;

	private UUID ejercicioId;
	private UUID alimentoGlobalId;
	private UUID porcionGlobalId;
	private UUID coachId;

	@BeforeEach
	@AfterEach
	void limpiar() {
		// TRUNCATE y no DELETE: los triggers de inmutabilidad rechazan el DELETE de filas del histórico.
		jdbc.execute("TRUNCATE serie_realizada, entrenamiento_realizado, ejercicio_rutina, dia_rutina, version_rutina, "
				+ "rutina, alimento_consumido, registro_libre_comida, registro_comida, alimento_planificado_comida, "
				+ "comida_planificada, dia_plan, version_plan, plan_alimentacion, evento_actividad, "
				+ "alerta_inactividad, resumen_semanal, registro_peso, foto_progreso, restriccion_alumno");
		jdbc.update("DELETE FROM porcion_alimento WHERE alimento_id IN (SELECT id FROM alimento WHERE nombre LIKE 'IT14-%')");
		jdbc.update("DELETE FROM alimento WHERE nombre LIKE 'IT14-%'");
		jdbc.update("DELETE FROM refresh_token");
		jdbc.update("DELETE FROM alumno");
		jdbc.update("DELETE FROM coach");
		jdbc.update("DELETE FROM usuario");
	}

	@Test
	void eliminarUnAlumnoLoDejaSinFilasEnNingunaTablaYNoTocaAOtroAlumnoNiAlCatalogoGlobal() {
		prepararCatalogoYCoach();
		UUID otro = crearAlumnoConDatosEnTodasLasTablas("otro");
		Map<String, Integer> antes = contarTodas();
		UUID alumno = crearAlumnoConDatosEnTodasLasTablas("alumno");
		assertThat(contarTodas()).isNotEqualTo(antes);

		jdbc.queryForList("SELECT eliminar_datos_alumno(?)", alumno);

		assertThat(contarTodas()).isEqualTo(antes);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM alumno WHERE id = ?", Integer.class, alumno)).isZero();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM alumno WHERE id = ?", Integer.class, otro)).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM alimento WHERE id = ?", Integer.class, alimentoGlobalId))
				.isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM alimento WHERE nombre = 'IT14-manual-alumno'",
				Integer.class)).isZero();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM alimento WHERE nombre = 'IT14-manual-otro'",
				Integer.class)).isEqualTo(1);
	}

	@Test
	void despuesDeEliminarUnDeleteDirectoSobreUnaTablaConTriggerSigueRechazado() {
		prepararCatalogoYCoach();
		UUID otro = crearAlumnoConDatosEnTodasLasTablas("otro");
		UUID alumno = crearAlumnoConDatosEnTodasLasTablas("alumno");

		jdbc.queryForList("SELECT eliminar_datos_alumno(?)", alumno);

		for (String tabla : List.of("dia_rutina", "ejercicio_rutina", "version_rutina", "dia_plan",
				"comida_planificada", "alimento_planificado_comida", "version_plan", "registro_comida",
				"alimento_consumido", "registro_libre_comida", "evento_actividad", "resumen_semanal")) {
			assertThatThrownBy(() -> jdbc.update("DELETE FROM " + tabla)).as(tabla)
					.isInstanceOf(DataIntegrityViolationException.class);
		}
		List<String> habilitados = triggersHabilitados();
		assertThat(habilitados).containsExactlyInAnyOrderElementsOf(TRIGGERS_DE_INMUTABILIDAD);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM alumno WHERE id = ?", Integer.class, otro)).isEqualTo(1);
	}

	@Test
	void unAlumnoInexistenteFallaSinDejarNingunTriggerDeshabilitado() {
		assertThatThrownBy(() -> jdbc.queryForList("SELECT eliminar_datos_alumno(?)", UUID.randomUUID()))
				.isInstanceOf(DataAccessException.class);

		List<String> habilitados = triggersHabilitados();
		assertThat(habilitados).hasSameSizeAs(TRIGGERS_DE_INMUTABILIDAD);
	}

	private List<String> triggersHabilitados() {
		String nombres = String.join(", ", TRIGGERS_DE_INMUTABILIDAD.stream().map(n -> "'" + n + "'").toList());
		return jdbc.queryForList("SELECT tgname FROM pg_trigger WHERE tgenabled = 'O' AND tgname IN (" + nombres + ")",
				String.class);
	}

	private Map<String, Integer> contarTodas() {
		Map<String, Integer> conteos = new LinkedHashMap<>();
		for (String tabla : TABLAS) {
			conteos.put(tabla, jdbc.queryForObject("SELECT count(*) FROM " + tabla, Integer.class));
		}
		return conteos;
	}

	private void prepararCatalogoYCoach() {
		ejercicioId = jdbc.queryForObject("SELECT id FROM ejercicio LIMIT 1", UUID.class);
		UUID usuarioCoach = usuario("coach-it14@ejemplo.com", "COACH");
		coachId = UUID.randomUUID();
		jdbc.update("INSERT INTO coach (id, usuario_id) VALUES (?, ?)", coachId, usuarioCoach);
		alimentoGlobalId = UUID.randomUUID();
		porcionGlobalId = UUID.randomUUID();
		jdbc.update("INSERT INTO alimento (id, nombre, fuente, creado_en) VALUES (?, 'IT14-global', 'CURADURIA', now())",
				alimentoGlobalId);
		porcion(porcionGlobalId, alimentoGlobalId);
	}

	private UUID usuario(String email, String rol) {
		UUID id = UUID.randomUUID();
		jdbc.update("INSERT INTO usuario (id, email, password_hash, rol, nombre, creado_en) VALUES (?, ?, 'hash', ?, 'Nombre', now())",
				id, email, rol);
		return id;
	}

	private void porcion(UUID id, UUID alimentoId) {
		jdbc.update("INSERT INTO porcion_alimento (id, alimento_id, descripcion, gramos, kcal, proteinas, carbohidratos, grasas, es_base) "
				+ "VALUES (?, ?, '100 g', 100, 100, 10, 10, 10, true)", id, alimentoId);
	}

	/** Un alumno con al menos una fila en cada tabla que el borrado tiene que alcanzar. */
	private UUID crearAlumnoConDatosEnTodasLasTablas(String nombre) {
		UUID usuarioId = usuario(nombre + "-it14@ejemplo.com", "ALUMNO");
		UUID alumnoId = UUID.randomUUID();
		jdbc.update("INSERT INTO alumno (id, usuario_id, coach_id, estado, consentimiento_en, creado_en) "
				+ "VALUES (?, ?, ?, 'ACTIVO', now(), now())", alumnoId, usuarioId, coachId);
		jdbc.update("INSERT INTO restriccion_alumno (id, alumno_id, texto, creado_en) VALUES (?, ?, 'Sin lactosa', now())",
				UUID.randomUUID(), alumnoId);
		jdbc.update("INSERT INTO refresh_token (id, usuario_id, hash, expira_en, creado_en) VALUES (?, ?, ?, now() + interval '1 day', now())",
				UUID.randomUUID(), usuarioId, UUID.randomUUID().toString().replace("-", "") + "0".repeat(32));

		UUID rutina = UUID.randomUUID();
		UUID versionRutina = UUID.randomUUID();
		UUID diaRutina = UUID.randomUUID();
		UUID ejercicioRutina = UUID.randomUUID();
		jdbc.update("INSERT INTO rutina (id, alumno_id, creado_en) VALUES (?, ?, now())", rutina, alumnoId);
		jdbc.update("INSERT INTO version_rutina (id, rutina_id, numero, fecha_inicio) VALUES (?, ?, 1, now())",
				versionRutina, rutina);
		jdbc.update("INSERT INTO dia_rutina (id, version_rutina_id, nombre, orden) VALUES (?, ?, 'Día 1', 0)",
				diaRutina, versionRutina);
		jdbc.update("INSERT INTO ejercicio_rutina (id, dia_rutina_id, ejercicio_id, orden, series, repeticiones_min, "
				+ "repeticiones_max, descanso_segundos, pide_rir) VALUES (?, ?, ?, 0, 3, 8, 12, 60, true)",
				ejercicioRutina, diaRutina, ejercicioId);
		UUID entrenamiento = UUID.randomUUID();
		jdbc.update("INSERT INTO entrenamiento_realizado (id, alumno_id, version_rutina_id, dia_rutina_id, estado, "
				+ "iniciado_en, finalizado_en, creado_en) VALUES (?, ?, ?, ?, 'FINALIZADO', now(), now(), now())",
				entrenamiento, alumnoId, versionRutina, diaRutina);
		jdbc.update("INSERT INTO serie_realizada (id, entrenamiento_id, ejercicio_id, ejercicio_rutina_id, orden, "
				+ "peso_kg, repeticiones, rir, realizada_en, creado_en) VALUES (?, ?, ?, ?, 1, 50, 10, 2, now(), now())",
				UUID.randomUUID(), entrenamiento, ejercicioId, ejercicioRutina);

		UUID alimentoManual = UUID.randomUUID();
		UUID porcionManual = UUID.randomUUID();
		jdbc.update("INSERT INTO alimento (id, nombre, fuente, creador_id, creado_en) VALUES (?, ?, 'MANUAL', ?, now())",
				alimentoManual, "IT14-manual-" + nombre, usuarioId);
		porcion(porcionManual, alimentoManual);

		UUID plan = UUID.randomUUID();
		UUID versionPlan = UUID.randomUUID();
		UUID diaPlan = UUID.randomUUID();
		UUID comida = UUID.randomUUID();
		jdbc.update("INSERT INTO plan_alimentacion (id, alumno_id, creado_en) VALUES (?, ?, now())", plan, alumnoId);
		jdbc.update("INSERT INTO version_plan (id, plan_id, numero, fecha_inicio) VALUES (?, ?, 1, now())",
				versionPlan, plan);
		jdbc.update("INSERT INTO dia_plan (id, version_plan_id, dia_semana, kcal, proteinas, carbohidratos, grasas) "
				+ "VALUES (?, ?, 'LUNES', 0, 0, 0, 0)", diaPlan, versionPlan);
		jdbc.update("INSERT INTO comida_planificada (id, dia_plan_id, nombre, orden) VALUES (?, ?, 'Almuerzo', 0)",
				comida, diaPlan);
		jdbc.update("INSERT INTO alimento_planificado_comida (id, comida_planificada_id, alimento_id, porcion_id, cantidad, orden) "
				+ "VALUES (?, ?, ?, ?, 1, 0)", UUID.randomUUID(), comida, alimentoGlobalId, porcionGlobalId);

		UUID registroEditado = UUID.randomUUID();
		UUID registroLibre = UUID.randomUUID();
		jdbc.update("INSERT INTO registro_comida (id, alumno_id, comida_planificada_id, fecha, modalidad, creado_en) "
				+ "VALUES (?, ?, ?, DATE '2026-01-10', 'EDITADO', now())", registroEditado, alumnoId, comida);
		jdbc.update("INSERT INTO alimento_consumido (id, registro_comida_id, alimento_id, porcion_id, cantidad, orden) "
				+ "VALUES (?, ?, ?, ?, 2, 0)", UUID.randomUUID(), registroEditado, alimentoManual, porcionManual);
		jdbc.update("INSERT INTO registro_comida (id, alumno_id, comida_planificada_id, fecha, modalidad, creado_en) "
				+ "VALUES (?, ?, ?, DATE '2026-01-11', 'LIBRE', now())", registroLibre, alumnoId, comida);
		jdbc.update("INSERT INTO registro_libre_comida (id, registro_comida_id, descripcion) VALUES (?, ?, 'Pizza')",
				UUID.randomUUID(), registroLibre);

		jdbc.update("INSERT INTO evento_actividad (id, alumno_id, tipo, referencia_id, ocurrido_en, fecha_local) "
				+ "VALUES (?, ?, 'ENTRENAMIENTO_FINALIZADO', ?, now(), DATE '2026-01-10')",
				UUID.randomUUID(), alumnoId, entrenamiento);
		jdbc.update("INSERT INTO alerta_inactividad (id, alumno_id, tipo, semana_inicio, estado, creada_en) "
				+ "VALUES (?, ?, 'INACTIVIDAD', DATE '2026-01-05', 'ABIERTA', now())", UUID.randomUUID(), alumnoId);
		jdbc.update("INSERT INTO resumen_semanal (id, alumno_id, semana_inicio, entrenamientos, series, volumen_kg, "
				+ "comidas_registradas, comidas_asignadas, racha_al_cierre, calculado_en) "
				+ "VALUES (?, ?, DATE '2026-01-05', 1, 1, 500, 2, 7, 1, now())", UUID.randomUUID(), alumnoId);
		jdbc.update("INSERT INTO registro_peso (id, alumno_id, fecha, kg, creado_en, actualizado_en) "
				+ "VALUES (?, ?, DATE '2026-01-10', 70.5, now(), now())", UUID.randomUUID(), alumnoId);
		jdbc.update("INSERT INTO foto_progreso (id, alumno_id, fecha, archivo, bytes, creado_en) "
				+ "VALUES (?, ?, DATE '2026-01-10', ?, 1000, now())", UUID.randomUUID(), alumnoId, UUID.randomUUID());
		return alumnoId;
	}
}
