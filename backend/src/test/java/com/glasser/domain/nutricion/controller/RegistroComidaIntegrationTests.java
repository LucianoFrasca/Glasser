package com.glasser.domain.nutricion.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import com.glasser.TestcontainersConfiguration;
import com.glasser.domain.auth.service.AccessTokenService;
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
 * Registro de comidas del alumno contra PostgreSQL real (Testcontainers): modalidades, macros calculados,
 * LIBRE sin macros, idempotencia (incluida la carrera de pedidos simultáneos), duplicados de comida y fecha,
 * aislamiento entre alumnos, versión cerrada del plan, comparativo del día, permisos por rol, restricciones de
 * la base y el contrato en {@code /v3/api-docs}. Limpia las tablas del plan y del registro antes y después de cada
 * test porque las FK (sin cascada) impiden que otros tests borren alumnos y coaches si quedaran filas.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class RegistroComidaIntegrationTests {

	private static final String PASSWORD_COACH = "una-contraseña-larga";
	private static final String BASE = "/api/alumno/registros-comida";

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private JdbcTemplate jdbc;
	@Autowired
	private JwtEncoder jwtEncoder;

	/** Prefijo único por test: los alimentos que crea se identifican por él y se borran al final. */
	private final String prefijo = "Zr" + UUID.randomUUID().toString().substring(0, 8);

	/** El lunes más reciente (hoy o antes): una fecha pasada o presente del día de la semana de las comidas. */
	private final LocalDate lunes = LocalDate.now(ZoneOffset.UTC).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));

	@BeforeEach
	@AfterEach
	void limpiar() {
		// TRUNCATE y no DELETE: los triggers de inmutabilidad rechazan el DELETE de filas del histórico.
		jdbc.execute("TRUNCATE evento_actividad, alimento_consumido, registro_libre_comida, registro_comida, alimento_planificado_comida, "
				+ "comida_planificada, dia_plan, version_plan, plan_alimentacion");
		jdbc.update("DELETE FROM porcion_alimento WHERE alimento_id IN (SELECT id FROM alimento WHERE nombre LIKE ?)",
				prefijo + "%");
		jdbc.update("DELETE FROM alimento WHERE nombre LIKE ?", prefijo + "%");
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

	private record Alim(String id, String porcionId) {
	}

	/** Alimento global con una porción de 100 g: 100 kcal, 10 P, 20 C, 5 G por porción. */
	private Alim alimentoGlobal(String nombre) {
		return alimentoGlobal(nombre, "100", "10", "20", "5");
	}

	private Alim alimentoGlobal(String nombre, String kcal, String proteinas, String carbohidratos, String grasas) {
		UUID id = UUID.randomUUID();
		UUID porcion = UUID.randomUUID();
		jdbc.update("INSERT INTO alimento (id, nombre, fuente, creado_en) VALUES (?, ?, 'CURADURIA', now())", id,
				prefijo + " " + nombre);
		jdbc.update("""
				INSERT INTO porcion_alimento (id, alimento_id, descripcion, gramos, kcal, proteinas, carbohidratos, grasas, es_base)
				VALUES (?, ?, '1 porción (100 g)', 100, ?::numeric, ?::numeric, ?::numeric, ?::numeric, true)
				""", porcion, id, kcal, proteinas, carbohidratos, grasas);
		return new Alim(id.toString(), porcion.toString());
	}

	/** Alimento MANUAL creado por la API con el token indicado (queda privado de ese usuario). */
	private Alim alimentoManual(String token, String nombre) throws Exception {
		MvcResult creado = mockMvc.perform(post("/api/alimentos").contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
				.content("{\"nombre\":\"" + prefijo + " " + nombre + "\",\"porcion\":{\"descripcion\":\"1 u\","
						+ "\"gramos\":50,\"kcal\":80,\"proteinas\":4,\"carbohidratos\":10,\"grasas\":2}}"))
				.andExpect(status().isCreated()).andReturn();
		return new Alim(json(creado, "$.id"), json(creado, "$.porciones[0].id"));
	}

	private static String item(Alim alimento, String cantidad) {
		return "{\"alimentoId\":\"" + alimento.id() + "\",\"porcionId\":\"" + alimento.porcionId() + "\",\"cantidad\":"
				+ cantidad + "}";
	}

	private static String comidaDelPlan(String nombre, String... items) {
		return "{\"nombre\":\"" + nombre + "\",\"alimentos\":[" + String.join(",", items) + "]}";
	}

	/** Un lunes con Desayuno (2 x avena) y Almuerzo (1 x pollo y 1 x arroz). */
	private String planDelLunes(Alim avena, Alim pollo, Alim arroz) {
		return "{\"dias\":[{\"diaSemana\":\"LUNES\",\"comidas\":[" + comidaDelPlan("Desayuno", item(avena, "2")) + ","
				+ comidaDelPlan("Almuerzo", item(pollo, "1"), item(arroz, "1")) + "]}]}";
	}

	private void guardarPlan(String tokenCoach, String alumnoId, String cuerpo) throws Exception {
		mockMvc.perform(put("/api/alumnos/" + alumnoId + "/plan-alimentacion").contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoach).content(cuerpo)).andExpect(status().isOk());
	}

	/** Alumno con plan (lunes: Desayuno y Almuerzo) y los alimentos usados; el almuerzo es el primer plan de pollo + arroz. */
	private record Escenario(String tokenCoach, AlumnoCreado alumno, Alim avena, Alim pollo, Alim arroz, Alim manzana,
			String desayuno, String almuerzo) {
	}

	private Escenario escenario(String emailCoach, String emailAlumno) throws Exception {
		String coach = tokenDeCoachNuevo(emailCoach);
		AlumnoCreado alumno = alumnoDe(coach, emailAlumno);
		Alim avena = alimentoGlobal("Avena");
		Alim pollo = alimentoGlobal("Pollo", "165", "31", "0", "3.6");
		Alim arroz = alimentoGlobal("Arroz", "130", "2.7", "28", "0.3");
		Alim manzana = alimentoGlobal("Manzana", "52", "0.3", "14", "0.2");
		guardarPlan(coach, alumno.id(), planDelLunes(avena, pollo, arroz));
		MvcResult plan = mockMvc.perform(get("/api/alumno/plan-alimentacion")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + alumno.token())).andReturn();
		return new Escenario(coach, alumno, avena, pollo, arroz, manzana, json(plan, "$.dias[0].comidas[0].id"),
				json(plan, "$.dias[0].comidas[1].id"));
	}

	private String cuerpo(UUID id, String comidaId, LocalDate fecha, String modalidad, String alimentos,
			String descripcion) {
		return "{\"id\":\"" + id + "\",\"comidaPlanificadaId\":\"" + comidaId + "\",\"fecha\":\"" + fecha
				+ "\",\"modalidad\":\"" + modalidad + "\""
				+ (alimentos == null ? "" : ",\"alimentos\":[" + alimentos + "]")
				+ (descripcion == null ? "" : ",\"descripcion\":\"" + descripcion + "\"") + "}";
	}

	/** El pedido mínimo de "Comí lo asignado". */
	private String loAsignado(UUID id, String comidaId) {
		return cuerpo(id, comidaId, lunes, "PLAN_COMPLETO", null, null);
	}

	private ResultActions registrar(String token, String cuerpo) throws Exception {
		return mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + token).content(cuerpo));
	}

	private ResultActions delDia(String token, Object fecha) throws Exception {
		return mockMvc.perform(get(BASE + "?fecha=" + fecha).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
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
	private List<Integer> enParalelo(int hilos, java.util.function.IntFunction<Callable<Integer>> tarea) throws Exception {
		ExecutorService pool = Executors.newFixedThreadPool(hilos);
		try {
			CountDownLatch salida = new CountDownLatch(1);
			List<Future<Integer>> futuros = new ArrayList<>();
			for (int i = 0; i < hilos; i++) {
				Callable<Integer> una = tarea.apply(i);
				futuros.add(pool.submit(() -> {
					salida.await();
					return una.call();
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

	// ---- comí lo asignado (un toque) e idempotencia ----

	@Test
	void comiLoAsignadoConUnPostMinimoDa201LuegoElMismo200ConLaMismaRespuestaYUnaSolaFila() throws Exception {
		Escenario e = escenario("coach@ejemplo.com", "juan@ejemplo.com");
		UUID id = UUID.randomUUID();
		String pedido = loAsignado(id, e.almuerzo());

		MvcResult primera = registrar(e.alumno().token(), pedido).andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(id.toString()))
				.andExpect(jsonPath("$.modalidad").value("PLAN_COMPLETO"))
				.andExpect(jsonPath("$.nombreComida").value("Almuerzo"))
				.andExpect(jsonPath("$.fecha").value(lunes.toString()))
				.andExpect(jsonPath("$.alimentos", hasSize(2)))
				// 1 x pollo (165 / 31 / 0 / 3,6) + 1 x arroz (130 / 2,7 / 28 / 0,3)
				.andExpect(jsonPath("$.asignado.kcal").value(295.0))
				.andExpect(jsonPath("$.asignado.proteinas").value(33.7))
				.andExpect(jsonPath("$.asignado.carbohidratos").value(28.0))
				.andExpect(jsonPath("$.asignado.grasas").value(3.9))
				.andExpect(jsonPath("$.consumido.kcal").value(295.0))
				.andExpect(jsonPath("$.consumido.proteinas").value(33.7)).andReturn();
		MvcResult segunda = registrar(e.alumno().token(), pedido).andExpect(status().isOk()).andReturn();

		assertThat(segunda.getResponse().getContentAsString()).isEqualTo(primera.getResponse().getContentAsString());
		assertThat(cantidad("registro_comida")).isEqualTo(1);
		assertThat(cantidad("alimento_consumido")).isZero();
	}

	@Test
	void sinConsentimientoElRegistroDeComidaDa409ConsentimientoRequeridoYNoGuardaNada() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoSinConsentimientoDe(coach, "juan@ejemplo.com");
		guardarPlan(coach, alumno.id(),
				planDelLunes(alimentoGlobal("Avena"), alimentoGlobal("Pollo"), alimentoGlobal("Arroz")));
		MvcResult plan = mockMvc.perform(get("/api/alumno/plan-alimentacion")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + alumno.token())).andReturn();
		String pedido = loAsignado(UUID.randomUUID(), json(plan, "$.dias[0].comidas[1].id"));

		registrar(alumno.token(), pedido).andExpect(status().isConflict())
				.andExpect(jsonPath("$.codigo").value("CONSENTIMIENTO_REQUERIDO"));
		assertThat(cantidad("registro_comida")).isZero();

		aceptarConsentimiento(alumno);

		registrar(alumno.token(), pedido).andExpect(status().isCreated());
	}

	@Test
	void unReintentoConOtroCuerpoNoModificaElRegistroYaCreado() throws Exception {
		Escenario e = escenario("coach@ejemplo.com", "juan@ejemplo.com");
		UUID id = UUID.randomUUID();
		registrar(e.alumno().token(), loAsignado(id, e.almuerzo())).andExpect(status().isCreated());

		registrar(e.alumno().token(), cuerpo(id, e.almuerzo(), lunes, "LIBRE", null, "Otra cosa"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.modalidad").value("PLAN_COMPLETO"));

		assertThat(cantidad("registro_libre_comida")).isZero();
		assertThat(jdbc.queryForObject("SELECT modalidad FROM registro_comida", String.class)).isEqualTo("PLAN_COMPLETO");
	}

	@Test
	void dosPostSimultaneosConElMismoIdCreanUnSoloRegistroYNingunoDa500() throws Exception {
		Escenario e = escenario("coach@ejemplo.com", "juan@ejemplo.com");
		String pedido = loAsignado(UUID.randomUUID(), e.almuerzo());

		List<Integer> codigos = enParalelo(6,
				i -> () -> registrar(e.alumno().token(), pedido).andReturn().getResponse().getStatus());

		assertThat(codigos).filteredOn(c -> c == 201).hasSize(1);
		assertThat(codigos).filteredOn(c -> c == 200).hasSize(5);
		assertThat(cantidad("registro_comida")).isEqualTo(1);
	}

	@Test
	void dosPostSimultaneosEditadosConElMismoIdGuardanLosAlimentosUnaSolaVez() throws Exception {
		Escenario e = escenario("coach@ejemplo.com", "juan@ejemplo.com");
		String pedido = cuerpo(UUID.randomUUID(), e.almuerzo(), lunes, "EDITADO", item(e.pollo(), "2"), null);

		List<Integer> codigos = enParalelo(6,
				i -> () -> registrar(e.alumno().token(), pedido).andReturn().getResponse().getStatus());

		assertThat(codigos).filteredOn(c -> c == 201).hasSize(1);
		assertThat(codigos).filteredOn(c -> c == 200).hasSize(5);
		assertThat(cantidad("registro_comida")).isEqualTo(1);
		assertThat(cantidad("alimento_consumido")).isEqualTo(1);
	}

	@Test
	void seisPostSimultaneosDeLaMismaComidaYFechaConIdsDistintosCreanUnoYElRestoDa409SinNingun500() throws Exception {
		Escenario e = escenario("coach@ejemplo.com", "juan@ejemplo.com");

		List<Integer> codigos = enParalelo(6, i -> () -> registrar(e.alumno().token(),
				loAsignado(UUID.randomUUID(), e.almuerzo())).andReturn().getResponse().getStatus());

		assertThat(codigos).filteredOn(c -> c == 201).hasSize(1);
		assertThat(codigos).filteredOn(c -> c == 409).hasSize(5);
		assertThat(cantidad("registro_comida")).isEqualTo(1);
	}

	@Test
	void noHayDuplicadosParaLaMismaComidaYFechaConOtroId() throws Exception {
		Escenario e = escenario("coach@ejemplo.com", "juan@ejemplo.com");
		registrar(e.alumno().token(), loAsignado(UUID.randomUUID(), e.almuerzo())).andExpect(status().isCreated());

		registrar(e.alumno().token(), loAsignado(UUID.randomUUID(), e.almuerzo())).andExpect(status().isConflict())
				.andExpect(jsonPath("$.codigo").value("COMIDA_YA_REGISTRADA"));
		registrar(e.alumno().token(), cuerpo(UUID.randomUUID(), e.almuerzo(), lunes, "LIBRE", null, "Pizza"))
				.andExpect(status().isConflict());

		assertThat(cantidad("registro_comida")).isEqualTo(1);
		assertThat(cantidad("registro_libre_comida")).isZero();
	}

	@Test
	void laMismaComidaEnOtraFechaDelMismoDiaDeLaSemanaEsOtroRegistro() throws Exception {
		Escenario e = escenario("coach@ejemplo.com", "juan@ejemplo.com");
		registrar(e.alumno().token(), loAsignado(UUID.randomUUID(), e.almuerzo())).andExpect(status().isCreated());

		registrar(e.alumno().token(), cuerpo(UUID.randomUUID(), e.almuerzo(), lunes.minusWeeks(1), "PLAN_COMPLETO", null,
				null)).andExpect(status().isCreated());

		assertThat(cantidad("registro_comida")).isEqualTo(2);
	}

	// ---- aislamiento ----

	@Test
	void unAlumnoNoPuedeRegistrarUnaComidaDelPlanDeOtroYRecibe404() throws Exception {
		Escenario a = escenario("coachA@ejemplo.com", "juan@ejemplo.com");
		String coachB = tokenDeCoachNuevo("coachB@ejemplo.com");
		AlumnoCreado alumnoB = alumnoDe(coachB, "ana@ejemplo.com");
		guardarPlan(coachB, alumnoB.id(), planDelLunes(a.avena(), a.pollo(), a.arroz()));

		registrar(alumnoB.token(), loAsignado(UUID.randomUUID(), a.almuerzo())).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));
		// Un alumno sin plan tampoco tiene comidas que registrar.
		AlumnoCreado alumnoC = alumnoDe(coachB, "luis@ejemplo.com");
		registrar(alumnoC.token(), loAsignado(UUID.randomUUID(), a.almuerzo())).andExpect(status().isNotFound());

		assertThat(cantidad("registro_comida")).isZero();
	}

	@Test
	void unIdDeRegistroDeOtroAlumnoResponde404YNoPisaNiRevelaNada() throws Exception {
		Escenario a = escenario("coachA@ejemplo.com", "juan@ejemplo.com");
		String coachB = tokenDeCoachNuevo("coachB@ejemplo.com");
		AlumnoCreado alumnoB = alumnoDe(coachB, "ana@ejemplo.com");
		guardarPlan(coachB, alumnoB.id(), planDelLunes(a.avena(), a.pollo(), a.arroz()));
		MvcResult planB = mockMvc.perform(get("/api/alumno/plan-alimentacion")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + alumnoB.token())).andReturn();
		String almuerzoB = json(planB, "$.dias[0].comidas[1].id");
		UUID idDeA = UUID.randomUUID();
		registrar(a.alumno().token(), loAsignado(idDeA, a.almuerzo())).andExpect(status().isCreated());

		registrar(alumnoB.token(), cuerpo(idDeA, almuerzoB, lunes, "LIBRE", null, "Pisando")).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));

		assertThat(cantidad("registro_comida")).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT modalidad FROM registro_comida WHERE id = ?", String.class, idDeA))
				.isEqualTo("PLAN_COMPLETO");
		assertThat(cantidad("registro_libre_comida")).isZero();
	}

	@Test
	void laConsultaDelDiaSoloMuestraLosRegistrosDelPropioAlumno() throws Exception {
		Escenario a = escenario("coachA@ejemplo.com", "juan@ejemplo.com");
		String coachB = tokenDeCoachNuevo("coachB@ejemplo.com");
		AlumnoCreado alumnoB = alumnoDe(coachB, "ana@ejemplo.com");
		registrar(a.alumno().token(), loAsignado(UUID.randomUUID(), a.almuerzo())).andExpect(status().isCreated());

		delDia(alumnoB.token(), lunes).andExpect(status().isOk()).andExpect(jsonPath("$.registros", hasSize(0)))
				.andExpect(jsonPath("$.comparativo.consumido.kcal").value(0.0));
		delDia(a.alumno().token(), lunes).andExpect(status().isOk()).andExpect(jsonPath("$.registros", hasSize(1)));
	}

	// ---- LIBRE ----

	@Test
	void unaComidaLibreCuentaComoRegistradaPeroSusMacrosSonNullYNoSumanAlComparativo() throws Exception {
		Escenario e = escenario("coach@ejemplo.com", "juan@ejemplo.com");
		registrar(e.alumno().token(), loAsignado(UUID.randomUUID(), e.desayuno())).andExpect(status().isCreated());

		registrar(e.alumno().token(), cuerpo(UUID.randomUUID(), e.almuerzo(), lunes, "LIBRE", null, "Pizza con amigos"))
				.andExpect(status().isCreated()).andExpect(jsonPath("$.modalidad").value("LIBRE"))
				.andExpect(jsonPath("$.descripcion").value("Pizza con amigos"))
				.andExpect(jsonPath("$.consumido").value(nullValue()))
				.andExpect(jsonPath("$.alimentos", hasSize(0)))
				.andExpect(jsonPath("$.asignado.kcal").value(295.0));

		// Solo suma el desayuno (2 x avena = 200 kcal): la libre está registrada pero no suma ni resta.
		delDia(e.alumno().token(), lunes).andExpect(status().isOk()).andExpect(jsonPath("$.registros", hasSize(2)))
				.andExpect(jsonPath("$.registros[0].nombreComida").value("Desayuno"))
				.andExpect(jsonPath("$.registros[1].modalidad").value("LIBRE"))
				.andExpect(jsonPath("$.registros[1].consumido").value(nullValue()))
				.andExpect(jsonPath("$.comparativo.consumido.kcal").value(200.0));
		assertThat(cantidad("registro_libre_comida")).isEqualTo(1);
	}

	// ---- EDITADO y REEMPLAZADO ----

	@Test
	void unaComidaEditadaCalculaLosMacrosConLaCantidadConsumida() throws Exception {
		Escenario e = escenario("coach@ejemplo.com", "juan@ejemplo.com");

		registrar(e.alumno().token(), cuerpo(UUID.randomUUID(), e.almuerzo(), lunes, "EDITADO",
				item(e.pollo(), "1.5") + "," + item(e.arroz(), "1"), null))
				.andExpect(status().isCreated()).andExpect(jsonPath("$.modalidad").value("EDITADO"))
				.andExpect(jsonPath("$.alimentos", hasSize(2)))
				.andExpect(jsonPath("$.alimentos[0].cantidad").value(1.5))
				// 1,5 x pollo (165 / 31 / 0 / 3,6) + 1 x arroz (130 / 2,7 / 28 / 0,3)
				.andExpect(jsonPath("$.consumido.kcal").value(377.5))
				.andExpect(jsonPath("$.consumido.proteinas").value(49.2))
				.andExpect(jsonPath("$.consumido.carbohidratos").value(28.0))
				.andExpect(jsonPath("$.consumido.grasas").value(5.7))
				.andExpect(jsonPath("$.asignado.kcal").value(295.0));

		assertThat(cantidad("alimento_consumido")).isEqualTo(2);
	}

	@Test
	void unaComidaReemplazadaAceptaAlimentosGlobalesYManualesPropiosPeroNoManualesDeOtro() throws Exception {
		Escenario e = escenario("coach@ejemplo.com", "juan@ejemplo.com");
		Alim propio = alimentoManual(e.alumno().token(), "Mi tostada");
		AlumnoCreado otro = alumnoDe(e.tokenCoach(), "ana@ejemplo.com");
		Alim ajeno = alimentoManual(otro.token(), "Su tostada");

		registrar(e.alumno().token(), cuerpo(UUID.randomUUID(), e.almuerzo(), lunes, "REEMPLAZADO",
				item(e.manzana(), "1") + "," + item(propio, "2"), null))
				.andExpect(status().isCreated()).andExpect(jsonPath("$.modalidad").value("REEMPLAZADO"))
				// 1 x manzana (52) + 2 x tostada (80)
				.andExpect(jsonPath("$.consumido.kcal").value(212.0));
		registrar(e.alumno().token(), cuerpo(UUID.randomUUID(), e.desayuno(), lunes, "REEMPLAZADO", item(ajeno, "1"), null))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"));

		assertThat(cantidad("registro_comida")).isEqualTo(1);
	}


	@Test
	void unAlumnoEditaLaCantidadDeUnAlimentoManualDelCoachAsignadoPeroUnManualAjenoNoAsignadoSigueRechazado()
			throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Alim pollo = alimentoGlobal("Pollo");
		Alim delCoach = alimentoManual(coach, "Barra del coach");
		guardarPlan(coach, alumno.id(), "{\"dias\":[{\"diaSemana\":\"LUNES\",\"comidas\":["
				+ comidaDelPlan("Almuerzo", item(pollo, "1"), item(delCoach, "2")) + "]}]}");
		MvcResult plan = mockMvc.perform(get("/api/alumno/plan-alimentacion")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + alumno.token())).andReturn();
		String almuerzo = json(plan, "$.dias[0].comidas[0].id");
		AlumnoCreado otro = alumnoDe(coach, "ana@ejemplo.com");
		Alim ajeno = alimentoManual(otro.token(), "Su tostada");

		registrar(alumno.token(), cuerpo(UUID.randomUUID(), almuerzo, lunes, "EDITADO",
				item(pollo, "1") + "," + item(delCoach, "1"), null))
				.andExpect(status().isCreated()).andExpect(jsonPath("$.modalidad").value("EDITADO"))
				// 1 x pollo (100) + 1 x barra del coach (80)
				.andExpect(jsonPath("$.consumido.kcal").value(180.0));
		registrar(alumno.token(), cuerpo(UUID.randomUUID(), almuerzo, lunes.plusWeeks(-1), "REEMPLAZADO",
				item(delCoach, "1") + "," + item(ajeno, "1"), null))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"));

		assertThat(cantidad("registro_comida")).isEqualTo(1);
	}
	@Test
	void editadoOReemplazadoQueNoSeDistinguenDelPlanOMezclanAlimentosSeRechazan() throws Exception {
		Escenario e = escenario("coach@ejemplo.com", "juan@ejemplo.com");
		String iguales = item(e.pollo(), "1") + "," + item(e.arroz(), "1");

		registrar(e.alumno().token(), cuerpo(UUID.randomUUID(), e.almuerzo(), lunes, "EDITADO", iguales, null))
				.andExpect(status().isBadRequest());
		registrar(e.alumno().token(), cuerpo(UUID.randomUUID(), e.almuerzo(), lunes, "EDITADO",
				item(e.pollo(), "1") + "," + item(e.manzana(), "1"), null)).andExpect(status().isBadRequest());
		registrar(e.alumno().token(), cuerpo(UUID.randomUUID(), e.almuerzo(), lunes, "REEMPLAZADO", iguales, null))
				.andExpect(status().isBadRequest());

		assertThat(cantidad("registro_comida")).isZero();
	}

	@Test
	void conElMaximoDeVeinteAlimentosElRegistroSeGuarda() throws Exception {
		Escenario e = escenario("coach@ejemplo.com", "juan@ejemplo.com");
		String veinte = IntStream.range(0, 20).mapToObj(i -> item(alimentoGlobal("Extra " + i), "1"))
				.reduce((a, b) -> a + "," + b).orElseThrow();

		registrar(e.alumno().token(), cuerpo(UUID.randomUUID(), e.almuerzo(), lunes, "REEMPLAZADO", veinte, null))
				.andExpect(status().isCreated()).andExpect(jsonPath("$.alimentos", hasSize(20)))
				.andExpect(jsonPath("$.consumido.kcal").value(2000.0));
		String veintiuno = veinte + "," + item(e.manzana(), "1");
		registrar(e.alumno().token(), cuerpo(UUID.randomUUID(), e.desayuno(), lunes, "REEMPLAZADO", veintiuno, null))
				.andExpect(status().isBadRequest());
	}

	// ---- versionado del plan ----

	@Test
	void unaComidaDeUnaVersionCerradaDelPlanSePuedeRegistrarYAsiSeSincronizaLoHechoSinConexion() throws Exception {
		Escenario e = escenario("coach@ejemplo.com", "juan@ejemplo.com");
		// El coach guarda una versión nueva: la v1 se cierra y sus comidas siguen existiendo.
		guardarPlan(e.tokenCoach(), e.alumno().id(), planDelLunes(e.manzana(), e.pollo(), e.arroz()));

		registrar(e.alumno().token(), loAsignado(UUID.randomUUID(), e.almuerzo())).andExpect(status().isCreated())
				.andExpect(jsonPath("$.asignado.kcal").value(295.0));

		// El comparativo usa los totales de la versión que el alumno seguía (v1: 2 x avena + pollo + arroz = 495).
		delDia(e.alumno().token(), lunes).andExpect(jsonPath("$.comparativo.asignado.kcal").value(495.0));
		assertThat(jdbc.queryForObject("SELECT count(*) FROM version_plan WHERE fecha_fin IS NULL", Integer.class))
				.isEqualTo(1);
	}

	// ---- comparativo ----

	@Test
	void elComparativoMuestraKcalProteinasCarbohidratosYGrasasAsignadosContraConsumidos() throws Exception {
		Escenario e = escenario("coach@ejemplo.com", "juan@ejemplo.com");
		registrar(e.alumno().token(), loAsignado(UUID.randomUUID(), e.desayuno())).andExpect(status().isCreated());
		registrar(e.alumno().token(), cuerpo(UUID.randomUUID(), e.almuerzo(), lunes, "EDITADO", item(e.pollo(), "1"), null))
				.andExpect(status().isCreated());

		// Asignado: 2 x avena + pollo + arroz = 495 / 53.7 / 68 / 13.9. Consumido: 2 x avena + pollo = 365 / 51 / 40 / 13.6.
		delDia(e.alumno().token(), lunes).andExpect(status().isOk())
				.andExpect(jsonPath("$.fecha").value(lunes.toString()))
				.andExpect(jsonPath("$.registros", hasSize(2)))
				.andExpect(jsonPath("$.comparativo.asignado.kcal").value(495.0))
				.andExpect(jsonPath("$.comparativo.asignado.proteinas").value(53.7))
				.andExpect(jsonPath("$.comparativo.asignado.carbohidratos").value(68.0))
				.andExpect(jsonPath("$.comparativo.asignado.grasas").value(13.9))
				.andExpect(jsonPath("$.comparativo.consumido.kcal").value(365.0))
				.andExpect(jsonPath("$.comparativo.consumido.proteinas").value(51.0))
				.andExpect(jsonPath("$.comparativo.consumido.carbohidratos").value(40.0))
				.andExpect(jsonPath("$.comparativo.consumido.grasas").value(13.6));
	}

	@Test
	void unDiaSinPlanTieneLoAsignadoEnNullYElConsumidoEnCero() throws Exception {
		Escenario e = escenario("coach@ejemplo.com", "juan@ejemplo.com");

		// El martes el plan no tiene día armado.
		delDia(e.alumno().token(), lunes.plusDays(1)).andExpect(status().isOk())
				.andExpect(jsonPath("$.registros", hasSize(0)))
				.andExpect(jsonPath("$.comparativo.asignado").value(nullValue()))
				.andExpect(jsonPath("$.comparativo.consumido.kcal").value(0.0));
	}

	// ---- validaciones ----

	@Test
	void fechasInvalidasOQueNoSonDelDiaDeLaSemanaDeLaComidaDan400() throws Exception {
		Escenario e = escenario("coach@ejemplo.com", "juan@ejemplo.com");

		// Un lunes futuro (dos semanas adelante), un domingo (no es el día de la comida) y una fecha de antes de 2020.
		registrar(e.alumno().token(), cuerpo(UUID.randomUUID(), e.almuerzo(), lunes.plusWeeks(2), "PLAN_COMPLETO", null,
				null)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"));
		registrar(e.alumno().token(), cuerpo(UUID.randomUUID(), e.almuerzo(), lunes.minusDays(1), "PLAN_COMPLETO", null,
				null)).andExpect(status().isBadRequest());
		registrar(e.alumno().token(), cuerpo(UUID.randomUUID(), e.almuerzo(), LocalDate.of(2019, 12, 30),
				"PLAN_COMPLETO", null, null)).andExpect(status().isBadRequest());
		registrar(e.alumno().token(), cuerpo(UUID.randomUUID(), e.almuerzo(), lunes.minusWeeks(14), "PLAN_COMPLETO",
				null, null)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"));
		registrar(e.alumno().token(), "{\"id\":\"" + UUID.randomUUID() + "\",\"comidaPlanificadaId\":\"" + e.almuerzo()
				+ "\",\"fecha\":\"" + lunes + "\"}").andExpect(status().isBadRequest());
		registrar(e.alumno().token(), cuerpo(UUID.randomUUID(), e.almuerzo(), lunes, "LIBRE", null, "   "))
				.andExpect(status().isBadRequest());
		registrar(e.alumno().token(), cuerpo(UUID.randomUUID(), e.almuerzo(), lunes, "LIBRE", null, "x".repeat(301)))
				.andExpect(status().isBadRequest());
		registrar(e.alumno().token(), cuerpo(UUID.randomUUID(), e.almuerzo(), lunes, "REEMPLAZADO",
				item(e.manzana(), "0"), null)).andExpect(status().isBadRequest());

		assertThat(cantidad("registro_comida")).isZero();
	}

	@Test
	void laConsultaDelDiaSinFechaOConFechaMalFormadaOFuturaDa400() throws Exception {
		Escenario e = escenario("coach@ejemplo.com", "juan@ejemplo.com");

		mockMvc.perform(get(BASE).header(HttpHeaders.AUTHORIZATION, "Bearer " + e.alumno().token()))
				.andExpect(status().isBadRequest());
		delDia(e.alumno().token(), "hoy").andExpect(status().isBadRequest());
		delDia(e.alumno().token(), LocalDate.now(ZoneOffset.UTC).plusDays(30)).andExpect(status().isBadRequest());
	}

	// ---- permisos ----

	@Test
	void soloElAlumnoUsaEstosEndpointsYElCoachOSinTokenNoPasan() throws Exception {
		Escenario e = escenario("coach@ejemplo.com", "juan@ejemplo.com");
		String pedido = loAsignado(UUID.randomUUID(), e.almuerzo());

		registrar(e.tokenCoach(), pedido).andExpect(status().isForbidden());
		delDia(e.tokenCoach(), lunes).andExpect(status().isForbidden());
		mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(pedido))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(get(BASE + "?fecha=" + lunes)).andExpect(status().isUnauthorized());
		assertThat(cantidad("registro_comida")).isZero();
	}

	@Test
	void unTokenDeAlumnoSinElClaimDeIdentidadDa403YNuncaUn500() throws Exception {
		String token = tokenSinClaimDeIdentidad("ALUMNO");

		registrar(token, loAsignado(UUID.randomUUID(), UUID.randomUUID().toString())).andExpect(status().isForbidden());
		delDia(token, lunes).andExpect(status().isForbidden());
	}

	// ---- base de datos ----

	@Test
	void laBaseRechazaDuplicadosModalidadesInvalidasYPorcionesQueNoSonDelAlimento() throws Exception {
		Escenario e = escenario("coach@ejemplo.com", "juan@ejemplo.com");
		UUID id = UUID.randomUUID();
		registrar(e.alumno().token(), loAsignado(id, e.almuerzo())).andExpect(status().isCreated());
		String insertar = "INSERT INTO registro_comida (id, alumno_id, comida_planificada_id, fecha, modalidad, creado_en) "
				+ "VALUES (?, ?::uuid, ?::uuid, ?, ?, now())";

		assertThatThrownBy(() -> jdbc.update(insertar, UUID.randomUUID(), e.alumno().id(), e.almuerzo(), lunes,
				"PLAN_COMPLETO")).isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update(insertar, UUID.randomUUID(), e.alumno().id(), e.desayuno(), lunes, "OTRA"))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update(insertar, UUID.randomUUID(), e.alumno().id(), e.desayuno(),
				LocalDate.of(2019, 12, 30), "PLAN_COMPLETO")).isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update(
				"INSERT INTO alimento_consumido (id, registro_comida_id, alimento_id, porcion_id, cantidad, orden) "
						+ "VALUES (?, ?, ?::uuid, ?::uuid, 1, 0)",
				UUID.randomUUID(), id, e.manzana().id(), e.pollo().porcionId()))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update(
				"INSERT INTO alimento_consumido (id, registro_comida_id, alimento_id, porcion_id, cantidad, orden) "
						+ "VALUES (?, ?, ?::uuid, ?::uuid, 0, 0)",
				UUID.randomUUID(), id, e.manzana().id(), e.manzana().porcionId()))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void laBaseRechazaModificarOBorrarRegistrosYTenerAlimentosYTextoLibreAlMismoTiempo() throws Exception {
		Escenario e = escenario("coach@ejemplo.com", "juan@ejemplo.com");
		UUID conAlimentos = UUID.randomUUID();
		UUID libre = UUID.randomUUID();
		registrar(e.alumno().token(), cuerpo(conAlimentos, e.almuerzo(), lunes, "REEMPLAZADO",
				item(e.manzana(), "1"), null)).andExpect(status().isCreated());
		registrar(e.alumno().token(), cuerpo(libre, e.desayuno(), lunes, "LIBRE", null, "Un sandwich"))
				.andExpect(status().isCreated());

		assertThatThrownBy(() -> jdbc.update("UPDATE registro_comida SET modalidad = 'EDITADO' WHERE id = ?",
				conAlimentos)).isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update("DELETE FROM registro_comida WHERE id = ?", conAlimentos))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update("UPDATE alimento_consumido SET cantidad = 5 WHERE registro_comida_id = ?",
				conAlimentos)).isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update("DELETE FROM alimento_consumido WHERE registro_comida_id = ?",
				conAlimentos)).isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update("UPDATE registro_libre_comida SET descripcion = 'Otro' "
				+ "WHERE registro_comida_id = ?", libre)).isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update("DELETE FROM registro_libre_comida WHERE registro_comida_id = ?", libre))
				.isInstanceOf(DataIntegrityViolationException.class);
		// Un registro no puede tener a la vez alimentos consumidos y texto libre.
		assertThatThrownBy(() -> jdbc.update(
				"INSERT INTO registro_libre_comida (id, registro_comida_id, descripcion) VALUES (?, ?, 'Algo')",
				UUID.randomUUID(), conAlimentos)).isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update(
				"INSERT INTO alimento_consumido (id, registro_comida_id, alimento_id, porcion_id, cantidad, orden) "
						+ "VALUES (?, ?, ?::uuid, ?::uuid, 1, 0)",
				UUID.randomUUID(), libre, e.manzana().id(), e.manzana().porcionId()))
				.isInstanceOf(DataIntegrityViolationException.class);

		assertThat(cantidad("registro_comida")).isEqualTo(2);
		assertThat(cantidad("alimento_consumido")).isEqualTo(1);
		assertThat(cantidad("registro_libre_comida")).isEqualTo(1);
	}

	// ---- contrato ----

	@Test
	void apiDocsIncluyeLosDosEndpointsDelRegistroDeComidas() throws Exception {
		mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
				.andExpect(jsonPath("$.paths['/api/alumno/registros-comida'].post").exists())
				.andExpect(jsonPath("$.paths['/api/alumno/registros-comida'].post.responses['201']").exists())
				.andExpect(jsonPath("$.paths['/api/alumno/registros-comida'].post.responses['200']").exists())
				.andExpect(jsonPath("$.paths['/api/alumno/registros-comida'].post.responses['409']").exists())
				.andExpect(jsonPath("$.paths['/api/alumno/registros-comida'].get").exists())
				.andExpect(jsonPath("$.components.schemas.RegistrarComidaRequest.properties.modalidad.enum").exists())
				.andExpect(jsonPath("$.components.schemas.RegistroComidaResponse.properties.consumido").exists())
				.andExpect(jsonPath("$.components.schemas.ComparativoDiaResponse").exists());
	}
}
