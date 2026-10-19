package com.glasser.shared.security;

import java.io.IOException;

import com.glasser.shared.error.ApiError;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Responde 403 con {@link ApiError} cuando el token es válido pero el rol no alcanza. */
@Component
public class ApiErrorAccessDeniedHandler implements AccessDeniedHandler {

	public static final String CODIGO = "SIN_PERMISO";
	public static final String MENSAJE = "No tenés permiso para hacer esto.";

	private final JsonMapper jsonMapper;

	public ApiErrorAccessDeniedHandler(JsonMapper jsonMapper) {
		this.jsonMapper = jsonMapper;
	}

	@Override
	public void handle(HttpServletRequest request, HttpServletResponse response,
			AccessDeniedException accessDeniedException) throws IOException {
		response.setStatus(HttpStatus.FORBIDDEN.value());
		response.setContentType("application/json");
		response.setCharacterEncoding("UTF-8");
		response.getWriter().write(jsonMapper.writeValueAsString(ApiError.sinDetalles(CODIGO, MENSAJE)));
	}
}
