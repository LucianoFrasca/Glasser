package com.glasser.shared.security;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import com.glasser.config.RateLimitProperties;
import com.glasser.shared.error.ApiError;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Rate limiting (D-182). Se registra en la cadena de seguridad justo después de leer el access token, así
 * el {@code sub} ya está disponible. Tres grupos:
 * <ul>
 * <li>público ({@code login}, {@code registro-coach}, {@code refresh} y {@code logout}): por IP y por ruta, con las
 * IPv6 agrupadas por /64; además el login tiene un contador por cuenta (hash del email normalizado);</li>
 * <li>escrituras autenticadas ({@code POST}, {@code PUT} y {@code DELETE} bajo {@code /api/}): por {@code sub};</li>
 * <li>consulta por código de barras, que dispara un pedido saliente a Open Food Facts: por {@code sub}.</li>
 * </ul>
 * Al excederse responde 429 con {@code Retry-After} y el formato {@link ApiError}. La ruta se normaliza
 * (minúsculas, sin barra final) para que una variante no esquive el límite. Una escritura sin token válido
 * no se cuenta: la rechaza la cadena con 401. El email del login se lee del cuerpo, que ya pasó por el tope de
 * 256 KB de {@link LimiteDeCuerpoFilter}, y la cadena lo recibe de nuevo con {@link CuerpoCacheado}. Nunca se
 * loguea nada del pedido: el email solo existe en memoria como hash.
 */
public class RateLimitFilter extends OncePerRequestFilter {

	private static final String LOGIN = "/api/auth/login";
	private static final String REGISTRO_COACH = "/api/auth/registro-coach";
	private static final String REFRESH = "/api/auth/refresh";
	private static final String LOGOUT = "/api/auth/logout";
	private static final String PREFIJO_API = "/api/";
	private static final String PREFIJO_CODIGO_BARRAS = "/api/alimentos/codigo-barras/";
	private static final String ENCABEZADO_PROXY = "X-Forwarded-For";

	/** IP literal (v4 o v6) con un prefijo CIDR opcional; descarta nombres de host, que se resolverían por DNS. */
	private static final Pattern IP_O_CIDR = Pattern.compile("[0-9a-fA-F:.]+(/[0-9]{1,3})?");

	private static final Pattern IPV4 = Pattern.compile("(\\d{1,3}\\.){3}\\d{1,3}");

	private final RateLimiter limiter;
	private final RateLimitProperties properties;
	private final JsonMapper jsonMapper;
	private final List<IpAddressMatcher> proxiesDeConfianza;

	/**
	 * @throws IllegalArgumentException si algún proxy de confianza no es una IP ni un rango CIDR válido: el backend
	 *                                  no arranca con una configuración que dejaría el límite sin efecto
	 */
	public RateLimitFilter(RateLimiter limiter, RateLimitProperties properties, JsonMapper jsonMapper) {
		this.limiter = limiter;
		this.properties = properties;
		this.jsonMapper = jsonMapper;
		this.proxiesDeConfianza = properties.proxiesDeConfianza().stream().map(String::trim)
				.filter(proxy -> !proxy.isEmpty()).map(RateLimitFilter::matcherDe).toList();
	}

