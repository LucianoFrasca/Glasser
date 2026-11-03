package com.glasser.domain.engagement.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Date;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.UUID;

import com.glasser.TestcontainersConfiguration;
import com.glasser.domain.engagement.repository.AlertaInactividadRepository;
import com.glasser.domain.engagement.service.TableroService;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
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
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Tablero y alertas del coach contra PostgreSQL real (Testcontainers): V12 sobre V11, quién entra al tablero,
 * adherencia con y sin plan, generación idempotente de alertas, alerta vista que no se regenera en la semana pero sí
 * en la siguiente, aislamiento coach contra coach en los tres endpoints, constraints de la tabla y cantidad de
 * consultas con 30 alumnos. Los alumnos se insertan por SQL (no por la API) para no pagar un BCrypt por cada uno.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class TableroIntegrationTests {

	private static final String PASSWORD_COACH = "una-contraseña-larga";
	private static final ZoneId BUENOS_AIRES = ZoneId.of("America/Argentina/Buenos_Aires");
	/** Tope de consultas del tablero: alumnos, actividad, comidas del plan, alta de alertas y alertas abiertas. */
	private static final int MAXIMO_DE_CONSULTAS = 5;

	@Autowired
	private AlertaInactividadRepository alertaRepository;
	@Autowired
	private TransactionTemplate transacciones;
	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private JdbcTemplate jdbc;
	@Autowired
	private TableroService tableroService;
	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@BeforeEach
	@AfterEach
	void limpiar() {
		jdbc.execute("TRUNCATE evento_actividad, alerta_inactividad, alimento_consumido, registro_libre_comida, "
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

	private record CoachCreado(String token, UUID id) {
	}

	private CoachCreado coachNuevo(String email) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/auth/registro-coach").contentType(MediaType.APPLICATION_JSON)
				.content("{\"nombre\":\"Coach\",\"email\":\"" + email + "\",\"password\":\"" + PASSWORD_COACH + "\"}"))
				.andReturn();
		UUID coachId = jdbc.queryForObject("SELECT c.id FROM coach c JOIN usuario u ON u.id = c.usuario_id "
				+ "WHERE u.email = ?", UUID.class, email);
		return new CoachCreado(json(result, "$.accessToken"), coachId);
	}

	/** Alumno insertado por SQL, con consentimiento aceptado hace 30 días si {@code conConsentimiento}. */
	private UUID alumno(UUID coachId, String nombre, String estado, boolean conConsentimiento) {
		UUID usuarioId = UUID.randomUUID();
		UUID alumnoId = UUID.randomUUID();
		jdbc.update("INSERT INTO usuario (id, email, password_hash, rol, nombre, creado_en) "
				+ "VALUES (?, ?, 'no-se-usa', 'ALUMNO', ?, now())", usuarioId, nombre + usuarioId + "@ejemplo.com", nombre);
		jdbc.update("INSERT INTO alumno (id, usuario_id, coach_id, estado, consentimiento_en, creado_en) VALUES "
				+ "(?, ?, ?, ?, " + (conConsentimiento ? "now() - interval '30 days'" : "NULL") + ", now())", alumnoId,
				usuarioId, coachId, estado);
		return alumnoId;
	}

	private UUID activo(UUID coachId, String nombre) {
		return alumno(coachId, nombre, "ACTIVO", true);
	}

	private static LocalDate hoy() {
		return LocalDate.now(BUENOS_AIRES);
	}

	private static LocalDate lunes() {
		return hoy().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
	}

	private void evento(UUID alumnoId, String tipo, LocalDate fechaLocal) {
		jdbc.update("INSERT INTO evento_actividad (id, alumno_id, tipo, referencia_id, ocurrido_en, fecha_local) "
				+ "VALUES (?, ?, ?, ?, now(), ?)", UUID.randomUUID(), alumnoId, tipo, UUID.randomUUID(),
				Date.valueOf(fechaLocal));
	}

	/** Plan vigente con dos comidas el lunes: el lunes ya transcurrió en cualquier día de la semana. */
	private void planConDosComidasElLunes(UUID alumnoId) {
		UUID plan = UUID.randomUUID();
		UUID version = UUID.randomUUID();
		UUID dia = UUID.randomUUID();
		jdbc.update("INSERT INTO plan_alimentacion (id, alumno_id, creado_en) VALUES (?, ?, now())", plan, alumnoId);
		jdbc.update("INSERT INTO version_plan (id, plan_id, numero, fecha_inicio) VALUES (?, ?, 1, now())", version, plan);
		jdbc.update("INSERT INTO dia_plan (id, version_plan_id, dia_semana, kcal, proteinas, carbohidratos, grasas) "
				+ "VALUES (?, ?, 'LUNES', 0, 0, 0, 0)", dia, version);
		jdbc.update("INSERT INTO comida_planificada (id, dia_plan_id, nombre, orden) VALUES (?, ?, 'Desayuno', 0), "
				+ "(?, ?, 'Almuerzo', 1)", UUID.randomUUID(), dia, UUID.randomUUID(), dia);
	}

	private ResultActions tablero(String token) throws Exception {
		return mockMvc.perform(get("/api/coach/tablero").header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
	}

	private ResultActions alertas(String token, UUID alumnoId) throws Exception {
		return mockMvc.perform(get("/api/alumnos/" + alumnoId + "/alertas").header(HttpHeaders.AUTHORIZATION,
				"Bearer " + token));
	}

	private ResultActions vista(String token, UUID alumnoId, Object alertaId) throws Exception {
		return mockMvc.perform(post("/api/alumnos/" + alumnoId + "/alertas/" + alertaId + "/vista")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
	}

	private int alertas(UUID alumnoId, String tipo) {
		return jdbc.queryForObject("SELECT count(*) FROM alerta_inactividad WHERE alumno_id = ? AND tipo = ?",
				Integer.class, alumnoId, tipo);
	}

	private UUID alertaDe(UUID alumnoId, String tipo) {
		return jdbc.queryForObject("SELECT id FROM alerta_inactividad WHERE alumno_id = ? AND tipo = ?", UUID.class,
				alumnoId, tipo);
	}

	// ---- quién entra al tablero ----

	@Test
	void pausadosBajasInvitadosYSinConsentimientoNoAparecenNiGeneranAlertas() throws Exception {
		CoachCreado coach = coachNuevo("coach@ejemplo.com");
		UUID activo = activo(coach.id(), "Activo");
		List<UUID> fuera = List.of(alumno(coach.id(), "Pausado", "PAUSADO", true),
				alumno(coach.id(), "Baja", "BAJA", true), alumno(coach.id(), "Invitado", "INVITADO", false),
				alumno(coach.id(), "SinConsentimiento", "ACTIVO", false));
		evento(activo, "COMIDA_REGISTRADA", hoy().minusDays(6));
		fuera.forEach(id -> evento(id, "COMIDA_REGISTRADA", hoy().minusDays(6)));

		tablero(coach.token()).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)))
				.andExpect(jsonPath("$[0].alumnoId").value(activo.toString()))
				.andExpect(jsonPath("$[0].nombre").value("Activo")).andExpect(jsonPath("$[0].inactivo").value(true));

		assertThat(alertas(activo, "INACTIVIDAD")).isEqualTo(1);
		fuera.forEach(id -> assertThat(alertas(id, "INACTIVIDAD")).isZero());
		assertThat(jdbc.queryForObject("SELECT count(*) FROM alerta_inactividad", Integer.class))
				.isEqualTo(jdbc.queryForObject("SELECT count(*) FROM alerta_inactividad WHERE alumno_id = ?",
						Integer.class, activo));
	}

	// ---- contenido de la fila ----

	@Test
	void laFilaTraeEntrenamientosAdherenciaRachaYUltimaActividadSinPesoNiDatosDeSalud() throws Exception {
		CoachCreado coach = coachNuevo("coach@ejemplo.com");
		UUID juan = activo(coach.id(), "Juan");
		planConDosComidasElLunes(juan);
		evento(juan, "ENTRENAMIENTO_FINALIZADO", lunes());
		evento(juan, "COMIDA_REGISTRADA", lunes());
		evento(juan, "PESO_REGISTRADO", lunes());

		tablero(coach.token()).andExpect(status().isOk()).andExpect(jsonPath("$[0].entrenamientosSemana").value(1))
				.andExpect(jsonPath("$[0].adherenciaAlimentaria").value(0.5))
				.andExpect(jsonPath("$[0].ultimaActividad").value(lunes().toString()))
				.andExpect(jsonPath("$[0].peso").doesNotExist()).andExpect(jsonPath("$[0].kg").doesNotExist());
	}

	@Test
	void sinPlanVigenteLaAdherenciaEsNull() throws Exception {
		CoachCreado coach = coachNuevo("coach@ejemplo.com");
		UUID juan = activo(coach.id(), "Juan");
		evento(juan, "COMIDA_REGISTRADA", lunes());

		tablero(coach.token()).andExpect(status().isOk()).andExpect(jsonPath("$[0].adherenciaAlimentaria").value(nullValue()));
	}

	// ---- alertas: idempotencia y semana ----

	@Test
	void leerElTableroDosVecesNoDuplicaLasAlertas() throws Exception {
		CoachCreado coach = coachNuevo("coach@ejemplo.com");
		UUID juan = activo(coach.id(), "Juan");
		evento(juan, "COMIDA_REGISTRADA", hoy().minusDays(5));

		tablero(coach.token()).andExpect(status().isOk());
		tablero(coach.token()).andExpect(status().isOk())
				.andExpect(jsonPath("$[0].alertas[?(@.tipo=='INACTIVIDAD')]", hasSize(1)))
				.andExpect(jsonPath("$[0].alertas[?(@.tipo=='INACTIVIDAD')].valor", contains(5)));

		assertThat(alertas(juan, "INACTIVIDAD")).isEqualTo(1);
	}

	@Test
	void unaAlertaVistaNoSeRegeneraEnLaMismaSemanaPeroSiEnLaSiguiente() throws Exception {
		CoachCreado coach = coachNuevo("coach@ejemplo.com");
		UUID juan = activo(coach.id(), "Juan");
		evento(juan, "COMIDA_REGISTRADA", hoy().minusDays(5));
		tablero(coach.token()).andExpect(status().isOk());
		UUID alerta = alertaDe(juan, "INACTIVIDAD");

		vista(coach.token(), juan, alerta).andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("VISTA"));
		tablero(coach.token()).andExpect(status().isOk())
				.andExpect(jsonPath("$[0].alertas[?(@.tipo=='INACTIVIDAD')]", hasSize(0)));
		assertThat(alertas(juan, "INACTIVIDAD")).isEqualTo(1);

		// La semana siguiente: la vista queda en la semana anterior y la lectura crea una nueva.
		jdbc.update("UPDATE alerta_inactividad SET semana_inicio = semana_inicio - 7 WHERE id = ?", alerta);
		tablero(coach.token()).andExpect(status().isOk())
				.andExpect(jsonPath("$[0].alertas[?(@.tipo=='INACTIVIDAD')]", hasSize(1)));
		assertThat(alertas(juan, "INACTIVIDAD")).isEqualTo(2);
	}

	@Test
	void unaRachaDeTresDiasCortadaGeneraRachaPerdidaConElLargoYSinDuplicarLaInactividad() throws Exception {
		CoachCreado coach = coachNuevo("coach@ejemplo.com");
		UUID juan = activo(coach.id(), "Juan");
		evento(juan, "ENTRENAMIENTO_FINALIZADO", hoy().minusDays(8));
		evento(juan, "COMIDA_REGISTRADA", hoy().minusDays(7));
		evento(juan, "COMIDA_REGISTRADA", hoy().minusDays(6));

		tablero(coach.token()).andExpect(status().isOk())
				.andExpect(jsonPath("$[0].rachaActual").value(0))
				.andExpect(jsonPath("$[0].alertas[?(@.tipo=='RACHA_PERDIDA')].valor", contains(3)))
				.andExpect(jsonPath("$[0].alertas[?(@.tipo=='INACTIVIDAD')].valor", contains(6)));
	}

	// ---- aislamiento ----

	@Test
	void unCoachNoVeAlumnosAlertasNiMarcaVistaLasDeOtroCoach() throws Exception {
		CoachCreado coachA = coachNuevo("a@ejemplo.com");
		CoachCreado coachB = coachNuevo("b@ejemplo.com");
		UUID deA = activo(coachA.id(), "DeA");
		UUID otroDeA = activo(coachA.id(), "OtroDeA");
		UUID deB = activo(coachB.id(), "DeB");
		evento(deA, "COMIDA_REGISTRADA", hoy().minusDays(6));
		evento(otroDeA, "COMIDA_REGISTRADA", hoy().minusDays(6));
		evento(deB, "COMIDA_REGISTRADA", hoy().minusDays(6));
		tablero(coachA.token()).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)));
		tablero(coachB.token()).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)))
				.andExpect(jsonPath("$[0].alumnoId").value(deB.toString()));
		UUID alertaDeA = alertaDe(deA, "INACTIVIDAD");

		alertas(coachB.token(), deA).andExpect(status().isNotFound()).andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));
		vista(coachB.token(), deA, alertaDeA).andExpect(status().isNotFound());
		// Una alerta propia pero bajo otro alumno, o con un id que no existe, tampoco aparece.
		vista(coachA.token(), otroDeA, alertaDeA).andExpect(status().isNotFound());
		vista(coachA.token(), deA, UUID.randomUUID()).andExpect(status().isNotFound());

		assertThat(jdbc.queryForObject("SELECT estado FROM alerta_inactividad WHERE id = ?", String.class, alertaDeA))
				.isEqualTo("ABIERTA");
		alertas(coachA.token(), deA).andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(alertaDeA.toString()));
	}

	@Test
	void unEventoAnteriorALaVentanaDe400DiasNoEntraAlCalculoDelTablero() throws Exception {
		CoachCreado coach = coachNuevo("coach@ejemplo.com");
		UUID viejo = activo(coach.id(), "Viejo");
		UUID reciente = activo(coach.id(), "Reciente");
		evento(viejo, "COMIDA_REGISTRADA", hoy().minusDays(450));
		evento(reciente, "COMIDA_REGISTRADA", hoy().minusDays(380));

		tablero(coach.token()).andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.alumnoId == '" + viejo + "')].ultimaActividad", contains(nullValue())))
				.andExpect(jsonPath("$[?(@.alumnoId == '" + reciente + "')].ultimaActividad",
						contains(hoy().minusDays(380).toString())));
	}

	@Test
	void elUpdateCondicionalDeVistaSoloCambiaUnaAlertaAbiertaYNoPisaLaVistaEn() throws Exception {
		CoachCreado coach = coachNuevo("coach@ejemplo.com");
		UUID juan = activo(coach.id(), "Juan");
		evento(juan, "COMIDA_REGISTRADA", hoy().minusDays(6));
		tablero(coach.token()).andExpect(status().isOk());
		UUID alerta = alertaDe(juan, "INACTIVIDAD");
		Instant primero = Instant.parse("2026-10-30T10:00:00Z");

		int primera = transacciones.execute(s -> alertaRepository.marcarVistaSiAbierta(alerta, primero));
		int segunda = transacciones.execute(s -> alertaRepository.marcarVistaSiAbierta(alerta, primero.plusSeconds(60)));

		assertThat(primera).isEqualTo(1);
		assertThat(segunda).isZero();
		assertThat(jdbc.queryForObject("SELECT vista_en FROM alerta_inactividad WHERE id = ?", java.sql.Timestamp.class,
				alerta).toInstant()).isEqualTo(primero);
	}

	@Test
	void marcarVistaDosVecesDa200ConElMismoMomento() throws Exception {
		CoachCreado coach = coachNuevo("coach@ejemplo.com");
		UUID juan = activo(coach.id(), "Juan");
		evento(juan, "COMIDA_REGISTRADA", hoy().minusDays(6));
		tablero(coach.token()).andExpect(status().isOk());
		UUID alerta = alertaDe(juan, "INACTIVIDAD");

		MvcResult primera = vista(coach.token(), juan, alerta).andExpect(status().isOk()).andReturn();
		MvcResult segunda = vista(coach.token(), juan, alerta).andExpect(status().isOk()).andReturn();

		assertThat(json(segunda, "$.vistaEn")).isEqualTo(json(primera, "$.vistaEn"));
	}

	@Test
	void unAlumnoNoPuedeUsarLosEndpointsDelCoach() throws Exception {
		CoachCreado coach = coachNuevo("coach@ejemplo.com");
		UUID juan = activo(coach.id(), "Juan");
		MvcResult alta = mockMvc.perform(post("/api/alumnos").contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + coach.token())
				.content("{\"nombre\":\"Ana\",\"email\":\"ana@ejemplo.com\"}")).andReturn();
		MvcResult login = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"ana@ejemplo.com\",\"password\":\"" + json(alta, "$.passwordProvisoria") + "\"}"))
				.andReturn();
		String tokenAlumno = json(login, "$.accessToken");

		tablero(tokenAlumno).andExpect(status().isForbidden());
		alertas(tokenAlumno, juan).andExpect(status().isForbidden());
		vista(tokenAlumno, juan, UUID.randomUUID()).andExpect(status().isForbidden());
		mockMvc.perform(get("/api/coach/tablero")).andExpect(status().isUnauthorized());
	}

	// ---- constraints de V12 ----

	@Test
	void laBaseRechazaTipoOEstadoInvalidosYUnaSegundaAlertaDeLaMismaSemana() throws Exception {
		CoachCreado coach = coachNuevo("coach@ejemplo.com");
		UUID juan = activo(coach.id(), "Juan");
		String insertar = "INSERT INTO alerta_inactividad (id, alumno_id, tipo, semana_inicio, estado, creada_en, vista_en) "
				+ "VALUES (?, ?, ?, ?, ?, now(), %s)";
		Date semana = Date.valueOf(lunes());
		jdbc.update(insertar.formatted("NULL"), UUID.randomUUID(), juan, "INACTIVIDAD", semana, "ABIERTA");

		assertThatThrownBy(() -> jdbc.update(insertar.formatted("NULL"), UUID.randomUUID(), juan, "INACTIVIDAD", semana,
				"ABIERTA")).isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update(insertar.formatted("NULL"), UUID.randomUUID(), juan, "PESO_SIN_CARGAR",
				semana, "ABIERTA")).isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update(insertar.formatted("NULL"), UUID.randomUUID(), juan, "SIN_ENTRENAR",
				semana, "CERRADA")).isInstanceOf(DataIntegrityViolationException.class);
		// VISTA exige vista_en: el estado y el momento no pueden contradecirse.
		assertThatThrownBy(() -> jdbc.update(insertar.formatted("NULL"), UUID.randomUUID(), juan, "SIN_ENTRENAR",
				semana, "VISTA")).isInstanceOf(DataIntegrityViolationException.class);
	}

	// ---- cantidad de consultas ----

	@Test
	void elTableroDe30AlumnosSeResuelveConUnaCantidadFijaDeConsultasYNoUnaPorAlumno() throws Exception {
		CoachCreado coach = coachNuevo("coach@ejemplo.com");
		for (int i = 0; i < 30; i++) {
			UUID alumno = activo(coach.id(), "Alumno" + i);
			planConDosComidasElLunes(alumno);
			evento(alumno, "ENTRENAMIENTO_FINALIZADO", hoy().minusDays(7 + i % 5));
			evento(alumno, "COMIDA_REGISTRADA", hoy().minusDays(6 + i % 5));
		}
		Statistics estadisticas = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		estadisticas.setStatisticsEnabled(true);

		// Primera lectura: crea alertas para los 30. Segunda: no crea ninguna. Ambas con las mismas consultas.
		estadisticas.clear();
		assertThat(tableroService.tablero(coach.id())).hasSize(30);
		long primera = estadisticas.getPrepareStatementCount();
		estadisticas.clear();
		assertThat(tableroService.tablero(coach.id())).hasSize(30);
		long segunda = estadisticas.getPrepareStatementCount();
		estadisticas.setStatisticsEnabled(false);

		assertThat(primera).isLessThanOrEqualTo(MAXIMO_DE_CONSULTAS);
		assertThat(segunda).isLessThanOrEqualTo(MAXIMO_DE_CONSULTAS);
		assertThat(jdbc.queryForObject("SELECT count(DISTINCT alumno_id) FROM alerta_inactividad", Integer.class))
				.isEqualTo(30);
	}
}
