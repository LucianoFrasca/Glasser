package com.glasser.domain.ejercicio.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.glasser.TestcontainersConfiguration;
import com.glasser.domain.auth.service.AccessTokenService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** El catálogo es seed de la migración V4: estos tests no escriben ni borran nada. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class EjercicioIntegrationTests {

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private JdbcTemplate jdbc;
	@Autowired
	private JwtEncoder jwtEncoder;

	private String bearer(String rol) {
		Instant ahora = Instant.now();
		JwtClaimsSet claims = JwtClaimsSet.builder().subject(UUID.randomUUID().toString())
				.claim(AccessTokenService.CLAIM_ROL, rol).issuedAt(ahora).expiresAt(ahora.plusSeconds(900))
				.build();
		String token = jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
				claims)).getTokenValue();
		return "Bearer " + token;
	}

	private ResultActions comoCoach(String ruta) throws Exception {
		return mockMvc.perform(get(ruta).header(HttpHeaders.AUTHORIZATION, bearer("COACH")));
	}

	/** Busca con el texto como parámetro, sin pasar por la plantilla de la URL (que re-codificaría el %). */
	private ResultActions buscarComoCoach(String q) throws Exception {
		return mockMvc.perform(get("/api/ejercicios").param("q", q)
				.header(HttpHeaders.AUTHORIZATION, bearer("COACH")));
	}

	private UUID idDeGrupo(String nombre) {
		return jdbc.queryForObject("SELECT id FROM grupo_muscular WHERE nombre = ?", UUID.class, nombre);
	}

	@Test
	void elSeedTiene8GruposY40EjerciciosYCadaGrupoTiene5() {
		assertThat(jdbc.queryForObject("SELECT count(*) FROM grupo_muscular", Integer.class)).isEqualTo(8);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM ejercicio", Integer.class)).isEqualTo(40);
		assertThat(jdbc.queryForObject("""
				SELECT count(*) FROM (
				    SELECT grupo_muscular_id FROM ejercicio GROUP BY grupo_muscular_id HAVING count(*) = 5
				) g""", Integer.class)).isEqualTo(8);
	}

	@Test
	void gruposMuscularesDevuelveLosOchoOrdenadosPorNombre() throws Exception {
		comoCoach("/api/grupos-musculares")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(8)))
				.andExpect(jsonPath("$[0].id").isNotEmpty())
				.andExpect(jsonPath("$[0].nombre").value("Bíceps"))
				.andExpect(jsonPath("$[1].nombre").value("Core"))
				.andExpect(jsonPath("$[7].nombre").value("Tríceps"));
	}

	@Test
	void sinTokenResponde401EnLosDosEndpoints() throws Exception {
		mockMvc.perform(get("/api/grupos-musculares")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/ejercicios")).andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
	}

	@Test
	void unCoachYUnAlumnoPuedenLeerLosDosEndpoints() throws Exception {
		for (String rol : new String[] { "COACH", "ALUMNO" }) {
			mockMvc.perform(get("/api/grupos-musculares").header(HttpHeaders.AUTHORIZATION, bearer(rol)))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$", hasSize(8)));
			mockMvc.perform(get("/api/ejercicios").header(HttpHeaders.AUTHORIZATION, bearer(rol)))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.totalElementos").value(40));
		}
	}

	@Test
	void soloLecturaEscribirEnElCatalogoResponde403() throws Exception {
		String coach = bearer("COACH");
		String alumno = bearer("ALUMNO");
		String cuerpo = "{\"nombre\":\"Ejercicio nuevo\"}";
		for (String token : new String[] { coach, alumno }) {
			for (String ruta : new String[] { "/api/ejercicios", "/api/grupos-musculares" }) {
				mockMvc.perform(post(ruta).header(HttpHeaders.AUTHORIZATION, token)
						.contentType(MediaType.APPLICATION_JSON).content(cuerpo))
						.andExpect(status().isForbidden());
				mockMvc.perform(put(ruta + "/" + UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, token)
						.contentType(MediaType.APPLICATION_JSON).content(cuerpo))
						.andExpect(status().isForbidden());
				mockMvc.perform(delete(ruta + "/" + UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, token))
						.andExpect(status().isForbidden());
			}
		}
		mockMvc.perform(post("/api/ejercicios").contentType(MediaType.APPLICATION_JSON).content(cuerpo))
				.andExpect(status().isUnauthorized());
		assertThat(jdbc.queryForObject("SELECT count(*) FROM ejercicio", Integer.class)).isEqualTo(40);
	}

	/** La regla de SecurityConfig abre solo las dos rutas exactas: cualquier variante cae en el deny by default. */
	@Test
	void lasVariantesDeLasRutasDelCatalogoResponden403() throws Exception {
		for (String ruta : new String[] { "/api/ejercicios/", "/api/ejercicios/" + UUID.randomUUID(),
				"/api/grupos-musculares/", "/api/grupos-musculares/" + UUID.randomUUID() }) {
			comoCoach(ruta).andExpect(status().isForbidden());
		}
	}

	@Test
	void filtraPorGrupoMuscularYDevuelveEjerciciosOrdenadosPorNombre() throws Exception {
		UUID pecho = idDeGrupo("Pecho");

		comoCoach("/api/ejercicios?grupoMuscularId=" + pecho)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElementos").value(5))
				.andExpect(jsonPath("$.contenido", hasSize(5)))
				.andExpect(jsonPath("$.contenido[0].nombre").value("Aperturas planas con mancuernas"))
				.andExpect(jsonPath("$.contenido[1].nombre").value("Cruces de cables en polea"))
				.andExpect(jsonPath("$.contenido[4].nombre").value("Pullover con mancuerna"))
				.andExpect(jsonPath("$.contenido[0].id").isNotEmpty())
				.andExpect(jsonPath("$.contenido[0].grupoMuscular.id").value(pecho.toString()))
				.andExpect(jsonPath("$.contenido[0].grupoMuscular.nombre").value("Pecho"));
	}

	@Test
	void grupoMuscularInexistenteDevuelvePaginaVacia() throws Exception {
		comoCoach("/api/ejercicios?grupoMuscularId=" + UUID.randomUUID())
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.contenido", hasSize(0)))
				.andExpect(jsonPath("$.totalElementos").value(0))
				.andExpect(jsonPath("$.totalPaginas").value(0));
	}

	@Test
	void busquedaNoDistingueMayusculasDeMinusculas() throws Exception {
		comoCoach("/api/ejercicios?q=PRESS&size=50")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.contenido[*].nombre", hasItem("Press de banca plano con barra")))
				.andExpect(jsonPath("$.contenido[*].nombre", hasItem("Press francés con barra")))
				.andExpect(jsonPath("$.totalElementos").value(4));
	}

	@Test
	void busquedaSinAcentosEncuentraNombresConAcento() throws Exception {
		comoCoach("/api/ejercicios?q=biceps")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElementos").value(1))
				.andExpect(jsonPath("$.contenido[0].nombre").value("Curl de bíceps parado con barra"));
		comoCoach("/api/ejercicios?q=JALON")
				.andExpect(jsonPath("$.contenido[0].nombre").value("Jalón al pecho en polea"));
	}

	@Test
	void busquedaConAcentoYMayusculaEncuentraNombresSinAcento() throws Exception {
		buscarComoCoach("PRÉSS")
				.andExpect(jsonPath("$.totalElementos").value(4));
		buscarComoCoach("Glúteo")
				.andExpect(jsonPath("$.contenido[0].nombre").value("Patada de glúteo en polea baja"));
		buscarComoCoach("ÉXTENSIÓN")
				.andExpect(jsonPath("$.contenido[0].nombre").value("Extensión de tríceps en polea con soga"));
	}

	@Test
	void elTextoDeBusquedaSeRecortaYUnTextoEnBlancoNoFiltra() throws Exception {
		buscarComoCoach("  biceps  ").andExpect(jsonPath("$.totalElementos").value(1));
		buscarComoCoach("  ").andExpect(jsonPath("$.totalElementos").value(40));
	}

	@Test
	void losComodinesDeLikeSeTratanComoTextoLiteral() throws Exception {
		buscarComoCoach("%").andExpect(jsonPath("$.totalElementos").value(0));
		buscarComoCoach("_").andExpect(jsonPath("$.totalElementos").value(0));
	}

	@Test
	void filtrosCombinadosTextoYGrupoMuscular() throws Exception {
		comoCoach("/api/ejercicios?q=press&grupoMuscularId=" + idDeGrupo("Pecho"))
				.andExpect(jsonPath("$.totalElementos").value(2))
				.andExpect(jsonPath("$.contenido[0].nombre").value("Press de banca plano con barra"))
				.andExpect(jsonPath("$.contenido[1].nombre").value("Press inclinado con mancuernas"));
		comoCoach("/api/ejercicios?q=press&grupoMuscularId=" + idDeGrupo("Core"))
				.andExpect(jsonPath("$.totalElementos").value(0));
	}

	@Test
	void paginaElResultadoYCalculaLosTotales() throws Exception {
		comoCoach("/api/ejercicios?size=15&page=2")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.contenido", hasSize(10)))
				.andExpect(jsonPath("$.pagina").value(2))
				.andExpect(jsonPath("$.tamanio").value(15))
				.andExpect(jsonPath("$.totalElementos").value(40))
				.andExpect(jsonPath("$.totalPaginas").value(3));
		comoCoach("/api/ejercicios?size=15&page=3")
				.andExpect(jsonPath("$.contenido", hasSize(0)));
		comoCoach("/api/ejercicios?size=50&page=1000")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.contenido", hasSize(0)));
		comoCoach("/api/ejercicios")
				.andExpect(jsonPath("$.contenido", hasSize(20)))
				.andExpect(jsonPath("$.tamanio").value(20));
	}

	@Test
	void laPaginacionNoRepiteNiPierdeEjercicios() throws Exception {
		String pagina0 = comoCoach("/api/ejercicios?size=20&page=0").andReturn().getResponse()
				.getContentAsString(StandardCharsets.UTF_8);
		String pagina1 = comoCoach("/api/ejercicios?size=20&page=1").andReturn().getResponse()
				.getContentAsString(StandardCharsets.UTF_8);
		List<String> nombres0 = JsonPath.read(pagina0, "$.contenido[*].nombre");
		List<String> nombres1 = JsonPath.read(pagina1, "$.contenido[*].nombre");

		assertThat(nombres0).doesNotContainAnyElementsOf(nombres1);
		assertThat(nombres0).isSorted();
		assertThat(nombres0.size() + nombres1.size()).isEqualTo(40);
	}

	@Test
	void elTamanioMaximoEs50YUnoMayorResponde400() throws Exception {
		comoCoach("/api/ejercicios?size=50").andExpect(status().isOk())
				.andExpect(jsonPath("$.contenido", hasSize(40)));
		comoCoach("/api/ejercicios?size=51").andExpect(status().isBadRequest());
	}

	@Test
	void parametrosInvalidosResponden400() throws Exception {
		comoCoach("/api/ejercicios?size=0").andExpect(status().isBadRequest());
		comoCoach("/api/ejercicios?page=-1").andExpect(status().isBadRequest());
		comoCoach("/api/ejercicios?page=1001").andExpect(status().isBadRequest());
		comoCoach("/api/ejercicios?page=42949673&size=50").andExpect(status().isBadRequest());
		comoCoach("/api/ejercicios?grupoMuscularId=no-es-un-uuid").andExpect(status().isBadRequest());
		comoCoach("/api/ejercicios?q=" + "a".repeat(101)).andExpect(status().isBadRequest());
	}
}
