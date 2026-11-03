package com.glasser.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import com.github.benmanes.caffeine.cache.Ticker;
import com.glasser.config.RateLimitProperties;
import io.github.bucket4j.TimeMeter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tools.jackson.databind.json.JsonMapper;

class RateLimitFilterTests {

	private static final String IP_CLIENTE = "203.0.113.7";
	private static final String IP_PROXY = "10.0.0.1";

	@AfterEach
	void limpiarContexto() {
		SecurityContextHolder.clearContext();
	}

	/** Login 3 por IP y 4 por cuenta, registro-coach 2, refresh 4, logout 2, escrituras 2 por minuto con ráfaga de 5, código de barras 2. */
	private static RateLimitProperties propiedades(Set<String> proxies) {
		return new RateLimitProperties(3, 4, 2, 4, 2, 2, 5, 2, 10, 1000, proxies);
	}

	private static RateLimitFilter filtro(RateLimitProperties properties) {
		RateLimiter limiter = new RateLimiter(1000, Duration.ofMinutes(10), TimeMeter.SYSTEM_NANOTIME,
				Ticker.systemTicker());
		return new RateLimitFilter(limiter, properties, JsonMapper.builder().build());
	}

	private static void autenticarComo(UUID usuario) {
		Jwt jwt = Jwt.withTokenValue("token-de-prueba").header("alg", "HS256").subject(usuario.toString())
				.issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
		SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
	}

