package com.glasser.domain.nutricion.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.glasser.domain.nutricion.client.OpenFoodFactsClient;
import com.glasser.domain.nutricion.client.ProductoExterno;
import com.glasser.domain.nutricion.dto.AlimentoResponse;
import com.glasser.domain.nutricion.dto.AlimentosPaginaResponse;
import com.glasser.domain.nutricion.dto.CrearAlimentoRequest;
import com.glasser.domain.nutricion.dto.LimitesAlimento;
import com.glasser.domain.nutricion.dto.PorcionRequest;
import com.glasser.domain.nutricion.dto.PorcionResponse;
import com.glasser.domain.nutricion.entity.Alimento;
import com.glasser.domain.nutricion.entity.FuenteAlimento;
import com.glasser.domain.nutricion.entity.PorcionAlimento;
import com.glasser.domain.nutricion.repository.AlimentoRepository;
import com.glasser.shared.error.RecursoNoEncontradoException;
import com.glasser.shared.error.ValidacionException;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Base de alimentos (RF-03). Los de CURADURIA y OPEN_FOOD_FACTS son globales; los MANUAL son privados de
 * quien los cargó, que sale siempre del token. Un MANUAL ajeno se trata como inexistente en todas las
 * consultas. Los macros se guardan solo en la porción: acá no se calculan totales por alimento.
 */
@Service
@Transactional(readOnly = true)
public class AlimentoService {

	/** Alimentos por página; fijo para que el cliente no pueda pedir páginas enormes. */
	public static final int TAMANIO_PAGINA = 50;

	/** Última página que se acepta; sin tope, una página enorme desborda el offset y termina en un 500. */
	public static final int PAGINA_MAXIMA = 1_000;

	static final String DESCRIPCION_PORCION_OFF = "100 g";
	private static final BigDecimal GRAMOS_PORCION_OFF = new BigDecimal("100.00");
	private static final String CONSTRAINT_CODIGO_MANUAL = "uq_alimento_codigo_manual";
	private static final String CONSTRAINT_CODIGO_GLOBAL = "uq_alimento_codigo_global";

	private static final Pattern CODIGO_BARRAS = Pattern.compile(LimitesAlimento.CODIGO_BARRAS_REGEX);

	/** Consultas a Open Food Facts en simultáneo; evita agotar los hilos y superar su límite de uso. */
	static final int CONSULTAS_SIMULTANEAS = 5;
	private static final Duration VIGENCIA_SIN_RESULTADO = Duration.ofMinutes(5);
	private static final int CODIGOS_SIN_RESULTADO_MAX = 10_000;

	private final AlimentoRepository alimentoRepository;
	private final OpenFoodFactsClient openFoodFactsClient;
	private final Clock clock;
	private final Semaphore cupoOpenFoodFacts = new Semaphore(CONSULTAS_SIMULTANEAS);
	private final CodigosSinResultado sinResultado =
			new CodigosSinResultado(VIGENCIA_SIN_RESULTADO, CODIGOS_SIN_RESULTADO_MAX);

	public AlimentoService(AlimentoRepository alimentoRepository, OpenFoodFactsClient openFoodFactsClient,
			Clock clock) {
		this.alimentoRepository = alimentoRepository;
		this.openFoodFactsClient = openFoodFactsClient;
		this.clock = clock;
	}

	/**
	 * Busca por nombre o marca, sin distinguir mayúsculas ni acentos. Devuelve los alimentos globales y los
	 * MANUAL del usuario. Un texto vacío lista todos.
	 */
	public AlimentosPaginaResponse buscar(UUID usuarioId, String q, int pagina) {
		String termino = escaparComodines(q == null ? "" : q.strip());
		Page<Alimento> resultado = alimentoRepository.buscar(usuarioId, termino, PageRequest.of(pagina, TAMANIO_PAGINA));
		List<UUID> ids = resultado.getContent().stream().map(Alimento::getId).toList();
		Map<UUID, Alimento> conPorciones = ids.isEmpty()
				? Map.of()
				: alimentoRepository.findConPorcionesByIdIn(ids).stream()
						.collect(Collectors.toMap(Alimento::getId, Function.identity()));
		List<AlimentoResponse> contenido = ids.stream().map(conPorciones::get).map(AlimentoService::aRespuesta).toList();
		return new AlimentosPaginaResponse(contenido, resultado.getNumber(), resultado.getSize(),
				resultado.getTotalElements(), resultado.getTotalPages());
	}

