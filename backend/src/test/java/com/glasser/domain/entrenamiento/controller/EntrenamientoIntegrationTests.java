package com.glasser.domain.entrenamiento.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

import com.glasser.TestcontainersConfiguration;
import com.glasser.domain.auth.service.AccessTokenService;
import com.glasser.shared.security.LimiteDeCuerpoFilter;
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
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Entrenamientos contra PostgreSQL real (Testcontainers): idempotencia (incluida la carrera de dos pedidos
 * con el mismo id), aislamiento entre alumnos, versión derivada del día aunque esté cerrada, validaciones,
 * lock de la sesión, historial, permisos por rol, CHECK de la base y el contrato en {@code /v3/api-docs}.
 * Limpia las tablas de entrenamiento y de rutina antes y después de cada test porque las FK (sin cascada)
 * impiden que otros tests borren alumnos y coaches si quedaran filas.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class EntrenamientoIntegrationTests {

	private static final String PASSWORD_COACH = "una-contraseña-larga";
	private static final String BASE = "/api/alumno/entrenamientos";

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private JdbcTemplate jdbc;
	@Autowired
	private DataSource dataSource;
	@Autowired
	private JwtEncoder jwtEncoder;

	@BeforeEach
	@AfterEach
	void limpiar() {
		// TRUNCATE y no DELETE: los triggers de inmutabilidad rechazan el DELETE de filas del histórico de rutinas.
		jdbc.execute("TRUNCATE evento_actividad, serie_realizada, entrenamiento_realizado, ejercicio_rutina, dia_rutina, version_rutina, rutina");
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

	/** Alumno ya creado: su id y el access token que obtiene al loguearse con la contraseña provisoria. */
	private record AlumnoCreado(String id, String token) {
	}

	/** Alumno que ya aceptó el consentimiento de datos de salud (RNF-27): sin eso no puede registrar nada. */
	private AlumnoCreado alumnoDe(String tokenCoach, String email) throws Exception {
		AlumnoCreado alumno = alumnoSinConsentimientoDe(tokenCoach, email);
		aceptarConsentimiento(alumno);
		return alumno;
	}

	private void aceptarConsentimiento(AlumnoCreado alumno) throws Exception {
		mockMvc.perform(post("/api/alumno/consentimiento").contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + alumno.token()).content("{\"acepto\":true}"))
				.andExpect(status().isOk());
	}

	private AlumnoCreado alumnoSinConsentimientoDe(String tokenCoach, String email) throws Exception {
		MvcResult alta = mockMvc.perform(post("/api/alumnos").contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoach)
				.content("{\"nombre\":\"Alumno\",\"email\":\"" + email + "\"}")).andReturn();
		MvcResult login = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"" + email + "\",\"password\":\"" + json(alta, "$.passwordProvisoria") + "\"}"))
				.andReturn();
		return new AlumnoCreado(json(alta, "$.id"), json(login, "$.accessToken"));
	}

	private List<UUID> ejerciciosDelCatalogo(int cantidad) {
		return jdbc.queryForList("SELECT id FROM ejercicio ORDER BY nombre LIMIT ?", UUID.class, cantidad);
	}

	/** Ids de la rutina vigente de un alumno: dos días, el primero con dos ejercicios y el segundo con uno. */
	private record Rutina(String dia1, String planificado1, String planificado2, String dia2, String planificadoDelDia2,
			UUID ejercicio1, UUID ejercicio2, UUID ejercicio3) {
	}

	private String ejercicioJson(UUID id, boolean pideRir) {
		return "{\"ejercicioId\":\"" + id + "\",\"series\":4,\"repeticionesMin\":8,\"repeticionesMax\":12,"
				+ "\"descansoSegundos\":90,\"pideRir\":" + pideRir + "}";
	}

	private Rutina rutinaDe(String tokenCoach, AlumnoCreado alumno) throws Exception {
		List<UUID> ids = ejerciciosDelCatalogo(3);
		mockMvc.perform(put("/api/alumnos/" + alumno.id() + "/rutina").contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoach)
				.content("{\"dias\":[{\"nombre\":\"Día 1\",\"ejercicios\":[" + ejercicioJson(ids.get(0), true) + ","
						+ ejercicioJson(ids.get(1), false) + "]},{\"nombre\":\"Día 2\",\"ejercicios\":["
						+ ejercicioJson(ids.get(2), true) + "]}]}"))
				.andExpect(status().isOk());
		MvcResult rutina = mockMvc.perform(get("/api/alumno/rutina")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + alumno.token())).andReturn();
		return new Rutina(json(rutina, "$.dias[0].id"), json(rutina, "$.dias[0].ejercicios[0].id"),
				json(rutina, "$.dias[0].ejercicios[1].id"), json(rutina, "$.dias[1].id"),
				json(rutina, "$.dias[1].ejercicios[0].id"), ids.get(0), ids.get(1), ids.get(2));
	}

	private static Instant haceUnaHora() {
		return Instant.now().minus(1, ChronoUnit.HOURS);
	}

	private static String iniciarJson(UUID id, String diaId, Instant iniciadoEn) {
		return "{\"id\":\"" + id + "\",\"diaRutinaId\":\"" + diaId + "\",\"iniciadoEn\":\"" + iniciadoEn + "\"}";
	}

	/** Los valores de peso, orden, etc. se pasan tal cual al JSON, así un test puede mandar uno inválido. */
	private static String serieJson(UUID id, UUID ejercicioId, String ejercicioRutinaId, Object orden, Object peso,
			Object repeticiones, Object rir, Instant realizadaEn) {
		return "{\"id\":\"" + id + "\",\"ejercicioId\":\"" + ejercicioId + "\",\"ejercicioRutinaId\":"
				+ (ejercicioRutinaId == null ? "null" : "\"" + ejercicioRutinaId + "\"") + ",\"orden\":" + orden
				+ ",\"pesoKg\":" + peso + ",\"repeticiones\":" + repeticiones + ",\"rir\":" + rir
				+ ",\"realizadaEn\":\"" + realizadaEn + "\"}";
	}

	private static String serieJson(UUID id, Rutina rutina, int orden) {
		return serieJson(id, rutina.ejercicio1(), rutina.planificado1(), orden, "80.5", 10, 2,
				Instant.now().minus(50, ChronoUnit.MINUTES));
	}

	private ResultActions iniciar(String token, String cuerpo) throws Exception {
		return mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + token).content(cuerpo));
	}

	private ResultActions registrarSerie(String token, Object entrenamientoId, String cuerpo) throws Exception {
		return mockMvc.perform(post(BASE + "/" + entrenamientoId + "/series").contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + token).content(cuerpo));
	}

	private ResultActions finalizar(String token, Object entrenamientoId, Instant finalizadoEn) throws Exception {
		return mockMvc.perform(post(BASE + "/" + entrenamientoId + "/finalizar")
				.contentType(MediaType.APPLICATION_JSON).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
				.content("{\"finalizadoEn\":\"" + finalizadoEn + "\"}"));
	}

	private ResultActions historial(String token, String query) throws Exception {
		return mockMvc.perform(get(BASE + query).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
	}

	/** Inicia una sesión del día 1 y devuelve su id. */
	private UUID sesionDe(AlumnoCreado alumno, Rutina rutina) throws Exception {
		UUID id = UUID.randomUUID();
		iniciar(alumno.token(), iniciarJson(id, rutina.dia1(), haceUnaHora())).andExpect(status().isCreated());
		return id;
	}

	private int cantidad(String tabla) {
		return jdbc.queryForObject("SELECT count(*) FROM " + tabla, Integer.class);
	}

	private String tokenSinClaimDeIdentidad(String rol) {
		Instant ahora = Instant.now();
		JwtClaimsSet claims = JwtClaimsSet.builder().subject(UUID.randomUUID().toString())
				.claim(AccessTokenService.CLAIM_ROL, rol).issuedAt(ahora).expiresAt(ahora.plusSeconds(900)).build();
		return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
				.getTokenValue();
	}

	/** Corre la misma tarea en {@code hilos} hilos que arrancan juntos y devuelve el status de cada uno. */
	private List<Integer> enParalelo(int hilos, Callable<Integer> tarea) throws Exception {
		ExecutorService pool = Executors.newFixedThreadPool(hilos);
		try {
			CountDownLatch salida = new CountDownLatch(1);
			List<Future<Integer>> futuros = new ArrayList<>();
			for (int i = 0; i < hilos; i++) {
				futuros.add(pool.submit(() -> {
					salida.await();
					return tarea.call();
				}));
			}
			salida.countDown();
			List<Integer> codigos = new ArrayList<>();
			for (Future<Integer> futuro : futuros) {
				codigos.add(futuro.get(30, TimeUnit.SECONDS));
			}
			return codigos;
		}
		finally {
			pool.shutdownNow();
		}
	}

	// ---- idempotencia ----

	@Test
	void iniciarElMismoEntrenamientoDosVecesDa201LuegoElMismo200ConLaMismaRespuestaYUnaSolaFila() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);
		UUID id = UUID.randomUUID();
		String cuerpo = iniciarJson(id, rutina.dia1(), haceUnaHora());

		MvcResult primera = iniciar(alumno.token(), cuerpo).andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(id.toString()))
				.andExpect(jsonPath("$.diaRutinaId").value(rutina.dia1()))
				.andExpect(jsonPath("$.versionRutina").value(1))
				.andExpect(jsonPath("$.estado").value("EN_CURSO"))
				.andExpect(jsonPath("$.iniciadoEn").isNotEmpty())
				.andExpect(jsonPath("$.finalizadoEn").value(nullValue()))
				.andExpect(jsonPath("$.series", hasSize(0))).andReturn();
		MvcResult segunda = iniciar(alumno.token(), cuerpo).andExpect(status().isOk()).andReturn();

		assertThat(segunda.getResponse().getContentAsString()).isEqualTo(primera.getResponse().getContentAsString());
		assertThat(cantidad("entrenamiento_realizado")).isEqualTo(1);
	}

	@Test
	void sinConsentimientoElEntrenamientoLaSerieYLaFinalizacionDan409ConsentimientoRequeridoYNoGuardanNada()
			throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoSinConsentimientoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);
		UUID id = UUID.randomUUID();

		iniciar(alumno.token(), iniciarJson(id, rutina.dia1(), haceUnaHora())).andExpect(status().isConflict())
				.andExpect(jsonPath("$.codigo").value("CONSENTIMIENTO_REQUERIDO"));
		mockMvc.perform(post(BASE + "/" + id + "/series").contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + alumno.token())
				.content(serieJson(UUID.randomUUID(), rutina, 1)))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CONSENTIMIENTO_REQUERIDO"));
		mockMvc.perform(post(BASE + "/" + id + "/finalizar").contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + alumno.token())
				.content("{\"finalizadoEn\":\"" + haceUnaHora() + "\"}"))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CONSENTIMIENTO_REQUERIDO"));

		assertThat(cantidad("entrenamiento_realizado")).isZero();
		assertThat(cantidad("serie_realizada")).isZero();
	}

	@Test
	void despuesDeAceptarElConsentimientoElMismoEntrenamientoSeRegistra() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoSinConsentimientoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);
		String cuerpo = iniciarJson(UUID.randomUUID(), rutina.dia1(), haceUnaHora());
		iniciar(alumno.token(), cuerpo).andExpect(status().isConflict());

		aceptarConsentimiento(alumno);

		iniciar(alumno.token(), cuerpo).andExpect(status().isCreated());
	}

	@Test
	void unReintentoConOtroCuerpoNoModificaLaSesionYaCreada() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);
		UUID id = UUID.randomUUID();
		Instant inicio = haceUnaHora();
		iniciar(alumno.token(), iniciarJson(id, rutina.dia1(), inicio)).andExpect(status().isCreated());

		iniciar(alumno.token(), iniciarJson(id, rutina.dia2(), inicio.plusSeconds(600))).andExpect(status().isOk())
				.andExpect(jsonPath("$.diaRutinaId").value(rutina.dia1()));

		assertThat(jdbc.queryForObject("SELECT dia_rutina_id::text FROM entrenamiento_realizado", String.class))
				.isEqualTo(rutina.dia1());
		assertThat(cantidad("entrenamiento_realizado")).isEqualTo(1);
	}

	@Test
	void registrarLaMismaSerieDosVecesDa201LuegoElMismo200ConLaMismaRespuestaYUnaSolaFila() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);
		UUID sesion = sesionDe(alumno, rutina);
		UUID idSerie = UUID.randomUUID();
		String cuerpo = serieJson(idSerie, rutina, 1);

		MvcResult primera = registrarSerie(alumno.token(), sesion, cuerpo).andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(idSerie.toString()))
				.andExpect(jsonPath("$.ejercicioId").value(rutina.ejercicio1().toString()))
				.andExpect(jsonPath("$.ejercicioRutinaId").value(rutina.planificado1()))
				.andExpect(jsonPath("$.orden").value(1))
				.andExpect(jsonPath("$.pesoKg").value(80.5))
				.andExpect(jsonPath("$.repeticiones").value(10))
				.andExpect(jsonPath("$.rir").value(2)).andReturn();
		MvcResult segunda = registrarSerie(alumno.token(), sesion, cuerpo).andExpect(status().isOk()).andReturn();

		assertThat(segunda.getResponse().getContentAsString()).isEqualTo(primera.getResponse().getContentAsString());
		assertThat(cantidad("serie_realizada")).isEqualTo(1);
	}

	@Test
	void dosPostSimultaneosDeEntrenamientoConElMismoIdCreanUnaSolaSesionYNingunoDa500() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);
		String cuerpo = iniciarJson(UUID.randomUUID(), rutina.dia1(), haceUnaHora());

		List<Integer> codigos = enParalelo(6,
				() -> iniciar(alumno.token(), cuerpo).andReturn().getResponse().getStatus());

		assertThat(codigos).filteredOn(c -> c == 201).hasSize(1);
		assertThat(codigos).filteredOn(c -> c == 200).hasSize(5);
		assertThat(cantidad("entrenamiento_realizado")).isEqualTo(1);
	}

	@Test
	void dosPostSimultaneosDeSerieConElMismoIdGuardanUnaSolaSerieYNingunoDa500() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);
		UUID sesion = sesionDe(alumno, rutina);
		String cuerpo = serieJson(UUID.randomUUID(), rutina, 1);

		List<Integer> codigos = enParalelo(6,
				() -> registrarSerie(alumno.token(), sesion, cuerpo).andReturn().getResponse().getStatus());

		assertThat(codigos).filteredOn(c -> c == 201).hasSize(1);
		assertThat(codigos).filteredOn(c -> c == 200).hasSize(5);
		assertThat(cantidad("serie_realizada")).isEqualTo(1);
	}

	@Test
	void elMismoIdDeSerieEnviadoALaVezADosSesionesDistintasDa201Y404YNuncaUn500() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);

		// Cada sesión tiene su propio lock, así que los dos pedidos pueden llegar juntos al INSERT.
		for (int i = 0; i < 8; i++) {
			UUID unaSesion = sesionDe(alumno, rutina);
			UUID otraSesion = sesionDe(alumno, rutina);
			String cuerpo = serieJson(UUID.randomUUID(), rutina, 1);
			CountDownLatch salida = new CountDownLatch(1);
			ExecutorService pool = Executors.newFixedThreadPool(2);
			try {
				Future<Integer> enUna = pool.submit(() -> {
					salida.await();
					return registrarSerie(alumno.token(), unaSesion, cuerpo).andReturn().getResponse().getStatus();
				});
				Future<Integer> enOtra = pool.submit(() -> {
					salida.await();
					return registrarSerie(alumno.token(), otraSesion, cuerpo).andReturn().getResponse().getStatus();
				});
				salida.countDown();

				assertThat(List.of(enUna.get(30, TimeUnit.SECONDS), enOtra.get(30, TimeUnit.SECONDS)))
						.containsExactlyInAnyOrder(201, 404);
			}
			finally {
				pool.shutdownNow();
			}
		}
		assertThat(cantidad("serie_realizada")).isEqualTo(8);
	}

	// ---- aislamiento ----

	@Test
	void usarElIdDeLaSesionDeOtroAlumnoDa404YNoModificaNada() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado juan = alumnoDe(coach, "juan@ejemplo.com");
		AlumnoCreado lucia = alumnoDe(coach, "lucia@ejemplo.com");
		Rutina rutinaDeJuan = rutinaDe(coach, juan);
		Rutina rutinaDeLucia = rutinaDe(coach, lucia);
		UUID sesionDeJuan = sesionDe(juan, rutinaDeJuan);
		UUID serieDeJuan = UUID.randomUUID();
		registrarSerie(juan.token(), sesionDeJuan, serieJson(serieDeJuan, rutinaDeJuan, 1))
				.andExpect(status().isCreated());

		// Lucía intenta crear con el id de Juan (con su propio día), registrar en su sesión y finalizarla.
		iniciar(lucia.token(), iniciarJson(sesionDeJuan, rutinaDeLucia.dia1(), haceUnaHora()))
				.andExpect(status().isNotFound()).andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));
		registrarSerie(lucia.token(), sesionDeJuan, serieJson(UUID.randomUUID(), rutinaDeLucia, 2))
				.andExpect(status().isNotFound()).andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));
		finalizar(lucia.token(), sesionDeJuan, Instant.now()).andExpect(status().isNotFound());
		// Y con la serie de Juan en una sesión propia.
		UUID sesionDeLucia = sesionDe(lucia, rutinaDeLucia);
		registrarSerie(lucia.token(), sesionDeLucia, serieJson(serieDeJuan, rutinaDeLucia, 1))
				.andExpect(status().isNotFound());
		registrarSerie(lucia.token(), sesionDeJuan, serieJson(serieDeJuan, rutinaDeJuan, 1))
				.andExpect(status().isNotFound());

		assertThat(jdbc.queryForObject("SELECT alumno_id::text FROM entrenamiento_realizado WHERE id = ?",
				String.class, sesionDeJuan)).isEqualTo(juan.id());
		assertThat(jdbc.queryForObject("SELECT estado FROM entrenamiento_realizado WHERE id = ?", String.class,
				sesionDeJuan)).isEqualTo("EN_CURSO");
		assertThat(jdbc.queryForObject("SELECT entrenamiento_id FROM serie_realizada WHERE id = ?", UUID.class,
				serieDeJuan)).isEqualTo(sesionDeJuan);
		assertThat(cantidad("entrenamiento_realizado")).isEqualTo(2);
		assertThat(cantidad("serie_realizada")).isEqualTo(1);
	}

	@Test
	void unDiaDeLaRutinaDeOtroAlumnoDa404ConElMismoMensajeQueUnDiaInexistente() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado juan = alumnoDe(coach, "juan@ejemplo.com");
		AlumnoCreado lucia = alumnoDe(coach, "lucia@ejemplo.com");
		Rutina rutinaDeJuan = rutinaDe(coach, juan);
		rutinaDe(coach, lucia);

		MvcResult ajeno = iniciar(lucia.token(), iniciarJson(UUID.randomUUID(), rutinaDeJuan.dia1(), haceUnaHora()))
				.andExpect(status().isNotFound()).andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO")).andReturn();
		MvcResult inexistente = iniciar(lucia.token(),
				iniciarJson(UUID.randomUUID(), UUID.randomUUID().toString(), haceUnaHora()))
				.andExpect(status().isNotFound()).andReturn();

		assertThat(json(ajeno, "$.mensaje")).isEqualTo(json(inexistente, "$.mensaje"));
		assertThat(cantidad("entrenamiento_realizado")).isZero();
	}

	@Test
	void unAlumnoSinRutinaNoPuedeIniciarUnEntrenamiento() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado conRutina = alumnoDe(coach, "juan@ejemplo.com");
		AlumnoCreado sinRutina = alumnoDe(coach, "lucia@ejemplo.com");
		Rutina rutina = rutinaDe(coach, conRutina);

		iniciar(sinRutina.token(), iniciarJson(UUID.randomUUID(), rutina.dia1(), haceUnaHora()))
				.andExpect(status().isNotFound());
	}

	// ---- versionado (regla 4) ----

	@Test
	void unaSesionConElDiaDeUnaVersionYaCerradaSeAceptaYApuntaALaVersionVieja() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina v1 = rutinaDe(coach, alumno);
		// El coach guarda una v2 mientras el alumno entrenaba sin conexión con la v1.
		Rutina v2 = rutinaDe(coach, alumno);
		assertThat(v2.dia1()).isNotEqualTo(v1.dia1());
		UUID id = UUID.randomUUID();

		iniciar(alumno.token(), iniciarJson(id, v1.dia1(), haceUnaHora())).andExpect(status().isCreated())
				.andExpect(jsonPath("$.versionRutina").value(1))
				.andExpect(jsonPath("$.diaRutinaId").value(v1.dia1()));
		registrarSerie(alumno.token(), id, serieJson(UUID.randomUUID(), v1, 1)).andExpect(status().isCreated());
		UUID otraSesion = UUID.randomUUID();
		iniciar(alumno.token(), iniciarJson(otraSesion, v2.dia1(), haceUnaHora().plusSeconds(60)))
				.andExpect(status().isCreated()).andExpect(jsonPath("$.versionRutina").value(2));

		historial(alumno.token(), "").andExpect(status().isOk())
				.andExpect(jsonPath("$.contenido[0].id").value(otraSesion.toString()))
				.andExpect(jsonPath("$.contenido[0].versionRutina").value(2))
				.andExpect(jsonPath("$.contenido[1].id").value(id.toString()))
				.andExpect(jsonPath("$.contenido[1].versionRutina").value(1))
				.andExpect(jsonPath("$.contenido[1].series", hasSize(1)));
		assertThat(jdbc.queryForObject("""
				SELECT v.numero FROM entrenamiento_realizado e JOIN version_rutina v ON v.id = e.version_rutina_id
				WHERE e.id = ?
				""", Integer.class, id)).isEqualTo(1);
		assertThat(jdbc.queryForObject("""
				SELECT count(*) FROM version_rutina WHERE numero = 1 AND fecha_fin IS NOT NULL
				""", Integer.class)).isEqualTo(1);
	}

	// ---- ejercicios de la serie (D-37) ----

	@Test
	void unEjercicioPlanificadoDeOtroDiaDa400() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);
		UUID sesion = sesionDe(alumno, rutina);

		registrarSerie(alumno.token(), sesion, serieJson(UUID.randomUUID(), rutina.ejercicio3(),
				rutina.planificadoDelDia2(), 1, "60", 10, 2, haceUnaHora())).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"));
		registrarSerie(alumno.token(), sesion, serieJson(UUID.randomUUID(), rutina.ejercicio1(),
				UUID.randomUUID().toString(), 1, "60", 10, 2, haceUnaHora())).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"));

		assertThat(cantidad("serie_realizada")).isZero();
	}

	@Test
	void unEjercicioExtraSinPlanificadoSeGuardaConElEjercicioRutinaNull() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);
		UUID sesion = sesionDe(alumno, rutina);

		registrarSerie(alumno.token(), sesion, serieJson(UUID.randomUUID(), rutina.ejercicio3(), null, 1, "40", 12,
				null, haceUnaHora())).andExpect(status().isCreated())
				.andExpect(jsonPath("$.ejercicioId").value(rutina.ejercicio3().toString()))
				.andExpect(jsonPath("$.ejercicioRutinaId").value(nullValue()));

		assertThat(jdbc.queryForObject("SELECT ejercicio_rutina_id FROM serie_realizada", UUID.class)).isNull();
	}

	@Test
	void reemplazarUnEjercicioGuardaElRealizadoYElPlanificadoAlQueReemplaza() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);
		UUID sesion = sesionDe(alumno, rutina);

		registrarSerie(alumno.token(), sesion, serieJson(UUID.randomUUID(), rutina.ejercicio3(),
				rutina.planificado1(), 1, "50", 10, 1, haceUnaHora())).andExpect(status().isCreated())
				.andExpect(jsonPath("$.ejercicioId").value(rutina.ejercicio3().toString()))
				.andExpect(jsonPath("$.ejercicioRutinaId").value(rutina.planificado1()));

		assertThat(jdbc.queryForObject("SELECT ejercicio_id FROM serie_realizada", UUID.class))
				.isEqualTo(rutina.ejercicio3());
		assertThat(jdbc.queryForObject("SELECT ejercicio_rutina_id::text FROM serie_realizada", String.class))
				.isEqualTo(rutina.planificado1());
	}

	@Test
	void unEjercicioQueNoEstaEnElCatalogoDa400() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);
		UUID sesion = sesionDe(alumno, rutina);

		registrarSerie(alumno.token(), sesion, serieJson(UUID.randomUUID(), UUID.randomUUID(), null, 1, "40", 12,
				null, haceUnaHora())).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"));
	}

	// ---- validaciones ----

	@Test
	void unaSerieConValoresInvalidosDa400ConCodigoValidacionYNoGuardaNada() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);
		UUID sesion = sesionDe(alumno, rutina);
		Instant hecha = haceUnaHora();
		UUID ejercicio = rutina.ejercicio1();

		List<String> invalidas = List.of(
				serieJson(UUID.randomUUID(), ejercicio, null, 1, "-1", 10, 2, hecha),
				serieJson(UUID.randomUUID(), ejercicio, null, 1, "-0.01", 10, 2, hecha),
				serieJson(UUID.randomUUID(), ejercicio, null, 1, "1000", 10, 2, hecha),
				serieJson(UUID.randomUUID(), ejercicio, null, 1, "999.991", 10, 2, hecha),
				serieJson(UUID.randomUUID(), ejercicio, null, 1, "80", 0, 2, hecha),
				serieJson(UUID.randomUUID(), ejercicio, null, 1, "80", 101, 2, hecha),
				serieJson(UUID.randomUUID(), ejercicio, null, 1, "80", 10, 6, hecha),
				serieJson(UUID.randomUUID(), ejercicio, null, 1, "80", 10, -1, hecha),
				serieJson(UUID.randomUUID(), ejercicio, null, 0, "80", 10, 2, hecha),
				serieJson(UUID.randomUUID(), ejercicio, null, 201, "80", 10, 2, hecha),
				serieJson(UUID.randomUUID(), ejercicio, null, 1, "80", 10, 2, Instant.now().plus(10, ChronoUnit.MINUTES)),
				serieJson(UUID.randomUUID(), ejercicio, null, 1, "null", 10, 2, hecha),
				serieJson(UUID.randomUUID(), ejercicio, null, "null", "80", 10, 2, hecha));
		for (String cuerpo : invalidas) {
			registrarSerie(alumno.token(), sesion, cuerpo).andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.codigo").value("VALIDACION"));
		}

		assertThat(cantidad("serie_realizada")).isZero();
	}

	@Test
	void losLimitesExactosDeUnaSerieSeAceptanYElPesoCeroEsValido() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);
		UUID sesion = sesionDe(alumno, rutina);
		Instant hecha = haceUnaHora();
		UUID ejercicio = rutina.ejercicio1();

		registrarSerie(alumno.token(), sesion, serieJson(UUID.randomUUID(), ejercicio, null, 200, "999.99", 100, 5,
				hecha)).andExpect(status().isCreated()).andExpect(jsonPath("$.pesoKg").value(999.99));
		registrarSerie(alumno.token(), sesion, serieJson(UUID.randomUUID(), ejercicio, null, 1, "0", 1, 0, hecha))
				.andExpect(status().isCreated()).andExpect(jsonPath("$.pesoKg").value(0.0));
		// Una fecha apenas adelantada (reloj del teléfono desfasado) entra dentro de la tolerancia de 5 minutos.
		registrarSerie(alumno.token(), sesion, serieJson(UUID.randomUUID(), ejercicio, null, 2, "20", 8, null,
				Instant.now().plus(2, ChronoUnit.MINUTES))).andExpect(status().isCreated());
	}

	@Test
	void elRirNullYElRirCeroSeGuardanDistintoEnLaBase() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);
		UUID sesion = sesionDe(alumno, rutina);
		UUID sinRir = UUID.randomUUID();
		UUID rirCero = UUID.randomUUID();

		registrarSerie(alumno.token(), sesion, serieJson(sinRir, rutina.ejercicio1(), null, 1, "60", 10, null,
				haceUnaHora())).andExpect(status().isCreated()).andExpect(jsonPath("$.rir").value(nullValue()));
		registrarSerie(alumno.token(), sesion, serieJson(rirCero, rutina.ejercicio1(), null, 2, "60", 10, 0,
				haceUnaHora())).andExpect(status().isCreated()).andExpect(jsonPath("$.rir").value(0));

		assertThat(jdbc.queryForObject("SELECT rir IS NULL FROM serie_realizada WHERE id = ?", Boolean.class, sinRir))
				.isTrue();
		assertThat(jdbc.queryForObject("SELECT rir FROM serie_realizada WHERE id = ?", Integer.class, rirCero))
				.isZero();
	}

	@Test
	void elRirSeAceptaAunqueElEjercicioPlanificadoNoLoPida() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);
		UUID sesion = sesionDe(alumno, rutina);
		assertThat(jdbc.queryForObject("SELECT pide_rir FROM ejercicio_rutina WHERE id = ?::uuid", Boolean.class,
				rutina.planificado2())).isFalse();

		registrarSerie(alumno.token(), sesion, serieJson(UUID.randomUUID(), rutina.ejercicio2(), rutina.planificado2(),
				1, "60", 10, 2, haceUnaHora())).andExpect(status().isCreated()).andExpect(jsonPath("$.rir").value(2));
	}

	@Test
	void unOrdenRepetidoConOtroIdDa409ConCodigoOrdenRepetidoYNoGuardaLaSerie() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);
		UUID sesion = sesionDe(alumno, rutina);
		registrarSerie(alumno.token(), sesion, serieJson(UUID.randomUUID(), rutina, 1)).andExpect(status().isCreated());

		registrarSerie(alumno.token(), sesion, serieJson(UUID.randomUUID(), rutina, 1)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.codigo").value("ORDEN_REPETIDO"));

		assertThat(cantidad("serie_realizada")).isEqualTo(1);
	}

	@Test
	void elOrdenSePuedeRepetirEnSesionesDistintas() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);

		registrarSerie(alumno.token(), sesionDe(alumno, rutina), serieJson(UUID.randomUUID(), rutina, 1))
				.andExpect(status().isCreated());
		registrarSerie(alumno.token(), sesionDe(alumno, rutina), serieJson(UUID.randomUUID(), rutina, 1))
				.andExpect(status().isCreated());
	}

	@Test
	void unInicioEnElFuturoOUnFinAnteriorAlInicioDan400() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);

		iniciar(alumno.token(), iniciarJson(UUID.randomUUID(), rutina.dia1(), Instant.now().plus(10, ChronoUnit.MINUTES)))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"));
		iniciar(alumno.token(), "{\"id\":\"" + UUID.randomUUID() + "\",\"iniciadoEn\":\"" + haceUnaHora() + "\"}")
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.detalles[0].campo").value("diaRutinaId"));
		assertThat(cantidad("entrenamiento_realizado")).isZero();

		UUID sesion = UUID.randomUUID();
		Instant inicio = haceUnaHora();
		iniciar(alumno.token(), iniciarJson(sesion, rutina.dia1(), inicio)).andExpect(status().isCreated());
		finalizar(alumno.token(), sesion, inicio.minusSeconds(1)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"));
		finalizar(alumno.token(), sesion, Instant.now().plus(10, ChronoUnit.MINUTES)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"));
		assertThat(jdbc.queryForObject("SELECT estado FROM entrenamiento_realizado", String.class))
				.isEqualTo("EN_CURSO");
	}

	@Test
	void unaFechaAnteriorA2020OFueraDelRangoDeLaBaseDa400YNuncaUn500() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);

		for (String fecha : List.of("2019-12-31T23:59:59Z", "-5000-01-01T00:00:00Z")) {
			iniciar(alumno.token(), "{\"id\":\"" + UUID.randomUUID() + "\",\"diaRutinaId\":\"" + rutina.dia1()
					+ "\",\"iniciadoEn\":\"" + fecha + "\"}").andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.codigo").value("VALIDACION"));
		}
		UUID sesion = sesionDe(alumno, rutina);
		registrarSerie(alumno.token(), sesion, serieJson(UUID.randomUUID(), rutina.ejercicio1(), null, 1, "80", 10, 2,
				Instant.parse("-5000-01-01T00:00:00Z"))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"));
		mockMvc.perform(post(BASE + "/" + sesion + "/finalizar").contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + alumno.token())
				.content("{\"finalizadoEn\":\"-5000-01-01T00:00:00Z\"}")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"));

		assertThat(cantidad("entrenamiento_realizado")).isEqualTo(1);
		assertThat(cantidad("serie_realizada")).isZero();
	}

	@Test
	void con20SesionesQueEmpiezanCercaUnaNuevaDa409PeroUnReintentoYOtroDiaSiguenAndando() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);
		Instant ahora = Instant.now();
		UUID primera = UUID.randomUUID();
		iniciar(alumno.token(), iniciarJson(primera, rutina.dia1(), ahora.minus(20, ChronoUnit.HOURS)))
				.andExpect(status().isCreated());
		for (int i = 1; i < 20; i++) {
			iniciar(alumno.token(), iniciarJson(UUID.randomUUID(), rutina.dia1(), ahora.minus(i, ChronoUnit.HOURS)))
					.andExpect(status().isCreated());
		}

		iniciar(alumno.token(), iniciarJson(UUID.randomUUID(), rutina.dia1(), ahora.minus(30, ChronoUnit.MINUTES)))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("LIMITE_DE_ENTRENAMIENTOS"));
		// El reintento de una sesión ya creada no es una sesión nueva, y lo sincronizado de otro día no se frena.
		iniciar(alumno.token(), iniciarJson(primera, rutina.dia1(), ahora.minus(20, ChronoUnit.HOURS)))
				.andExpect(status().isOk());
		iniciar(alumno.token(), iniciarJson(UUID.randomUUID(), rutina.dia1(), ahora.minus(3, ChronoUnit.DAYS)))
				.andExpect(status().isCreated());

		assertThat(cantidad("entrenamiento_realizado")).isEqualTo(21);
	}

	// ---- finalizar ----

	@Test
	void unaSerieNuevaEnUnEntrenamientoFinalizadoDa409YUnaYaGuardadaSigueDando200() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);
		UUID sesion = sesionDe(alumno, rutina);
		UUID guardada = UUID.randomUUID();
		registrarSerie(alumno.token(), sesion, serieJson(guardada, rutina, 1)).andExpect(status().isCreated());
		finalizar(alumno.token(), sesion, Instant.now()).andExpect(status().isOk());

		registrarSerie(alumno.token(), sesion, serieJson(UUID.randomUUID(), rutina, 2)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.codigo").value("ENTRENAMIENTO_FINALIZADO"));
		// El reintento de una serie que el servidor ya tenía no es una serie nueva.
		registrarSerie(alumno.token(), sesion, serieJson(guardada, rutina, 1)).andExpect(status().isOk());

		assertThat(cantidad("serie_realizada")).isEqualTo(1);
	}

	@Test
	void finalizarDosVecesDa200ConElMismoFinalizadoEnYLasSeriesOrdenadas() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);
		UUID sesion = sesionDe(alumno, rutina);
		UUID s1 = UUID.randomUUID();
		UUID s2 = UUID.randomUUID();
		registrarSerie(alumno.token(), sesion, serieJson(s2, rutina, 2)).andExpect(status().isCreated());
		registrarSerie(alumno.token(), sesion, serieJson(s1, rutina, 1)).andExpect(status().isCreated());
		Instant fin = Instant.now().minus(10, ChronoUnit.MINUTES);

		MvcResult primera = finalizar(alumno.token(), sesion, fin).andExpect(status().isOk())
				.andExpect(jsonPath("$.estado").value("FINALIZADO"))
				.andExpect(jsonPath("$.finalizadoEn").isNotEmpty())
				.andExpect(jsonPath("$.series", hasSize(2)))
				.andExpect(jsonPath("$.series[0].id").value(s1.toString()))
				.andExpect(jsonPath("$.series[1].id").value(s2.toString())).andReturn();
		MvcResult segunda = finalizar(alumno.token(), sesion, Instant.now()).andExpect(status().isOk()).andReturn();

		assertThat(json(segunda, "$.finalizadoEn")).isEqualTo(json(primera, "$.finalizadoEn"));
		assertThat(segunda.getResponse().getContentAsString()).isEqualTo(primera.getResponse().getContentAsString());
	}

	@Test
	void unaSerieQueRecibeUn201QuedaSiempreEnLaRespuestaDeFinalizarPorqueSeSerializanConElLock() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);

		for (int i = 0; i < 8; i++) {
			UUID sesion = sesionDe(alumno, rutina);
			UUID serie = UUID.randomUUID();
			CountDownLatch salida = new CountDownLatch(1);
			ExecutorService pool = Executors.newFixedThreadPool(2);
			try {
				Future<MvcResult> registro = pool.submit(() -> {
					salida.await();
					return registrarSerie(alumno.token(), sesion, serieJson(serie, rutina, 1)).andReturn();
				});
				Future<MvcResult> cierre = pool.submit(() -> {
					salida.await();
					return finalizar(alumno.token(), sesion, Instant.now()).andReturn();
				});
				salida.countDown();
				int estadoDeLaSerie = registro.get(30, TimeUnit.SECONDS).getResponse().getStatus();
				MvcResult finalizada = cierre.get(30, TimeUnit.SECONDS);

				assertThat(finalizada.getResponse().getStatus()).isEqualTo(200);
				List<String> seriesEnLaRespuesta = JsonPath.read(finalizada.getResponse().getContentAsString(),
						"$.series[*].id");
				if (estadoDeLaSerie == 201) {
					assertThat(seriesEnLaRespuesta).containsExactly(serie.toString());
				}
				else {
					assertThat(estadoDeLaSerie).isEqualTo(409);
					assertThat(seriesEnLaRespuesta).isEmpty();
				}
			}
			finally {
				pool.shutdownNow();
			}
		}
	}

	@Test
	void siElLockDeLaSesionNoSeObtieneATiempoRegistrarUnaSerieYFinalizarDan409() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);
		UUID sesion = sesionDe(alumno, rutina);

		ExecutorService pool = Executors.newFixedThreadPool(2);
		try (Connection otraTransaccion = dataSource.getConnection()) {
			otraTransaccion.setAutoCommit(false);
			try (PreparedStatement lock = otraTransaccion
					.prepareStatement("SELECT id FROM entrenamiento_realizado WHERE id = ? FOR UPDATE")) {
				lock.setObject(1, sesion);
				lock.executeQuery();
			}
			Future<MvcResult> registro = pool.submit(
					() -> registrarSerie(alumno.token(), sesion, serieJson(UUID.randomUUID(), rutina, 1)).andReturn());
			Future<MvcResult> cierre = pool.submit(() -> finalizar(alumno.token(), sesion, Instant.now()).andReturn());
			try {
				MvcResult registrada = registro.get(15, TimeUnit.SECONDS);
				MvcResult cerrada = cierre.get(15, TimeUnit.SECONDS);
				assertThat(registrada.getResponse().getStatus()).isEqualTo(409);
				assertThat(json(registrada, "$.codigo")).isEqualTo("CONFLICTO_CONCURRENCIA");
				assertThat(cerrada.getResponse().getStatus()).isEqualTo(409);
				assertThat(json(cerrada, "$.codigo")).isEqualTo("CONFLICTO_CONCURRENCIA");
			}
			finally {
				otraTransaccion.rollback();
			}
		}
		finally {
			pool.shutdownNow();
		}
		assertThat(cantidad("serie_realizada")).isZero();
		assertThat(jdbc.queryForObject("SELECT estado FROM entrenamiento_realizado", String.class))
				.isEqualTo("EN_CURSO");
	}

	// ---- estado del alumno y permisos ----

	@Test
	void unAlumnoInvitadoYUnoPausadoEntrenanPeroUnoEnBajaRecibe404EnTodo() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado invitado = alumnoDe(coach, "invitado@ejemplo.com");
		AlumnoCreado pausado = alumnoDe(coach, "pausado@ejemplo.com");
		AlumnoCreado enBaja = alumnoDe(coach, "baja@ejemplo.com");
		Rutina rutinaInvitado = rutinaDe(coach, invitado);
		Rutina rutinaPausado = rutinaDe(coach, pausado);
		Rutina rutinaEnBaja = rutinaDe(coach, enBaja);
		jdbc.update("UPDATE alumno SET estado = 'PAUSADO' WHERE id = ?::uuid", pausado.id());

		UUID sesionDelInvitado = sesionDe(invitado, rutinaInvitado);
		sesionDe(pausado, rutinaPausado);
		UUID sesionEnBaja = sesionDe(enBaja, rutinaEnBaja);
		mockMvc.perform(delete("/api/alumnos/" + enBaja.id()).header(HttpHeaders.AUTHORIZATION, "Bearer " + coach))
				.andExpect(status().isNoContent());

		iniciar(enBaja.token(), iniciarJson(UUID.randomUUID(), rutinaEnBaja.dia1(), haceUnaHora()))
				.andExpect(status().isNotFound());
		iniciar(enBaja.token(), iniciarJson(sesionEnBaja, rutinaEnBaja.dia1(), haceUnaHora()))
				.andExpect(status().isNotFound());
		registrarSerie(enBaja.token(), sesionEnBaja, serieJson(UUID.randomUUID(), rutinaEnBaja, 1))
				.andExpect(status().isNotFound());
		finalizar(enBaja.token(), sesionEnBaja, Instant.now()).andExpect(status().isNotFound());
		historial(enBaja.token(), "").andExpect(status().isNotFound());
		registrarSerie(invitado.token(), sesionDelInvitado, serieJson(UUID.randomUUID(), rutinaInvitado, 1))
				.andExpect(status().isCreated());
		assertThat(cantidad("serie_realizada")).isEqualTo(1);
		assertThat(cantidad("entrenamiento_realizado")).isEqualTo(3);
	}

	@Test
	void unCoachRecibe403EnLosCuatroEndpointsYSinTokenSeResponde401() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		UUID id = UUID.randomUUID();
		String serie = serieJson(UUID.randomUUID(), UUID.randomUUID(), null, 1, "80", 10, 2, haceUnaHora());

		iniciar(coach, iniciarJson(id, UUID.randomUUID().toString(), haceUnaHora())).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
		registrarSerie(coach, id, serie).andExpect(status().isForbidden());
		finalizar(coach, id, Instant.now()).andExpect(status().isForbidden());
		historial(coach, "").andExpect(status().isForbidden());

		mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
				.content(iniciarJson(id, UUID.randomUUID().toString(), haceUnaHora())))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(post(BASE + "/" + id + "/series").contentType(MediaType.APPLICATION_JSON).content(serie))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(post(BASE + "/" + id + "/finalizar").contentType(MediaType.APPLICATION_JSON)
				.content("{\"finalizadoEn\":\"" + Instant.now() + "\"}")).andExpect(status().isUnauthorized());
		mockMvc.perform(get(BASE)).andExpect(status().isUnauthorized());
		assertThat(cantidad("entrenamiento_realizado")).isZero();
	}

	@Test
	void unTokenSinElClaimDeAlumnoDa403YNuncaUn500() throws Exception {
		String token = tokenSinClaimDeIdentidad("ALUMNO");
		UUID id = UUID.randomUUID();

		iniciar(token, iniciarJson(id, UUID.randomUUID().toString(), haceUnaHora())).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
		registrarSerie(token, id, serieJson(UUID.randomUUID(), UUID.randomUUID(), null, 1, "80", 10, 2, haceUnaHora()))
				.andExpect(status().isForbidden());
		finalizar(token, id, Instant.now()).andExpect(status().isForbidden());
		historial(token, "").andExpect(status().isForbidden());
	}

	@Test
	void unCuerpoDeMasDe256KbDa413() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		String enorme = "{\"relleno\":\"" + "x".repeat((int) LimiteDeCuerpoFilter.MAX_BYTES) + "\"}";

		iniciar(alumno.token(), enorme).andExpect(status().is(413))
				.andExpect(jsonPath("$.codigo").value("CUERPO_DEMASIADO_GRANDE"));
		registrarSerie(alumno.token(), UUID.randomUUID(), enorme).andExpect(status().is(413));
		mockMvc.perform(post(BASE + "/" + UUID.randomUUID() + "/finalizar").contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + alumno.token()).content(enorme))
				.andExpect(status().is(413));
	}

	// ---- historial ----

	@Test
	void elHistorialPaginaDelMasRecienteAlMasViejoConLasSeriesOrdenadasYSoloDeLosUltimos90Dias() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);
		Instant ahora = Instant.now();
		UUID masViejo = UUID.randomUUID();
		UUID medio = UUID.randomUUID();
		UUID reciente = UUID.randomUUID();
		UUID fueraDeLaVentana = UUID.randomUUID();
		// Se crean desordenadas para comprobar que el orden sale del inicio y no de la creación.
		iniciar(alumno.token(), iniciarJson(medio, rutina.dia1(), ahora.minus(2, ChronoUnit.DAYS)))
				.andExpect(status().isCreated());
		iniciar(alumno.token(), iniciarJson(fueraDeLaVentana, rutina.dia1(), ahora.minus(100, ChronoUnit.DAYS)))
				.andExpect(status().isCreated());
		iniciar(alumno.token(), iniciarJson(reciente, rutina.dia1(), ahora.minus(1, ChronoUnit.HOURS)))
				.andExpect(status().isCreated());
		iniciar(alumno.token(), iniciarJson(masViejo, rutina.dia1(), ahora.minus(30, ChronoUnit.DAYS)))
				.andExpect(status().isCreated());
		UUID tercera = UUID.randomUUID();
		UUID primera = UUID.randomUUID();
		UUID segunda = UUID.randomUUID();
		registrarSerie(alumno.token(), reciente, serieJson(tercera, rutina, 3)).andExpect(status().isCreated());
		registrarSerie(alumno.token(), reciente, serieJson(primera, rutina, 1)).andExpect(status().isCreated());
		registrarSerie(alumno.token(), reciente, serieJson(segunda, rutina, 2)).andExpect(status().isCreated());

		historial(alumno.token(), "?page=0&size=2").andExpect(status().isOk())
				.andExpect(jsonPath("$.contenido", hasSize(2)))
				.andExpect(jsonPath("$.contenido[0].id").value(reciente.toString()))
				.andExpect(jsonPath("$.contenido[0].diaRutinaId").value(rutina.dia1()))
				.andExpect(jsonPath("$.contenido[0].series", hasSize(3)))
				.andExpect(jsonPath("$.contenido[0].series[0].id").value(primera.toString()))
				.andExpect(jsonPath("$.contenido[0].series[1].id").value(segunda.toString()))
				.andExpect(jsonPath("$.contenido[0].series[2].id").value(tercera.toString()))
				.andExpect(jsonPath("$.contenido[1].id").value(medio.toString()))
				.andExpect(jsonPath("$.contenido[1].series", hasSize(0)))
				.andExpect(jsonPath("$.pagina").value(0))
				.andExpect(jsonPath("$.tamanio").value(2))
				.andExpect(jsonPath("$.totalElementos").value(3))
				.andExpect(jsonPath("$.totalPaginas").value(2));
		historial(alumno.token(), "?page=1&size=2").andExpect(status().isOk())
				.andExpect(jsonPath("$.contenido", hasSize(1)))
				.andExpect(jsonPath("$.contenido[0].id").value(masViejo.toString()))
				.andExpect(jsonPath("$.pagina").value(1));
		historial(alumno.token(), "").andExpect(jsonPath("$.contenido", hasSize(3)))
				.andExpect(jsonPath("$.tamanio").value(20));
	}

	@Test
	void elHistorialEsSoloDelAlumnoDelToken() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado juan = alumnoDe(coach, "juan@ejemplo.com");
		AlumnoCreado lucia = alumnoDe(coach, "lucia@ejemplo.com");
		Rutina rutinaDeJuan = rutinaDe(coach, juan);
		Rutina rutinaDeLucia = rutinaDe(coach, lucia);
		UUID sesionDeJuan = sesionDe(juan, rutinaDeJuan);
		registrarSerie(juan.token(), sesionDeJuan, serieJson(UUID.randomUUID(), rutinaDeJuan, 1))
				.andExpect(status().isCreated());
		UUID sesionDeLucia = sesionDe(lucia, rutinaDeLucia);

		historial(juan.token(), "").andExpect(jsonPath("$.contenido", hasSize(1)))
				.andExpect(jsonPath("$.contenido[0].id").value(sesionDeJuan.toString()))
				.andExpect(jsonPath("$.totalElementos").value(1));
		historial(lucia.token(), "").andExpect(jsonPath("$.contenido", hasSize(1)))
				.andExpect(jsonPath("$.contenido[0].id").value(sesionDeLucia.toString()))
				.andExpect(jsonPath("$.contenido[0].series", hasSize(0)));
	}

	@Test
	void unHistorialVacioDa200ConLaPaginaVacia() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");

		historial(alumno.token(), "").andExpect(status().isOk()).andExpect(jsonPath("$.contenido", hasSize(0)))
				.andExpect(jsonPath("$.totalElementos").value(0)).andExpect(jsonPath("$.totalPaginas").value(0));
	}

	@Test
	void unTamanioOUnaPaginaFueraDeRangoDan400() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");

		historial(alumno.token(), "?size=51").andExpect(status().isBadRequest());
		historial(alumno.token(), "?size=0").andExpect(status().isBadRequest());
		historial(alumno.token(), "?page=-1").andExpect(status().isBadRequest());
		historial(alumno.token(), "?page=1001").andExpect(status().isBadRequest());
		historial(alumno.token(), "?size=50").andExpect(status().isOk()).andExpect(jsonPath("$.tamanio").value(50));
	}

	// ---- restricciones de la base ----

	private void insertarEntrenamiento(UUID id, String alumnoId, String diaId, String estado, String iniciadoEn,
			String finalizadoEn) {
		jdbc.update("""
				INSERT INTO entrenamiento_realizado
				    (id, alumno_id, version_rutina_id, dia_rutina_id, estado, iniciado_en, finalizado_en, creado_en)
				SELECT ?::uuid, ?::uuid, version_rutina_id, id, ?, %s, %s, now() FROM dia_rutina WHERE id = ?::uuid
				""".formatted(iniciadoEn, finalizadoEn), id.toString(), alumnoId, estado, diaId);
	}

	private void insertarSerie(UUID entrenamientoId, UUID ejercicioId, int orden, String peso, int repeticiones,
			String rir) {
		jdbc.update("""
				INSERT INTO serie_realizada (id, entrenamiento_id, ejercicio_id, ejercicio_rutina_id, orden, peso_kg,
				    repeticiones, rir, realizada_en, creado_en)
				VALUES (gen_random_uuid(), ?, ?, NULL, ?, %s, ?, %s, now(), now())
				""".formatted(peso, rir), entrenamientoId, ejercicioId, orden, repeticiones);
	}

	@Test
	void laBaseRechazaSesionesConEstadoOFechasIncoherentes() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);
		UUID id = UUID.randomUUID();

		// Válidas: EN_CURSO sin fin y FINALIZADO con fin igual o posterior al inicio.
		insertarEntrenamiento(id, alumno.id(), rutina.dia1(), "EN_CURSO", "now()", "NULL");
		insertarEntrenamiento(UUID.randomUUID(), alumno.id(), rutina.dia1(), "FINALIZADO", "now()", "now()");

		assertThatThrownBy(() -> insertarEntrenamiento(UUID.randomUUID(), alumno.id(), rutina.dia1(), "EN_CURSO",
				"now()", "now()")).isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> insertarEntrenamiento(UUID.randomUUID(), alumno.id(), rutina.dia1(), "FINALIZADO",
				"now()", "NULL")).isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> insertarEntrenamiento(UUID.randomUUID(), alumno.id(), rutina.dia1(), "FINALIZADO",
				"now()", "now() - interval '1 second'")).isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> insertarEntrenamiento(UUID.randomUUID(), alumno.id(), rutina.dia1(), "CANCELADO",
				"now()", "NULL")).isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> insertarEntrenamiento(id, alumno.id(), rutina.dia1(), "EN_CURSO", "now()", "NULL"))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThat(cantidad("entrenamiento_realizado")).isEqualTo(2);
	}

	@Test
	void laBaseRechazaUnaVersionQueNoEsLaDelDiaYUnAlumnoOUnDiaInexistente() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina v1 = rutinaDe(coach, alumno);
		rutinaDe(coach, alumno);

		// Día de la v1 con la versión 2: el FK compuesto no deja que apunten a versiones distintas.
		assertThatThrownBy(() -> jdbc.update("""
				INSERT INTO entrenamiento_realizado
				    (id, alumno_id, version_rutina_id, dia_rutina_id, estado, iniciado_en, creado_en)
				VALUES (gen_random_uuid(), ?::uuid, (SELECT id FROM version_rutina WHERE numero = 2), ?::uuid,
				    'EN_CURSO', now(), now())
				""", alumno.id(), v1.dia1())).isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> insertarEntrenamiento(UUID.randomUUID(), UUID.randomUUID().toString(), v1.dia1(),
				"EN_CURSO", "now()", "NULL")).isInstanceOf(DataIntegrityViolationException.class);
		assertThat(cantidad("entrenamiento_realizado")).isZero();
	}

	@Test
	void laBaseRechazaSeriesConValoresInvalidosYOrdenRepetido() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);
		UUID sesion = sesionDe(alumno, rutina);
		UUID ejercicio = rutina.ejercicio1();

		// Los límites exactos entran, incluido el RIR null y el peso 0.
		insertarSerie(sesion, ejercicio, 1, "0", 1, "NULL");
		insertarSerie(sesion, ejercicio, 200, "999.99", 100, "5");
		insertarSerie(sesion, ejercicio, 2, "50", 10, "0");

		assertThatThrownBy(() -> insertarSerie(sesion, ejercicio, 3, "-1", 10, "2"))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> insertarSerie(sesion, ejercicio, 3, "1000", 10, "2"))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> insertarSerie(sesion, ejercicio, 3, "50", 0, "2"))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> insertarSerie(sesion, ejercicio, 3, "50", 101, "2"))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> insertarSerie(sesion, ejercicio, 3, "50", 10, "6"))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> insertarSerie(sesion, ejercicio, 3, "50", 10, "-1"))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> insertarSerie(sesion, ejercicio, 0, "50", 10, "2"))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> insertarSerie(sesion, ejercicio, 201, "50", 10, "2"))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> insertarSerie(sesion, ejercicio, 2, "50", 10, "2"))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> insertarSerie(sesion, UUID.randomUUID(), 3, "50", 10, "2"))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThat(cantidad("serie_realizada")).isEqualTo(3);
	}

	@Test
	void ningunaFkBorraEnCascadaElHistorialDeEntrenamientos() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Rutina rutina = rutinaDe(coach, alumno);
		UUID sesion = sesionDe(alumno, rutina);
		registrarSerie(alumno.token(), sesion, serieJson(UUID.randomUUID(), rutina, 1)).andExpect(status().isCreated());

		assertThatThrownBy(() -> jdbc.update("DELETE FROM entrenamiento_realizado"))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update("DELETE FROM alumno")).isInstanceOf(DataIntegrityViolationException.class);
		assertThat(cantidad("entrenamiento_realizado")).isEqualTo(1);
		assertThat(cantidad("serie_realizada")).isEqualTo(1);
	}

	// ---- contrato OpenAPI ----

	@Test
	void apiDocsIncluyeLosCuatroEndpointsDeEntrenamientos() throws Exception {
		mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
				.andExpect(jsonPath("$.paths['/api/alumno/entrenamientos'].post.responses['201']").exists())
				.andExpect(jsonPath("$.paths['/api/alumno/entrenamientos'].post.responses['200']").exists())
				.andExpect(jsonPath("$.paths['/api/alumno/entrenamientos'].get.responses['200']").exists())
				.andExpect(jsonPath("$.paths['/api/alumno/entrenamientos/{entrenamientoId}/series'].post.responses['409']")
						.exists())
				.andExpect(jsonPath("$.paths['/api/alumno/entrenamientos/{entrenamientoId}/finalizar'].post.responses['200']")
						.exists())
				.andExpect(jsonPath("$.components.schemas.EntrenamientoResponse").exists())
				.andExpect(jsonPath("$.components.schemas.RegistrarSerieRequest").exists())
				.andExpect(jsonPath("$.components.schemas.EntrenamientosPaginaResponse").exists());
	}
}
