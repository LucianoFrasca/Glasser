package com.glasser.domain.cuenta.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import com.glasser.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Exportación y eliminación de la cuenta del alumno contra PostgreSQL real (Testcontainers): contrato HTTP,
 * permisos por rol, que no exige el consentimiento y que la eliminación borra la cuenta y deja intacto al resto.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CuentaIntegrationTests {

	private static final String PASSWORD_COACH = "una-contraseña-larga";
	private static final String EXPORTACION = "/api/alumno/exportacion";
	private static final String CUENTA = "/api/alumno/cuenta";
	private static final Path DIRECTORIO = directorioTemporal();

	@DynamicPropertySource
	static void propiedades(DynamicPropertyRegistry registry) {
		registry.add("glasser.progreso.directorio", () -> DIRECTORIO.toString());
	}

	private static Path directorioTemporal() {
		try {
			return Files.createTempDirectory("glasser-cuenta-test");
		}
		catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private JdbcTemplate jdbc;

	@BeforeEach
	@AfterEach
	void limpiar() throws IOException {
		jdbc.execute("TRUNCATE evento_actividad, foto_progreso, registro_peso");
		jdbc.update("DELETE FROM restriccion_alumno");
		jdbc.update("DELETE FROM alumno");
		jdbc.update("DELETE FROM refresh_token");
		jdbc.update("DELETE FROM coach");
		jdbc.update("DELETE FROM usuario");
		try (Stream<Path> archivos = Files.list(DIRECTORIO)) {
			for (Path archivo : archivos.toList()) {
				Files.delete(archivo);
			}
		}
	}

	private String json(MvcResult result, String path) throws Exception {
		return JsonPath.read(result.getResponse().getContentAsString(), path);
	}

	private String tokenDeCoachNuevo(String email) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/auth/registro-coach").contentType(MediaType.APPLICATION_JSON)
				.content("{\"nombre\":\"Coach\",\"email\":\"" + email + "\",\"password\":\"" + PASSWORD_COACH + "\"}"))
				.andReturn();
		return json(result, "$.accessToken");
	}

	/** Un alumno recién dado de alta, que inicia sesión y NO acepta el consentimiento. */
	private String tokenDeAlumnoNuevo(String tokenCoach, String email) throws Exception {
		MvcResult alta = mockMvc.perform(post("/api/alumnos").contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoach)
				.content("{\"nombre\":\"Alumno\",\"email\":\"" + email + "\"}")).andReturn();
		MvcResult login = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"" + email + "\",\"password\":\"" + json(alta, "$.passwordProvisoria") + "\"}"))
				.andReturn();
		return json(login, "$.accessToken");
	}

	private int cantidad(String tabla) {
		return jdbc.queryForObject("SELECT count(*) FROM " + tabla, Integer.class);
	}

	@Test
	void exportarSinConsentimientoDa200ConLosHeadersDeDescargaYNingunSecreto() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		String alumno = tokenDeAlumnoNuevo(coach, "juan@ejemplo.com");

		MvcResult resultado = mockMvc.perform(get(EXPORTACION).header(HttpHeaders.AUTHORIZATION, "Bearer " + alumno))
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.CONTENT_TYPE, startsWith(MediaType.APPLICATION_JSON_VALUE)))
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
				.andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
						startsWith("attachment; filename=\"glasser-datos-")))
				.andExpect(jsonPath("$.alumno.email").value("juan@ejemplo.com"))
				.andExpect(jsonPath("$.alumno.consentimientoEn").doesNotExist())
				.andExpect(jsonPath("$.entrenamientos", hasSize(0)))
				.andExpect(jsonPath("$.fotosProgreso", hasSize(0)))
				.andReturn();

		String cuerpo = resultado.getResponse().getContentAsString();
		assertThat(cuerpo).contains("\n  ");
		assertThat(cuerpo).doesNotContain("password").doesNotContain("hash").doesNotContain("token");
	}

	@Test
	void exportarYEliminarSonSoloDelAlumnoYRequierenAutenticacion() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");

		mockMvc.perform(get(EXPORTACION).header(HttpHeaders.AUTHORIZATION, "Bearer " + coach))
				.andExpect(status().isForbidden());
		mockMvc.perform(delete(CUENTA).header(HttpHeaders.AUTHORIZATION, "Bearer " + coach))
				.andExpect(status().isForbidden());
		mockMvc.perform(get(EXPORTACION)).andExpect(status().isUnauthorized());
		mockMvc.perform(delete(CUENTA)).andExpect(status().isUnauthorized());
	}

	@Test
	void eliminarDa204BorraLaCuentaYNoTocaAOtroAlumnoNiAlCoach() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		String alumno = tokenDeAlumnoNuevo(coach, "juan@ejemplo.com");
		String otro = tokenDeAlumnoNuevo(coach, "ana@ejemplo.com");

		mockMvc.perform(delete(CUENTA).header(HttpHeaders.AUTHORIZATION, "Bearer " + alumno))
				.andExpect(status().isNoContent());

		assertThat(cantidad("alumno")).isEqualTo(1);
		assertThat(cantidad("usuario")).isEqualTo(2);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM usuario WHERE email = 'juan@ejemplo.com'", Integer.class))
				.isZero();
		mockMvc.perform(get(EXPORTACION).header(HttpHeaders.AUTHORIZATION, "Bearer " + alumno))
				.andExpect(status().isNotFound());
		mockMvc.perform(delete(CUENTA).header(HttpHeaders.AUTHORIZATION, "Bearer " + alumno))
				.andExpect(status().isNotFound());
		mockMvc.perform(get(EXPORTACION).header(HttpHeaders.AUTHORIZATION, "Bearer " + otro))
				.andExpect(status().isOk());
	}
}
