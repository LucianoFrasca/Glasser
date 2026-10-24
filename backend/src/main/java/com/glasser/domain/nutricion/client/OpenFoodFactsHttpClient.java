package com.glasser.domain.nutricion.client;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Optional;
import java.util.regex.Pattern;

import com.glasser.config.OpenFoodFactsProperties;
import com.glasser.domain.nutricion.dto.LimitesAlimento;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Cliente HTTP de Open Food Facts. El host viene de la configuración, el código ya llega validado como
 * solo dígitos, no sigue redirecciones y los timeouts son cortos. Lo que devuelve Open Food Facts es
 * contenido de terceros: se valida y se sanea antes de usarlo. Cualquier falla se traduce en "no
 * encontrado" para que el flujo del usuario no se rompa.
 */
@Component
@EnableConfigurationProperties(OpenFoodFactsProperties.class)
public class OpenFoodFactsHttpClient implements OpenFoodFactsClient {

	private static final Logger log = LoggerFactory.getLogger(OpenFoodFactsHttpClient.class);

	private static final String RUTA = "/api/v2/product/{codigo}.json?fields=product_name,brands,nutriments";
	private static final String USER_AGENT = "Glasser/0.1 (backend de la app Glasser)";
	private static final BigDecimal VALOR_MAX = new BigDecimal(LimitesAlimento.VALOR_MAX);
	/** Con {@code fields=} la respuesta legítima ocupa unos pocos KB; más que esto no es de Open Food Facts. */
	private static final int RESPUESTA_MAX_BYTES = 256 * 1024;
	private static final Pattern DECIMAL_SIMPLE = Pattern.compile("\\d{1,5}(\\.\\d{1,10})?");

	private final RestClient restClient;
	private final JsonMapper mapper = JsonMapper.builder().build();

	public OpenFoodFactsHttpClient(OpenFoodFactsProperties properties) {
		Duration timeout = Duration.ofMillis(properties.timeoutMs());
		HttpClient http = HttpClient.newBuilder()
				.connectTimeout(timeout)
				.followRedirects(HttpClient.Redirect.NEVER)
				.build();
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
		factory.setReadTimeout(timeout);
		this.restClient = RestClient.builder()
				.baseUrl(properties.baseUrl())
				.requestFactory(factory)
				.defaultHeader(HttpHeaders.USER_AGENT, USER_AGENT)
				.build();
	}

	@Override
	public Optional<ProductoExterno> buscarPorCodigoBarras(String codigoBarras) {
		try {
			byte[] cuerpo = restClient.get().uri(RUTA, codigoBarras).exchange((pedido, respuesta) -> {
				if (respuesta.getStatusCode().is2xxSuccessful()) {
					// Lee de más en uno para detectar que se pasó del tope sin cargar el cuerpo entero.
					return respuesta.getBody().readNBytes(RESPUESTA_MAX_BYTES + 1);
				}
				if (respuesta.getStatusCode().value() != 404) {
					log.warn("Open Food Facts respondió {}.", respuesta.getStatusCode().value());
				}
				return null;
			});
			if (cuerpo == null || cuerpo.length > RESPUESTA_MAX_BYTES) {
				return Optional.empty();
			}
			return aProducto(mapper.readTree(cuerpo));
		}
		catch (RestClientException | JacksonException e) {
			// Solo la clase de la falla: el mensaje puede traer la URL o el cuerpo de la respuesta.
			log.warn("Open Food Facts no respondió bien ({}).", e.getClass().getSimpleName());
			return Optional.empty();
		}
	}

	private static Optional<ProductoExterno> aProducto(JsonNode respuesta) {
		if (respuesta.path("status").asInt(0) != 1) {
			return Optional.empty();
		}
		JsonNode producto = respuesta.path("product");
		JsonNode nutrientes = producto.path("nutriments");
		String nombre = recortar(limpiar(producto.path("product_name").asString("")), LimitesAlimento.NOMBRE_MAX);
		Optional<BigDecimal> kcal = valor(nutrientes.path("energy-kcal_100g"));
		Optional<BigDecimal> proteinas = valor(nutrientes.path("proteins_100g"));
		Optional<BigDecimal> carbohidratos = valor(nutrientes.path("carbohydrates_100g"));
		Optional<BigDecimal> grasas = valor(nutrientes.path("fat_100g"));
		if (nombre.isEmpty() || kcal.isEmpty() || proteinas.isEmpty() || carbohidratos.isEmpty() || grasas.isEmpty()) {
			return Optional.empty();
		}
		String marca = recortar(limpiar(producto.path("brands").asString("").split(",")[0]), LimitesAlimento.MARCA_MAX);
		return Optional.of(new ProductoExterno(nombre, marca.isEmpty() ? null : marca, kcal.get(), proteinas.get(),
				carbohidratos.get(), grasas.get()));
	}

	/** Número de 0 a 10.000 con 2 decimales, o vacío si falta, no es un número o se sale del rango. */
	private static Optional<BigDecimal> valor(JsonNode nodo) {
		BigDecimal numero;
		try {
			if (nodo.isNumber()) {
				if (!Double.isFinite(nodo.doubleValue())) {
					return Optional.empty();
				}
				numero = nodo.decimalValue();
			}
			else if (nodo.isString() && DECIMAL_SIMPLE.matcher(nodo.asString().strip()).matches()) {
				// Sin exponente: un "1e-999999999" haría trabajar a setScale sin límite.
				numero = new BigDecimal(nodo.asString().strip());
			}
			else {
				return Optional.empty();
			}
		}
		catch (RuntimeException e) {
			return Optional.empty();
		}
		BigDecimal redondeado = numero.setScale(2, RoundingMode.HALF_UP);
		if (redondeado.signum() < 0 || redondeado.compareTo(VALOR_MAX) > 0) {
			return Optional.empty();
		}
		return Optional.of(redondeado);
	}

	/** Reemplaza los caracteres de control y de formato (como el que invierte el texto) por espacios y recorta los bordes. */
	private static String limpiar(String texto) {
		return texto.replaceAll("[\\p{Cntrl}\\p{Cf}]", " ").strip();
	}

	private static String recortar(String texto, int maximo) {
		return texto.codePointCount(0, texto.length()) <= maximo
				? texto
				: texto.substring(0, texto.offsetByCodePoints(0, maximo)).strip();
	}
}
