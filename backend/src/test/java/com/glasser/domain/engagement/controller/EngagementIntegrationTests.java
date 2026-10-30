package com.glasser.domain.engagement.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;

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
 * Eventos de actividad, racha y zona horaria contra PostgreSQL real (Testcontainers): V11 sobre V10, el trigger de
 * solo alta, la idempotencia por (tipo, referencia), un evento por peso y día, el aislamiento entre alumnos y la
 * validación de la zona.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class EngagementIntegrationTests {

	private static final String PASSWORD_COACH = "una-contraseña-larga";
	private static final ZoneId BUENOS_AIRES = ZoneId.of("America/Argentina/Buenos_Aires");

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private JdbcTemplate jdbc;

	@BeforeEach
	@AfterEach
	void limpiar() {
		jdbc.execute("TRUNCATE evento_actividad, registro_peso");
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

	private AlumnoCreado alumnoDe(String tokenCoach, String email) throws Exception {
		MvcResult alta = mockMvc.perform(post("/api/alumnos").contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoach)
				.content("{\"nombre\":\"Alumno\",\"email\":\"" + email + "\"}")).andReturn();
		MvcResult login = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"" + email + "\",\"password\":\"" + json(alta, "$.passwordProvisoria") + "\"}"))
				.andReturn();
		String token = json(login, "$.accessToken");
		mockMvc.perform(post("/api/alumno/consentimiento").contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + token).content("{\"acepto\":true}"))
				.andExpect(status().isOk());
		return new AlumnoCreado(json(alta, "$.id"), token);
	}

	private ResultActions guardarPeso(String token, UUID id, String kg) throws Exception {
		LocalDate hoy = LocalDate.now(ZoneOffset.UTC);
		return mockMvc.perform(put("/api/alumno/registros-peso/" + hoy).contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
				.content("{\"id\":\"" + id + "\",\"kg\":" + kg + "}"));
	}

	private ResultActions racha(String token) throws Exception {
		return mockMvc.perform(get("/api/alumno/engagement/racha").header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
	}

	private ResultActions zona(String token, String cuerpo) throws Exception {
		return mockMvc.perform(put("/api/alumno/zona-horaria").contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + token).content(cuerpo));
	}

	private UUID insertarEvento(String alumnoId, String tipo, LocalDate fechaLocal) {
		UUID id = UUID.randomUUID();
		jdbc.update("INSERT INTO evento_actividad (id, alumno_id, tipo, referencia_id, ocurrido_en, fecha_local) "
				+ "VALUES (?, ?, ?, ?, now(), ?)", id, UUID.fromString(alumnoId), tipo, UUID.randomUUID(),
				java.sql.Date.valueOf(fechaLocal));
		return id;
	}

	private int eventos(String tipo) {
		return jdbc.queryForObject("SELECT count(*) FROM evento_actividad WHERE tipo = ?", Integer.class, tipo);
	}

	// ---- eventos: un evento por registro, solo de alta ----

	@Test
	void guardarUnPesoCreaUnEventoYRepetirloOReemplazarElDelMismoDiaNoCreaOtro() throws Exception {
		AlumnoCreado alumno = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com");
		UUID id = UUID.randomUUID();

		guardarPeso(alumno.token(), id, "72.5").andExpect(status().isCreated());
		assertThat(eventos("PESO_REGISTRADO")).isEqualTo(1);

		guardarPeso(alumno.token(), id, "72.5").andExpect(status().isOk());
		guardarPeso(alumno.token(), UUID.randomUUID(), "73.0").andExpect(status().isOk());

		assertThat(eventos("PESO_REGISTRADO")).isEqualTo(1);
	}

	@Test
	void elPesoGeneraEventoPeroNoCuentaParaLaRacha() throws Exception {
		AlumnoCreado alumno = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com");

		guardarPeso(alumno.token(), UUID.randomUUID(), "72.5").andExpect(status().isCreated());

		racha(alumno.token()).andExpect(status().isOk()).andExpect(jsonPath("$.rachaActual").value(0))
				.andExpect(jsonPath("$.ultimaActividad").doesNotExist());
	}

	@Test
	void unEventoNoSePuedeModificarNiBorrar() throws Exception {
		AlumnoCreado alumno = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com");
		UUID evento = insertarEvento(alumno.id(), "COMIDA_REGISTRADA", LocalDate.now(BUENOS_AIRES));

		assertThatThrownBy(() -> jdbc.update("UPDATE evento_actividad SET fecha_local = ? WHERE id = ?",
				java.sql.Date.valueOf(LocalDate.of(2026, 1, 1)), evento)).isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update("DELETE FROM evento_actividad WHERE id = ?", evento))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThat(eventos("COMIDA_REGISTRADA")).isEqualTo(1);
	}

	@Test
	void elMismoRegistroDeOrigenNoPuedeGenerarDosEventosDelMismoTipo() throws Exception {
		AlumnoCreado alumno = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com");
		UUID origen = UUID.randomUUID();
		String sql = "INSERT INTO evento_actividad (id, alumno_id, tipo, referencia_id, ocurrido_en, fecha_local) "
				+ "VALUES (?, ?, 'COMIDA_REGISTRADA', ?, now(), current_date)";
		jdbc.update(sql, UUID.randomUUID(), UUID.fromString(alumno.id()), origen);

		assertThatThrownBy(() -> jdbc.update(sql, UUID.randomUUID(), UUID.fromString(alumno.id()), origen))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	// ---- racha ----

	@Test
	void laRachaMuestraActualMaximaUltimoDiaYRiesgoDelPropioAlumnoYNoDeOtro() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com");
		AlumnoCreado otro = alumnoDe(coach, "ana@ejemplo.com");
		LocalDate hoy = LocalDate.now(BUENOS_AIRES);
		insertarEvento(alumno.id(), "ENTRENAMIENTO_FINALIZADO", hoy.minusDays(2));
		insertarEvento(alumno.id(), "COMIDA_REGISTRADA", hoy.minusDays(1));
		insertarEvento(alumno.id(), "COMIDA_REGISTRADA", hoy.minusDays(1));

		racha(alumno.token()).andExpect(status().isOk()).andExpect(jsonPath("$.rachaActual").value(2))
				.andExpect(jsonPath("$.rachaMaxima").value(2))
				.andExpect(jsonPath("$.ultimaActividad").value(hoy.minusDays(1).toString()))
				.andExpect(jsonPath("$.enRiesgoHoy").value(true));
		racha(otro.token()).andExpect(status().isOk()).andExpect(jsonPath("$.rachaActual").value(0))
				.andExpect(jsonPath("$.rachaMaxima").value(0)).andExpect(jsonPath("$.enRiesgoHoy").value(false));
	}

	@Test
	void unCoachNoPuedeLeerLaRachaDeAlumno() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");

		racha(coach).andExpect(status().isForbidden());
	}

	// ---- zona horaria ----

	@Test
	void cambiarLaZonaResponde204SeGuardaYNoMueveLosEventosYaGuardados() throws Exception {
		AlumnoCreado alumno = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com");
		LocalDate dia = LocalDate.of(2026, 6, 30);
		UUID evento = insertarEvento(alumno.id(), "COMIDA_REGISTRADA", dia);

		zona(alumno.token(), "{\"zona\":\"America/Santiago\"}").andExpect(status().isNoContent());

		assertThat(jdbc.queryForObject("SELECT zona_horaria FROM alumno WHERE id = ?", String.class,
				UUID.fromString(alumno.id()))).isEqualTo("America/Santiago");
		assertThat(jdbc.queryForObject("SELECT fecha_local FROM evento_actividad WHERE id = ?", java.sql.Date.class, evento)
				.toLocalDate()).isEqualTo(dia);
	}

	@Test
	void unAlumnoNuevoTieneLaZonaDeBuenosAiresPorDefecto() throws Exception {
		AlumnoCreado alumno = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com");

		assertThat(jdbc.queryForObject("SELECT zona_horaria FROM alumno WHERE id = ?", String.class,
				UUID.fromString(alumno.id()))).isEqualTo("America/Argentina/Buenos_Aires");
	}

	@Test
	void unaZonaInvalidaOVaciaResponde400() throws Exception {
		AlumnoCreado alumno = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com");

		zona(alumno.token(), "{\"zona\":\"Marte/Olympus\"}").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"));
		zona(alumno.token(), "{\"zona\":\"\"}").andExpect(status().isBadRequest());
		zona(alumno.token(), "{}").andExpect(status().isBadRequest());
	}
}
