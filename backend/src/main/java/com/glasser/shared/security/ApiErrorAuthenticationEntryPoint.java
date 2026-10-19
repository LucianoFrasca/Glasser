package com.glasser.shared.security;

import java.io.IOException;

import com.glasser.shared.error.ApiError;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Responde 401 con {@link ApiError} cuando falta el token o es inválido, vencido o manipulado.
 * El mensaje es genérico: no dice cuál de esos casos fue.
 */
@Component
public class ApiErrorAuthenticationEntryPoint implements AuthenticationEntryPoint {

	public static final String CODIGO = "NO_AUTENTICADO";
	public static final String MENSAJE = "Necesitás iniciar sesión para continuar.";

	private final JsonMapper jsonMapper;

	public ApiErrorAuthenticationEntryPoint(JsonMapper jsonMapper) {
		this.jsonMapper = jsonMapper;
	}

	@Override
	public void commence(HttpServletRequest request, HttpServletResponse response,
			AuthenticationException authException) throws IOException {
		response.setStatus(HttpStatus.UNAUTHORIZED.value());
		response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
		response.setContentType("application/json");
		response.setCharacterEncoding("UTF-8");
		response.getWriter().write(jsonMapper.writeValueAsString(ApiError.sinDetalles(CODIGO, MENSAJE)));
	}
}
