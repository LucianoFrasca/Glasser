package com.glasser.domain.progreso.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import com.glasser.TestcontainersConfiguration;
import com.glasser.domain.auth.service.AccessTokenService;
import com.glasser.domain.progreso.dto.LimitesProgreso;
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
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Peso y fotos de progreso contra PostgreSQL real (Testcontainers) y un directorio temporal: idempotencia,
 * un peso por fecha, aislamiento alumno-alumno y coach-alumno (404), el coach sin acceso a las fotos,
 * consentimiento, validación de la imagen, tope de tamaño y de cantidad, y borrados (fila y archivo).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ProgresoIntegrationTests {

	private static final String PASSWORD_COACH = "una-contraseña-larga";
	private static final String PESOS = "/api/alumno/registros-peso";
	private static final String FOTOS = "/api/alumno/fotos-progreso";
	private static final Path DIRECTORIO = directorioTemporal();

	@DynamicPropertySource
	static void propiedades(DynamicPropertyRegistry registry) {
		registry.add("glasser.progreso.directorio", () -> DIRECTORIO.toString());
	}

	private static Path directorioTemporal() {
		try {
			return Files.createTempDirectory("glasser-fotos-test");
		}
		catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private JdbcTemplate jdbc;
	@Autowired
	private JwtEncoder jwtEncoder;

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

	private AlumnoCreado alumnoDe(String tokenCoach, String email, boolean aceptaConsentimiento) throws Exception {
		MvcResult alta = mockMvc.perform(post("/api/alumnos").contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoach)
				.content("{\"nombre\":\"Alumno\",\"email\":\"" + email + "\"}")).andReturn();
		MvcResult login = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"" + email + "\",\"password\":\"" + json(alta, "$.passwordProvisoria") + "\"}"))
				.andReturn();
		String token = json(login, "$.accessToken");
		if (aceptaConsentimiento) {
			mockMvc.perform(post("/api/alumno/consentimiento").contentType(MediaType.APPLICATION_JSON)
					.header(HttpHeaders.AUTHORIZATION, "Bearer " + token).content("{\"acepto\":true}"))
					.andExpect(status().isOk());
		}
		return new AlumnoCreado(json(alta, "$.id"), token);
	}

	private static LocalDate hoy() {
		return LocalDate.now(ZoneOffset.UTC);
	}

	private ResultActions guardarPeso(String token, LocalDate fecha, UUID id, String kg) throws Exception {
		return mockMvc.perform(put(PESOS + "/" + fecha).contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
				.content("{\"id\":\"" + id + "\",\"kg\":" + kg + "}"));
	}

	private ResultActions listarPesos(String token, String query) throws Exception {
		return mockMvc.perform(get(PESOS + query).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
	}

	private static byte[] imagen(String formato, int ancho, int alto) throws IOException {
		BufferedImage img = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(img, formato, out);
		return out.toByteArray();
	}

	private ResultActions subirFoto(String token, UUID id, LocalDate fecha, byte[] contenido) throws Exception {
		return mockMvc.perform(multipart(HttpMethod.PUT, FOTOS + "/" + id)
				.file(new MockMultipartFile("archivo", "mi-foto-privada.jpg", "image/jpeg", contenido))
				.param("fecha", fecha.toString()).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
	}

	private long archivosEnDisco() throws IOException {
		try (Stream<Path> archivos = Files.list(DIRECTORIO)) {
			return archivos.count();
		}
	}

	private int cantidad(String tabla) {
		return jdbc.queryForObject("SELECT count(*) FROM " + tabla, Integer.class);
	}

	private String tokenSinClaimDeAlumno() {
		var ahora = java.time.Instant.now();
		JwtClaimsSet claims = JwtClaimsSet.builder().subject(UUID.randomUUID().toString())
				.claim(AccessTokenService.CLAIM_ROL, "ALUMNO").issuedAt(ahora).expiresAt(ahora.plusSeconds(900)).build();
		return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
				.getTokenValue();
	}

	// ---- peso: idempotencia y un peso por fecha ----

	@Test
	void guardarUnPesoDa201YRepetirElMismoRequestDa200ConLoMismoYUnaSolaFila() throws Exception {
		AlumnoCreado alumno = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com", true);
		UUID id = UUID.randomUUID();

		guardarPeso(alumno.token(), hoy(), id, "72.5").andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(id.toString())).andExpect(jsonPath("$.fecha").value(hoy().toString()))
				.andExpect(jsonPath("$.kg").value(72.5));
		guardarPeso(alumno.token(), hoy(), id, "72.5").andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(id.toString())).andExpect(jsonPath("$.kg").value(72.5));

		assertThat(cantidad("registro_peso")).isEqualTo(1);
	}

	@Test
	void unPesoEnteroSeAceptaYSeDevuelveConUnDecimal() throws Exception {
		AlumnoCreado alumno = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com", true);

		guardarPeso(alumno.token(), hoy(), UUID.randomUUID(), "72").andExpect(status().isCreated())
				.andExpect(jsonPath("$.kg").value(72.0));
	}

	@Test
	void guardarElMismoDiaConOtroIdReemplazaElPesoYDejaUnaSolaFila() throws Exception {
		AlumnoCreado alumno = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com", true);
		UUID primero = UUID.randomUUID();
		UUID segundo = UUID.randomUUID();

		guardarPeso(alumno.token(), hoy(), primero, "72.5").andExpect(status().isCreated());
		guardarPeso(alumno.token(), hoy(), segundo, "71.8").andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(segundo.toString())).andExpect(jsonPath("$.kg").value(71.8));

		assertThat(cantidad("registro_peso")).isEqualTo(1);
		listarPesos(alumno.token(), "").andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)))
				.andExpect(jsonPath("$[0].id").value(segundo.toString())).andExpect(jsonPath("$[0].kg").value(71.8));
	}

	@Test
	void dosPesosDeLaMismaFechaYAlumnoNoPuedenCoexistirNiSiSeInsertaDirectoEnLaBase() throws Exception {
		AlumnoCreado alumno = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com", true);
		guardarPeso(alumno.token(), hoy(), UUID.randomUUID(), "72").andExpect(status().isCreated());

		assertThatThrownBy(() -> jdbc.update("""
				INSERT INTO registro_peso (id, alumno_id, fecha, kg, creado_en, actualizado_en)
				VALUES (?, ?, ?, 70, now(), now())
				""", UUID.randomUUID(), UUID.fromString(alumno.id()), hoy()))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void laBaseRechazaUnPesoFueraDeRango() throws Exception {
		AlumnoCreado alumno = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com", true);

		assertThatThrownBy(() -> jdbc.update("""
				INSERT INTO registro_peso (id, alumno_id, fecha, kg, creado_en, actualizado_en)
				VALUES (?, ?, ?, 19.9, now(), now())
				""", UUID.randomUUID(), UUID.fromString(alumno.id()), hoy()))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	// ---- peso: validaciones ----

	@Test
	void unPesoInvalidoOUnaFechaFueraDeVentanaDa400ConApiErrorYNoEscribe() throws Exception {
		AlumnoCreado alumno = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com", true);

		guardarPeso(alumno.token(), hoy(), UUID.randomUUID(), "19.9").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"));
		guardarPeso(alumno.token(), hoy(), UUID.randomUUID(), "500.1").andExpect(status().isBadRequest());
		guardarPeso(alumno.token(), hoy(), UUID.randomUUID(), "72.55").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"));
		guardarPeso(alumno.token(), hoy(), UUID.randomUUID(), "null").andExpect(status().isBadRequest());
		guardarPeso(alumno.token(), hoy().plusDays(1).plusDays(1), UUID.randomUUID(), "72")
				.andExpect(status().isBadRequest());
		guardarPeso(alumno.token(), hoy().minusDays(8), UUID.randomUUID(), "72").andExpect(status().isBadRequest());
		mockMvc.perform(put(PESOS + "/no-es-una-fecha").contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + alumno.token())
				.content("{\"id\":\"" + UUID.randomUUID() + "\",\"kg\":72}")).andExpect(status().isBadRequest());

		guardarPeso(alumno.token(), hoy().minusDays(7), UUID.randomUUID(), "72").andExpect(status().isCreated());
		assertThat(cantidad("registro_peso")).isEqualTo(1);
	}

	@Test
	void sinConsentimientoGuardarUnPesoDa409YNoEscribe() throws Exception {
		AlumnoCreado alumno = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com", false);

		guardarPeso(alumno.token(), hoy(), UUID.randomUUID(), "72").andExpect(status().isConflict())
				.andExpect(jsonPath("$.codigo").value("CONSENTIMIENTO_REQUERIDO"));
		assertThat(cantidad("registro_peso")).isZero();
	}

	// ---- peso: listado y borrado ----

	@Test
	void elListadoSaleOrdenadoPorFechaYRespetaElRangoYElTopeDe366Dias() throws Exception {
		AlumnoCreado alumno = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com", true);
		guardarPeso(alumno.token(), hoy(), UUID.randomUUID(), "72").andExpect(status().isCreated());
		guardarPeso(alumno.token(), hoy().minusDays(3), UUID.randomUUID(), "73").andExpect(status().isCreated());
		jdbc.update("INSERT INTO registro_peso (id, alumno_id, fecha, kg, creado_en, actualizado_en) "
				+ "VALUES (?, ?, ?, 80, now(), now())", UUID.randomUUID(), UUID.fromString(alumno.id()),
				hoy().minusDays(100));

		listarPesos(alumno.token(), "").andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)))
				.andExpect(jsonPath("$[0].kg").value(73.0)).andExpect(jsonPath("$[1].kg").value(72.0));
		listarPesos(alumno.token(), "?desde=" + hoy().minusDays(120)).andExpect(jsonPath("$", hasSize(3)))
				.andExpect(jsonPath("$[0].kg").value(80.0));
		listarPesos(alumno.token(), "?desde=" + hoy() + "&hasta=" + hoy().minusDays(1))
				.andExpect(status().isBadRequest());
		listarPesos(alumno.token(), "?desde=" + hoy().minusDays(400)).andExpect(status().isBadRequest());
	}

	@Test
	void borrarUnPesoDa204LuegoUnReintentoDa404YLaFilaYaNoEsta() throws Exception {
		AlumnoCreado alumno = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com", true);
		guardarPeso(alumno.token(), hoy(), UUID.randomUUID(), "72").andExpect(status().isCreated());

		mockMvc.perform(delete(PESOS + "/" + hoy()).header(HttpHeaders.AUTHORIZATION, "Bearer " + alumno.token()))
				.andExpect(status().isNoContent());
		mockMvc.perform(delete(PESOS + "/" + hoy()).header(HttpHeaders.AUTHORIZATION, "Bearer " + alumno.token()))
				.andExpect(status().isNotFound());
		assertThat(cantidad("registro_peso")).isZero();
	}

	// ---- peso: aislamiento ----

	@Test
	void unAlumnoNoVeNiBorraNiPisaElPesoDeOtroAlumno() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado a = alumnoDe(coach, "a@ejemplo.com", true);
		AlumnoCreado b = alumnoDe(coach, "b@ejemplo.com", true);
		UUID idDeA = UUID.randomUUID();
		guardarPeso(a.token(), hoy(), idDeA, "72").andExpect(status().isCreated());

		// B usa el id de A: responde como inexistente y no cambia nada.
		guardarPeso(b.token(), hoy(), idDeA, "90").andExpect(status().isNotFound())
				.andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));
		listarPesos(b.token(), "").andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
		mockMvc.perform(delete(PESOS + "/" + hoy()).header(HttpHeaders.AUTHORIZATION, "Bearer " + b.token()))
				.andExpect(status().isNotFound());
		listarPesos(a.token(), "").andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].kg").value(72.0));
	}

	@Test
	void unCoachLeeElPesoDeSuAlumnoPeroDelAlumnoDeOtroCoachRecibe404() throws Exception {
		String coachA = tokenDeCoachNuevo("coachA@ejemplo.com");
		String coachB = tokenDeCoachNuevo("coachB@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coachA, "juan@ejemplo.com", true);
		guardarPeso(alumno.token(), hoy(), UUID.randomUUID(), "72.5").andExpect(status().isCreated());
		String ruta = "/api/alumnos/" + alumno.id() + "/registros-peso";

		mockMvc.perform(get(ruta).header(HttpHeaders.AUTHORIZATION, "Bearer " + coachA)).andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].kg").value(72.5));
		mockMvc.perform(get(ruta).header(HttpHeaders.AUTHORIZATION, "Bearer " + coachB))
				.andExpect(status().isNotFound()).andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));
		mockMvc.perform(get("/api/alumnos/" + UUID.randomUUID() + "/registros-peso")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + coachA)).andExpect(status().isNotFound());
	}

	@Test
	void losRolesNoCruzanSusRutasYSinTokenOConTokenSinClaimNoHayAcceso() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado alumno = alumnoDe(coach, "juan@ejemplo.com", true);

		mockMvc.perform(get(PESOS).header(HttpHeaders.AUTHORIZATION, "Bearer " + coach)).andExpect(status().isForbidden());
		mockMvc.perform(get("/api/alumnos/" + alumno.id() + "/registros-peso")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + alumno.token())).andExpect(status().isForbidden());
		mockMvc.perform(get(FOTOS).header(HttpHeaders.AUTHORIZATION, "Bearer " + coach)).andExpect(status().isForbidden());
		mockMvc.perform(get(PESOS)).andExpect(status().isUnauthorized());
		mockMvc.perform(get(FOTOS)).andExpect(status().isUnauthorized());
		mockMvc.perform(get(PESOS).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenSinClaimDeAlumno()))
				.andExpect(status().isForbidden());
	}

	// ---- fotos: subida e idempotencia ----

	@Test
	void subirUnaFotoDa201ListaSusMetadatosSinRutasYLaDescargaComoJpegConLosEncabezadosFijos() throws Exception {
		AlumnoCreado alumno = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com", true);
		UUID id = UUID.randomUUID();

		subirFoto(alumno.token(), id, hoy(), imagen("png", 30, 20)).andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(id.toString())).andExpect(jsonPath("$.fecha").value(hoy().toString()))
				.andExpect(jsonPath("$.creadoEn").exists()).andExpect(jsonPath("$.archivo").doesNotExist());

		MvcResult lista = mockMvc.perform(get(FOTOS).header(HttpHeaders.AUTHORIZATION, "Bearer " + alumno.token()))
				.andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)))
				.andExpect(jsonPath("$[0].id").value(id.toString())).andReturn();
		assertThat(lista.getResponse().getContentAsString()).doesNotContain(".jpg").doesNotContain("archivo")
				.doesNotContain("mi-foto-privada");

		MvcResult descarga = mockMvc.perform(get(FOTOS + "/" + id + "/archivo")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + alumno.token())).andExpect(status().isOk())
				.andExpect(content().contentType(MediaType.IMAGE_JPEG))
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("private")))
				.andExpect(header().string("X-Content-Type-Options", "nosniff")).andReturn();
		byte[] jpeg = descarga.getResponse().getContentAsByteArray();
		assertThat(jpeg[0] & 0xFF).isEqualTo(0xFF);
		assertThat(jpeg[1] & 0xFF).isEqualTo(0xD8);
		assertThat(ImageIO.read(new ByteArrayInputStream(jpeg)).getWidth()).isEqualTo(30);
	}

	@Test
	void elArchivoEnDiscoSeLlamaComoUnUuidDelServidorYNuncaComoElNombreDelCliente() throws Exception {
		AlumnoCreado alumno = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com", true);
		UUID id = UUID.randomUUID();

		subirFoto(alumno.token(), id, hoy(), imagen("jpg", 10, 10)).andExpect(status().isCreated());

		UUID archivo = jdbc.queryForObject("SELECT archivo FROM foto_progreso WHERE id = ?", UUID.class, id);
		assertThat(archivo).isNotEqualTo(id);
		try (Stream<Path> archivos = Files.list(DIRECTORIO)) {
			assertThat(archivos.map(p -> p.getFileName().toString()).toList()).containsExactly(archivo + ".jpg");
		}
	}

	@Test
	void reintentarLaMismaSubidaDa200ConLosMismosMetadatosYNoGuardaOtroArchivo() throws Exception {
		AlumnoCreado alumno = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com", true);
		UUID id = UUID.randomUUID();
		byte[] foto = imagen("jpg", 10, 10);

		MvcResult primera = subirFoto(alumno.token(), id, hoy(), foto).andExpect(status().isCreated()).andReturn();
		MvcResult segunda = subirFoto(alumno.token(), id, hoy(), foto).andExpect(status().isOk()).andReturn();

		assertThat(segunda.getResponse().getContentAsString()).isEqualTo(primera.getResponse().getContentAsString());
		assertThat(cantidad("foto_progreso")).isEqualTo(1);
		assertThat(archivosEnDisco()).isEqualTo(1);
	}

	@Test
	void dosSubidasSimultaneasConElMismoIdDejanUnaSolaFotoYUnSoloArchivo() throws Exception {
		AlumnoCreado alumno = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com", true);
		UUID id = UUID.randomUUID();
		byte[] foto = imagen("jpg", 10, 10);

		List<Integer> codigos = java.util.stream.IntStream.range(0, 4).parallel()
				.mapToObj(i -> {
					try {
						return subirFoto(alumno.token(), id, hoy(), foto).andReturn().getResponse().getStatus();
					}
					catch (Exception e) {
						throw new IllegalStateException(e);
					}
				}).toList();

		assertThat(codigos).containsOnly(200, 201).contains(201);
		assertThat(cantidad("foto_progreso")).isEqualTo(1);
		assertThat(archivosEnDisco()).isEqualTo(1);
	}

	@Test
	void subirUnaFotoConElIdDeOtroAlumnoDa404YNoGuardaNada() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado a = alumnoDe(coach, "a@ejemplo.com", true);
		AlumnoCreado b = alumnoDe(coach, "b@ejemplo.com", true);
		UUID idDeA = UUID.randomUUID();
		subirFoto(a.token(), idDeA, hoy(), imagen("jpg", 10, 10)).andExpect(status().isCreated());

		subirFoto(b.token(), idDeA, hoy(), imagen("jpg", 10, 10)).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));

		assertThat(cantidad("foto_progreso")).isEqualTo(1);
		assertThat(archivosEnDisco()).isEqualTo(1);
	}

	// ---- fotos: validación ----

	@Test
	void unArchivoQueNoEsUnaImagenDa400AunqueDigaSerJpegYNoDejaFilaNiArchivo() throws Exception {
		AlumnoCreado alumno = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com", true);

		subirFoto(alumno.token(), UUID.randomUUID(), hoy(), "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"));

		assertThat(cantidad("foto_progreso")).isZero();
		assertThat(archivosEnDisco()).isZero();
	}

	@Test
	void unaImagenDeMasDe4000PixelesPorLadoDa400() throws Exception {
		AlumnoCreado alumno = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com", true);

		subirFoto(alumno.token(), UUID.randomUUID(), hoy(),
				imagen("png", LimitesProgreso.FOTO_LADO_MAX_PX + 1, 2)).andExpect(status().isBadRequest());

		assertThat(archivosEnDisco()).isZero();
	}

	@Test
	void unaFotoDeMasDe5MbDa413YNoDejaFilaNiArchivo() throws Exception {
		AlumnoCreado alumno = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com", true);

		subirFoto(alumno.token(), UUID.randomUUID(), hoy(), new byte[LimitesProgreso.FOTO_BYTES_MAX + 1])
				.andExpect(status().is(413)).andExpect(jsonPath("$.codigo").value("FOTO_DEMASIADO_GRANDE"));

		assertThat(cantidad("foto_progreso")).isZero();
		assertThat(archivosEnDisco()).isZero();
	}

	@Test
	void unaFechaFuturaODeAntesDe2020Da400() throws Exception {
		AlumnoCreado alumno = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com", true);
		byte[] foto = imagen("jpg", 10, 10);

		subirFoto(alumno.token(), UUID.randomUUID(), hoy().plusDays(2), foto).andExpect(status().isBadRequest());
		subirFoto(alumno.token(), UUID.randomUUID(), LocalDate.of(2019, 12, 31), foto).andExpect(status().isBadRequest());
		assertThat(archivosEnDisco()).isZero();
	}

	@Test
	void sinConsentimientoSubirUnaFotoDa409YNoGuardaNada() throws Exception {
		AlumnoCreado alumno = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com", false);

		subirFoto(alumno.token(), UUID.randomUUID(), hoy(), imagen("jpg", 10, 10)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.codigo").value("CONSENTIMIENTO_REQUERIDO"));
		assertThat(archivosEnDisco()).isZero();
	}

	@Test
	void conCienFotosLaSiguienteDa409ConElCodigoLimiteDeFotosYNoGuardaNada() throws Exception {
		AlumnoCreado alumno = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com", true);
		for (int i = 0; i < LimitesProgreso.FOTOS_POR_ALUMNO_MAX; i++) {
			jdbc.update("INSERT INTO foto_progreso (id, alumno_id, fecha, archivo, bytes, creado_en) "
					+ "VALUES (?, ?, ?, ?, 10, now())", UUID.randomUUID(), UUID.fromString(alumno.id()), hoy(),
					UUID.randomUUID());
		}

		subirFoto(alumno.token(), UUID.randomUUID(), hoy(), imagen("jpg", 10, 10)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.codigo").value("LIMITE_DE_FOTOS"));

		assertThat(cantidad("foto_progreso")).isEqualTo(LimitesProgreso.FOTOS_POR_ALUMNO_MAX);
		assertThat(archivosEnDisco()).isZero();
	}

	// ---- fotos: aislamiento y borrado ----

	@Test
	void descargarOBorrarLaFotoDeOtroAlumnoDa404YLaFotoSigueIntacta() throws Exception {
		String coach = tokenDeCoachNuevo("coach@ejemplo.com");
		AlumnoCreado a = alumnoDe(coach, "a@ejemplo.com", true);
		AlumnoCreado b = alumnoDe(coach, "b@ejemplo.com", true);
		UUID id = UUID.randomUUID();
		subirFoto(a.token(), id, hoy(), imagen("jpg", 10, 10)).andExpect(status().isCreated());

		mockMvc.perform(get(FOTOS + "/" + id + "/archivo").header(HttpHeaders.AUTHORIZATION, "Bearer " + b.token()))
				.andExpect(status().isNotFound()).andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"));
		mockMvc.perform(delete(FOTOS + "/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + b.token()))
				.andExpect(status().isNotFound());
		mockMvc.perform(get(FOTOS).header(HttpHeaders.AUTHORIZATION, "Bearer " + b.token()))
				.andExpect(jsonPath("$", hasSize(0)));

		assertThat(cantidad("foto_progreso")).isEqualTo(1);
		assertThat(archivosEnDisco()).isEqualTo(1);
		mockMvc.perform(get(FOTOS + "/" + id + "/archivo").header(HttpHeaders.AUTHORIZATION, "Bearer " + a.token()))
				.andExpect(status().isOk());
	}

	@Test
	void borrarUnaFotoPropiaDa204BorraLaFilaYElArchivoYLaDescargaPasaA404() throws Exception {
		AlumnoCreado alumno = alumnoDe(tokenDeCoachNuevo("coach@ejemplo.com"), "juan@ejemplo.com", true);
		UUID id = UUID.randomUUID();
		subirFoto(alumno.token(), id, hoy(), imagen("jpg", 10, 10)).andExpect(status().isCreated());

		mockMvc.perform(delete(FOTOS + "/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + alumno.token()))
				.andExpect(status().isNoContent());

		assertThat(cantidad("foto_progreso")).isZero();
		assertThat(archivosEnDisco()).isZero();
		mockMvc.perform(get(FOTOS + "/" + id + "/archivo").header(HttpHeaders.AUTHORIZATION, "Bearer " + alumno.token()))
				.andExpect(status().isNotFound());
		mockMvc.perform(delete(FOTOS + "/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + alumno.token()))
				.andExpect(status().isNotFound());
	}

	// ---- contrato ----

	@Test
	void elContratoOpenApiDocumentaLasRutasNuevas() throws Exception {
		mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
				.andExpect(jsonPath("$.paths['/api/alumno/registros-peso/{fecha}'].put").exists())
				.andExpect(jsonPath("$.paths['/api/alumno/registros-peso/{fecha}'].delete").exists())
				.andExpect(jsonPath("$.paths['/api/alumno/registros-peso'].get").exists())
				.andExpect(jsonPath("$.paths['/api/alumnos/{alumnoId}/registros-peso'].get").exists())
				.andExpect(jsonPath("$.paths['/api/alumno/fotos-progreso/{id}'].put").exists())
				.andExpect(jsonPath("$.paths['/api/alumno/fotos-progreso/{id}'].delete").exists())
				.andExpect(jsonPath("$.paths['/api/alumno/fotos-progreso'].get").exists())
				.andExpect(jsonPath("$.paths['/api/alumno/fotos-progreso/{id}/archivo'].get").exists());
	}
}
