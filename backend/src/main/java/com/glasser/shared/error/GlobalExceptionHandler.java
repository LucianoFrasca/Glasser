package com.glasser.shared.error;

import java.util.List;

import com.glasser.shared.security.ApiErrorAccessDeniedHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Traduce toda excepción al formato {@link ApiError}. Extiende el handler base de Spring para que
 * los errores del framework (ruta inexistente, método no permitido, etc.) también usen el mismo
 * formato en lugar del cuerpo por defecto.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	private static final String MENSAJE_ERROR_INTERNO = "Ocurrió un error inesperado. Intentá de nuevo más tarde.";

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		List<ApiError.DetalleCampo> detalles = ex.getBindingResult().getFieldErrors().stream()
				.map(e -> new ApiError.DetalleCampo(e.getField(), e.getDefaultMessage()))
				.toList();
		return ResponseEntity.badRequest()
				.body(new ApiError("VALIDACION", "Hay datos que no son válidos.", detalles));
	}

	@Override
	protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		return ResponseEntity.badRequest().body(ApiError.sinDetalles("JSON_INVALIDO",
				"No pudimos leer lo que enviaste. Revisá el formato e intentá de nuevo."));
	}

	/** Errores del framework sin handler propio: se conserva el status y se oculta el detalle interno. */
	@Override
	protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
			HttpStatusCode statusCode, WebRequest request) {
		HttpStatus status = HttpStatus.resolve(statusCode.value());
		String codigo = status != null ? status.name() : "ERROR";
		String mensaje = statusCode.is4xxClientError()
				? "No pudimos procesar la solicitud."
				: MENSAJE_ERROR_INTERNO;
		return ResponseEntity.status(statusCode).headers(headers).body(ApiError.sinDetalles(codigo, mensaje));
	}

	@ExceptionHandler(RecursoNoEncontradoException.class)
	public ResponseEntity<ApiError> handleRecursoNoEncontrado(RecursoNoEncontradoException ex) {
		return ResponseEntity.status(HttpStatus.NOT_FOUND)
				.body(ApiError.sinDetalles("NO_ENCONTRADO", RecursoNoEncontradoException.MENSAJE));
	}

	/** Regla de negocio de validación: el mensaje está escrito para el usuario. */
	@ExceptionHandler(ValidacionException.class)
	public ResponseEntity<ApiError> handleValidacion(ValidacionException ex) {
		return ResponseEntity.badRequest().body(ApiError.sinDetalles("VALIDACION", ex.getMessage()));
	}

	@ExceptionHandler(ConflictoDeConcurrenciaException.class)
	public ResponseEntity<ApiError> handleConflictoDeConcurrencia(ConflictoDeConcurrenciaException ex) {
		return ResponseEntity.status(HttpStatus.CONFLICT)
				.body(ApiError.sinDetalles("CONFLICTO_CONCURRENCIA", ConflictoDeConcurrenciaException.MENSAJE));
	}

	@ExceptionHandler(EntrenamientoFinalizadoException.class)
	public ResponseEntity<ApiError> handleEntrenamientoFinalizado(EntrenamientoFinalizadoException ex) {
		return ResponseEntity.status(HttpStatus.CONFLICT)
				.body(ApiError.sinDetalles("ENTRENAMIENTO_FINALIZADO", EntrenamientoFinalizadoException.MENSAJE));
	}

	@ExceptionHandler(OrdenDeSerieRepetidoException.class)
	public ResponseEntity<ApiError> handleOrdenDeSerieRepetido(OrdenDeSerieRepetidoException ex) {
		return ResponseEntity.status(HttpStatus.CONFLICT)
				.body(ApiError.sinDetalles("ORDEN_REPETIDO", OrdenDeSerieRepetidoException.MENSAJE));
	}

	@ExceptionHandler(LimiteDeEntrenamientosException.class)
	public ResponseEntity<ApiError> handleLimiteDeEntrenamientos(LimiteDeEntrenamientosException ex) {
		return ResponseEntity.status(HttpStatus.CONFLICT)
				.body(ApiError.sinDetalles("LIMITE_DE_ENTRENAMIENTOS", LimiteDeEntrenamientosException.MENSAJE));
	}

	@ExceptionHandler(ComidaYaRegistradaException.class)
	public ResponseEntity<ApiError> handleComidaYaRegistrada(ComidaYaRegistradaException ex) {
		return ResponseEntity.status(HttpStatus.CONFLICT)
				.body(ApiError.sinDetalles("COMIDA_YA_REGISTRADA", ComidaYaRegistradaException.MENSAJE));
	}

	@ExceptionHandler(LimiteDeRegistrosDeComidaException.class)
	public ResponseEntity<ApiError> handleLimiteDeRegistrosDeComida(LimiteDeRegistrosDeComidaException ex) {
		return ResponseEntity.status(HttpStatus.CONFLICT)
				.body(ApiError.sinDetalles("LIMITE_DE_REGISTROS_DE_COMIDA", LimiteDeRegistrosDeComidaException.MENSAJE));
	}

	@ExceptionHandler(ConsentimientoRequeridoException.class)
	public ResponseEntity<ApiError> handleConsentimientoRequerido(ConsentimientoRequeridoException ex) {
		return ResponseEntity.status(HttpStatus.CONFLICT)
				.body(ApiError.sinDetalles("CONSENTIMIENTO_REQUERIDO", ConsentimientoRequeridoException.MENSAJE));
	}

	@ExceptionHandler(LimiteDeFotosException.class)
	public ResponseEntity<ApiError> handleLimiteDeFotos(LimiteDeFotosException ex) {
		return ResponseEntity.status(HttpStatus.CONFLICT)
				.body(ApiError.sinDetalles("LIMITE_DE_FOTOS", LimiteDeFotosException.MENSAJE));
	}

	@ExceptionHandler(ProcesamientoSaturadoException.class)
	public ResponseEntity<ApiError> handleProcesamientoSaturado(ProcesamientoSaturadoException ex) {
		return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).header("Retry-After", "5")
				.body(ApiError.sinDetalles("SERVIDOR_OCUPADO", ProcesamientoSaturadoException.MENSAJE));
	}

	@ExceptionHandler(FotoDemasiadoGrandeException.class)
	public ResponseEntity<ApiError> handleFotoDemasiadoGrande(FotoDemasiadoGrandeException ex) {
		return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE)
				.body(ApiError.sinDetalles("FOTO_DEMASIADO_GRANDE", FotoDemasiadoGrandeException.MENSAJE));
	}

	/**
	 * Un {@code AccessDeniedException} lanzado desde un controller (por ejemplo, un claim ausente en el
	 * token) no llega al filtro de seguridad porque este advice lo atraparía como error genérico: se
	 * responde acá con el mismo cuerpo que el resto de los 403.
	 */
	@ExceptionHandler(AccessDeniedException.class)
	public ResponseEntity<ApiError> handleAccesoDenegado(AccessDeniedException ex) {
		return ResponseEntity.status(HttpStatus.FORBIDDEN)
				.body(ApiError.sinDetalles(ApiErrorAccessDeniedHandler.CODIGO, ApiErrorAccessDeniedHandler.MENSAJE));
	}

	@ExceptionHandler(CredencialesInvalidasException.class)
	public ResponseEntity<ApiError> handleCredencialesInvalidas(CredencialesInvalidasException ex) {
		return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
				.body(ApiError.sinDetalles("CREDENCIALES_INVALIDAS", CredencialesInvalidasException.MENSAJE));
	}

	@ExceptionHandler(SesionInvalidaException.class)
	public ResponseEntity<ApiError> handleSesionInvalida(SesionInvalidaException ex) {
		return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
				.body(ApiError.sinDetalles("SESION_INVALIDA", SesionInvalidaException.MENSAJE));
	}

	@ExceptionHandler(EmailEnUsoException.class)
	public ResponseEntity<ApiError> handleEmailEnUso(EmailEnUsoException ex) {
		return ResponseEntity.status(HttpStatus.CONFLICT)
				.body(ApiError.sinDetalles("EMAIL_EN_USO", EmailEnUsoException.MENSAJE));
	}

	@ExceptionHandler(ConsentimientoYaAceptadoException.class)
	public ResponseEntity<ApiError> handleConsentimientoYaAceptado(ConsentimientoYaAceptadoException ex) {
		return ResponseEntity.status(HttpStatus.CONFLICT)
				.body(ApiError.sinDetalles("CONSENTIMIENTO_YA_ACEPTADO", ConsentimientoYaAceptadoException.MENSAJE));
	}

	/** El mensaje es dinámico (nombra la transición y el estado de origen), por eso se usa {@code ex.getMessage()}. */
	@ExceptionHandler(TransicionDeEstadoInvalidaException.class)
	public ResponseEntity<ApiError> handleTransicionDeEstadoInvalida(TransicionDeEstadoInvalidaException ex) {
		return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiError.sinDetalles("TRANSICION_INVALIDA", ex.getMessage()));
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ApiError> handleGenerica(Exception ex) {
		log.error("Error no controlado", ex);
		return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
				.body(ApiError.sinDetalles("ERROR_INTERNO", MENSAJE_ERROR_INTERNO));
	}
}
