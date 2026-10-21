package com.glasser.domain.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import javax.crypto.spec.SecretKeySpec;

import com.glasser.TestcontainersConfiguration;
import com.glasser.config.JwtProperties;
import com.glasser.domain.auth.service.AccessTokenService;
import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AuthIntegrationTests {

	private static final String PASSWORD = "una-contraseña-larga";

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private JdbcTemplate jdbc;
	@Autowired
	private JwtEncoder jwtEncoder;
	@Autowired
	private JwtProperties jwtProperties;

	@BeforeEach
	void limpiar() {
		// Orden por FK: restriccion_alumno y alumno dependen de coach/usuario (parte 6), así que se
		// borran primero. No se tocan grupo_muscular ni ejercicio (seed de otra parte).
		jdbc.update("DELETE FROM restriccion_alumno");
		jdbc.update("DELETE FROM alumno");
		jdbc.update("DELETE FROM refresh_token");
		jdbc.update("DELETE FROM coach");
		jdbc.update("DELETE FROM usuario");
	}

	private String cuerpoRegistro(String email) {
		return "{\"nombre\":\"Ana\",\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}";
	}

	private MvcResult registrar(String email) throws Exception {
		return mockMvc.perform(post("/api/auth/registro-coach").contentType(MediaType.APPLICATION_JSON)
				.content(cuerpoRegistro(email))).andReturn();
	}

	private String json(MvcResult result, String path) throws Exception {
		return JsonPath.read(result.getResponse().getContentAsString(), path);
	}

	private MvcResult refrescar(String refreshToken) throws Exception {
		return mockMvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
				.content("{\"refreshToken\":\"" + refreshToken + "\"}")).andReturn();
	}

	private String tokenCon(JwtEncoder encoder, UUID sub, String rol, Instant emitido, Instant vence) {
		JwtClaimsSet claims = JwtClaimsSet.builder().subject(sub.toString())
				.claim(AccessTokenService.CLAIM_ROL, rol).issuedAt(emitido).expiresAt(vence).build();
		return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
				.getTokenValue();
	}

	@Test
	void registroCreaCoachConRolCoachAunqueElRequestPidaOtroRol() throws Exception {
		mockMvc.perform(post("/api/auth/registro-coach").contentType(MediaType.APPLICATION_JSON)
				.content("{\"nombre\":\"Ana\",\"email\":\"ana@ejemplo.com\",\"password\":\"" + PASSWORD
						+ "\",\"rol\":\"ALUMNO\"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.accessToken").isNotEmpty())
				.andExpect(jsonPath("$.refreshToken").isNotEmpty())
				.andExpect(jsonPath("$.tipo").value("Bearer"))
				.andExpect(jsonPath("$.expiraEnSegundos").value(900))
				.andExpect(jsonPath("$.usuario.rol").value("COACH"))
				.andExpect(jsonPath("$.usuario.coachId").isNotEmpty())
				.andExpect(jsonPath("$.usuario.email").value("ana@ejemplo.com"));
		assertThat(jdbc.queryForObject("SELECT count(*) FROM coach", Integer.class)).isEqualTo(1);
	}

	@Test
	void registroConEmailDuplicadoConOtraCapitalizacionResponde409() throws Exception {
		registrar("ana@ejemplo.com");

		mockMvc.perform(post("/api/auth/registro-coach").contentType(MediaType.APPLICATION_JSON)
				.content(cuerpoRegistro("ANA@Ejemplo.COM")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.codigo").value("EMAIL_EN_USO"));
		assertThat(jdbc.queryForObject("SELECT count(*) FROM usuario", Integer.class)).isEqualTo(1);
	}

	@Test
	void registroConContraseñaCortaResponde400() throws Exception {
		mockMvc.perform(post("/api/auth/registro-coach").contentType(MediaType.APPLICATION_JSON)
				.content("{\"nombre\":\"Ana\",\"email\":\"ana@ejemplo.com\",\"password\":\"corta\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"))
				.andExpect(jsonPath("$.detalles[0].campo").value("password"));
	}

	@Test
	void registroConContraseñaQueSuperaLos72BytesResponde400() throws Exception {
		String emojis = "😀".repeat(20);
		mockMvc.perform(post("/api/auth/registro-coach").contentType(MediaType.APPLICATION_JSON)
				.content("{\"nombre\":\"Ana\",\"email\":\"ana@ejemplo.com\",\"password\":\"" + emojis + "\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detalles[0].campo").value("password"));
	}

	@Test
	void registroConCaracterDeControlEnElNombreResponde400YNoQuedaComoEmailEnUso() throws Exception {
		mockMvc.perform(post("/api/auth/registro-coach").contentType(MediaType.APPLICATION_JSON)
				.content("{\"nombre\":\"Ana\\u0000\",\"email\":\"ana@ejemplo.com\",\"password\":\"" + PASSWORD + "\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"))
				.andExpect(jsonPath("$.detalles[0].campo").value("nombre"));
		assertThat(jdbc.queryForObject("SELECT count(*) FROM usuario", Integer.class)).isZero();
	}

	@Test
	void loginConContraseñaQueSuperaLos72BytesResponde400() throws Exception {
		String emojis = "😀".repeat(20);
		mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"ana@ejemplo.com\",\"password\":\"" + emojis + "\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detalles[0].campo").value("password"));
	}

	@Test
	void loginConCaracterDeControlEnElEmailResponde400() throws Exception {
		registrar("ana@ejemplo.com");

		mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"a\\u0000b@ejemplo.com\",\"password\":\"" + PASSWORD + "\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"));
	}

	@Test
	void loginCorrectoDevuelveTokensTambienConOtraCapitalizacionDelEmail() throws Exception {
		registrar("ana@ejemplo.com");

		mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"ANA@ejemplo.com\",\"password\":\"" + PASSWORD + "\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.accessToken").isNotEmpty())
				.andExpect(jsonPath("$.refreshToken").isNotEmpty())
				.andExpect(jsonPath("$.usuario.rol").value("COACH"));
	}

	@Test
	void loginFallidoDaElMismoCuerpoConEmailInexistenteYConContraseñaErronea() throws Exception {
		registrar("ana@ejemplo.com");

		MvcResult inexistente = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"nadie@ejemplo.com\",\"password\":\"" + PASSWORD + "\"}"))
				.andExpect(status().isUnauthorized()).andReturn();
		MvcResult erronea = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"ana@ejemplo.com\",\"password\":\"otra-contraseña-larga\"}"))
				.andExpect(status().isUnauthorized()).andReturn();

		assertThat(inexistente.getResponse().getContentAsString())
				.isEqualTo(erronea.getResponse().getContentAsString())
				.contains("CREDENCIALES_INVALIDAS");
	}

	@Test
	void meConTokenValidoDevuelveElUsuarioDelToken() throws Exception {
		MvcResult registro = registrar("ana@ejemplo.com");

		mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION,
				"Bearer " + json(registro, "$.accessToken")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(json(registro, "$.usuario.id")))
				.andExpect(jsonPath("$.nombre").value("Ana"))
				.andExpect(jsonPath("$.email").value("ana@ejemplo.com"))
				.andExpect(jsonPath("$.rol").value("COACH"))
				.andExpect(jsonPath("$.coachId").value(json(registro, "$.usuario.coachId")));
	}

	@Test
	void meSinTokenResponde401ConApiError() throws Exception {
		mockMvc.perform(get("/api/me"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"))
				.andExpect(jsonPath("$.detalles").isEmpty());
	}

	@Test
	void meConTokenVencidoResponde401ConApiError() throws Exception {
		Instant hace10Minutos = Instant.now().minusSeconds(600);
		String vencido = tokenCon(jwtEncoder, UUID.randomUUID(), "COACH", hace10Minutos.minusSeconds(900),
				hace10Minutos);

		mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + vencido))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
	}

	@Test
	void meConTokenFirmadoConOtraClaveResponde401ConApiError() throws Exception {
		JwtEncoder ajeno = new NimbusJwtEncoder(new ImmutableSecret<>(new SecretKeySpec(
				"otra-clave-que-no-es-la-del-servidor-0123456789".getBytes(StandardCharsets.UTF_8), "HmacSHA256")));
		String manipulado = tokenCon(ajeno, UUID.randomUUID(), "COACH", Instant.now(),
				Instant.now().plusSeconds(900));

		mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + manipulado))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
	}

	@Test
	void meConTokenAlteradoEnElPayloadResponde401() throws Exception {
		String token = json(registrar("ana@ejemplo.com"), "$.accessToken");
		String[] partes = token.split("\\.");
		String payloadFalso = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(
				("{\"sub\":\"" + UUID.randomUUID() + "\",\"rol\":\"COACH\",\"exp\":9999999999}")
						.getBytes(StandardCharsets.UTF_8));

		mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION,
				"Bearer " + partes[0] + "." + payloadFalso + "." + partes[2]))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
	}

	@Test
	void meRechazaUnJwtFirmadoConHs512AunqueUseLaMismaClave() throws Exception {
		JwtEncoder encoderHs512 = new NimbusJwtEncoder(new ImmutableSecret<>(new SecretKeySpec(
				jwtProperties.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA512")));
		JwtClaimsSet claims = JwtClaimsSet.builder().subject(UUID.randomUUID().toString())
				.claim(AccessTokenService.CLAIM_ROL, "COACH")
				.issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(900)).build();
		String token = encoderHs512.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS512).build(),
				claims)).getTokenValue();

		mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
	}

	@Test
	void meConTokenSinClaimExpResponde401() throws Exception {
		JwtClaimsSet claims = JwtClaimsSet.builder().subject(UUID.randomUUID().toString())
				.claim(AccessTokenService.CLAIM_ROL, "COACH").issuedAt(Instant.now()).build();
		String token = jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
				claims)).getTokenValue();

		mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
	}

	@Test
	void unCoachNoEntraAlasRutasDelAlumnoYRecibe403ConApiError() throws Exception {
		String token = json(registrar("ana@ejemplo.com"), "$.accessToken");

		mockMvc.perform(get("/api/alumno/cualquiera").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
	}

	@Test
	void refreshRotaElParYRevocaElTokenUsado() throws Exception {
		MvcResult registro = registrar("ana@ejemplo.com");
		String viejo = json(registro, "$.refreshToken");

		MvcResult rotado = refrescar(viejo);

		assertThat(rotado.getResponse().getStatus()).isEqualTo(200);
		String nuevo = json(rotado, "$.refreshToken");
		assertThat(nuevo).isNotEqualTo(viejo);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM refresh_token WHERE revocado_en IS NOT NULL",
				Integer.class)).isEqualTo(1);
		mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION,
				"Bearer " + json(rotado, "$.accessToken"))).andExpect(status().isOk());
	}

	@Test
	void reusarUnRefreshYaRotadoRevocaTodaLaFamiliaYResponde401() throws Exception {
		String original = json(registrar("ana@ejemplo.com"), "$.refreshToken");
		String vigente = json(refrescar(original), "$.refreshToken");

		MvcResult reuso = refrescar(original);

		assertThat(reuso.getResponse().getStatus()).isEqualTo(401);
		assertThat(reuso.getResponse().getContentAsString()).contains("SESION_INVALIDA");
		assertThat(jdbc.queryForObject("SELECT count(*) FROM refresh_token WHERE revocado_en IS NULL",
				Integer.class)).isZero();
		assertThat(refrescar(vigente).getResponse().getStatus()).isEqualTo(401);
	}

	@Test
	void refreshVencidoResponde401() throws Exception {
		String token = json(registrar("ana@ejemplo.com"), "$.refreshToken");
		jdbc.update("UPDATE refresh_token SET expira_en = now() - interval '1 minute'");

		MvcResult respuesta = refrescar(token);

		assertThat(respuesta.getResponse().getStatus()).isEqualTo(401);
		assertThat(respuesta.getResponse().getContentAsString()).contains("SESION_INVALIDA");
	}

	@Test
	void refreshInexistenteResponde401() throws Exception {
		assertThat(refrescar("token-que-nunca-existio").getResponse().getStatus()).isEqualTo(401);
	}

	@Test
	void dosRefreshSimultaneosConElMismoTokenSoloUnoGanaYLaFamiliaQuedaConsistente() throws Exception {
		String original = json(registrar("ana@ejemplo.com"), "$.refreshToken");

		ExecutorService pool = Executors.newFixedThreadPool(2);
		try {
			Callable<Integer> intentoDeRefresh = () -> refrescar(original).getResponse().getStatus();
			List<Future<Integer>> resultados = pool.invokeAll(List.of(intentoDeRefresh, intentoDeRefresh));

			List<Integer> estados = resultados.stream().map(this::valorDe).toList();
			assertThat(estados).containsExactlyInAnyOrder(200, 401);
			// El lock evita que las dos pasen: la segunda ve el token ya revocado por la primera,
			// lo toma como reuso y revoca toda la familia, incluido el token recién rotado.
			assertThat(jdbc.queryForObject("SELECT count(*) FROM refresh_token WHERE revocado_en IS NULL",
					Integer.class)).isZero();
		}
		finally {
			pool.shutdown();
		}
	}

	private MvcResult cerrarSesion(String refreshToken) throws Exception {
		return mockMvc.perform(post("/api/auth/logout").contentType(MediaType.APPLICATION_JSON)
				.content("{\"refreshToken\":\"" + refreshToken + "\"}")).andReturn();
	}

	@Test
	void logoutRevocaElRefreshYYaNoSePuedeRenovar() throws Exception {
		String refresh = json(registrar("ana@ejemplo.com"), "$.refreshToken");

		assertThat(cerrarSesion(refresh).getResponse().getStatus()).isEqualTo(204);

		assertThat(refrescar(refresh).getResponse().getStatus()).isEqualTo(401);
	}

	@Test
	void logoutSoloCierraLaSesionDeEseDispositivo() throws Exception {
		String esteDispositivo = json(registrar("ana@ejemplo.com"), "$.refreshToken");
		String otroDispositivo = json(mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"ana@ejemplo.com\",\"password\":\"" + PASSWORD + "\"}")).andReturn(),
				"$.refreshToken");

		cerrarSesion(esteDispositivo);

		assertThat(refrescar(otroDispositivo).getResponse().getStatus()).isEqualTo(200);
	}

	@Test
	void logoutConUnTokenYaRotadoRespondeIgualYNoRevocaLaFamilia() throws Exception {
		String original = json(registrar("ana@ejemplo.com"), "$.refreshToken");
		String vigente = json(refrescar(original), "$.refreshToken");

		assertThat(cerrarSesion(original).getResponse().getStatus()).isEqualTo(204);

		assertThat(refrescar(vigente).getResponse().getStatus()).isEqualTo(200);
	}

	@Test
	void logoutConUnTokenInexistenteResponde204() throws Exception {
		assertThat(cerrarSesion("token-que-nunca-existio").getResponse().getStatus()).isEqualTo(204);
	}

	@Test
	void logoutSinTokenResponde400() throws Exception {
		mockMvc.perform(post("/api/auth/logout").contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"));
	}

	@Test
	void logoutIgnoraUnAccessTokenVencidoEnElHeader() throws Exception {
		String refresh = json(registrar("ana@ejemplo.com"), "$.refreshToken");

		mockMvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, "Bearer token-vencido-o-basura")
				.contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"" + refresh + "\"}"))
				.andExpect(status().isNoContent());
	}

	private int valorDe(Future<Integer> futuro) {
		try {
			return futuro.get();
		}
		catch (Exception e) {
			throw new RuntimeException(e);
		}
	}

	@Test
	void laBaseGuardaElHashSha256DelRefreshYNuncaElTokenEnClaro() throws Exception {
		String token = json(registrar("ana@ejemplo.com"), "$.refreshToken");

		String guardado = jdbc.queryForObject("SELECT hash FROM refresh_token", String.class);

		assertThat(guardado).isNotEqualTo(token).matches("[0-9a-f]{64}");
		assertThat(jdbc.queryForObject("SELECT count(*) FROM refresh_token WHERE hash = ?", Integer.class, token))
				.isZero();
	}

	@Test
	void laContraseñaSeGuardaConBcryptDeFactor12() throws Exception {
		registrar("ana@ejemplo.com");

		String hash = jdbc.queryForObject("SELECT password_hash FROM usuario", String.class);

		assertThat(hash).startsWith("$2a$12$").doesNotContain(PASSWORD);
	}

	@Test
	void ningunaRespuestaExponePasswordNiPasswordHash() throws Exception {
		MvcResult registro = registrar("ana@ejemplo.com");
		MvcResult login = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"ana@ejemplo.com\",\"password\":\"" + PASSWORD + "\"}")).andReturn();
		MvcResult refresh = refrescar(json(registro, "$.refreshToken"));
		MvcResult me = mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION,
				"Bearer " + json(registro, "$.accessToken"))).andReturn();

		for (MvcResult resultado : new MvcResult[] {registro, login, refresh, me}) {
			assertThat(resultado.getResponse().getContentAsString().toLowerCase())
					.doesNotContain("password")
					.doesNotContain("passwordhash")
					.doesNotContain("$2a$");
		}
	}

	@Test
	void elContratoOpenApiIncluyeLosEndpointsDeAuthYElEsquemaBearer() throws Exception {
		mockMvc.perform(get("/v3/api-docs"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.paths['/api/auth/registro-coach'].post").exists())
				.andExpect(jsonPath("$.paths['/api/auth/login'].post").exists())
				.andExpect(jsonPath("$.paths['/api/auth/refresh'].post").exists())
				.andExpect(jsonPath("$.paths['/api/auth/logout'].post").exists())
				.andExpect(jsonPath("$.paths['/api/me'].get.security[0].bearerAuth").exists())
				.andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
				.andExpect(content().string(not(containsString("passwordHash"))));
	}
}
