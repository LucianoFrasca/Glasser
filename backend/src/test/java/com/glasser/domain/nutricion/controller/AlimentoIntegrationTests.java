package com.glasser.domain.nutricion.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.glasser.TestcontainersConfiguration;
import com.glasser.domain.auth.service.AccessTokenService;
import com.glasser.domain.nutricion.client.OpenFoodFactsClient;
import com.glasser.domain.nutricion.client.ProductoExterno;
import org.junit.jupiter.api.AfterEach;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Contra PostgreSQL real. Open Food Facts se simula: estos tests nunca tocan la red. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AlimentoIntegrationTests {

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private JdbcTemplate jdbc;
	@Autowired
	private JwtEncoder jwtEncoder;
	@MockitoBean
	private OpenFoodFactsClient openFoodFactsClient;

	private final List<UUID> usuarios = new ArrayList<>();
	/** Prefijo único por test: las búsquedas lo usan para no depender de lo que haya en la tabla. */
	private final String marca = "Zz" + UUID.randomUUID().toString().substring(0, 8);

	@AfterEach
	void limpiar() {
		jdbc.update("DELETE FROM porcion_alimento WHERE alimento_id IN (SELECT id FROM alimento WHERE nombre LIKE ?)",
				marca + "%");
		jdbc.update("DELETE FROM alimento WHERE nombre LIKE ?", marca + "%");
		usuarios.forEach(id -> jdbc.update("DELETE FROM usuario WHERE id = ?", id));
	}

	private UUID usuario(String rol) {
		UUID id = UUID.randomUUID();
		jdbc.update("INSERT INTO usuario (id, email, password_hash, rol, nombre, creado_en) VALUES (?, ?, 'x', ?, 'Test', now())",
				id, id + "@test.com", rol);
		usuarios.add(id);
		return id;
	}

	private String bearer(UUID usuarioId, String rol) {
		Instant ahora = Instant.now();
		JwtClaimsSet claims = JwtClaimsSet.builder().subject(usuarioId.toString())
				.claim(AccessTokenService.CLAIM_ROL, rol).issuedAt(ahora).expiresAt(ahora.plusSeconds(900)).build();
		return "Bearer " + jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
				claims)).getTokenValue();
	}

	private static String cuerpo(String nombre, String codigo) {
		return """
				{"nombre":"%s","marca":"Casa","codigoBarras":%s,
				 "porcion":{"descripcion":"1 feta (30 g)","gramos":30,"kcal":90.5,"proteinas":6,"carbohidratos":1.5,"grasas":7}}
				""".formatted(nombre, codigo == null ? "null" : "\"" + codigo + "\"");
	}

	private ResultActions crear(UUID usuarioId, String rol, String json) throws Exception {
		return mockMvc.perform(post("/api/alimentos").header(HttpHeaders.AUTHORIZATION, bearer(usuarioId, rol))
				.contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private ResultActions buscar(UUID usuarioId, String rol, String q) throws Exception {
		return mockMvc.perform(get("/api/alimentos").param("q", q)
				.header(HttpHeaders.AUTHORIZATION, bearer(usuarioId, rol)));
	}

	private ResultActions porCodigo(UUID usuarioId, String rol, String codigo) throws Exception {
		return mockMvc.perform(get("/api/alimentos/codigo-barras/" + codigo)
				.header(HttpHeaders.AUTHORIZATION, bearer(usuarioId, rol)));
	}

	private static String codigoUnico() {
		return String.valueOf(1_000_000_000_000L + (long) (Math.random() * 8_000_000_000_000L));
	}

	private void insertarGlobal(String nombre, String fuente, String codigo) {
		UUID id = UUID.randomUUID();
		jdbc.update("INSERT INTO alimento (id, nombre, codigo_barras, fuente, creado_en) VALUES (?, ?, ?, ?, now())",
				id, nombre, codigo, fuente);
		jdbc.update("""
				INSERT INTO porcion_alimento (id, alimento_id, descripcion, gramos, kcal, proteinas, carbohidratos, grasas, es_base)
				VALUES (?, ?, '100 g', 100, 50, 1, 2, 3, true)
				""", UUID.randomUUID(), id);
	}

	// aislamiento de los MANUAL

	@Test
	void unManualSoloLoVeQuienLoCreoEnLaBusquedaYAlPedirloPorCodigoDeBarras() throws Exception {
		UUID a = usuario("COACH");
		UUID b = usuario("ALUMNO");
		String codigo = codigoUnico();
		when(openFoodFactsClient.buscarPorCodigoBarras(anyString())).thenReturn(Optional.empty());
		crear(a, "COACH", cuerpo(marca + " Queso", codigo)).andExpect(status().isCreated());

		buscar(a, "COACH", marca).andExpect(status().isOk()).andExpect(jsonPath("$.contenido", hasSize(1)));
		buscar(b, "ALUMNO", marca).andExpect(status().isOk()).andExpect(jsonPath("$.contenido", hasSize(0)))
				.andExpect(jsonPath("$.totalElementos").value(0));
		porCodigo(a, "COACH", codigo).andExpect(status().isOk()).andExpect(jsonPath("$.fuente").value("MANUAL"));
		porCodigo(b, "ALUMNO", codigo).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));
	}

	@Test
	void dosUsuariosPuedenCargarUnManualConElMismoCodigoSinEnterarseUnoDelOtro() throws Exception {
		UUID a = usuario("COACH");
		UUID b = usuario("ALUMNO");
		String codigo = codigoUnico();

		crear(a, "COACH", cuerpo(marca + " A", codigo)).andExpect(status().isCreated());
		crear(b, "ALUMNO", cuerpo(marca + " B", codigo)).andExpect(status().isCreated());

		porCodigo(a, "COACH", codigo).andExpect(jsonPath("$.nombre").value(marca + " A"));
		porCodigo(b, "ALUMNO", codigo).andExpect(jsonPath("$.nombre").value(marca + " B"));
	}

	@Test
	void unUsuarioNoPuedeRepetirSuPropioCodigoDeBarras() throws Exception {
		UUID a = usuario("COACH");
		String codigo = codigoUnico();
		crear(a, "COACH", cuerpo(marca + " Uno", codigo)).andExpect(status().isCreated());

		crear(a, "COACH", cuerpo(marca + " Dos", codigo)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"));
	}

	// POST

	@Test
	void elCreadorSaleDelTokenAunqueElCuerpoMandeOtro() throws Exception {
		UUID a = usuario("ALUMNO");
		UUID otro = usuario("COACH");
		String json = """
				{"nombre":"%s Pan","creadorId":"%s","fuente":"CURADURIA",
				 "porcion":{"descripcion":"1 rodaja","gramos":25,"kcal":60,"proteinas":2,"carbohidratos":12,"grasas":1}}
				""".formatted(marca, otro);

		crear(a, "ALUMNO", json).andExpect(status().isCreated()).andExpect(jsonPath("$.fuente").value("MANUAL"));

		assertThat(jdbc.queryForObject("SELECT creador_id FROM alimento WHERE nombre = ?", UUID.class, marca + " Pan"))
				.isEqualTo(a);
	}

	@Test
	void crearDevuelveElAlimentoConSuPorcionBaseYLosMacrosDeLaPorcion() throws Exception {
		UUID a = usuario("COACH");

		crear(a, "COACH", cuerpo(marca + " Queso", null)).andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").exists())
				.andExpect(jsonPath("$.marca").value("Casa"))
				.andExpect(jsonPath("$.codigoBarras").doesNotExist())
				.andExpect(jsonPath("$.porciones", hasSize(1)))
				.andExpect(jsonPath("$.porciones[0].base").value(true))
				.andExpect(jsonPath("$.porciones[0].gramos").value(30))
				.andExpect(jsonPath("$.porciones[0].kcal").value(90.5))
				.andExpect(jsonPath("$.porciones[0].proteinas").value(6))
				.andExpect(jsonPath("$.porciones[0].carbohidratos").value(1.5))
				.andExpect(jsonPath("$.porciones[0].grasas").value(7));
	}

	@Test
	void crearRechazaMacrosYGramosFueraDeRangoYCamposFaltantes() throws Exception {
		UUID a = usuario("COACH");
		String base = "\"nombre\":\"" + marca + " X\",";
		String[] invalidos = {
				"{" + base + "\"porcion\":{\"descripcion\":\"1\",\"gramos\":0,\"kcal\":1,\"proteinas\":1,\"carbohidratos\":1,\"grasas\":1}}",
				"{" + base + "\"porcion\":{\"descripcion\":\"1\",\"gramos\":10,\"kcal\":-1,\"proteinas\":1,\"carbohidratos\":1,\"grasas\":1}}",
				"{" + base + "\"porcion\":{\"descripcion\":\"1\",\"gramos\":10,\"kcal\":1,\"proteinas\":10001,\"carbohidratos\":1,\"grasas\":1}}",
				"{" + base + "\"porcion\":{\"descripcion\":\"1\",\"gramos\":10,\"kcal\":1,\"proteinas\":1,\"carbohidratos\":1.234,\"grasas\":1}}",
				"{" + base + "\"porcion\":{\"descripcion\":\"1\",\"gramos\":10,\"kcal\":1,\"proteinas\":1,\"carbohidratos\":1}}",
				"{" + base + "\"codigoBarras\":\"123\",\"porcion\":{\"descripcion\":\"1\",\"gramos\":10,\"kcal\":1,\"proteinas\":1,\"carbohidratos\":1,\"grasas\":1}}",
				"{\"nombre\":\"  \",\"porcion\":{\"descripcion\":\"1\",\"gramos\":10,\"kcal\":1,\"proteinas\":1,\"carbohidratos\":1,\"grasas\":1}}",
				"{" + base + "\"porcion\":null}"
		};
		for (String json : invalidos) {
			crear(a, "COACH", json).andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.codigo").value("VALIDACION"));
		}
		assertThat(jdbc.queryForObject("SELECT count(*) FROM alimento WHERE nombre LIKE ?", Integer.class, marca + "%"))
				.isZero();
	}

	@Test
	void sinTokenResponde401() throws Exception {
		mockMvc.perform(get("/api/alimentos")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/alimentos/codigo-barras/7790742001234")).andExpect(status().isUnauthorized());
		mockMvc.perform(post("/api/alimentos").contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isUnauthorized());
	}

	// búsqueda

	@Test
	void buscarNoDistingueMayusculasNiAcentosYBuscaEnLaMarca() throws Exception {
		UUID a = usuario("ALUMNO");
		insertarGlobal(marca + " Ñoquis de calabaza", "CURADURIA", null);
		jdbc.update("INSERT INTO alimento (id, nombre, marca, fuente, creado_en) VALUES (?, ?, 'Pastífico Ágil', 'CURADURIA', now())",
				UUID.randomUUID(), marca + " Fideos");

		buscar(a, "ALUMNO", marca.toLowerCase() + " NOQUIS").andExpect(jsonPath("$.contenido", hasSize(1)))
				.andExpect(jsonPath("$.contenido[0].nombre").value(marca + " Ñoquis de calabaza"))
				.andExpect(jsonPath("$.contenido[0].porciones", hasSize(1)));
		buscar(a, "ALUMNO", "pastifico agil").andExpect(jsonPath("$.contenido[?(@.nombre=='" + marca + " Fideos')]",
				hasSize(1)));
	}

	@Test
	void buscarVeLosGlobalesDeCuraduriaYOpenFoodFactsYLosPropiosPeroNoLosAjenos() throws Exception {
		UUID a = usuario("COACH");
		UUID b = usuario("COACH");
		insertarGlobal(marca + " Curado", "CURADURIA", null);
		insertarGlobal(marca + " Off", "OPEN_FOOD_FACTS", null);
		crear(a, "COACH", cuerpo(marca + " Mio", null)).andExpect(status().isCreated());
		crear(b, "COACH", cuerpo(marca + " Ajeno", null)).andExpect(status().isCreated());

		buscar(a, "COACH", marca).andExpect(jsonPath("$.contenido", hasSize(3)))
				.andExpect(jsonPath("$.contenido[0].nombre").value(marca + " Curado"))
				.andExpect(jsonPath("$.contenido[1].nombre").value(marca + " Mio"))
				.andExpect(jsonPath("$.contenido[2].nombre").value(marca + " Off"));
	}

	@Test
	void buscarTrataLosComodinesDeLikeComoTextoLiteral() throws Exception {
		UUID a = usuario("COACH");
		insertarGlobal(marca + " Avena", "CURADURIA", null);

		buscar(a, "COACH", "%").andExpect(jsonPath("$.contenido", hasSize(0)));
		buscar(a, "COACH", "_").andExpect(jsonPath("$.contenido", hasSize(0)));
		buscar(a, "COACH", marca + " Ave_a").andExpect(jsonPath("$.contenido", hasSize(0)));
	}

	@Test
	void buscarPaginaDe50EnOrdenPorNombre() throws Exception {
		UUID a = usuario("COACH");
		jdbc.update("""
				INSERT INTO alimento (id, nombre, fuente, creado_en)
				SELECT gen_random_uuid(), ?::text || ' ' || lpad(n::text, 3, '0'), 'CURADURIA', now() FROM generate_series(1, 55) n
				""", marca);

		buscar(a, "COACH", marca).andExpect(jsonPath("$.contenido", hasSize(50)))
				.andExpect(jsonPath("$.tamanio").value(50))
				.andExpect(jsonPath("$.totalElementos").value(55))
				.andExpect(jsonPath("$.totalPaginas").value(2))
				.andExpect(jsonPath("$.contenido[0].nombre").value(marca + " 001"));
		mockMvc.perform(get("/api/alimentos").param("q", marca).param("pagina", "1")
				.header(HttpHeaders.AUTHORIZATION, bearer(a, "COACH")))
				.andExpect(jsonPath("$.contenido", hasSize(5)));
	}

	@Test
	void buscarRechazaUnaPaginaFueraDeRangoYUnTextoLargo() throws Exception {
		UUID a = usuario("COACH");

		mockMvc.perform(get("/api/alimentos").param("pagina", "-1").header(HttpHeaders.AUTHORIZATION, bearer(a, "COACH")))
				.andExpect(status().isBadRequest());
		mockMvc.perform(get("/api/alimentos").param("pagina", "1001").header(HttpHeaders.AUTHORIZATION, bearer(a, "COACH")))
				.andExpect(status().isBadRequest());
		buscar(a, "COACH", "x".repeat(101)).andExpect(status().isBadRequest());
	}

	// código de barras

	@Test
	void unCodigoDeOpenFoodFactsSeGuardaComoGlobalYLaSegundaVezSaleDeLaBase() throws Exception {
		UUID a = usuario("COACH");
		UUID b = usuario("ALUMNO");
		String codigo = codigoUnico();
		when(openFoodFactsClient.buscarPorCodigoBarras(codigo)).thenReturn(Optional.of(new ProductoExterno(
				marca + " Yogur", "Marca", new BigDecimal("61.00"), new BigDecimal("3.50"), new BigDecimal("4.70"),
				new BigDecimal("3.30"))));

		porCodigo(a, "COACH", codigo).andExpect(status().isOk())
				.andExpect(jsonPath("$.fuente").value("OPEN_FOOD_FACTS"))
				.andExpect(jsonPath("$.codigoBarras").value(codigo))
				.andExpect(jsonPath("$.porciones[0].descripcion").value("100 g"))
				.andExpect(jsonPath("$.porciones[0].kcal").value(61.0));
		porCodigo(b, "ALUMNO", codigo).andExpect(status().isOk())
				.andExpect(jsonPath("$.fuente").value("OPEN_FOOD_FACTS"));

		verify(openFoodFactsClient, times(1)).buscarPorCodigoBarras(codigo);
		assertThat(jdbc.queryForObject("SELECT creador_id FROM alimento WHERE codigo_barras = ?", UUID.class, codigo))
				.isNull();
	}

	@Test
	void siOpenFoodFactsNoLoConoceResponde404YNoGuardaNada() throws Exception {
		UUID a = usuario("COACH");
		String codigo = codigoUnico();
		when(openFoodFactsClient.buscarPorCodigoBarras(codigo)).thenReturn(Optional.empty());

		porCodigo(a, "COACH", codigo).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));

		assertThat(jdbc.queryForObject("SELECT count(*) FROM alimento WHERE codigo_barras = ?", Integer.class, codigo))
				.isZero();
	}

	@Test
	void unCodigoInvalidoResponde400SinConsultarOpenFoodFacts() throws Exception {
		UUID a = usuario("COACH");

		porCodigo(a, "COACH", "123").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"));
		porCodigo(a, "COACH", "abcdefgh").andExpect(status().isBadRequest());

		verify(openFoodFactsClient, never()).buscarPorCodigoBarras(anyString());
	}

	// constraints de la base

	@Test
	void laBaseNoPermiteDosGlobalesConElMismoCodigoNiUnManualSinCreador() {
		String codigo = codigoUnico();
		insertarGlobal(marca + " Uno", "CURADURIA", codigo);

		assertThatThrownBy(() -> insertarGlobal(marca + " Dos", "OPEN_FOOD_FACTS", codigo))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update(
				"INSERT INTO alimento (id, nombre, fuente, creado_en) VALUES (?, ?, 'MANUAL', now())",
				UUID.randomUUID(), marca + " Sin dueño")).isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void laBaseRechazaUnaSegundaPorcionBaseYMacrosFueraDeRango() {
		insertarGlobal(marca + " Arroz", "CURADURIA", null);
		UUID id = jdbc.queryForObject("SELECT id FROM alimento WHERE nombre = ?", UUID.class, marca + " Arroz");

		assertThatThrownBy(() -> jdbc.update("""
				INSERT INTO porcion_alimento (id, alimento_id, descripcion, gramos, kcal, proteinas, carbohidratos, grasas, es_base)
				VALUES (?, ?, 'otra', 10, 1, 1, 1, 1, true)
				""", UUID.randomUUID(), id)).isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update("""
				INSERT INTO porcion_alimento (id, alimento_id, descripcion, gramos, kcal, proteinas, carbohidratos, grasas, es_base)
				VALUES (?, ?, 'negativa', 10, -1, 1, 1, 1, false)
				""", UUID.randomUUID(), id)).isInstanceOf(DataIntegrityViolationException.class);
	}
}
