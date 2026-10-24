package com.glasser.domain.nutricion.controller;

import com.glasser.config.OpenApiConfig;
import com.glasser.domain.nutricion.dto.AlimentoResponse;
import com.glasser.domain.nutricion.dto.AlimentosPaginaResponse;
import com.glasser.domain.nutricion.dto.CrearAlimentoRequest;
import com.glasser.domain.nutricion.dto.LimitesAlimento;
import com.glasser.domain.nutricion.service.AlimentoService;
import com.glasser.shared.error.ApiError;
import com.glasser.shared.security.IdentidadDelToken;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Base de alimentos para coach y alumno. El usuario sale siempre del access token, nunca de la URL ni del
 * cuerpo: los alimentos MANUAL son privados de quien los cargó.
 */
@RestController
@RequestMapping("/api/alimentos")
@Tag(name = "Alimentos", description = "Base de alimentos: búsqueda, código de barras y carga manual.")
@SecurityRequirement(name = OpenApiConfig.ESQUEMA_BEARER)
public class AlimentoController {

	private final AlimentoService alimentoService;

	public AlimentoController(AlimentoService alimentoService) {
		this.alimentoService = alimentoService;
	}

	@GetMapping
	@Operation(summary = "Buscar alimentos",
			description = "Busca por nombre o marca sin distinguir mayúsculas ni acentos, ordenado por nombre, "
					+ "50 por página. Devuelve los alimentos globales (curaduría y Open Food Facts) y los "
					+ "cargados a mano por el propio usuario; nunca los de otros. Sin texto lista todos. "
					+ "Las porciones traen los macros de la porción entera: los de una cantidad son "
					+ "cantidad × macros de la porción.")
	@ApiResponse(responseCode = "200", description = "Página de alimentos")
	@ApiResponse(responseCode = "400",
			description = "Parámetro inválido: página fuera de 0 a " + AlimentoService.PAGINA_MAXIMA
					+ " o texto de más de 100 caracteres (código VALIDACION)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "401", description = "Falta el token o es inválido o está vencido (código NO_AUTENTICADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public AlimentosPaginaResponse buscar(@AuthenticationPrincipal Jwt jwt,
			@Parameter(description = "Texto a buscar en el nombre o la marca, por ejemplo \"leche\"")
			@RequestParam(required = false) @Size(max = LimitesAlimento.BUSQUEDA_MAX) String q,
			@Parameter(description = "Número de página, de 0 a " + AlimentoService.PAGINA_MAXIMA)
			@RequestParam(defaultValue = "0") @Min(0) @Max(AlimentoService.PAGINA_MAXIMA) int pagina) {
		return alimentoService.buscar(IdentidadDelToken.usuarioId(jwt), q, pagina);
	}

	@GetMapping("/codigo-barras/{codigo}")
	@Operation(summary = "Buscar un alimento por código de barras",
			description = "Busca en la base propia (globales y los cargados a mano por el usuario). Si no está, "
					+ "consulta Open Food Facts desde el servidor y guarda el resultado para las próximas veces. "
					+ "Si Open Food Facts no lo conoce, no tiene sus datos nutricionales completos o no responde "
					+ "a tiempo, responde 404: la app puede ofrecer la carga manual.")
	@ApiResponse(responseCode = "200", description = "Alimento encontrado")
	@ApiResponse(responseCode = "400", description = "El código no tiene entre 8 y 14 dígitos (código VALIDACION)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "401", description = "Falta el token o es inválido o está vencido (código NO_AUTENTICADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "404", description = "No hay un alimento con ese código (código NO_ENCONTRADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public AlimentoResponse porCodigoBarras(@AuthenticationPrincipal Jwt jwt,
			@Parameter(description = "Solo dígitos, de 8 a 14", example = "7790742001234")
			@PathVariable String codigo) {
		return alimentoService.buscarPorCodigoBarras(IdentidadDelToken.usuarioId(jwt), codigo);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Cargar un alimento a mano",
			description = "Crea un alimento con una porción y sus macros. Queda privado: solo lo ven las "
					+ "búsquedas de quien lo creó, que sale del token. El código de barras es opcional y no se "
					+ "puede repetir entre los alimentos del mismo usuario.")
	@ApiResponse(responseCode = "201", description = "Alimento creado")
	@ApiResponse(responseCode = "400",
			description = "Datos inválidos, o ya tenés un alimento con ese código de barras (código VALIDACION)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	@ApiResponse(responseCode = "401", description = "Falta el token o es inválido o está vencido (código NO_AUTENTICADO)",
			content = @Content(schema = @Schema(implementation = ApiError.class)))
	public AlimentoResponse crear(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CrearAlimentoRequest request) {
		return alimentoService.crear(IdentidadDelToken.usuarioId(jwt), request);
	}
}
