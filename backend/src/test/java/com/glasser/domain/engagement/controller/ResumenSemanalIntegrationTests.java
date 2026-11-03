package com.glasser.domain.engagement.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Date;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.glasser.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Resumen semanal contra PostgreSQL real (Testcontainers): V13 sobre V12, contenido de la foto con entrenamientos,
 * series, comidas, plan, racha y peso reales, foto congelada, lecturas concurrentes, trigger, zona horaria, 204 y 400
 * y aislamiento coach contra coach.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ResumenSemanalIntegrationTests {

	private static final String PASSWORD_COACH = "una-contraseña-larga";
	private static final ZoneId BUENOS_AIRES = ZoneId.of("America/Argentina/Buenos_Aires");

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private JdbcTemplate jdbc;

	@BeforeEach
	@AfterEach
	void limpiar() {
		// TRUNCATE y no DELETE: los triggers de inmutabilidad rechazan el DELETE de filas del histórico.
		jdbc.execute("TRUNCATE resumen_semanal, evento_actividad, registro_peso, serie_realizada, entrenamiento_realizado, "
				+ "ejercicio_rutina, dia_rutina, version_rutina, rutina, alimento_consumido, registro_libre_comida, "
				+ "registro_comida, alimento_planificado_comida, comida_planificada, dia_plan, version_plan, "
				+ "plan_alimentacion");
		jdbc.update("DELETE FROM restriccion_alumno");
		jdbc.update("DELETE FROM alumno");
		jdbc.update("DELETE FROM refresh_token");
		jdbc.update("DELETE FROM coach");
		jdbc.update("DELETE FROM usuario");
	}

	// ---- helpers ----

	private String json(MvcResult result, String path) throws Exception {
		return JsonPath.read(result.getResponse().getContentAsString(), path);
	}

	private String tokenDeCoachNuevo(String email) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/auth/registro-coach").contentType(MediaType.APPLICATION_JSON)
				.content("{\"nombre\":\"Coach\",\"email\":\"" + email + "\",\"password\":\"" + PASSWORD_COACH + "\"}"))
				.andReturn();
		return json(result, "$.accessToken");
	}

	private record AlumnoCreado(UUID id, String token) {
	}

	/** Alumno con consentimiento aceptado hace 200 días (la API lo deja en "ahora" y eso taparía las semanas pasadas). */
	private AlumnoCreado alumnoDe(String tokenCoach, String email, boolean conConsentimiento) throws Exception {
		MvcResult alta = mockMvc.perform(post("/api/alumnos").contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoach)
				.content("{\"nombre\":\"Alumno\",\"email\":\"" + email + "\"}")).andReturn();
		MvcResult login = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"" + email + "\",\"password\":\"" + json(alta, "$.passwordProvisoria") + "\"}"))
				.andReturn();
		String token = json(login, "$.accessToken");
		UUID id = UUID.fromString(json(alta, "$.id"));
		if (conConsentimiento) {
			mockMvc.perform(post("/api/alumno/consentimiento").contentType(MediaType.APPLICATION_JSON)
					.header(HttpHeaders.AUTHORIZATION, "Bearer " + token).content("{\"acepto\":true}"))
					.andExpect(status().isOk());
			jdbc.update("UPDATE alumno SET consentimiento_en = now() - interval '200 days' WHERE id = ?", id);
		}
		return new AlumnoCreado(id, token);
	}

	private static LocalDate hoy() {
		return LocalDate.now(BUENOS_AIRES);
	}

	/**
	 * Lunes de una semana cerrada hace más de 9 días en Buenos Aires: la lectura la guarda sea cual sea el día en que
	 * corre el test (la anterior a la última cerrada se guarda recién desde el miércoles).
	 */
	private static LocalDate semana() {
		return hoy().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(2);
	}

	private static String deLaSemana() {
		return "?semana=" + semana();
	}

	private void evento(UUID alumnoId, String tipo, UUID referenciaId, LocalDate fechaLocal) {
		jdbc.update("INSERT INTO evento_actividad (id, alumno_id, tipo, referencia_id, ocurrido_en, fecha_local) "
				+ "VALUES (?, ?, ?, ?, now(), ?)", UUID.randomUUID(), alumnoId, tipo, referenciaId,
				Date.valueOf(fechaLocal));
	}

	private void comida(UUID alumnoId, LocalDate fecha) {
		evento(alumnoId, "COMIDA_REGISTRADA", UUID.randomUUID(), fecha);
	}

	private void peso(UUID alumnoId, LocalDate fecha, String kg) {
		jdbc.update("INSERT INTO registro_peso (id, alumno_id, fecha, kg, creado_en, actualizado_en) "
				+ "VALUES (?, ?, ?, ?::numeric, now(), now())", UUID.randomUUID(), alumnoId, Date.valueOf(fecha), kg);
	}

	/** Rutina de un día cargada por el coach: da la versión, el día y el ejercicio que piden las FK de las sesiones. */
	private record Rutina(UUID versionId, UUID diaId, UUID ejercicioId) {
	}

	private Rutina rutinaDe(String tokenCoach, AlumnoCreado alumno) throws Exception {
		UUID ejercicio = jdbc.queryForObject("SELECT id FROM ejercicio ORDER BY nombre LIMIT 1", UUID.class);
		mockMvc.perform(put("/api/alumnos/" + alumno.id() + "/rutina").contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoach)
				.content("{\"dias\":[{\"nombre\":\"Día 1\",\"ejercicios\":[{\"ejercicioId\":\"" + ejercicio
						+ "\",\"series\":4,\"repeticionesMin\":8,\"repeticionesMax\":12,\"descansoSegundos\":90,"
						+ "\"pideRir\":false}]}]}"))
				.andExpect(status().isOk());
		return new Rutina(jdbc.queryForObject("SELECT version_rutina_id FROM dia_rutina LIMIT 1", UUID.class),
				jdbc.queryForObject("SELECT id FROM dia_rutina LIMIT 1", UUID.class), ejercicio);
	}

	/** Entrenamiento finalizado el día local indicado, con una serie por cada par peso y repeticiones. */
	private void entrenamiento(UUID alumnoId, Rutina rutina, LocalDate dia, String[]... pesoYRepeticiones) {
		UUID id = UUID.randomUUID();
		Instant inicio = dia.atTime(12, 0).atZone(BUENOS_AIRES).toInstant();
		jdbc.update("INSERT INTO entrenamiento_realizado (id, alumno_id, version_rutina_id, dia_rutina_id, estado, "
				+ "iniciado_en, finalizado_en, creado_en) VALUES (?, ?, ?, ?, 'FINALIZADO', ?::timestamptz, "
				+ "?::timestamptz, now())", id, alumnoId, rutina.versionId(), rutina.diaId(), inicio.toString(),
				inicio.plusSeconds(3600).toString());
		int orden = 1;
		for (String[] serie : pesoYRepeticiones) {
			jdbc.update("INSERT INTO serie_realizada (id, entrenamiento_id, ejercicio_id, orden, peso_kg, repeticiones, "
					+ "realizada_en, creado_en) VALUES (?, ?, ?, ?, ?::numeric, ?::integer, ?::timestamptz, now())",
					UUID.randomUUID(), id, rutina.ejercicioId(), orden++, serie[0], serie[1], inicio.toString());
		}
		evento(alumnoId, "ENTRENAMIENTO_FINALIZADO", id, dia);
	}

	/** Plan vigente con dos comidas el lunes y una el sábado: 3 asignadas en los 7 días. */
	private void planConTresComidas(UUID alumnoId) {
		UUID plan = UUID.randomUUID();
		UUID version = UUID.randomUUID();
		UUID lunes = UUID.randomUUID();
		UUID sabado = UUID.randomUUID();
		jdbc.update("INSERT INTO plan_alimentacion (id, alumno_id, creado_en) VALUES (?, ?, now())", plan, alumnoId);
		jdbc.update("INSERT INTO version_plan (id, plan_id, numero, fecha_inicio) VALUES (?, ?, 1, now())", version, plan);
		jdbc.update("INSERT INTO dia_plan (id, version_plan_id, dia_semana, kcal, proteinas, carbohidratos, grasas) "
				+ "VALUES (?, ?, 'LUNES', 0, 0, 0, 0), (?, ?, 'SABADO', 0, 0, 0, 0)", lunes, version, sabado, version);
		jdbc.update("INSERT INTO comida_planificada (id, dia_plan_id, nombre, orden) VALUES (?, ?, 'Desayuno', 0), "
				+ "(?, ?, 'Almuerzo', 1), (?, ?, 'Cena', 0)", UUID.randomUUID(), lunes, UUID.randomUUID(), lunes,
				UUID.randomUUID(), sabado);
	}

	private ResultActions delAlumno(String token, String query) throws Exception {
		return mockMvc.perform(get("/api/alumno/engagement/resumen-semanal" + query).header(HttpHeaders.AUTHORIZATION,
				"Bearer " + token));
	}

	private ResultActions delCoach(String token, UUID alumnoId, String query) throws Exception {
		return mockMvc.perform(get("/api/alumnos/" + alumnoId + "/resumen-semanal" + query)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
	}

	private int resumenesGuardados(UUID alumnoId) {
		return jdbc.queryForObject("SELECT count(*) FROM resumen_semanal WHERE alumno_id = ?", Integer.class, alumnoId);
	}

	/** Un alumno con la semana cerrada completa: 2 entrenamientos, 3 series, 2 comidas, plan de 3, racha 4, peso -0,8. */
	private record Escenario(String tokenCoach, AlumnoCreado alumno) {
	}

	private Escenario semanaCompleta() throws Exception {
		String tokenCoach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado juan = alumnoDe(tokenCoach, "juan@ejemplo.com", true);
		Rutina rutina = rutinaDe(tokenCoach, juan);
		LocalDate lunes = semana();
		entrenamiento(juan.id(), rutina, lunes.plusDays(1), new String[] { "80", "10" }, new String[] { "60.5", "8" });
		entrenamiento(juan.id(), rutina, lunes.plusDays(2), new String[] { "100", "5" });
		comida(juan.id(), lunes.plusDays(4));
		comida(juan.id(), lunes.plusDays(5));
		planConTresComidas(juan.id());
		peso(juan.id(), lunes.minusWeeks(3), "80.0");
		peso(juan.id(), lunes.plusDays(1), "79.5");
		peso(juan.id(), lunes.plusDays(6), "79.2");
		return new Escenario(tokenCoach, juan);
	}

	// ---- contenido ----

	@Test
	void elAlumnoLeeElResumenDeLaUltimaSemanaCerradaConTodosSusTotales() throws Exception {
		Escenario e = semanaCompleta();
		LocalDate lunes = semana();

		delAlumno(e.alumno().token(), deLaSemana()).andExpect(status().isOk())
				.andExpect(jsonPath("$.semanaInicio").value(lunes.toString()))
				.andExpect(jsonPath("$.semanaFin").value(lunes.plusDays(6).toString()))
				.andExpect(jsonPath("$.entrenamientos").value(2)).andExpect(jsonPath("$.series").value(3))
				// 80 x 10 + 60,5 x 8 + 100 x 5
				.andExpect(jsonPath("$.volumenKg").value(1784.0)).andExpect(jsonPath("$.comidasRegistradas").value(2))
				.andExpect(jsonPath("$.comidasAsignadas").value(3))
				.andExpect(jsonPath("$.adherenciaAlimentaria").value(0.67))
				// martes, miércoles, viernes y sábado, con el domingo vacío que no corta
				.andExpect(jsonPath("$.rachaAlCierre").value(4))
				// el último peso de la semana (79,2) menos el último anterior (80,0)
				.andExpect(jsonPath("$.variacionPesoKg").value(-0.8))
				.andExpect(jsonPath("$.calculadoEn").isNotEmpty());
		assertThat(resumenesGuardados(e.alumno().id())).isEqualTo(1);
	}

	@Test
	void elCoachLeeElMismoResumenDeSuAlumnoYUnCoachAjenoRecibeElMismo404QueConUnoInexistente() throws Exception {
		Escenario e = semanaCompleta();
		String tokenOtroCoach = tokenDeCoachNuevo("otro@ejemplo.com");
		String desdeAlumno = delAlumno(e.alumno().token(), "?semana=" + semana()).andReturn().getResponse()
				.getContentAsString();

		String desdeCoach = delCoach(e.tokenCoach(), e.alumno().id(), "?semana=" + semana()).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();

		assertThat(desdeCoach).isEqualTo(desdeAlumno);
		delCoach(tokenOtroCoach, e.alumno().id(), "").andExpect(status().isNotFound())
				.andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));
		delCoach(tokenOtroCoach, UUID.randomUUID(), "").andExpect(status().isNotFound())
				.andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));
		assertThat(resumenesGuardados(e.alumno().id())).isEqualTo(1);
	}

	@Test
	void elCoachNoVeUnAlumnoPausadoNiUnoSinConsentimiento() throws Exception {
		String tokenCoach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado pausado = alumnoDe(tokenCoach, "pausado@ejemplo.com", true);
		AlumnoCreado sinConsentimiento = alumnoDe(tokenCoach, "sin@ejemplo.com", false);
		jdbc.update("UPDATE alumno SET estado = 'PAUSADO' WHERE id = ?", pausado.id());

		delCoach(tokenCoach, pausado.id(), "").andExpect(status().isNotFound());
		delCoach(tokenCoach, sinConsentimiento.id(), "").andExpect(status().isNotFound());
		assertThat(resumenesGuardados(pausado.id()) + resumenesGuardados(sinConsentimiento.id())).isZero();
	}

	@Test
	void unAlumnoSinConsentimientoNoLeeSuResumenPorqueIncluyePeso() throws Exception {
		AlumnoCreado juan = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com", false);

		delAlumno(juan.token(), deLaSemana()).andExpect(status().isConflict())
				.andExpect(jsonPath("$.codigo").value("CONSENTIMIENTO_REQUERIDO"));
	}

	@Test
	void unaSemanaSinActividadSeGuardaConCerosYSinVariacionDePeso() throws Exception {
		AlumnoCreado juan = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com", true);

		delAlumno(juan.token(), "?semana=" + semana().minusWeeks(1)).andExpect(status().isOk())
				.andExpect(jsonPath("$.entrenamientos").value(0)).andExpect(jsonPath("$.series").value(0))
				.andExpect(jsonPath("$.volumenKg").value(0.0)).andExpect(jsonPath("$.comidasRegistradas").value(0))
				.andExpect(jsonPath("$.comidasAsignadas").value(0))
				.andExpect(jsonPath("$.adherenciaAlimentaria").value(nullValue()))
				.andExpect(jsonPath("$.rachaAlCierre").value(0)).andExpect(jsonPath("$.variacionPesoKg").value(nullValue()));
		assertThat(resumenesGuardados(juan.id())).isEqualTo(1);
	}

	@Test
	void sinPesoPrevioLaVariacionEsNullAunqueLaSemanaTengaPeso() throws Exception {
		AlumnoCreado juan = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com", true);
		peso(juan.id(), semana().plusDays(2), "79.5");

		delAlumno(juan.token(), deLaSemana()).andExpect(status().isOk()).andExpect(jsonPath("$.variacionPesoKg").value(nullValue()));
	}

	@Test
	void laVariacionDePesoNoSeGuardaYAlBorrarElPesoLaFotoYCongeladaDejaDeMostrarla() throws Exception {
		Escenario e = semanaCompleta();
		String primera = delAlumno(e.alumno().token(), deLaSemana()).andExpect(jsonPath("$.variacionPesoKg").value(-0.8))
				.andReturn().getResponse().getContentAsString();
		assertThat(resumenesGuardados(e.alumno().id())).isEqualTo(1);

		// El alumno borra los pesos de esa semana: la fila congelada sigue igual pero el coach ya no ve la variación.
		jdbc.update("DELETE FROM registro_peso WHERE alumno_id = ? AND fecha >= ?", e.alumno().id(),
				Date.valueOf(semana()));
		String segunda = delCoach(e.tokenCoach(), e.alumno().id(), deLaSemana()).andExpect(status().isOk())
				.andExpect(jsonPath("$.variacionPesoKg").value(nullValue())).andReturn().getResponse()
				.getContentAsString();

		assertThat(JsonPath.<Integer>read(segunda, "$.entrenamientos")).isEqualTo(2);
		assertThat(JsonPath.<String>read(segunda, "$.calculadoEn")).isEqualTo(JsonPath.<String>read(primera, "$.calculadoEn"));
		assertThat(resumenesGuardados(e.alumno().id())).isEqualTo(1);
	}

	@Test
	void laTablaResumenSemanalYaNoTieneColumnaDeVariacionDePeso() {
		Integer columnas = jdbc.queryForObject("SELECT count(*) FROM information_schema.columns "
				+ "WHERE table_name = 'resumen_semanal' AND column_name LIKE '%peso%'", Integer.class);

		assertThat(columnas).isZero();
	}

	// ---- 204 y 400 ----

	@Test
	void laSemanaEnCursoLaFuturaLaAnteriorAlConsentimientoYLaDeHaceMasDeDoceSemanasDan204SinCuerpo() throws Exception {
		AlumnoCreado juan = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com", true);
		LocalDate lunesActual = semana().plusWeeks(2);

		for (LocalDate lunes : List.of(lunesActual, lunesActual.plusWeeks(1), lunesActual.minusWeeks(13))) {
			delAlumno(juan.token(), "?semana=" + lunes).andExpect(status().isNoContent()).andExpect(content().string(""));
		}
		// Consentimiento esta semana: ya no hay ninguna semana cerrada con datos de salud.
		jdbc.update("UPDATE alumno SET consentimiento_en = now() WHERE id = ?", juan.id());
		delAlumno(juan.token(), deLaSemana()).andExpect(status().isNoContent()).andExpect(content().string(""));
		assertThat(resumenesGuardados(juan.id())).isZero();
	}

	@Test
	void unaSemanaQueNoEsLunesOConFormatoInvalidoDa400() throws Exception {
		String tokenCoach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado juan = alumnoDe(tokenCoach, "juan@ejemplo.com", true);

		for (String query : List.of("?semana=" + semana().plusDays(1), "?semana=26-10-2026", "?semana=ayer", "?semana=")) {
			delAlumno(juan.token(), query).andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.codigo").value("VALIDACION"));
			delCoach(tokenCoach, juan.id(), query).andExpect(status().isBadRequest());
		}
		assertThat(resumenesGuardados(juan.id())).isZero();
	}

	// ---- la foto ----

	@Test
	void elResumenEstaCongeladoUnaSegundaLecturaNoCambiaTrasUnEventoNuevoDeEsaSemana() throws Exception {
		Escenario e = semanaCompleta();
		String primera = delAlumno(e.alumno().token(), deLaSemana()).andReturn().getResponse().getContentAsString();

		comida(e.alumno().id(), semana().plusDays(3));
		comida(e.alumno().id(), semana().plusDays(3));
		peso(e.alumno().id(), semana().plusDays(3), "70.0");
		String segunda = delAlumno(e.alumno().token(), deLaSemana()).andReturn().getResponse().getContentAsString();

		assertThat(segunda).isEqualTo(primera);
		assertThat(JsonPath.<Integer>read(segunda, "$.comidasRegistradas")).isEqualTo(2);
		assertThat(resumenesGuardados(e.alumno().id())).isEqualTo(1);
	}

	@Test
	void variasLecturasConcurrentesDeLaMismaSemanaCreanUnaSolaFilaYDevuelvenLaMismaFoto() throws Exception {
		Escenario e = semanaCompleta();
		int lectores = 8;
		ExecutorService pool = Executors.newFixedThreadPool(lectores);
		CountDownLatch largada = new CountDownLatch(1);
		List<Future<MvcResult>> lecturas = new ArrayList<>();
		for (int i = 0; i < lectores; i++) {
			lecturas.add(pool.submit(() -> {
				largada.await();
				return delAlumno(e.alumno().token(), deLaSemana()).andReturn();
			}));
		}
		largada.countDown();
		List<String> cuerpos = new ArrayList<>();
		for (Future<MvcResult> lectura : lecturas) {
			MvcResult resultado = lectura.get();
			assertThat(resultado.getResponse().getStatus()).isEqualTo(200);
			cuerpos.add(resultado.getResponse().getContentAsString());
		}
		pool.shutdown();

		assertThat(cuerpos).hasSize(lectores).containsOnly(cuerpos.get(0));
		assertThat(resumenesGuardados(e.alumno().id())).isEqualTo(1);
	}

	@Test
	void laFilaGuardadaNoSePuedeModificarNiBorrarPorElTrigger() throws Exception {
		Escenario e = semanaCompleta();
		delAlumno(e.alumno().token(), deLaSemana()).andExpect(status().isOk());

		assertThatThrownBy(() -> jdbc.update("UPDATE resumen_semanal SET entrenamientos = 9 WHERE alumno_id = ?",
				e.alumno().id())).isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("son historicas");
		assertThatThrownBy(() -> jdbc.update("DELETE FROM resumen_semanal WHERE alumno_id = ?", e.alumno().id()))
				.isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("son historicas");
		assertThat(jdbc.queryForObject("SELECT entrenamientos FROM resumen_semanal WHERE alumno_id = ?", Integer.class,
				e.alumno().id())).isEqualTo(2);
	}

	@Test
	void losCheckYLaUniqueDeLaTablaRechazanNegativosYDuplicados() throws Exception {
		Escenario e = semanaCompleta();
		delAlumno(e.alumno().token(), deLaSemana()).andExpect(status().isOk());
		String insertar = "INSERT INTO resumen_semanal (id, alumno_id, semana_inicio, entrenamientos, series, volumen_kg, "
				+ "comidas_registradas, comidas_asignadas, racha_al_cierre, calculado_en) "
				+ "VALUES (?, ?, ?, ?, 0, 0, 0, 0, 0, now())";

		assertThatThrownBy(() -> jdbc.update(insertar, UUID.randomUUID(), e.alumno().id(), Date.valueOf(semana()), 0))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update(insertar, UUID.randomUUID(), e.alumno().id(),
				Date.valueOf(semana().minusWeeks(1)), -1)).isInstanceOf(DataIntegrityViolationException.class);
	}

	// ---- zona horaria ----

	@Test
	void laSemanaCerradaSeCortaConLaZonaDelAlumno() throws Exception {
		AlumnoCreado juan = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com", true);
		ZoneId zona = ZoneId.of("Pacific/Kiritimati");
		jdbc.update("UPDATE alumno SET zona_horaria = ? WHERE id = ?", zona.getId(), juan.id());
		LocalDate esperado = LocalDate.now(zona).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1);

		delAlumno(juan.token(), "").andExpect(status().isOk())
				.andExpect(jsonPath("$.semanaInicio").value(esperado.toString()));
	}

	// ---- autorización por rol ----

	@Test
	void cadaEndpointExigeSuRolYElToken() throws Exception {
		Escenario e = semanaCompleta();

		delAlumno(e.tokenCoach(), "").andExpect(status().isForbidden());
		delCoach(e.alumno().token(), e.alumno().id(), "").andExpect(status().isForbidden());
		mockMvc.perform(get("/api/alumno/engagement/resumen-semanal")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/alumnos/" + e.alumno().id() + "/resumen-semanal")).andExpect(status().isUnauthorized());
	}
}