	private static MockHttpServletResponse enviar(RateLimitFilter filter, String metodo, String ruta, String ip,
			String reenviadas) throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest(metodo, ruta);
		request.setRemoteAddr(ip);
		if (reenviadas != null) {
			request.addHeader("X-Forwarded-For", reenviadas);
		}
		MockHttpServletResponse response = new MockHttpServletResponse();
		filter.doFilter(request, response, new MockFilterChain());
		return response;
	}

	private static MockHttpServletResponse enviar(RateLimitFilter filter, String metodo, String ruta)
			throws Exception {
		return enviar(filter, metodo, ruta, IP_CLIENTE, null);
	}

	@Test
	void elLoginSeLimitaPorIpYResponde429ConRetryAfterYFormatoApiError() throws Exception {
		RateLimitFilter filter = filtro(propiedades(Set.of()));
		for (int i = 0; i < 3; i++) {
			assertThat(enviar(filter, "POST", "/api/auth/login").getStatus()).isEqualTo(200);
		}

		MockHttpServletResponse bloqueada = enviar(filter, "POST", "/api/auth/login");

		assertThat(bloqueada.getStatus()).isEqualTo(429);
		assertThat(Long.parseLong(bloqueada.getHeader("Retry-After"))).isPositive();
		assertThat(bloqueada.getContentAsString()).contains("DEMASIADOS_PEDIDOS").contains("Esperá");
		assertThat(enviar(filter, "POST", "/api/auth/login", "198.51.100.9", null).getStatus()).isEqualTo(200);
	}

	@Test
	void registroCoachYRefreshTienenSuPropioLimitePorIp() throws Exception {
		RateLimitFilter filter = filtro(propiedades(Set.of()));
		for (int i = 0; i < 2; i++) {
			enviar(filter, "POST", "/api/auth/registro-coach");
		}

		assertThat(enviar(filter, "POST", "/api/auth/registro-coach").getStatus()).isEqualTo(429);
		assertThat(enviar(filter, "POST", "/api/auth/refresh").getStatus()).isEqualTo(200);
		assertThat(enviar(filter, "POST", "/api/auth/login").getStatus()).isEqualTo(200);
	}

	@Test
	void unaRutaConMayusculasOBarraFinalNoEsquivaElLimite() throws Exception {
		RateLimitFilter filter = filtro(propiedades(Set.of()));
		enviar(filter, "POST", "/api/auth/login");
		enviar(filter, "POST", "/API/AUTH/LOGIN");
		enviar(filter, "POST", "/api/auth/login/");

		assertThat(enviar(filter, "POST", "/Api/Auth/Login//").getStatus()).isEqualTo(429);
	}

	@Test
	void unaRutaConLetrasCodificadasEnPorcentajeNoEsquivaElLimite() throws Exception {
		RateLimitFilter filter = filtro(propiedades(Set.of()));
		enviar(filter, "POST", "/api/auth/login");
		enviar(filter, "POST", "/api/auth/%6Cogin");
		enviar(filter, "POST", "/%61pi/auth/login");

		assertThat(enviar(filter, "POST", "/api/auth/login").getStatus()).isEqualTo(429);
	}

	@Test
	void unPatchCuentaComoEscritura() throws Exception {
		RateLimitFilter filter = filtro(propiedades(Set.of()));
		autenticarComo(UUID.randomUUID());
		for (int i = 0; i < 5; i++) {
			enviar(filter, "PATCH", "/api/alumnos/x");
		}

		assertThat(enviar(filter, "PATCH", "/api/alumnos/x").getStatus()).isEqualTo(429);
	}

	@Test
	void sinProxiesDeConfianzaElHeaderXForwardedForSeIgnoraYNoSePuedeFalsearLaIp() throws Exception {
		RateLimitFilter filter = filtro(propiedades(Set.of()));
		for (int i = 0; i < 3; i++) {
			enviar(filter, "POST", "/api/auth/login", IP_CLIENTE, "1.1.1." + i);
		}

		assertThat(enviar(filter, "POST", "/api/auth/login", IP_CLIENTE, "9.9.9.9").getStatus()).isEqualTo(429);
	}

	@Test
	void conUnProxyDeConfianzaLaClaveEsLaUltimaIpQueNoEsDeUnProxy() throws Exception {
		RateLimitFilter filter = filtro(propiedades(Set.of(IP_PROXY)));
		for (int i = 0; i < 3; i++) {
			// Lo que el cliente antepone al header cambia en cada pedido, pero la dirección que agrega el proxy no.
			enviar(filter, "POST", "/api/auth/login", IP_PROXY, "falsa-" + i + ", " + IP_CLIENTE);
		}

		assertThat(enviar(filter, "POST", "/api/auth/login", IP_PROXY, "otra-falsa, " + IP_CLIENTE).getStatus())
				.isEqualTo(429);
		assertThat(enviar(filter, "POST", "/api/auth/login", IP_PROXY, "198.51.100.9").getStatus()).isEqualTo(200);
	}

	@Test
	void conUnProxyDeConfianzaSeJuntanLasLineasDelHeaderYSeIgnoraElPuertoDeOrigen() throws Exception {
		RateLimitFilter filter = filtro(propiedades(Set.of(IP_PROXY)));
		for (int i = 0; i < 3; i++) {
			MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
			request.setRemoteAddr(IP_PROXY);
			// El cliente manda la primera línea; el proxy agrega la suya con la IP real y el puerto de origen.
			request.addHeader("X-Forwarded-For", "falsa-" + i);
			request.addHeader("X-Forwarded-For", IP_CLIENTE + ":" + (40000 + i));
			filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
		}

		assertThat(enviar(filter, "POST", "/api/auth/login", IP_PROXY, IP_CLIENTE + ":50000").getStatus())
				.isEqualTo(429);
	}

	@Test
	void unaEntradaDelHeaderQueNoEsUnaIpCaeALaIpDeLaConexion() throws Exception {
		RateLimitFilter filter = filtro(propiedades(Set.of(IP_PROXY)));
		for (int i = 0; i < 3; i++) {
			enviar(filter, "POST", "/api/auth/login", IP_PROXY, "no-es-una-ip-" + i);
		}

		assertThat(enviar(filter, "POST", "/api/auth/login", IP_PROXY, "tampoco-" + 9).getStatus()).isEqualTo(429);
	}

	@Test
	void unHeaderXForwardedForDeUnaConexionQueNoEsProxyDeConfianzaSeIgnora() throws Exception {
		RateLimitFilter filter = filtro(propiedades(Set.of(IP_PROXY)));
		for (int i = 0; i < 3; i++) {
			enviar(filter, "POST", "/api/auth/login", IP_CLIENTE, "falsa-" + i);
		}

		assertThat(enviar(filter, "POST", "/api/auth/login", IP_CLIENTE, "otra").getStatus()).isEqualTo(429);
	}

	@Test
	void lasEscriturasAutenticadasSeLimitanPorUsuarioYUnUsuarioNoConsumeElCupoDeOtro() throws Exception {
		RateLimitFilter filter = filtro(propiedades(Set.of()));
		autenticarComo(UUID.randomUUID());
		for (int i = 0; i < 5; i++) {
			assertThat(enviar(filter, "PUT", "/api/alumno/registros-peso/2026-11-01").getStatus()).isEqualTo(200);
		}

		MockHttpServletResponse bloqueada = enviar(filter, "POST", "/api/alumno/entrenamientos");
		autenticarComo(UUID.randomUUID());

		assertThat(bloqueada.getStatus()).isEqualTo(429);
		assertThat(bloqueada.getHeader("Retry-After")).isNotNull();
		assertThat(enviar(filter, "DELETE", "/api/alumno/fotos-progreso/x").getStatus()).isEqualTo(200);
	}

	@Test
	void laRafagaDeEscriturasDeUnaSincronizacionLegitimaNoSeBloqueaConLosLimitesPorDefecto() throws Exception {
		RateLimitFilter filter = filtro(new RateLimitProperties(10, 30, 5, 20, 20, 120, 300, 30, 10, 1000, Set.of()));
		autenticarComo(UUID.randomUUID());

		for (int i = 0; i < 300; i++) {
			assertThat(enviar(filter, "POST", "/api/alumno/entrenamientos/x/series").getStatus()).isEqualTo(200);
		}
	}

	@Test
	void lasLecturasNoCuentanComoEscrituras() throws Exception {
		RateLimitFilter filter = filtro(propiedades(Set.of()));
		autenticarComo(UUID.randomUUID());

		for (int i = 0; i < 50; i++) {
			assertThat(enviar(filter, "GET", "/api/alumno/entrenamientos").getStatus()).isEqualTo(200);
		}
	}

	@Test
	void unaEscrituraSinTokenNoSeCuentaYLaRechazaLaCadenaDeSeguridad() throws Exception {
		RateLimitFilter filter = filtro(propiedades(Set.of()));

		for (int i = 0; i < 20; i++) {
			assertThat(enviar(filter, "POST", "/api/alumno/entrenamientos").getStatus()).isEqualTo(200);
		}
	}

	@Test
	void laConsultaPorCodigoDeBarrasTieneSuPropioLimitePorUsuarioYNoGastaElDeEscrituras() throws Exception {
		RateLimitFilter filter = filtro(propiedades(Set.of()));
		autenticarComo(UUID.randomUUID());
		enviar(filter, "GET", "/api/alimentos/codigo-barras/7790001");
		enviar(filter, "GET", "/api/alimentos/codigo-barras/7790002");

		assertThat(enviar(filter, "GET", "/API/Alimentos/Codigo-Barras/7790003/").getStatus()).isEqualTo(429);
		assertThat(enviar(filter, "POST", "/api/alimentos").getStatus()).isEqualTo(200);
	}

	private static String credenciales(String email) {
		return "{\"email\":\"" + email + "\",\"password\":\"x\"}";
	}

	private static MockHttpServletResponse login(RateLimitFilter filter, String ip, String email) throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
		request.setRemoteAddr(ip);
		request.setContent(credenciales(email).getBytes(StandardCharsets.UTF_8));
		MockHttpServletResponse response = new MockHttpServletResponse();
		// El controller rechaza las credenciales: solo los intentos fallidos gastan el cupo de la cuenta.
		filter.doFilter(request, response, (req, res) -> ((MockHttpServletResponse) res).setStatus(401));
		return response;
	}

	@Test
	void unLoginCorrectoNoGastaElCupoDeLaCuenta() throws Exception {
		RateLimitFilter filter = filtro(propiedades(Set.of()));
		for (int i = 0; i < 10; i++) {
			MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
			request.setRemoteAddr("203.0.113." + i);
			request.setContent(credenciales("ana@ejemplo.com").getBytes(StandardCharsets.UTF_8));
			MockHttpServletResponse response = new MockHttpServletResponse();
			filter.doFilter(request, response, new MockFilterChain());
			assertThat(response.getStatus()).isEqualTo(200);
		}

		assertThat(login(filter, "198.51.100.77", "ana@ejemplo.com").getStatus()).isEqualTo(401);
	}

	@Test
	void unCharsetDistintoDeUtf8NoEsquivaElContadorPorCuenta() throws Exception {
		RateLimitFilter filter = filtro(propiedades(Set.of()));
		byte[] cuerpo = "{\"email\":\"ana@ejemplo.com\",\"password\":\"clave-é\"}"
				.getBytes(StandardCharsets.ISO_8859_1);
		for (int i = 0; i < 5; i++) {
			MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
			request.setRemoteAddr("203.0.113." + i);
			request.setContentType("application/json;charset=ISO-8859-1");
			request.setCharacterEncoding("ISO-8859-1");
			request.setContent(cuerpo);
			MockHttpServletResponse response = new MockHttpServletResponse();
			filter.doFilter(request, response, (req, res) -> ((MockHttpServletResponse) res).setStatus(401));
			assertThat(response.getStatus()).isEqualTo(i < 4 ? 401 : 429);
		}
	}

	@Test
	void unPedidoQueYaSuperoElLimiteDeIpNoLeeElCuerpo() throws Exception {
		RateLimitFilter filter = filtro(propiedades(Set.of()));
		for (int i = 0; i < 3; i++) {
			enviar(filter, "POST", "/api/auth/login");
		}
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login") {
			@Override
			public jakarta.servlet.ServletInputStream getInputStream() {
				throw new AssertionError("no debería leer el cuerpo");
			}
		};
		request.setRemoteAddr(IP_CLIENTE);
		MockHttpServletResponse response = new MockHttpServletResponse();

		filter.doFilter(request, response, new MockFilterChain());

		assertThat(response.getStatus()).isEqualTo(429);
	}

	@Test
	void elLoginSeLimitaPorCuentaAunqueCambieLaIpYLasVariantesDelEmailCuentanComoLaMisma() throws Exception {
		RateLimitFilter filter = filtro(propiedades(Set.of()));
		String[] variantes = { "ana@ejemplo.com", "ANA@ejemplo.com", " ana@ejemplo.com ", "Ana@Ejemplo.com" };
		for (int i = 0; i < 4; i++) {
			assertThat(login(filter, "203.0.113." + i, variantes[i]).getStatus()).isEqualTo(401);
		}

		MockHttpServletResponse bloqueada = login(filter, "198.51.100.77", "ana@ejemplo.com");

		assertThat(bloqueada.getStatus()).isEqualTo(429);
		assertThat(bloqueada.getHeader("Retry-After")).isNotNull();
		assertThat(login(filter, "198.51.100.77", "otra@ejemplo.com").getStatus()).isEqualTo(401);
	}

	@Test
	void despuesDeMirarElEmailElCuerpoDelLoginLlegaIntactoAlResto() throws Exception {
		RateLimitFilter filter = filtro(propiedades(Set.of()));
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
		String cuerpo = credenciales("ana@ejemplo.com");
		request.setContent(cuerpo.getBytes(StandardCharsets.UTF_8));
		AtomicReference<String> recibido = new AtomicReference<>();

		filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> recibido
				.set(new String(req.getInputStream().readAllBytes(), StandardCharsets.UTF_8)));

		assertThat(recibido.get()).isEqualTo(cuerpo);
	}

	@Test
	void unLoginSinEmailLegibleSoloCuentaPorIpYNoRompeElPedido() throws Exception {
		RateLimitFilter filter = filtro(propiedades(Set.of()));
		for (int i = 0; i < 3; i++) {
			MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
			request.setRemoteAddr(IP_CLIENTE);
			request.setContent("esto no es json".getBytes(StandardCharsets.UTF_8));
			MockHttpServletResponse response = new MockHttpServletResponse();
			filter.doFilter(request, response, new MockFilterChain());
			assertThat(response.getStatus()).isEqualTo(200);
		}

		assertThat(enviar(filter, "POST", "/api/auth/login").getStatus()).isEqualTo(429);
	}

	@Test
	void lasIpv6DelMismoPrefijo64ComparteElContadorYOtroPrefijoNo() throws Exception {
		RateLimitFilter filter = filtro(propiedades(Set.of()));
		for (int i = 0; i < 3; i++) {
			enviar(filter, "POST", "/api/auth/refresh", "2001:db8:1:2:0:0:0:" + (i + 1), null);
		}
		// refresh admite 4: la cuarta del mismo /64, con otra dirección, pasa; la quinta no.
		assertThat(enviar(filter, "POST", "/api/auth/refresh", "2001:db8:1:2:aaaa:bbbb:cccc:dddd", null).getStatus())
				.isEqualTo(200);

		assertThat(enviar(filter, "POST", "/api/auth/refresh", "2001:db8:1:2:1111:2222:3333:4444", null).getStatus())
				.isEqualTo(429);
		assertThat(enviar(filter, "POST", "/api/auth/refresh", "2001:db8:1:3:0:0:0:1", null).getStatus())
				.isEqualTo(200);
	}

	@Test
	void elLogoutSeLimitaPorIp() throws Exception {
		RateLimitFilter filter = filtro(propiedades(Set.of()));
		enviar(filter, "POST", "/api/auth/logout");
		enviar(filter, "POST", "/api/auth/logout");

		assertThat(enviar(filter, "POST", "/api/auth/logout").getStatus()).isEqualTo(429);
		assertThat(enviar(filter, "POST", "/api/auth/logout", "198.51.100.9", null).getStatus()).isEqualTo(200);
	}

	@Test
	void unRangoCidrDeProxiesDeConfianzaAceptaCualquierProxyDelRangoYTomaLaIpDelCliente() throws Exception {
		RateLimitFilter filter = filtro(propiedades(Set.of("10.0.0.0/8", "fd00::/8")));
		for (int i = 0; i < 3; i++) {
			enviar(filter, "POST", "/api/auth/login", "10.1." + i + ".9", "falsa-" + i + ", " + IP_CLIENTE + ", 10.2.3.4");
		}

		assertThat(enviar(filter, "POST", "/api/auth/login", "10.200.0.1", IP_CLIENTE).getStatus()).isEqualTo(429);
		assertThat(enviar(filter, "POST", "/api/auth/login", "192.0.2.5", "198.51.100.9").getStatus()).isEqualTo(200);
		assertThat(enviar(filter, "POST", "/api/auth/login", "fd00::7", "198.51.100.9").getStatus()).isEqualTo(200);
	}

	@Test
	void unProxyDeConfianzaInvalidoHaceFallarElArranque() {
		assertThatThrownBy(() -> filtro(propiedades(Set.of("10.0.0.0/8", "mi-proxy.interno"))))
				.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("mi-proxy.interno");
		assertThatThrownBy(() -> filtro(propiedades(Set.of("10.0.0.0/99"))))
				.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("10.0.0.0/99");
	}
}
