package com.glasser.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

	/** Nombre del esquema bearer; los endpoints protegidos lo referencian con {@code @SecurityRequirement}. */
	public static final String ESQUEMA_BEARER = "bearerAuth";

	@Bean
	public OpenAPI glasserOpenApi() {
		return new OpenAPI()
				.info(new Info()
						.title("Glasser API")
						.version("0.0.1")
						.description("API de Glasser: el coach arma rutinas y alimentación, y el alumno las "
								+ "ejecuta y registra, incluso sin conexión. Este documento es el contrato que "
								+ "consume la app Android."))
				.components(new Components().addSecuritySchemes(ESQUEMA_BEARER, new SecurityScheme()
						.type(SecurityScheme.Type.HTTP)
						.scheme("bearer")
						.bearerFormat("JWT")
						.description("Access token JWT que devuelve el login. Se envía como "
								+ "Authorization: Bearer <token>.")));
	}
}
