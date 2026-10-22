package com.glasser.domain.rutina.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
 * Rutinas versionadas contra PostgreSQL real (Testcontainers): versionado, aislamiento coach↔alumno,
 * permisos por rol, restricciones de la base y el contrato en {@code /v3/api-docs}. Limpia las tablas
 * de rutina antes y después de cada test porque los otros tests de integración borran alumnos y
 * coaches, y las FK de rutina (sin cascada) lo impedirían si quedaran filas.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class RutinaIntegrationTests {

	private static final String PASSWORD_COACH = "una-contraseña-larga";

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
		// TRUNCATE y no DELETE: los triggers de inmutabilidad rechazan el DELETE de filas del histórico.
		jdbc.execute("TRUNCATE serie_realizada, entrenamiento_realizado, ejercicio_rutina, dia_rutina, version_rutina, rutina");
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

	private List<UUID> ejerciciosDelCatalogo(int cantidad) {
		return jdbc.queryForList("SELECT id FROM ejercicio ORDER BY nombre LIMIT ?", UUID.class, cantidad);
	}

	private static String ejercicio(UUID id, String extra) {
		return "{\"ejercicioId\":\"" + id + "\",\"series\":4,\"repeticionesMin\":8,\"repeticionesMax\":12,"
				+ "\"descansoSegundos\":90,\"pideRir\":true" + extra + "}";
	}

	private static String dia(String nombre, String... ejercicios) {
		return "{\"nombre\":\"" + nombre + "\",\"ejercicios\":[" + String.join(",", ejercicios) + "]}";
	}

	private static String rutina(String... dias) {
		return "{\"dias\":[" + String.join(",", dias) + "]}";
	}

	private ResultActions guardar(String tokenCoach, String alumnoId, String cuerpo) throws Exception {
		return mockMvc.perform(put("/api/alumnos/" + alumnoId + "/rutina").contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoach).content(cuerpo));
	}

	private ResultActions verComoCoach(String tokenCoach, String alumnoId) throws Exception {
		return mockMvc.perform(get("/api/alumnos/" + alumnoId + "/rutina")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoach));
	}

	private ResultActions verComoAlumno(String tokenAlumno) throws Exception {
		return mockMvc.perform(get("/api/alumno/rutina").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAlumno));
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

	// ---- versionado ----

	@Test
	void flujoDelCoachGuardarLeerYGuardarDeNuevoCierraLaV1YDejaLaV2VigenteSinTocarLosIdsDeLaV1() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		List<UUID> ids = ejerciciosDelCatalogo(3);

		MvcResult v1 = guardar(coach, alumno.id(), rutina(
				dia("Día 1", ejercicio(ids.get(0), ",\"cargaSugeridaKg\":60.5,\"nota\":\"  Bajá controlado  \""),
						ejercicio(ids.get(1), "")),
				dia("Día 2", ejercicio(ids.get(2), ""))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(1))
				.andExpect(jsonPath("$.fechaInicio").isNotEmpty())
				.andExpect(jsonPath("$.dias", hasSize(2)))
				.andExpect(jsonPath("$.dias[0].nombre").value("Día 1"))
				.andExpect(jsonPath("$.dias[0].ejercicios", hasSize(2)))
				.andExpect(jsonPath("$.dias[0].ejercicios[0].ejercicioId").value(ids.get(0).toString()))
				.andExpect(jsonPath("$.dias[0].ejercicios[0].nombre").isNotEmpty())
				.andExpect(jsonPath("$.dias[0].ejercicios[0].grupoMuscular").isNotEmpty())
				.andExpect(jsonPath("$.dias[0].ejercicios[0].series").value(4))
				.andExpect(jsonPath("$.dias[0].ejercicios[0].repeticionesMin").value(8))
				.andExpect(jsonPath("$.dias[0].ejercicios[0].repeticionesMax").value(12))
				.andExpect(jsonPath("$.dias[0].ejercicios[0].descansoSegundos").value(90))
				.andExpect(jsonPath("$.dias[0].ejercicios[0].cargaSugeridaKg").value(60.5))
				.andExpect(jsonPath("$.dias[0].ejercicios[0].pideRir").value(true))
				.andExpect(jsonPath("$.dias[0].ejercicios[0].nota").value("Bajá controlado"))
				.andExpect(jsonPath("$.dias[0].ejercicios[1].cargaSugeridaKg").value(nullValue()))
				.andExpect(jsonPath("$.dias[0].ejercicios[1].nota").value(nullValue()))
				.andReturn();

		verComoCoach(coach, alumno.id()).andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(1))
				.andExpect(jsonPath("$.dias[0].ejercicios[0].id").value(json(v1, "$.dias[0].ejercicios[0].id")))
				.andExpect(jsonPath("$.dias[0].ejercicios[0].cargaSugeridaKg").value(60.5))
				.andExpect(jsonPath("$.dias[1].nombre").value("Día 2"));

		List<UUID> idsDeLaV1 = jdbc.queryForList("""
				SELECT er.id FROM ejercicio_rutina er
				JOIN dia_rutina d ON d.id = er.dia_rutina_id
				JOIN version_rutina v ON v.id = d.version_rutina_id
				WHERE v.numero = 1 ORDER BY d.orden, er.orden
				""", UUID.class);
		assertThat(idsDeLaV1).hasSize(3);
		assertThat(idsDeLaV1.get(0).toString()).isEqualTo(json(v1, "$.dias[0].ejercicios[0].id"));

		MvcResult v2 = guardar(coach, alumno.id(), rutina(dia("Único", ejercicio(ids.get(0), ""))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(2))
				.andExpect(jsonPath("$.dias", hasSize(1)))
				.andReturn();

		assertThat(cantidad("rutina")).isEqualTo(1);
		assertThat(cantidad("version_rutina")).isEqualTo(2);
		assertThat(jdbc.queryForObject("SELECT fecha_fin FROM version_rutina WHERE numero = 1",
				java.sql.Timestamp.class)).isNotNull();
		assertThat(jdbc.queryForObject("SELECT fecha_fin FROM version_rutina WHERE numero = 2",
				java.sql.Timestamp.class)).isNull();
		// La v1 conserva su contenido y sus ids: es lo que van a referenciar los entrenamientos.
		assertThat(jdbc.queryForList("""
				SELECT er.id FROM ejercicio_rutina er
				JOIN dia_rutina d ON d.id = er.dia_rutina_id
				JOIN version_rutina v ON v.id = d.version_rutina_id
				WHERE v.numero = 1 ORDER BY d.orden, er.orden
				""", UUID.class)).containsExactlyElementsOf(idsDeLaV1);
		assertThat(jdbc.queryForObject("""
				SELECT count(*) FROM dia_rutina d JOIN version_rutina v ON v.id = d.version_rutina_id
				WHERE v.numero = 1 AND d.nombre IN ('Día 1', 'Día 2')
				""", Integer.class)).isEqualTo(2);
		assertThat(json(v2, "$.dias[0].ejercicios[0].id")).isNotIn(idsDeLaV1.stream().map(UUID::toString).toList());

		verComoCoach(coach, alumno.id()).andExpect(jsonPath("$.version").value(2));
		verComoAlumno(alumno.token()).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(2));
	}

	@Test
	void unSoloVigenteTrasGuardadosRepetidos() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		UUID ejercicio = ejerciciosDelCatalogo(1).get(0);

		for (int i = 1; i <= 5; i++) {
			guardar(coach, alumno.id(), rutina(dia("Día", ejercicio(ejercicio, ""))))
					.andExpect(status().isOk()).andExpect(jsonPath("$.version").value(i));
		}

		assertThat(jdbc.queryForObject("SELECT count(*) FROM version_rutina WHERE fecha_fin IS NULL", Integer.class))
				.isEqualTo(1);
		assertThat(jdbc.queryForList("SELECT numero FROM version_rutina ORDER BY numero", Integer.class))
				.containsExactly(1, 2, 3, 4, 5);
	}

	@Test
	void guardadosConcurrentesDelMismoAlumnoNuncaDejanDosVigentesNiNumerosRepetidos() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		String cuerpo = rutina(dia("Día", ejercicio(ejerciciosDelCatalogo(1).get(0), "")));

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
				// 409 solo puede ser el choque del alta inicial de la rutina; nunca un 500.
				assertThat(codigo).isIn(200, 409);
				if (codigo == 200) {
					guardadosOk++;
				}
			}
			assertThat(guardadosOk).isGreaterThanOrEqualTo(1);
			assertThat(cantidad("version_rutina")).isEqualTo(guardadosOk);
		}
		finally {
			pool.shutdownNow();
		}
		assertThat(jdbc.queryForObject("SELECT count(*) FROM version_rutina WHERE fecha_fin IS NULL", Integer.class))
				.isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT max(numero) FROM version_rutina", Integer.class))
				.isEqualTo(cantidad("version_rutina"));
	}

	@Test
	void unGuardadoQueNoObtieneElLockATiempoRecibe409EnLugarDeQuedarEsperando() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		String cuerpo = rutina(dia("Día", ejercicio(ejerciciosDelCatalogo(1).get(0), "")));
		guardar(coach, alumno.id(), cuerpo).andExpect(status().isOk());

		ExecutorService pool = Executors.newSingleThreadExecutor();
		try (Connection otraTransaccion = dataSource.getConnection()) {
			otraTransaccion.setAutoCommit(false);
			try (PreparedStatement lock = otraTransaccion
					.prepareStatement("SELECT id FROM rutina WHERE alumno_id = ? FOR UPDATE")) {
				lock.setObject(1, UUID.fromString(alumno.id()));
				lock.executeQuery();
			}
			Future<Integer> guardado = pool
					.submit(() -> guardar(coach, alumno.id(), cuerpo).andReturn().getResponse().getStatus());
			try {
				assertThat(guardado.get(15, TimeUnit.SECONDS)).isEqualTo(409);
			}
			finally {
				otraTransaccion.rollback();
			}
		}
		finally {
			pool.shutdownNow();
		}
		assertThat(cantidad("version_rutina")).isEqualTo(1);
	}

	// ---- aislamiento y sin rutina ----

	@Test
	void coachBRecibe404AlLeerYAlGuardarLaRutinaDelAlumnoDeCoachA() throws Exception {
		String coachA = tokenDeCoachNuevo("coachA@ejemplo.com");
		String coachB = tokenDeCoachNuevo("coachB@ejemplo.com");
		AlumnoCreado alumnoDeA = alumnoDe(coachA, "juan@ejemplo.com");
		UUID ejercicio = ejerciciosDelCatalogo(1).get(0);
		guardar(coachA, alumnoDeA.id(), rutina(dia("Día", ejercicio(ejercicio, "")))).andExpect(status().isOk());

		verComoCoach(coachB, alumnoDeA.id()).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));
		guardar(coachB, alumnoDeA.id(), rutina(dia("Otra", ejercicio(ejercicio, ""))))
				.andExpect(status().isNotFound()).andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));

		assertThat(cantidad("version_rutina")).isEqualTo(1);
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
	void sinRutinaElCoachSobreAlumnoPropioYElAlumnoRecibenElMismo204SinCuerpo() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");

		verComoCoach(coach, alumno.id()).andExpect(status().isNoContent()).andExpect(content().string(""));
		verComoAlumno(alumno.token()).andExpect(status().isNoContent()).andExpect(content().string(""));
	}

	@Test
	void cadaAlumnoLeeSoloSuPropiaRutina() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado juan = alumnoDe(coach, "juan@ejemplo.com");
		AlumnoCreado lucia = alumnoDe(coach, "lucia@ejemplo.com");
		UUID ejercicio = ejerciciosDelCatalogo(1).get(0);
		guardar(coach, juan.id(), rutina(dia("Rutina de Juan", ejercicio(ejercicio, "")))).andExpect(status().isOk());

		verComoAlumno(juan.token()).andExpect(status().isOk())
				.andExpect(jsonPath("$.dias[0].nombre").value("Rutina de Juan"));
		verComoAlumno(lucia.token()).andExpect(status().isNoContent());

		guardar(coach, lucia.id(), rutina(dia("Rutina de Lucía", ejercicio(ejercicio, "")))).andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(1));
		verComoAlumno(juan.token()).andExpect(jsonPath("$.dias[0].nombre").value("Rutina de Juan"));
		verComoAlumno(lucia.token()).andExpect(jsonPath("$.dias[0].nombre").value("Rutina de Lucía"));
	}

	@Test
	void unAlumnoInvitadoYUnoPausadoRecibenRutinaPeroUnoEnBajaDa404() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado invitado = alumnoDe(coach, "invitado@ejemplo.com");
		AlumnoCreado pausado = alumnoDe(coach, "pausado@ejemplo.com");
		AlumnoCreado enBaja = alumnoDe(coach, "baja@ejemplo.com");
		String cuerpo = rutina(dia("Día", ejercicio(ejerciciosDelCatalogo(1).get(0), "")));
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
		String cuerpo = rutina(dia("Día", ejercicio(ejerciciosDelCatalogo(1).get(0), "")));

		verComoCoach(alumno.token(), alumno.id()).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
		guardar(alumno.token(), alumno.id(), cuerpo).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
		verComoAlumno(coach).andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
		assertThat(cantidad("version_rutina")).isZero();
	}

	@Test
	void sinTokenLosTresEndpointsRespondenUnauthorized() throws Exception {
		String alumnoId = UUID.randomUUID().toString();

		mockMvc.perform(get("/api/alumnos/" + alumnoId + "/rutina")).andExpect(status().isUnauthorized());
		mockMvc.perform(put("/api/alumnos/" + alumnoId + "/rutina").contentType(MediaType.APPLICATION_JSON)
				.content(rutina())).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/alumno/rutina")).andExpect(status().isUnauthorized());
	}

	@Test
	void unTokenSinElClaimDeIdentidadDa403YNuncaUn500() throws Exception {
		String alumnoId = UUID.randomUUID().toString();

		verComoCoach(tokenSinClaimDeIdentidad("COACH"), alumnoId).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
		guardar(tokenSinClaimDeIdentidad("COACH"), alumnoId, rutina(dia("Día", ejercicio(UUID.randomUUID(), ""))))
				.andExpect(status().isForbidden());
		verComoAlumno(tokenSinClaimDeIdentidad("ALUMNO")).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
	}

	// ---- validaciones ----

	@Test
	void unaRutinaInvalidaDa400ConCodigoValidacionYNoCreaNada() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		UUID ejercicio = ejerciciosDelCatalogo(1).get(0);

		// día sin ejercicios
		guardar(coach, alumno.id(), rutina(dia("Día 1"))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"));
		// sin días
		guardar(coach, alumno.id(), rutina()).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"));
		// parámetro fuera de rango, con el campo en el detalle
		guardar(coach, alumno.id(), rutina(dia("Día 1", ejercicio(ejercicio, "").replace("\"series\":4", "\"series\":11"))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detalles[0].campo").value("dias[0].ejercicios[0].series"));
		// repeticiones mínimas mayores a las máximas
		guardar(coach, alumno.id(), rutina(dia("Día 1", ejercicio(ejercicio, "")
				.replace("\"repeticionesMin\":8", "\"repeticionesMin\":13"))))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"));
		// carga negativa
		guardar(coach, alumno.id(), rutina(dia("Día 1", ejercicio(ejercicio, ",\"cargaSugeridaKg\":-1"))))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"));
		// nombres de día repetidos
		guardar(coach, alumno.id(), rutina(dia("Piernas", ejercicio(ejercicio, "")),
				dia("piernas", ejercicio(ejercicio, "")))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"));
		// nombres que Java acepta como distintos y la base normaliza igual (sigma final): 400, no 500
		guardar(coach, alumno.id(), rutina(dia("ΑΣ", ejercicio(ejercicio, "")),
				dia("ασ", ejercicio(ejercicio, "")))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"));
		// carácter NUL en el nombre o en la nota: PostgreSQL no lo admite y responde 400, no 500
		guardar(coach, alumno.id(), rutina(dia("Día\\u00001", ejercicio(ejercicio, ""))))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"));
		guardar(coach, alumno.id(), rutina(dia("Día 1", ejercicio(ejercicio, ",\"nota\":\"Bajá\\u0000lento\""))))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"));
		// ejercicio inexistente en el catálogo
		guardar(coach, alumno.id(), rutina(dia("Día 1", ejercicio(UUID.randomUUID(), ""))))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"))
				.andExpect(jsonPath("$.mensaje").value("Alguno de los ejercicios elegidos no existe en el catálogo."));

		assertThat(cantidad("rutina")).isZero();
		assertThat(cantidad("version_rutina")).isZero();
	}

	@Test
	void unaRutinaInvalidaNoCierraLaVersionVigente() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		UUID ejercicio = ejerciciosDelCatalogo(1).get(0);
		guardar(coach, alumno.id(), rutina(dia("Día 1", ejercicio(ejercicio, "")))).andExpect(status().isOk());

		guardar(coach, alumno.id(), rutina(dia("Día 1", ejercicio(UUID.randomUUID(), ""))))
				.andExpect(status().isBadRequest());

		assertThat(jdbc.queryForObject("SELECT count(*) FROM version_rutina WHERE fecha_fin IS NULL", Integer.class))
				.isEqualTo(1);
		verComoCoach(coach, alumno.id()).andExpect(jsonPath("$.version").value(1));
	}

	// ---- restricciones de la base ----

	@Test
	void laBaseRechazaParametrosInvalidosYNoBorraElHistoricoEnCascada() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		UUID ejercicio = ejerciciosDelCatalogo(1).get(0);
		guardar(coach, alumno.id(), rutina(dia("Día 1", ejercicio(ejercicio, "")))).andExpect(status().isOk());

		// INSERT y no UPDATE: el UPDATE lo frena antes el trigger de inmutabilidad, no el CHECK.
		String insertarCopia = """
				INSERT INTO ejercicio_rutina (id, dia_rutina_id, ejercicio_id, orden, series, repeticiones_min,
				    repeticiones_max, descanso_segundos, carga_sugerida_kg, pide_rir)
				SELECT gen_random_uuid(), dia_rutina_id, ejercicio_id, 1, %d, %d, %d, 90, %s, false
				FROM ejercicio_rutina
				""";
		assertThatThrownBy(() -> jdbc.update(insertarCopia.formatted(4, 20, 10, "NULL")))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update(insertarCopia.formatted(11, 8, 12, "NULL")))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update(insertarCopia.formatted(4, 8, 12, "-1")))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update("DELETE FROM version_rutina"))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update("DELETE FROM rutina")).isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update("DELETE FROM alumno")).isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update("""
				INSERT INTO version_rutina (id, rutina_id, numero, fecha_inicio)
				SELECT gen_random_uuid(), rutina_id, 99, now() FROM version_rutina LIMIT 1
				""")).isInstanceOf(DataIntegrityViolationException.class);
		assertThat(cantidad("ejercicio_rutina")).isEqualTo(1);
	}

	@Test
	void laBaseNoDejaModificarNiBorrarElHistoricoNiReabrirUnaVersionCerrada() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		UUID ejercicio = ejerciciosDelCatalogo(1).get(0);
		guardar(coach, alumno.id(), rutina(dia("Día 1", ejercicio(ejercicio, "")))).andExpect(status().isOk());
		guardar(coach, alumno.id(), rutina(dia("Día 1", ejercicio(ejercicio, "")))).andExpect(status().isOk());

		List<String> cambios = List.of(
				"UPDATE ejercicio_rutina SET nota = 'cambiada'",
				"DELETE FROM ejercicio_rutina",
				"UPDATE dia_rutina SET nombre = 'Otro'",
				"DELETE FROM dia_rutina",
				"UPDATE version_rutina SET fecha_fin = now() WHERE fecha_fin IS NOT NULL",
				"UPDATE version_rutina SET fecha_fin = NULL WHERE fecha_fin IS NOT NULL",
				"UPDATE version_rutina SET numero = 99 WHERE fecha_fin IS NULL",
				"UPDATE version_rutina SET fecha_fin = now(), fecha_inicio = now() WHERE fecha_fin IS NULL");
		for (String cambio : cambios) {
			assertThatThrownBy(() -> jdbc.update(cambio)).as(cambio)
					.isInstanceOf(DataIntegrityViolationException.class);
		}

		assertThat(cantidad("ejercicio_rutina")).isEqualTo(2);
		assertThat(jdbc.queryForList("SELECT numero FROM version_rutina WHERE fecha_fin IS NOT NULL", Integer.class))
				.containsExactly(1);
		verComoCoach(coach, alumno.id()).andExpect(jsonPath("$.version").value(2));
	}

	// ---- tope del cuerpo ----

	@Test
	void unCuerpoDeMasDe256KbDa413AntesDeLlegarALaSeguridadYALaApi() throws Exception {
		String enorme = "{\"relleno\":\"" + "x".repeat((int) LimiteDeCuerpoFilter.MAX_BYTES) + "\"}";

		mockMvc.perform(put("/api/alumnos/" + UUID.randomUUID() + "/rutina").contentType(MediaType.APPLICATION_JSON)
				.content(enorme)).andExpect(status().is(413))
				.andExpect(jsonPath("$.codigo").value("CUERPO_DEMASIADO_GRANDE"));
	}

	@Test
	void unCuerpoChunkedSinLargoDa411() throws Exception {
		mockMvc.perform(put("/api/alumnos/" + UUID.randomUUID() + "/rutina").contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.TRANSFER_ENCODING, "chunked")).andExpect(status().is(411))
				.andExpect(jsonPath("$.codigo").value("LARGO_REQUERIDO"));
	}

	// ---- contrato OpenAPI ----

	@Test
	void apiDocsIncluyeLosTresEndpointsDeRutina() throws Exception {
		mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
				.andExpect(jsonPath("$.paths['/api/alumnos/{alumnoId}/rutina'].get").exists())
				.andExpect(jsonPath("$.paths['/api/alumnos/{alumnoId}/rutina'].put").exists())
				.andExpect(jsonPath("$.paths['/api/alumno/rutina'].get").exists())
				.andExpect(jsonPath("$.paths['/api/alumno/rutina'].get.responses['204']").exists())
				.andExpect(jsonPath("$.components.schemas.RutinaResponse").exists())
				.andExpect(jsonPath("$.components.schemas.GuardarRutinaRequest").exists());
	}
}
