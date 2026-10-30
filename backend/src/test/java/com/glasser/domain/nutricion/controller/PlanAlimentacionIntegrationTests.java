package com.glasser.domain.nutricion.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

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
 * Plan de alimentación versionado contra PostgreSQL real (Testcontainers): versionado, totales por día,
 * aislamiento coach↔alumno, alimentos disponibles, restricciones y triggers de la base y el contrato en
 * {@code /v3/api-docs}. Limpia las tablas del plan antes y después de cada test porque los otros tests de
 * integración borran alumnos y coaches, y las FK del plan (sin cascada) lo impedirían si quedaran filas.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PlanAlimentacionIntegrationTests {

	private static final String PASSWORD_COACH = "una-contraseña-larga";

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private JdbcTemplate jdbc;
	@Autowired
	private DataSource dataSource;
	@Autowired
	private JwtEncoder jwtEncoder;

	/** Prefijo único por test: los alimentos que crea se identifican por él y se borran al final. */
	private final String prefijo = "Zp" + UUID.randomUUID().toString().substring(0, 8);

	@BeforeEach
	@AfterEach
	void limpiar() {
		// TRUNCATE y no DELETE: los triggers de inmutabilidad rechazan el DELETE de filas del histórico.
		// Los registros de comidas (V9) apuntan a las comidas del plan: PostgreSQL exige truncarlos juntos.
		jdbc.execute("TRUNCATE alimento_consumido, registro_libre_comida, registro_comida, alimento_planificado_comida, "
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

	/** Alumno ya creado: su id y el access token que obtiene al loguearse con la contraseña provisoria. */
	private record AlumnoCreado(String id, String token) {
	}

	private AlumnoCreado alumnoDe(String tokenCoach, String email) throws Exception {
		MvcResult alta = mockMvc.perform(post("/api/alumnos").contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoach)
				.content("{\"nombre\":\"Alumno\",\"email\":\"" + email + "\"}")).andReturn();
		MvcResult login = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"" + email + "\",\"password\":\"" + json(alta, "$.passwordProvisoria") + "\"}"))
				.andReturn();
		return new AlumnoCreado(json(alta, "$.id"), json(login, "$.accessToken"));
	}

	/** Un alimento con su porción base. */
	private record Alim(String id, String porcionId) {
	}

	/** Alimento global con una porción de 100 g: 100 kcal, 10 P, 20 C, 5 G por porción. */
	private Alim alimentoGlobal(String nombre) {
		return alimentoGlobal(nombre, "CURADURIA", "100", "10", "20", "5");
	}

	private Alim alimentoGlobal(String nombre, String fuente, String kcal, String proteinas, String carbohidratos,
			String grasas) {
		UUID id = UUID.randomUUID();
		UUID porcion = UUID.randomUUID();
		jdbc.update("INSERT INTO alimento (id, nombre, fuente, creado_en) VALUES (?, ?, ?, now())", id,
				prefijo + " " + nombre, fuente);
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
		return "{\"alimentoId\":\"" + alimento.id() + "\",\"porcionId\":\"" + alimento.porcionId()
				+ "\",\"cantidad\":" + cantidad + "}";
	}

	private static String comida(String nombre, String... items) {
		return "{\"nombre\":\"" + nombre + "\",\"alimentos\":[" + String.join(",", items) + "]}";
	}

	private static String dia(String diaSemana, String... comidas) {
		return "{\"diaSemana\":\"" + diaSemana + "\",\"comidas\":[" + String.join(",", comidas) + "]}";
	}

	private static String plan(String... dias) {
		return "{\"dias\":[" + String.join(",", dias) + "]}";
	}

	private ResultActions guardar(String tokenCoach, String alumnoId, String cuerpo) throws Exception {
		return mockMvc.perform(put("/api/alumnos/" + alumnoId + "/plan-alimentacion")
				.contentType(MediaType.APPLICATION_JSON).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoach)
				.content(cuerpo));
	}

	private ResultActions verComoCoach(String tokenCoach, String alumnoId) throws Exception {
		return mockMvc.perform(get("/api/alumnos/" + alumnoId + "/plan-alimentacion")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoach));
	}

	private ResultActions verComoAlumno(String tokenAlumno) throws Exception {
		return mockMvc.perform(get("/api/alumno/plan-alimentacion")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAlumno));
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

	private String planDeUnDia(Alim alimento) {
		return plan(dia("LUNES", comida("Desayuno", item(alimento, "1"))));
	}

	// ---- versionado ----

	@Test
	void flujoDelCoachGuardarLeerYGuardarDeNuevoCierraLaV1YDejaLaV2VigenteSinTocarLaV1() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Alim avena = alimentoGlobal("Avena");
		Alim huevo = alimentoGlobal("Huevo", "OPEN_FOOD_FACTS", "70", "6", "0.5", "5");

		MvcResult v1 = guardar(coach, alumno.id(), plan(
				dia("MARTES", comida("Cena", item(huevo, "2"))),
				dia("LUNES", comida("  Desayuno ", item(avena, "1.5"), item(huevo, "1")), comida("Almuerzo", item(avena, "2")))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(1))
				.andExpect(jsonPath("$.versionId").isNotEmpty())
				.andExpect(jsonPath("$.fechaInicio").isNotEmpty())
				.andExpect(jsonPath("$.dias", hasSize(2)))
				// siempre en orden de semana, aunque el request venga desordenado
				.andExpect(jsonPath("$.dias[0].diaSemana").value("LUNES"))
				.andExpect(jsonPath("$.dias[1].diaSemana").value("MARTES"))
				.andExpect(jsonPath("$.dias[0].comidas", hasSize(2)))
				.andExpect(jsonPath("$.dias[0].comidas[0].nombre").value("Desayuno"))
				.andExpect(jsonPath("$.dias[0].comidas[0].alimentos[0].alimentoId").value(avena.id()))
				.andExpect(jsonPath("$.dias[0].comidas[0].alimentos[0].nombre").value(prefijo + " Avena"))
				.andExpect(jsonPath("$.dias[0].comidas[0].alimentos[0].porcionId").value(avena.porcionId()))
				.andExpect(jsonPath("$.dias[0].comidas[0].alimentos[0].porcionDescripcion").value("1 porción (100 g)"))
				.andExpect(jsonPath("$.dias[0].comidas[0].alimentos[0].porcionGramos").value(100.0))
				.andExpect(jsonPath("$.dias[0].comidas[0].alimentos[0].cantidad").value(1.5))
				// 1,5 x (100 kcal, 10 P, 20 C, 5 G)
				.andExpect(jsonPath("$.dias[0].comidas[0].alimentos[0].macros.kcal").value(150.0))
				.andExpect(jsonPath("$.dias[0].comidas[0].alimentos[0].macros.proteinas").value(15.0))
				.andExpect(jsonPath("$.dias[0].comidas[0].alimentos[0].macros.carbohidratos").value(30.0))
				.andExpect(jsonPath("$.dias[0].comidas[0].alimentos[0].macros.grasas").value(7.5))
				// macros de una porción entera (cantidad 1), para recalcular con otra cantidad
				.andExpect(jsonPath("$.dias[0].comidas[0].alimentos[0].macrosPorcion.kcal").value(100.0))
				.andExpect(jsonPath("$.dias[0].comidas[0].alimentos[0].macrosPorcion.proteinas").value(10.0))
				.andExpect(jsonPath("$.dias[0].comidas[0].alimentos[0].macrosPorcion.carbohidratos").value(20.0))
				.andExpect(jsonPath("$.dias[0].comidas[0].alimentos[0].macrosPorcion.grasas").value(5.0))
				.andReturn();

		verComoCoach(coach, alumno.id()).andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(1))
				.andExpect(jsonPath("$.versionId").value(json(v1, "$.versionId")))
				.andExpect(jsonPath("$.dias[0].id").value(json(v1, "$.dias[0].id")))
				.andExpect(jsonPath("$.dias[0].comidas[0].alimentos[1].id")
						.value(json(v1, "$.dias[0].comidas[0].alimentos[1].id")))
				.andExpect(jsonPath("$.dias[1].comidas[0].nombre").value("Cena"));

		List<UUID> idsDeLaV1 = idsDeAlimentosPlanificados(1);
		assertThat(idsDeLaV1).hasSize(4);

		MvcResult v2 = guardar(coach, alumno.id(), plan(dia("JUEVES", comida("Merienda", item(avena, "1")))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(2))
				.andExpect(jsonPath("$.dias", hasSize(1)))
				.andReturn();

		assertThat(cantidad("plan_alimentacion")).isEqualTo(1);
		assertThat(cantidad("version_plan")).isEqualTo(2);
		assertThat(jdbc.queryForObject("SELECT fecha_fin FROM version_plan WHERE numero = 1", java.sql.Timestamp.class))
				.isNotNull();
		assertThat(jdbc.queryForObject("SELECT fecha_fin FROM version_plan WHERE numero = 2", java.sql.Timestamp.class))
				.isNull();
		// La v1 conserva su contenido y sus ids; la v2 tiene filas nuevas.
		assertThat(idsDeAlimentosPlanificados(1)).containsExactlyElementsOf(idsDeLaV1);
		assertThat(jdbc.queryForObject("""
				SELECT count(*) FROM dia_plan d JOIN version_plan v ON v.id = d.version_plan_id
				WHERE v.numero = 1 AND d.dia_semana IN ('LUNES', 'MARTES')
				""", Integer.class)).isEqualTo(2);
		assertThat(json(v2, "$.dias[0].comidas[0].alimentos[0].id")).isNotIn(idsDeLaV1.stream().map(UUID::toString).toList());
		assertThat(json(v2, "$.versionId")).isNotEqualTo(json(v1, "$.versionId"));

		verComoCoach(coach, alumno.id()).andExpect(jsonPath("$.version").value(2));
		verComoAlumno(alumno.token()).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(2))
				.andExpect(jsonPath("$.dias[0].diaSemana").value("JUEVES"));
	}

	private List<UUID> idsDeAlimentosPlanificados(int numeroDeVersion) {
		return jdbc.queryForList("""
				SELECT ap.id FROM alimento_planificado_comida ap
				JOIN comida_planificada c ON c.id = ap.comida_planificada_id
				JOIN dia_plan d ON d.id = c.dia_plan_id
				JOIN version_plan v ON v.id = d.version_plan_id
				WHERE v.numero = ? ORDER BY d.dia_semana, c.orden, ap.orden
				""", UUID.class, numeroDeVersion);
	}

	@Test
	void totalesPorDiaSeCalculanYSeGuardanYUnDiaSinComidasQuedaEnCero() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Alim pollo = alimentoGlobal("Pollo", "CURADURIA", "165", "31", "0", "3.6");
		Alim arroz = alimentoGlobal("Arroz", "CURADURIA", "130.5", "2.7", "28", "0.3");

		guardar(coach, alumno.id(), plan(
				dia("LUNES", comida("Almuerzo", item(pollo, "1.5"), item(arroz, "2")), comida("Cena", item(pollo, "1"))),
				dia("DOMINGO")))
				.andExpect(status().isOk())
				// kcal: 247,50 + 261,00 + 165,00 ; P: 46,50 + 5,40 + 31,00 ; C: 0 + 56 ; G: 5,40 + 0,60 + 3,60
				.andExpect(jsonPath("$.dias[0].totales.kcal").value(673.5))
				.andExpect(jsonPath("$.dias[0].totales.proteinas").value(82.9))
				.andExpect(jsonPath("$.dias[0].totales.carbohidratos").value(56.0))
				.andExpect(jsonPath("$.dias[0].totales.grasas").value(9.6))
				.andExpect(jsonPath("$.dias[1].diaSemana").value("DOMINGO"))
				.andExpect(jsonPath("$.dias[1].comidas", hasSize(0)))
				.andExpect(jsonPath("$.dias[1].totales.kcal").value(0.0))
				.andExpect(jsonPath("$.dias[1].totales.proteinas").value(0.0))
				.andExpect(jsonPath("$.dias[1].totales.carbohidratos").value(0.0))
				.andExpect(jsonPath("$.dias[1].totales.grasas").value(0.0));

		assertThat(jdbc.queryForObject("SELECT kcal FROM dia_plan WHERE dia_semana = 'LUNES'", java.math.BigDecimal.class))
				.isEqualByComparingTo("673.50");
		assertThat(jdbc.queryForObject("SELECT grasas FROM dia_plan WHERE dia_semana = 'DOMINGO'", java.math.BigDecimal.class))
				.isEqualByComparingTo("0");
		// Los macros del alimento no se guardan: solo la cantidad y la referencia a la porción.
		verComoAlumno(alumno.token()).andExpect(jsonPath("$.dias[0].totales.kcal").value(673.5))
				.andExpect(jsonPath("$.dias[0].comidas[0].alimentos[1].macros.kcal").value(261.0));
	}

	@Test
	void unSoloVigenteTrasGuardadosRepetidos() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Alim avena = alimentoGlobal("Avena");

		for (int i = 1; i <= 5; i++) {
			guardar(coach, alumno.id(), planDeUnDia(avena)).andExpect(status().isOk())
					.andExpect(jsonPath("$.version").value(i));
		}

		assertThat(jdbc.queryForObject("SELECT count(*) FROM version_plan WHERE fecha_fin IS NULL", Integer.class))
				.isEqualTo(1);
		assertThat(jdbc.queryForList("SELECT numero FROM version_plan ORDER BY numero", Integer.class))
				.containsExactly(1, 2, 3, 4, 5);
	}

	@Test
	void guardadosConcurrentesDelMismoAlumnoNuncaDejanDosVigentesNiNumerosRepetidos() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		String cuerpo = planDeUnDia(alimentoGlobal("Avena"));

		ExecutorService pool = Executors.newFixedThreadPool(4);
		try {
			List<Future<Integer>> resultados = new ArrayList<>();
			for (int i = 0; i < 4; i++) {
				Callable<Integer> guardado = () -> guardar(coach, alumno.id(), cuerpo).andReturn().getResponse()
						.getStatus();
				resultados.add(pool.submit(guardado));
			}
			int guardadosOk = 0;
			for (Future<Integer> resultado : resultados) {
				int codigo = resultado.get();
				// 409 solo puede ser el choque del alta inicial del plan; nunca un 500.
				assertThat(codigo).isIn(200, 409);
				if (codigo == 200) {
					guardadosOk++;
				}
			}
			assertThat(guardadosOk).isGreaterThanOrEqualTo(1);
			assertThat(cantidad("version_plan")).isEqualTo(guardadosOk);
		}
		finally {
			pool.shutdownNow();
		}
		assertThat(jdbc.queryForObject("SELECT count(*) FROM version_plan WHERE fecha_fin IS NULL", Integer.class))
				.isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT max(numero) FROM version_plan", Integer.class))
				.isEqualTo(cantidad("version_plan"));
	}

	@Test
	void unGuardadoQueNoObtieneElLockATiempoRecibe409EnLugarDeQuedarEsperando() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		String cuerpo = planDeUnDia(alimentoGlobal("Avena"));
		guardar(coach, alumno.id(), cuerpo).andExpect(status().isOk());

		ExecutorService pool = Executors.newSingleThreadExecutor();
		try (Connection otraTransaccion = dataSource.getConnection()) {
			otraTransaccion.setAutoCommit(false);
			try (PreparedStatement lock = otraTransaccion
					.prepareStatement("SELECT id FROM plan_alimentacion WHERE alumno_id = ? FOR UPDATE")) {
				lock.setObject(1, UUID.fromString(alumno.id()));
				lock.executeQuery();
			}
			Future<MvcResult> guardado = pool.submit(() -> guardar(coach, alumno.id(), cuerpo).andReturn());
			try {
				MvcResult resultado = guardado.get(15, TimeUnit.SECONDS);
				assertThat(resultado.getResponse().getStatus()).isEqualTo(409);
				assertThat(json(resultado, "$.codigo")).isEqualTo("CONFLICTO_CONCURRENCIA");
			}
			finally {
				otraTransaccion.rollback();
			}
		}
		finally {
			pool.shutdownNow();
		}
		assertThat(cantidad("version_plan")).isEqualTo(1);
	}

	// ---- aislamiento y sin plan ----

	@Test
	void coachBRecibe404AlLeerYAlGuardarElPlanDelAlumnoDeCoachA() throws Exception {
		String coachA = tokenDeCoachNuevo("coachA@ejemplo.com");
		String coachB = tokenDeCoachNuevo("coachB@ejemplo.com");
		AlumnoCreado alumnoDeA = alumnoDe(coachA, "juan@ejemplo.com");
		Alim avena = alimentoGlobal("Avena");
		guardar(coachA, alumnoDeA.id(), planDeUnDia(avena)).andExpect(status().isOk());

		verComoCoach(coachB, alumnoDeA.id()).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));
		guardar(coachB, alumnoDeA.id(), planDeUnDia(avena)).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));

		assertThat(cantidad("version_plan")).isEqualTo(1);
	}

	@Test
	void alumnoInexistenteDaElMismoNoEncontradoQueUnoAjeno() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		String ajeno = tokenDeCoachNuevo("otro@ejemplo.com");

		String mensajeDeAjeno = json(verComoCoach(ajeno, alumno.id()).andReturn(), "$.mensaje");
		String mensajeDeInexistente = json(verComoCoach(coach, UUID.randomUUID().toString()).andReturn(), "$.mensaje");

		assertThat(mensajeDeAjeno).isEqualTo(mensajeDeInexistente);
	}

	@Test
	void sinPlanElCoachSobreAlumnoPropioYElAlumnoRecibenElMismo204SinCuerpo() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");

		verComoCoach(coach, alumno.id()).andExpect(status().isNoContent()).andExpect(content().string(""));
		verComoAlumno(alumno.token()).andExpect(status().isNoContent()).andExpect(content().string(""));
	}

	@Test
	void cadaAlumnoLeeSoloSuPropioPlan() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado juan = alumnoDe(coach, "juan@ejemplo.com");
		AlumnoCreado lucia = alumnoDe(coach, "lucia@ejemplo.com");
		Alim avena = alimentoGlobal("Avena");
		guardar(coach, juan.id(), plan(dia("LUNES", comida("Plan de Juan", item(avena, "1"))))).andExpect(status().isOk());

		verComoAlumno(juan.token()).andExpect(status().isOk())
				.andExpect(jsonPath("$.dias[0].comidas[0].nombre").value("Plan de Juan"));
		verComoAlumno(lucia.token()).andExpect(status().isNoContent());

		guardar(coach, lucia.id(), plan(dia("LUNES", comida("Plan de Lucía", item(avena, "1")))))
				.andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
		verComoAlumno(juan.token()).andExpect(jsonPath("$.dias[0].comidas[0].nombre").value("Plan de Juan"));
		verComoAlumno(lucia.token()).andExpect(jsonPath("$.dias[0].comidas[0].nombre").value("Plan de Lucía"));
	}

	@Test
	void unAlumnoInvitadoYUnoPausadoRecibenPlanPeroUnoEnBajaDa404() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado invitado = alumnoDe(coach, "invitado@ejemplo.com");
		AlumnoCreado pausado = alumnoDe(coach, "pausado@ejemplo.com");
		AlumnoCreado enBaja = alumnoDe(coach, "baja@ejemplo.com");
		String cuerpo = planDeUnDia(alimentoGlobal("Avena"));
		jdbc.update("UPDATE alumno SET estado = 'PAUSADO' WHERE id = ?::uuid", pausado.id());

		guardar(coach, invitado.id(), cuerpo).andExpect(status().isOk());
		guardar(coach, pausado.id(), cuerpo).andExpect(status().isOk());

		guardar(coach, enBaja.id(), cuerpo).andExpect(status().isOk());
		mockMvc.perform(delete("/api/alumnos/" + enBaja.id()).header(HttpHeaders.AUTHORIZATION, "Bearer " + coach))
				.andExpect(status().isNoContent());
		verComoCoach(coach, enBaja.id()).andExpect(status().isNotFound());
		guardar(coach, enBaja.id(), cuerpo).andExpect(status().isNotFound());
		verComoAlumno(enBaja.token()).andExpect(status().isNotFound());
	}

	// ---- permisos ----

	@Test
	void unAlumnoNoEntraALosEndpointsDelCoachYUnCoachNoEntraALosDelAlumno() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		String cuerpo = planDeUnDia(alimentoGlobal("Avena"));

		verComoCoach(alumno.token(), alumno.id()).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
		guardar(alumno.token(), alumno.id(), cuerpo).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
		verComoAlumno(coach).andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
		assertThat(cantidad("version_plan")).isZero();
	}

	@Test
	void sinTokenLosTresEndpointsRespondenUnauthorized() throws Exception {
		String alumnoId = UUID.randomUUID().toString();

		mockMvc.perform(get("/api/alumnos/" + alumnoId + "/plan-alimentacion")).andExpect(status().isUnauthorized());
		mockMvc.perform(put("/api/alumnos/" + alumnoId + "/plan-alimentacion").contentType(MediaType.APPLICATION_JSON)
				.content(plan())).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/alumno/plan-alimentacion")).andExpect(status().isUnauthorized());
	}

	@Test
	void unTokenSinElClaimDeIdentidadDa403YNuncaUn500() throws Exception {
		String alumnoId = UUID.randomUUID().toString();
		String cuerpo = plan(dia("LUNES", comida("Cena", item(new Alim(UUID.randomUUID().toString(), UUID.randomUUID().toString()), "1"))));

		verComoCoach(tokenSinClaimDeIdentidad("COACH"), alumnoId).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
		guardar(tokenSinClaimDeIdentidad("COACH"), alumnoId, cuerpo).andExpect(status().isForbidden());
		verComoAlumno(tokenSinClaimDeIdentidad("ALUMNO")).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
	}

	// ---- alimentos disponibles ----

	@Test
	void unAlimentoManualDeOtroUsuarioOUnoInexistenteDanElMismo400YElPropioSeAcepta() throws Exception {
		String coachA = tokenDeCoachNuevo("coachA@ejemplo.com");
		String coachB = tokenDeCoachNuevo("coachB@ejemplo.com");
		AlumnoCreado alumnoDeA = alumnoDe(coachA, "juan@ejemplo.com");
		AlumnoCreado alumnoDeB = alumnoDe(coachB, "lucia@ejemplo.com");
		Alim manualDeB = alimentoManual(coachB, "Receta de B");
		Alim inexistente = new Alim(UUID.randomUUID().toString(), UUID.randomUUID().toString());

		MvcResult ajeno = guardar(coachA, alumnoDeA.id(), planDeUnDia(manualDeB)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION")).andReturn();
		MvcResult noExiste = guardar(coachA, alumnoDeA.id(), planDeUnDia(inexistente)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION")).andReturn();
		assertThat(json(ajeno, "$.mensaje")).isEqualTo(json(noExiste, "$.mensaje"));
		assertThat(cantidad("version_plan")).isZero();

		guardar(coachB, alumnoDeB.id(), planDeUnDia(manualDeB)).andExpect(status().isOk())
				.andExpect(jsonPath("$.dias[0].comidas[0].alimentos[0].nombre").value(prefijo + " Receta de B"))
				// 1 u = 80 kcal, 4 P, 10 C, 2 G
				.andExpect(jsonPath("$.dias[0].totales.kcal").value(80.0));
	}

	@Test
	void unAlimentoManualDeUnAlumnoNoSePuedeUsarEnElPlan() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Alim delAlumno = alimentoManual(alumno.token(), "Receta del alumno");

		guardar(coach, alumno.id(), planDeUnDia(delAlumno)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"));
	}

	@Test
	void unaPorcionQueNoEsDelAlimentoDa400() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Alim avena = alimentoGlobal("Avena");
		Alim huevo = alimentoGlobal("Huevo");

		guardar(coach, alumno.id(), planDeUnDia(new Alim(avena.id(), huevo.porcionId()))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"));

		assertThat(cantidad("version_plan")).isZero();
	}

	// ---- validaciones ----

	@Test
	void unPlanInvalidoDa400ConCodigoValidacionYNoCreaNada() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Alim avena = alimentoGlobal("Avena");
		Alim huevo = alimentoGlobal("Huevo");

		// día repetido
		guardar(coach, alumno.id(), plan(dia("LUNES", comida("Desayuno", item(avena, "1"))),
				dia("LUNES", comida("Cena", item(huevo, "1"))))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"));
		// sin días y sin ninguna comida
		guardar(coach, alumno.id(), plan()).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"));
		guardar(coach, alumno.id(), plan(dia("LUNES"), dia("MARTES"))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"));
		// día de la semana inexistente
		guardar(coach, alumno.id(), planDeUnDia(avena).replace("LUNES", "FERIADO")).andExpect(status().isBadRequest());
		// comida sin alimentos
		guardar(coach, alumno.id(), plan(dia("LUNES", comida("Desayuno")))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"));
		// nombres de comida repetidos en un día, sin importar mayúsculas ni espacios
		guardar(coach, alumno.id(), plan(dia("LUNES", comida("Cena", item(avena, "1")),
				comida(" cena ", item(huevo, "1"))))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"));
		// nombres que Java acepta como distintos y la base normaliza igual (sigma final): 400, no 500
		guardar(coach, alumno.id(), plan(dia("LUNES", comida("ΑΣ", item(avena, "1")),
				comida("ασ", item(huevo, "1"))))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"));
		// carácter NUL, de control y de formato en el nombre
		guardar(coach, alumno.id(), plan(dia("LUNES", comida("Ce\\u0000na", item(avena, "1")))))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"));
		guardar(coach, alumno.id(), plan(dia("LUNES", comida("Ce\\u202Ena", item(avena, "1")))))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"));
		// nombre de 61 caracteres
		guardar(coach, alumno.id(), plan(dia("LUNES", comida("a".repeat(61), item(avena, "1")))))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"));
		// cantidad: cero, negativa, pasada de 9999,99 y con tres decimales
		for (String cantidad : List.of("0", "-1", "10000", "9999.991", "1.234")) {
			guardar(coach, alumno.id(), plan(dia("LUNES", comida("Cena", item(avena, cantidad)))))
					.andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"));
		}
		// alimento repetido en la misma comida
		guardar(coach, alumno.id(), plan(dia("LUNES", comida("Cena", item(avena, "1"), item(avena, "2")))))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"));

		assertThat(cantidad("plan_alimentacion")).isZero();
		assertThat(cantidad("version_plan")).isZero();
	}

	@Test
	void lasCotasDeComidasYAlimentosSeAplicanEnLaApi() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		List<Alim> alimentos = IntStream.range(0, 21).mapToObj(i -> alimentoGlobal("A" + i)).toList();

		String[] ochoComidas = IntStream.range(0, 8)
				.mapToObj(i -> comida("Comida " + i, item(alimentos.get(0), "1"))).toArray(String[]::new);
		String[] nueveComidas = IntStream.range(0, 9)
				.mapToObj(i -> comida("Comida " + i, item(alimentos.get(0), "1"))).toArray(String[]::new);
		String[] veinteAlimentos = alimentos.subList(0, 20).stream().map(a -> item(a, "1")).toArray(String[]::new);
		String[] veintiunoAlimentos = alimentos.stream().map(a -> item(a, "1")).toArray(String[]::new);

		guardar(coach, alumno.id(), plan(dia("LUNES", nueveComidas))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"))
				.andExpect(jsonPath("$.detalles[0].campo").value("dias[0].comidas"));
		guardar(coach, alumno.id(), plan(dia("LUNES", comida("Cena", veintiunoAlimentos))))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"))
				.andExpect(jsonPath("$.detalles[0].campo").value("dias[0].comidas[0].alimentos"));
		assertThat(cantidad("version_plan")).isZero();

		guardar(coach, alumno.id(), plan(dia("LUNES", ochoComidas), dia("MARTES", comida("Cena", veinteAlimentos))))
				.andExpect(status().isOk());
	}

	@Test
	void unPlanInvalidoNoCierraLaVersionVigente() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Alim avena = alimentoGlobal("Avena");
		guardar(coach, alumno.id(), planDeUnDia(avena)).andExpect(status().isOk());

		guardar(coach, alumno.id(), plan(dia("LUNES", comida("Cena", item(avena, "0"))))).andExpect(status().isBadRequest());
		guardar(coach, alumno.id(), planDeUnDia(new Alim(UUID.randomUUID().toString(), UUID.randomUUID().toString())))
				.andExpect(status().isBadRequest());

		assertThat(jdbc.queryForObject("SELECT count(*) FROM version_plan WHERE fecha_fin IS NULL", Integer.class))
				.isEqualTo(1);
		verComoCoach(coach, alumno.id()).andExpect(jsonPath("$.version").value(1));
	}

	// ---- tope del cuerpo (D-43) ----

	@Test
	void elPeorCasoDe7Dias8ComidasY20AlimentosEntraEnElTopeDe256KbConHolgura() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		List<Alim> alimentos = IntStream.range(0, 20).mapToObj(i -> alimentoGlobal("A" + i)).toList();
		String[] veinte = alimentos.stream().map(a -> item(a, "9999.99")).toArray(String[]::new);
		String[] ocho = IntStream.range(0, 8).mapToObj(i -> comida("x".repeat(60 - 1) + i, veinte)).toArray(String[]::new);
		String[] dias = java.util.Arrays.stream(new String[] { "LUNES", "MARTES", "MIERCOLES", "JUEVES", "VIERNES",
				"SABADO", "DOMINGO" }).map(d -> dia(d, ocho)).toArray(String[]::new);
		String cuerpo = plan(dias);

		int bytes = cuerpo.getBytes(StandardCharsets.UTF_8).length;
		assertThat(bytes).as("tamaño del peor caso").isLessThan((int) LimiteDeCuerpoFilter.MAX_BYTES * 2 / 3);

		guardar(coach, alumno.id(), cuerpo).andExpect(status().isOk()).andExpect(jsonPath("$.dias", hasSize(7)));
		assertThat(cantidad("alimento_planificado_comida")).isEqualTo(7 * 8 * 20);
	}

	// ---- restricciones y triggers de la base ----

	@Test
	void laBaseRechazaPorcionesDeOtroAlimentoYRangosInvalidosYNoBorraElHistoricoEnCascada() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Alim avena = alimentoGlobal("Avena");
		Alim huevo = alimentoGlobal("Huevo");
		guardar(coach, alumno.id(), planDeUnDia(avena)).andExpect(status().isOk());

		// INSERT y no UPDATE: el UPDATE lo frena antes el trigger de inmutabilidad, no el CHECK.
		String insertarCopia = """
				INSERT INTO alimento_planificado_comida (id, comida_planificada_id, alimento_id, porcion_id, cantidad, orden)
				SELECT gen_random_uuid(), comida_planificada_id, ?::uuid, ?::uuid, ?::numeric, 1
				FROM alimento_planificado_comida
				""";
		// FK compuesto: la porción tiene que ser del alimento
		assertThatThrownBy(() -> jdbc.update(insertarCopia, avena.id(), huevo.porcionId(), "1"))
				.isInstanceOf(DataIntegrityViolationException.class);
		// cantidad > 0
		assertThatThrownBy(() -> jdbc.update(insertarCopia, huevo.id(), huevo.porcionId(), "0"))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update(insertarCopia, huevo.id(), huevo.porcionId(), "-1"))
				.isInstanceOf(DataIntegrityViolationException.class);
		// día de la semana fuera del dominio y totales negativos
		assertThatThrownBy(() -> jdbc.update("""
				INSERT INTO dia_plan (id, version_plan_id, dia_semana, kcal, proteinas, carbohidratos, grasas)
				SELECT gen_random_uuid(), version_plan_id, 'FERIADO', 0, 0, 0, 0 FROM dia_plan
				""")).isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update("""
				INSERT INTO dia_plan (id, version_plan_id, dia_semana, kcal, proteinas, carbohidratos, grasas)
				SELECT gen_random_uuid(), version_plan_id, 'MARTES', -1, 0, 0, 0 FROM dia_plan
				""")).isInstanceOf(DataIntegrityViolationException.class);
		// día repetido en la versión
		assertThatThrownBy(() -> jdbc.update("""
				INSERT INTO dia_plan (id, version_plan_id, dia_semana, kcal, proteinas, carbohidratos, grasas)
				SELECT gen_random_uuid(), version_plan_id, dia_semana, 0, 0, 0, 0 FROM dia_plan
				""")).isInstanceOf(DataIntegrityViolationException.class);
		// sin cascada: no se borra un padre con hijos
		assertThatThrownBy(() -> jdbc.update("DELETE FROM version_plan")).isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update("DELETE FROM plan_alimentacion"))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update("DELETE FROM alumno")).isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update("DELETE FROM porcion_alimento WHERE id = ?::uuid", avena.porcionId()))
				.isInstanceOf(DataIntegrityViolationException.class);
		// una segunda versión vigente
		assertThatThrownBy(() -> jdbc.update("""
				INSERT INTO version_plan (id, plan_id, numero, fecha_inicio)
				SELECT gen_random_uuid(), plan_id, 99, now() FROM version_plan LIMIT 1
				""")).isInstanceOf(DataIntegrityViolationException.class);
		assertThat(cantidad("alimento_planificado_comida")).isEqualTo(1);
	}

	@Test
	void laBaseNoDejaModificarNiBorrarElHistoricoNiReabrirUnaVersionCerrada() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		Alim avena = alimentoGlobal("Avena");
		guardar(coach, alumno.id(), planDeUnDia(avena)).andExpect(status().isOk());
		guardar(coach, alumno.id(), planDeUnDia(avena)).andExpect(status().isOk());

		List<String> cambios = List.of(
				"UPDATE alimento_planificado_comida SET cantidad = 5",
				"DELETE FROM alimento_planificado_comida",
				"UPDATE comida_planificada SET nombre = 'Otro'",
				"DELETE FROM comida_planificada",
				"UPDATE dia_plan SET kcal = 1",
				"DELETE FROM dia_plan",
				"UPDATE version_plan SET fecha_fin = now() WHERE fecha_fin IS NOT NULL",
				"UPDATE version_plan SET fecha_fin = NULL WHERE fecha_fin IS NOT NULL",
				"UPDATE version_plan SET numero = 99 WHERE fecha_fin IS NULL",
				"UPDATE version_plan SET fecha_fin = now(), fecha_inicio = now() WHERE fecha_fin IS NULL",
				"UPDATE porcion_alimento SET kcal = kcal + 1",
				"UPDATE porcion_alimento SET gramos = gramos + 1");
		for (String cambio : cambios) {
			assertThatThrownBy(() -> jdbc.update(cambio)).as(cambio).isInstanceOf(DataIntegrityViolationException.class);
		}

		assertThat(cantidad("alimento_planificado_comida")).isEqualTo(2);
		assertThat(jdbc.queryForList("SELECT numero FROM version_plan WHERE fecha_fin IS NOT NULL", Integer.class))
				.containsExactly(1);
		verComoCoach(coach, alumno.id()).andExpect(jsonPath("$.version").value(2));
	}

	// ---- tope del cuerpo ----

	@Test
	void unCuerpoDeMasDe256KbDa413() throws Exception {
		String enorme = "{\"relleno\":\"" + "x".repeat((int) LimiteDeCuerpoFilter.MAX_BYTES) + "\"}";

		mockMvc.perform(put("/api/alumnos/" + UUID.randomUUID() + "/plan-alimentacion")
				.contentType(MediaType.APPLICATION_JSON).content(enorme)).andExpect(status().is(413))
				.andExpect(jsonPath("$.codigo").value("CUERPO_DEMASIADO_GRANDE"));
	}

	// ---- contrato OpenAPI ----

	@Test
	void apiDocsIncluyeLosTresEndpointsDelPlanDeAlimentacion() throws Exception {
		mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
				.andExpect(jsonPath("$.paths['/api/alumnos/{alumnoId}/plan-alimentacion'].get").exists())
				.andExpect(jsonPath("$.paths['/api/alumnos/{alumnoId}/plan-alimentacion'].put").exists())
				.andExpect(jsonPath("$.paths['/api/alumno/plan-alimentacion'].get").exists())
				.andExpect(jsonPath("$.paths['/api/alumno/plan-alimentacion'].get.responses['204']").exists())
				.andExpect(jsonPath("$.paths['/api/alumnos/{alumnoId}/plan-alimentacion'].put.responses['409']").exists())
				.andExpect(jsonPath("$.components.schemas.PlanAlimentacionResponse").exists())
				.andExpect(jsonPath("$.components.schemas.DiaPlanResponse.properties.totales").exists())
				.andExpect(jsonPath("$.components.schemas.GuardarPlanAlimentacionRequest").exists())
				.andExpect(jsonPath("$.components.schemas.DiaPlanRequest.properties.diaSemana.enum").exists());
	}
}
