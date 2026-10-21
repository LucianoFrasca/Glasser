package com.glasser.domain.alumno.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.glasser.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Tests de integración del dominio alumno contra PostgreSQL real (Testcontainers): aislamiento
 * coach↔alumno, el 403 por rol cruzado y el bloqueo de login de un alumno dado de baja. Comparte el
 * mismo contenedor y la misma cache de contexto que {@code AuthIntegrationTests}, por eso la
 * limpieza respeta el mismo orden por FK (ver el comentario de {@code limpiar()} acá y allá).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AlumnoIntegrationTests {

	/** Password que cumple la política de auth (8 a 72 caracteres, D-19). */
	private static final String PASSWORD_COACH = "una-contraseña-larga";

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private JdbcTemplate jdbc;

	@BeforeEach
	void limpiar() {
		// Mismo orden que AuthIntegrationTests: restriccion_alumno y alumno dependen de coach/usuario,
		// se borran primero. No se tocan grupo_muscular ni ejercicio (seed de otra parte).
		jdbc.update("DELETE FROM restriccion_alumno");
		jdbc.update("DELETE FROM alumno");
		jdbc.update("DELETE FROM refresh_token");
		jdbc.update("DELETE FROM coach");
		jdbc.update("DELETE FROM usuario");
	}

	private String json(MvcResult result, String path) throws Exception {
		return JsonPath.read(result.getResponse().getContentAsString(), path);
	}

	private MvcResult registrarCoach(String email) throws Exception {
		return mockMvc.perform(post("/api/auth/registro-coach").contentType(MediaType.APPLICATION_JSON)
				.content("{\"nombre\":\"Coach\",\"email\":\"" + email + "\",\"password\":\"" + PASSWORD_COACH + "\"}"))
				.andReturn();
	}

	private String tokenDeCoachNuevo(String email) throws Exception {
		return json(registrarCoach(email), "$.accessToken");
	}

	private MvcResult darDeAltaAlumno(String tokenCoach, String nombre, String email) throws Exception {
		return mockMvc.perform(post("/api/alumnos").contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoach)
				.content("{\"nombre\":\"" + nombre + "\",\"email\":\"" + email + "\"}"))
				.andReturn();
	}

	private MvcResult login(String email, String password) throws Exception {
		return mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}")).andReturn();
	}

	@Test
	void unAlumnoNoEntraARutasDelCoachYRecibe403ConApiError() throws Exception {
		String tokenCoach = tokenDeCoachNuevo("coach@ejemplo.com");
		MvcResult alta = darDeAltaAlumno(tokenCoach, "Juan", "juan@ejemplo.com");
		String tokenAlumno = json(login("juan@ejemplo.com", json(alta, "$.passwordProvisoria")), "$.accessToken");

		mockMvc.perform(get("/api/alumnos").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAlumno))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
	}

	@Test
	void unCoachNoEntraAlEndpointDeConsentimientoDelAlumnoYRecibe403ConApiError() throws Exception {
		String tokenCoach = tokenDeCoachNuevo("coach@ejemplo.com");

		mockMvc.perform(post("/api/alumno/consentimiento").contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoach)
				.content("{\"acepto\":true}"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
	}

	@Test
	void coachBNoPuedeVerElDetalleDeUnAlumnoDeCoachAYRecibe404() throws Exception {
		String tokenCoachA = tokenDeCoachNuevo("coachA@ejemplo.com");
		String tokenCoachB = tokenDeCoachNuevo("coachB@ejemplo.com");
		String alumnoDeAId = json(darDeAltaAlumno(tokenCoachA, "Juan", "juan@ejemplo.com"), "$.id");

		mockMvc.perform(get("/api/alumnos/" + alumnoDeAId).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoachB))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));
	}

	@Test
	void coachBNoPuedeEditarAUnAlumnoDeCoachAYRecibe404() throws Exception {
		String tokenCoachA = tokenDeCoachNuevo("coachA@ejemplo.com");
		String tokenCoachB = tokenDeCoachNuevo("coachB@ejemplo.com");
		String alumnoDeAId = json(darDeAltaAlumno(tokenCoachA, "Juan", "juan@ejemplo.com"), "$.id");

		mockMvc.perform(patch("/api/alumnos/" + alumnoDeAId).contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoachB)
				.content("{\"restriccionesSalud\":\"Hombro\"}"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));
	}

	@Test
	void coachBNoPuedeDarDeBajaAUnAlumnoDeCoachAYRecibe404() throws Exception {
		String tokenCoachA = tokenDeCoachNuevo("coachA@ejemplo.com");
		String tokenCoachB = tokenDeCoachNuevo("coachB@ejemplo.com");
		String alumnoDeAId = json(darDeAltaAlumno(tokenCoachA, "Juan", "juan@ejemplo.com"), "$.id");

		mockMvc.perform(delete("/api/alumnos/" + alumnoDeAId).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoachB))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));

		// Al coach B no le dejó pasar el 404: el alumno de A sigue activo, no quedó dado de baja.
		assertThat(jdbc.queryForObject("SELECT estado FROM alumno WHERE id = ?::uuid", String.class, alumnoDeAId))
				.isEqualTo("INVITADO");
	}

	@Test
	void listarDelCoachAutenticadoNoIncluyeLosAlumnosDeOtroCoach() throws Exception {
		String tokenCoachA = tokenDeCoachNuevo("coachA@ejemplo.com");
		String tokenCoachB = tokenDeCoachNuevo("coachB@ejemplo.com");
		String alumnoDeAId = json(darDeAltaAlumno(tokenCoachA, "Juan", "juan@ejemplo.com"), "$.id");
		String alumnoDeBId = json(darDeAltaAlumno(tokenCoachB, "Lucía", "lucia@ejemplo.com"), "$.id");

		MvcResult listadoDeA = mockMvc
				.perform(get("/api/alumnos").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoachA))
				.andExpect(status().isOk()).andReturn();

		java.util.List<String> idsListados = JsonPath.read(listadoDeA.getResponse().getContentAsString(), "$[*].id");
		assertThat(idsListados).contains(alumnoDeAId).doesNotContain(alumnoDeBId);
	}

	/**
	 * Hallazgo MEDIO 2 / D-26, de punta a punta: dar de baja a un alumno no solo cambia su estado,
	 * también le bloquea el login, aunque la contraseña provisoria siga siendo la correcta.
	 */
	@Test
	void unAlumnoDadoDeBajaNoPuedeLoguearseAunqueLaContraseñaSeaCorrecta() throws Exception {
		String tokenCoach = tokenDeCoachNuevo("coach@ejemplo.com");
		MvcResult alta = darDeAltaAlumno(tokenCoach, "Juan", "juan@ejemplo.com");
		String alumnoId = json(alta, "$.id");
		String passwordProvisoria = json(alta, "$.passwordProvisoria");

		mockMvc.perform(
				delete("/api/alumnos/" + alumnoId).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoach))
				.andExpect(status().isNoContent());

		mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"juan@ejemplo.com\",\"password\":\"" + passwordProvisoria + "\"}"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.codigo").value("CREDENCIALES_INVALIDAS"));
	}
}