	private static IpAddressMatcher matcherDe(String proxy) {
		try {
			if (IP_O_CIDR.matcher(proxy).matches()) {
				return new IpAddressMatcher(proxy);
			}
		}
		catch (IllegalArgumentException e) {
			// Cae al mismo mensaje de abajo: el detalle del JDK no agrega nada.
		}
		throw new IllegalArgumentException(
				"glasser.rate-limit.proxies-de-confianza: \"" + proxy + "\" no es una IP ni un rango CIDR.");
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String ruta = rutaNormalizada(request);
		HttpServletRequest pedido = request;
		long espera = consumir(request, ruta);
		String claveCuenta = null;
		if (espera == 0 && "POST".equals(request.getMethod()) && LOGIN.equals(ruta)) {
			// El cuerpo se lee solo si el pedido ya pasó el contador por IP.
			CuerpoCacheado conCuerpo = new CuerpoCacheado(request, request.getInputStream().readAllBytes());
			pedido = conCuerpo;
			claveCuenta = claveDeCuenta(conCuerpo);
			if (claveCuenta != null) {
				espera = limiter.consumir(claveCuenta, new RateLimiter.Limite(properties.loginPorCuentaPorMinuto(),
						properties.loginPorCuentaPorMinuto()));
			}
		}
		if (espera > 0) {
			response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
			response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(espera));
			response.setContentType("application/json");
			response.setCharacterEncoding("UTF-8");
			response.getWriter().write(jsonMapper.writeValueAsString(ApiError.sinDetalles("DEMASIADOS_PEDIDOS",
					"Hiciste demasiados pedidos seguidos. Esperá un momento e intentá de nuevo.")));
			return;
		}
		chain.doFilter(pedido, response);
		if (claveCuenta != null && response.getStatus() < 400) {
			// Un login correcto no gasta el cupo de la cuenta: quien conoce un email no puede frenar al dueño
			// con su propia sesión, solo con intentos fallidos.
			limiter.devolver(claveCuenta);
		}
	}

	/** Contadores que no necesitan el cuerpo: el login cuenta aquí solo por IP. */
	private long consumir(HttpServletRequest request, String ruta) {
		String metodo = request.getMethod();
		if ("POST".equals(metodo)) {
			RateLimiter.Limite limitePublico = switch (ruta) {
				case LOGIN -> new RateLimiter.Limite(properties.loginPorMinuto(), properties.loginPorMinuto());
				case REGISTRO_COACH -> new RateLimiter.Limite(properties.registroCoachPorMinuto(),
						properties.registroCoachPorMinuto());
				case REFRESH -> new RateLimiter.Limite(properties.refreshPorMinuto(), properties.refreshPorMinuto());
				case LOGOUT -> new RateLimiter.Limite(properties.logoutPorMinuto(), properties.logoutPorMinuto());
				default -> null;
			};
			if (limitePublico != null) {
				return limiter.consumir("publico:" + ruta + ":" + claveDeIp(ipDelCliente(request)), limitePublico);
			}
		}
		String usuario = usuarioAutenticado();
		if (usuario == null) {
			return 0;
		}
		if (esEscritura(metodo) && ruta.startsWith(PREFIJO_API)) {
			return limiter.consumir("escritura:" + usuario,
					new RateLimiter.Limite(properties.escriturasRafaga(), properties.escriturasPorMinuto()));
		}
		if ("GET".equals(metodo) && ruta.startsWith(PREFIJO_CODIGO_BARRAS)) {
			return limiter.consumir("codigo-barras:" + usuario,
					new RateLimiter.Limite(properties.codigoBarrasPorMinuto(), properties.codigoBarrasPorMinuto()));
		}
		return 0;
	}

	/** Clave del contador por cuenta del login. Sin email legible no se cuenta: el controller responde 400. */
	private String claveDeCuenta(CuerpoCacheado request) {
		String email = emailDelCuerpo(request.cuerpo(), request.getCharacterEncoding());
		return email == null ? null : "cuenta:" + hashDe(email.trim().toLowerCase(Locale.ROOT));
	}

	/** Lee el cuerpo con el charset del pedido, como el conversor de Spring: si no, otro charset esquiva el contador. */
	private String emailDelCuerpo(byte[] cuerpo, String charset) {
		try {
			Charset codificacion = charset == null ? StandardCharsets.UTF_8 : Charset.forName(charset);
			JsonNode email = jsonMapper.readTree(new InputStreamReader(new ByteArrayInputStream(cuerpo), codificacion))
					.path("email");
			return email.isString() && !email.asString().isBlank() ? email.asString() : null;
		}
		catch (RuntimeException e) {
			return null;
		}
	}

	/** El email no se guarda ni se loguea: la clave del contador es el SHA-256 del email normalizado. */
	private static String hashDe(String valor) {
		try {
			return HexFormat.of()
					.formatHex(MessageDigest.getInstance("SHA-256").digest(valor.getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	private static boolean esEscritura(String metodo) {
		return !"GET".equals(metodo) && !"HEAD".equals(metodo) && !"OPTIONS".equals(metodo);
	}

	/** Ruta decodificada, como la ve el ruteo: {@code /api/auth/%6Cogin} cuenta como {@code /api/auth/login}. */
	private static String rutaNormalizada(HttpServletRequest request) {
		String ruta = UrlPathHelper.defaultInstance.getPathWithinApplication(request).toLowerCase(Locale.ROOT);
		int fin = ruta.length();
		while (fin > 1 && ruta.charAt(fin - 1) == '/') {
			fin--;
		}
		return ruta.substring(0, fin);
	}

	private static String usuarioAutenticado() {
		Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
		return autenticacion instanceof JwtAuthenticationToken jwt ? jwt.getToken().getSubject() : null;
	}

	/**
	 * IP de la conexión. Solo si la conexión viene de un proxy de confianza (IP o rango CIDR) se mira
	 * {@code X-Forwarded-For}, y se toma la última dirección que no sea de un proxy de confianza: lo que el
	 * cliente antepone al header no sirve para falsear la clave.
	 */
	private String ipDelCliente(HttpServletRequest request) {
		String ipConexion = request.getRemoteAddr();
		List<String> lineas = Collections.list(request.getHeaders(ENCABEZADO_PROXY));
		if (lineas.isEmpty() || !esProxyDeConfianza(ipConexion)) {
			return ipConexion;
		}
		// Un proxy puede agregar su propia línea del header en vez de concatenar: se juntan todas, en orden.
		String[] ips = String.join(",", lineas).split(",");
		for (int i = ips.length - 1; i >= 0; i--) {
			String ip = sinPuerto(ips[i].trim());
			if (!ip.isEmpty() && !esProxyDeConfianza(ip)) {
				return esIpLiteral(ip) ? ip : ipConexion;
			}
		}
		return ipConexion;
	}

	/** Algunos balanceadores agregan el puerto de origen ({@code 1.2.3.4:5678} o {@code [::1]:5678}). */
	private static String sinPuerto(String ip) {
		if (ip.startsWith("[")) {
			int cierre = ip.indexOf(']');
			return cierre > 0 ? ip.substring(1, cierre) : ip;
		}
		int dosPuntos = ip.indexOf(':');
		return dosPuntos > 0 && dosPuntos == ip.lastIndexOf(':') ? ip.substring(0, dosPuntos) : ip;
	}

	/** Solo IP literales: una entrada que no lo es no sirve de clave y nunca se resuelve por DNS. */
	private static boolean esIpLiteral(String ip) {
		if (IPV4.matcher(ip).matches()) {
			return true;
		}
		if (!ip.contains(":") || !IP_O_CIDR.matcher(ip).matches() || ip.contains("/")) {
			return false;
		}
		try {
			// Con ':' el JDK la trata como literal IPv6 y no resuelve nombres.
			InetAddress.getByName(ip);
			return true;
		}
		catch (UnknownHostException e) {
			return false;
		}
	}

	private boolean esProxyDeConfianza(String ip) {
		if (proxiesDeConfianza.isEmpty() || !IP_O_CIDR.matcher(ip).matches()) {
			return false;
		}
		try {
			return proxiesDeConfianza.stream().anyMatch(proxy -> proxy.matches(ip));
		}
		catch (IllegalArgumentException e) {
			return false;
		}
	}

	/**
	 * Clave de contador de una IP. Una red IPv6 entrega un /64 a cada cliente: sin agrupar, quien tiene uno puede
	 * rotar entre 2^64 direcciones para esquivar el límite, así que las IPv6 cuentan por su prefijo /64.
	 */
	private static String claveDeIp(String ip) {
		if (!ip.contains(":")) {
			return ip;
		}
		try {
			// Con ':' el JDK la trata como literal IPv6 y no resuelve nombres.
			InetAddress direccion = InetAddress.getByName(ip);
			if (direccion instanceof Inet6Address v6) {
				return HexFormat.of().formatHex(v6.getAddress(), 0, 8) + "::/64";
			}
			return direccion.getHostAddress();
		}
		catch (UnknownHostException e) {
			return ip;
		}
	}
}
