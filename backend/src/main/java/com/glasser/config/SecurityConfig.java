package com.glasser.config;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.glasser.domain.auth.entity.Rol;
import com.glasser.domain.auth.service.AccessTokenService;
import com.glasser.shared.security.ApiErrorAccessDeniedHandler;
import com.glasser.shared.security.ApiErrorAuthenticationEntryPoint;
import com.glasser.shared.security.RateLimitFilter;
import com.glasser.shared.security.RateLimiter;
import com.github.benmanes.caffeine.cache.Ticker;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import io.github.bucket4j.TimeMeter;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import tools.jackson.databind.json.JsonMapper;

/**
 * Seguridad stateless con JWT HS256. Públicos: {@code /api/auth/**} y la documentación OpenAPI;
 * todo lo demás exige un access token válido. El rol se refuerza además en cada servicio.
 */
@Configuration
@EnableConfigurationProperties({ JwtProperties.class, RateLimitProperties.class })
public class SecurityConfig {

	/** Factor de costo de BCrypt (mínimo exigido por el proyecto). */
	static final int BCRYPT_STRENGTH = 12;

	/** Prefijo de las únicas rutas que no requieren un access token. */
	private static final String PREFIJO_AUTH_PUBLICO = "/api/auth/";

	@Bean
	public SecurityFilterChain securityFilterChain(HttpSecurity http,
			JwtAuthenticationConverter jwtAuthenticationConverter,
			BearerTokenResolver bearerTokenResolver,
			ApiErrorAuthenticationEntryPoint entryPoint,
			ApiErrorAccessDeniedHandler accessDeniedHandler,
			RateLimiter rateLimiter,
			RateLimitProperties rateLimitProperties,
			JsonMapper jsonMapper) {
		http
				.csrf(AbstractHttpConfigurer::disable)
				.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.authorizeHttpRequests(auth -> auth
						.requestMatchers(HttpMethod.POST, "/api/auth/registro-coach", "/api/auth/login",
								"/api/auth/refresh", "/api/auth/logout").permitAll()
						.requestMatchers(HttpMethod.GET, "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html")
						.permitAll()
						.requestMatchers(HttpMethod.GET, "/api/alimentos", "/api/alimentos/codigo-barras/*")
						.hasAnyRole(Rol.COACH.name(), Rol.ALUMNO.name())
						.requestMatchers(HttpMethod.POST, "/api/alimentos")
						.hasAnyRole(Rol.COACH.name(), Rol.ALUMNO.name())
						.requestMatchers("/api/alumno/**").hasRole(Rol.ALUMNO.name())
						.requestMatchers("/api/alumnos/**").hasRole(Rol.COACH.name())
						.requestMatchers("/api/coach/**").hasRole(Rol.COACH.name())
						.requestMatchers("/api/me").authenticated()
						.requestMatchers(HttpMethod.GET, "/api/grupos-musculares", "/api/ejercicios")
						.hasAnyRole(Rol.COACH.name(), Rol.ALUMNO.name())
						// Deny by default: cualquier ruta nueva tiene que declarar su regla acá.
						.anyRequest().denyAll())
				.exceptionHandling(e -> e
						.authenticationEntryPoint(entryPoint)
						.accessDeniedHandler(accessDeniedHandler))
				.oauth2ResourceServer(o -> o
						.bearerTokenResolver(bearerTokenResolver)
						.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter))
						.authenticationEntryPoint(entryPoint)
						.accessDeniedHandler(accessDeniedHandler))
				// Después de leer el token, para tener el sub. No es un @Component: así no se registra también
				// como filtro del servlet.
				.addFilterAfter(new RateLimitFilter(rateLimiter, rateLimitProperties, jsonMapper),
						BearerTokenAuthenticationFilter.class);
		return http.build();
	}

	/** Contadores del rate limiting (D-182), con reloj real. */
	@Bean
	public RateLimiter rateLimiter(RateLimitProperties properties) {
		return new RateLimiter(properties.maxContadores(), Duration.ofMinutes(properties.expiracionMinutos()),
				TimeMeter.SYSTEM_NANOTIME, Ticker.systemTicker());
	}

	/**
	 * Ignora el header {@code Authorization} en {@code /api/auth/**}: un access token vencido que el
	 * cliente arrastre (por ejemplo, al llamar a {@code /refresh}) no tiene que poder tumbar esas
	 * rutas públicas con un 401 antes de llegar al controller.
	 */
	@Bean
	public BearerTokenResolver bearerTokenResolver() {
		DefaultBearerTokenResolver delegado = new DefaultBearerTokenResolver();
		return request -> request.getRequestURI().startsWith(request.getContextPath() + PREFIJO_AUTH_PUBLICO)
				? null
				: delegado.resolve(request);
	}

	@Bean
	public PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder(BCRYPT_STRENGTH);
	}

	@Bean
	public JwtEncoder jwtEncoder(JwtProperties properties) {
		return new NimbusJwtEncoder(new ImmutableSecret<>(clave(properties)));
	}

	/**
	 * Además del algoritmo (fijo en HS256, ya rechaza {@code alg: none} y cualquier otro), exige que
	 * {@code exp}, {@code sub} (UUID) y {@code rol} (un {@link Rol} válido) estén presentes. Sin esto,
	 * un JWT sin {@code exp} no vencería nunca y un {@code sub} inválido rompería el controller con un
	 * 500 en lugar de un 401.
	 */
	@Bean
	public JwtDecoder jwtDecoder(JwtProperties properties) {
		NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(clave(properties))
				.macAlgorithm(MacAlgorithm.HS256)
				.build();
		OAuth2TokenValidator<org.springframework.security.oauth2.jwt.Jwt> validador = JwtValidators
				.createDefaultWithValidators(
						new JwtClaimValidator<Instant>(JwtClaimNames.EXP, Objects::nonNull),
						new JwtClaimValidator<String>(JwtClaimNames.SUB, SecurityConfig::esUuidValido),
						new JwtClaimValidator<String>(AccessTokenService.CLAIM_ROL, SecurityConfig::esRolValido));
		decoder.setJwtValidator(validador);
		return decoder;
	}

	private static boolean esUuidValido(String valor) {
		if (valor == null) {
			return false;
		}
		try {
			UUID.fromString(valor);
			return true;
		}
		catch (IllegalArgumentException e) {
			return false;
		}
	}

	private static boolean esRolValido(String valor) {
		if (valor == null) {
			return false;
		}
		try {
			Rol.valueOf(valor);
			return true;
		}
		catch (IllegalArgumentException e) {
			return false;
		}
	}

	/** El claim {@code rol} se convierte en la authority {@code ROLE_<rol>}. */
	@Bean
	public JwtAuthenticationConverter jwtAuthenticationConverter() {
		JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
		converter.setJwtGrantedAuthoritiesConverter(jwt -> {
			String rol = jwt.getClaimAsString(AccessTokenService.CLAIM_ROL);
			return rol == null ? List.of() : List.of(new SimpleGrantedAuthority("ROLE_" + rol));
		});
		return converter;
	}

	private static SecretKey clave(JwtProperties properties) {
		return new SecretKeySpec(properties.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
	}
}