	/**
	 * Busca primero en la base local (globales y MANUAL propios). Si no está, consulta Open Food Facts y
	 * guarda el resultado como OPEN_FOOD_FACTS para que la próxima vez salga de acá. No abre una
	 * transacción: no se retiene una conexión de la base mientras se espera a un servicio externo.
	 *
	 * @throws ValidacionException          si el código no son entre 8 y 14 dígitos
	 * @throws RecursoNoEncontradoException si no está en la base ni en Open Food Facts, o este no responde
	 */
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	public AlimentoResponse buscarPorCodigoBarras(UUID usuarioId, String codigoBarras) {
		if (codigoBarras == null || !CODIGO_BARRAS.matcher(codigoBarras).matches()) {
			throw new ValidacionException("El código de barras tiene que tener entre 8 y 14 dígitos.");
		}
		Optional<Alimento> local = visiblePorCodigo(codigoBarras, usuarioId);
		if (local.isPresent()) {
			return aRespuesta(local.get());
		}
		ProductoExterno producto = consultarOpenFoodFacts(codigoBarras).orElseThrow(RecursoNoEncontradoException::new);
		Alimento alimento = new Alimento(producto.nombre(), producto.marca(), codigoBarras,
				FuenteAlimento.OPEN_FOOD_FACTS, null, clock.instant());
		alimento.agregarPorcionBase(DESCRIPCION_PORCION_OFF, GRAMOS_PORCION_OFF,
				producto.kcalPor100g(), producto.proteinasPor100g(), producto.carbohidratosPor100g(),
				producto.grasasPor100g());
		try {
			return aRespuesta(alimentoRepository.saveAndFlush(alimento));
		}
		catch (DataIntegrityViolationException e) {
			// Otro pedido guardó el mismo código a la vez: se devuelve ese alimento y no se duplica.
			if (!CONSTRAINT_CODIGO_GLOBAL.equals(constraintViolada(e))) {
				throw e;
			}
			return visiblePorCodigo(codigoBarras, usuarioId).map(AlimentoService::aRespuesta)
					.orElseThrow(RecursoNoEncontradoException::new);
		}
	}

	/** Carga un alimento a mano. El creador es el usuario del token y el alimento queda privado. */
	@Transactional
	public AlimentoResponse crear(UUID usuarioId, CrearAlimentoRequest request) {
		String marca = request.marca() == null ? "" : request.marca().strip();
		Alimento alimento = new Alimento(request.nombre().strip(), marca.isEmpty() ? null : marca,
				request.codigoBarras(), FuenteAlimento.MANUAL, usuarioId, clock.instant());
		PorcionRequest porcion = request.porcion();
		alimento.agregarPorcionBase(porcion.descripcion().strip(), porcion.gramos(), porcion.kcal(),
				porcion.proteinas(), porcion.carbohidratos(), porcion.grasas());
		try {
			return aRespuesta(alimentoRepository.saveAndFlush(alimento));
		}
		catch (DataIntegrityViolationException e) {
			if (!CONSTRAINT_CODIGO_MANUAL.equals(constraintViolada(e))) {
				throw e;
			}
			throw new ValidacionException("Ya cargaste un alimento con ese código de barras.");
		}
	}

	/**
	 * Consulta Open Food Facts con dos frenos mientras no exista el rate limiting general (D-20): un código
	 * que ya no devolvió nada no se vuelve a pedir por un rato, y si ya hay {@value #CONSULTAS_SIMULTANEAS}
	 * consultas en curso no se espera: se responde como no encontrado, sin recordarlo.
	 */
	private Optional<ProductoExterno> consultarOpenFoodFacts(String codigoBarras) {
		if (sinResultado.contiene(codigoBarras, clock.instant())) {
			return Optional.empty();
		}
		if (!cupoOpenFoodFacts.tryAcquire()) {
			return Optional.empty();
		}
		try {
			Optional<ProductoExterno> producto = openFoodFactsClient.buscarPorCodigoBarras(codigoBarras);
			if (producto.isEmpty()) {
				sinResultado.recordar(codigoBarras, clock.instant());
			}
			return producto;
		}
		finally {
			cupoOpenFoodFacts.release();
		}
	}

	/** Prefiere el alimento global al MANUAL propio si hubiera los dos con el mismo código. */
	private Optional<Alimento> visiblePorCodigo(String codigoBarras, UUID usuarioId) {
		return alimentoRepository.findVisiblesPorCodigoBarras(codigoBarras, usuarioId).stream()
				.min(Comparator.comparing(a -> a.getFuente() == FuenteAlimento.MANUAL));
	}

	/** Escapa {@code !}, {@code %} y {@code _} con {@code !} para que el texto del usuario no actúe de comodín. */
	private static String escaparComodines(String texto) {
		return texto.replace("!", "!!").replace("%", "!%").replace("_", "!_");
	}

	private static String constraintViolada(DataIntegrityViolationException e) {
		return e.getCause() instanceof ConstraintViolationException cve ? cve.getConstraintName() : null;
	}

	private static AlimentoResponse aRespuesta(Alimento alimento) {
		List<PorcionResponse> porciones = alimento.getPorciones().stream()
				.sorted(Comparator.comparing(PorcionAlimento::isBase).reversed()
						.thenComparing(PorcionAlimento::getDescripcion))
				.map(p -> new PorcionResponse(p.getId(), p.getDescripcion(), p.getGramos(), p.getKcal(),
						p.getProteinas(), p.getCarbohidratos(), p.getGrasas(), p.isBase()))
				.toList();
		return new AlimentoResponse(alimento.getId(), alimento.getNombre(), alimento.getMarca(),
				alimento.getCodigoBarras(), alimento.getFuente(), porciones);
	}
}
