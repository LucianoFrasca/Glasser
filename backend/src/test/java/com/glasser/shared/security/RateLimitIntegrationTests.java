package com.glasser.shared.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.glasser.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * El filtro de rate limiting dentro de la cadena de seguridad real (D-182), con límites bajos para poder
 * agotarlos: el login por IP y las escrituras autenticadas por usuario, con el {@code sub} del JWT.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestPropertySource(properties = {
		"glasser.rate-limit.login-por-minuto=2",
		"glasser.rate-limit.escrituras-por-minuto=1",
		"glasser.rate-limit.escrituras-rafaga=3" })
class RateLimitIntegrationTests {

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private JdbcTemplate jdbc;

	@Test
	void elLoginSuperadoElLimiteResponde429ConRetryAfterYApiError() throws Exception {
		String credenciales = "{\"email\":\"nadie@ejemplo.com\",\"password\":\"incorrecta-123\"}";
		for (int i = 0; i < 2; i++) {
			mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(credenciales))
					.andExpect(status().isUnauthorized());
		}

		mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(credenciales))
				.andExpect(status().isTooManyRequests())
				.andExpect(header().exists(HttpHeaders.RETRY_AFTER))
				.andExpect(jsonPath("$.codigo").value("DEMASIADOS_PEDIDOS"));
	}

	@Test
	void lasEscriturasAutenticadasSuperadoElLimiteDeSuUsuarioResponden429ConElTokenReal() throws Exception {
		jdbc.update("DELETE FROM refresh_token");
		jdbc.update("DELETE FROM coach");
		jdbc.update("DELETE FROM usuario");
		String registro = mockMvc.perform(post("/api/auth/registro-coach").contentType(MediaType.APPLICATION_JSON)
				.content("{\"nombre\":\"Ana\",\"email\":\"ana-rl@ejemplo.com\",\"password\":\"una-contraseña-larga\"}"))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		String bearer = "Bearer " + JsonPath.read(registro, "$.accessToken");

		for (int i = 0; i < 3; i++) {
			mockMvc.perform(post("/api/alimentos").header(HttpHeaders.AUTHORIZATION, bearer)
					.contentType(MediaType.APPLICATION_JSON).content("{}"))
					.andExpect(status().isBadRequest());
		}

		mockMvc.perform(post("/api/alimentos").header(HttpHeaders.AUTHORIZATION, bearer)
				.contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isTooManyRequests())
				.andExpect(header().exists(HttpHeaders.RETRY_AFTER));
	}
}
