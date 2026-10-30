package com.glasser.shared.security;

import java.io.IOException;
import java.util.regex.Pattern;

import com.glasser.shared.error.ApiError;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

/**
 * Tope de tamaño para el cuerpo de toda request, antes de que Jackson lo lea en memoria: un cuerpo de
 * más de {@link #MAX_BYTES} responde 413. Un cuerpo sin {@code Content-Length} (chunked) responde 411,
 * porque su tamaño no se puede conocer de antemano; los clientes de la app siempre lo mandan.
 * Corre antes que la cadena de seguridad, así un cuerpo enorme no llega ni a validar el token.
 * La única excepción es la subida de una foto de progreso ({@code PUT /api/alumno/fotos-progreso/{id}}),
 * que tiene su propio tope, {@link #MAX_BYTES_FOTO} (D-102); el resto de la API conserva los 256 KB.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class LimiteDeCuerpoFilter extends OncePerRequestFilter {

	public static final long MAX_BYTES = 256 * 1024;

	/**
	 * Tope de la subida de una foto: los 5 MB de la foto más 64 KB de sobrecosto del multipart (límites y
	 * encabezados de las partes). El tamaño de la foto en sí lo valida el service.
	 */
	public static final long MAX_BYTES_FOTO = 5L * 1024 * 1024 + 64 * 1024;

	private static final Pattern RUTA_DE_FOTO = Pattern.compile(
			"/api/alumno/fotos-progreso/[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

	private final JsonMapper jsonMapper;

	public LimiteDeCuerpoFilter(JsonMapper jsonMapper) {
		this.jsonMapper = jsonMapper;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		long largo = request.getContentLengthLong();
		if (largo > topeDe(request)) {
			responder(response, HttpStatus.CONTENT_TOO_LARGE, "CUERPO_DEMASIADO_GRANDE",
					"Lo que enviaste es demasiado grande.");
			return;
		}
		if (largo < 0 && request.getHeader(HttpHeaders.TRANSFER_ENCODING) != null) {
			responder(response, HttpStatus.LENGTH_REQUIRED, "LARGO_REQUERIDO",
					"No pudimos procesar la solicitud. Intentá de nuevo.");
			return;
		}
		chain.doFilter(request, response);
	}

	private static long topeDe(HttpServletRequest request) {
		boolean esSubidaDeFoto = HttpMethod.PUT.matches(request.getMethod())
				&& RUTA_DE_FOTO.matcher(request.getRequestURI().substring(request.getContextPath().length())).matches();
		return esSubidaDeFoto ? MAX_BYTES_FOTO : MAX_BYTES;
	}

	private void responder(HttpServletResponse response, HttpStatus status, String codigo, String mensaje)
			throws IOException {
		response.setStatus(status.value());
		response.setContentType("application/json");
		response.setCharacterEncoding("UTF-8");
		response.getWriter().write(jsonMapper.writeValueAsString(ApiError.sinDetalles(codigo, mensaje)));
	}
}
