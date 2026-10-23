package com.glasser.domain.nutricion.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import com.glasser.config.OpenFoodFactsProperties;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Contra un servidor HTTP local simulado: estos tests nunca tocan la red real. */
class OpenFoodFactsHttpClientTests {

	private static final String CODIGO = "7790742001234";

	private HttpServer servidor;
	private final AtomicReference<String> rutaPedida = new AtomicReference<>();
	private final AtomicReference<String> userAgent = new AtomicReference<>();
	private volatile int estado = 200;
	private volatile String cuerpo = "";
	private volatile long demoraMs = 0;
	private OpenFoodFactsHttpClient client;

	@BeforeEach
	void levantarServidor() throws IOException {
		servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		servidor.createContext("/", exchange -> {
			rutaPedida.set(exchange.getRequestURI().toString());
			userAgent.set(exchange.getRequestHeaders().getFirst("User-Agent"));
			try {
				Thread.sleep(demoraMs);
			}
			catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().add("Content-Type", "application/json");
			try {
				exchange.sendResponseHeaders(estado, bytes.length == 0 ? -1 : bytes.length);
				if (bytes.length > 0) {
					exchange.getResponseBody().write(bytes);
				}
			}
			catch (IOException e) {
				// el cliente ya cortó por el timeout: es lo que prueba el test de la demora
			}
			finally {
				exchange.close();
			}
		});
		servidor.start();
		client = clienteConTimeout(500);
	}

	@AfterEach
	void apagarServidor() {
		servidor.stop(0);
	}

	private OpenFoodFactsHttpClient clienteConTimeout(long timeoutMs) {
		return new OpenFoodFactsHttpClient(new OpenFoodFactsProperties(
				"http://127.0.0.1:" + servidor.getAddress().getPort(), timeoutMs));
	}

	private static String producto(String nombre, String marcas, String nutrientes) {
		return "{\"status\":1,\"product\":{\"product_name\":\"" + nombre + "\",\"brands\":\"" + marcas
				+ "\",\"nutriments\":{" + nutrientes + "}}}";
	}

	private static final String NUTRIENTES_COMPLETOS = "\"energy-kcal_100g\":61,\"proteins_100g\":3.456,"
			+ "\"carbohydrates_100g\":\"4.7\",\"fat_100g\":3.3";

	@Test
	void devuelveElProductoConLosMacrosPor100gRedondeadosA2Decimales() {
		cuerpo = producto("Yogur natural", "La Serenísima, Otra", NUTRIENTES_COMPLETOS);

		Optional<ProductoExterno> resultado = client.buscarPorCodigoBarras(CODIGO);

		assertThat(resultado).isPresent();
		ProductoExterno p = resultado.get();
		assertThat(p.nombre()).isEqualTo("Yogur natural");
		assertThat(p.marca()).isEqualTo("La Serenísima");
		assertThat(p.kcalPor100g()).isEqualByComparingTo("61.00");
		assertThat(p.proteinasPor100g()).isEqualByComparingTo("3.46");
		assertThat(p.carbohidratosPor100g()).isEqualByComparingTo("4.70");
		assertThat(p.grasasPor100g()).isEqualByComparingTo("3.30");
	}

	@Test
	void pideElCodigoAlHostConfiguradoYSeIdentificaConUserAgent() {
		cuerpo = producto("Yogur", "", NUTRIENTES_COMPLETOS);

		client.buscarPorCodigoBarras(CODIGO);

		assertThat(rutaPedida.get()).startsWith("/api/v2/product/" + CODIGO + ".json");
		assertThat(userAgent.get()).startsWith("Glasser/");
	}

	@Test
	void sinMarcaDevuelveMarcaNull() {
		cuerpo = producto("Yogur", "", NUTRIENTES_COMPLETOS);

		assertThat(client.buscarPorCodigoBarras(CODIGO)).get().extracting(ProductoExterno::marca).isNull();
	}

	@Test
	void unProductoQueOpenFoodFactsNoConoceDaVacio() {
		estado = 404;
		cuerpo = "{\"status\":0,\"status_verbose\":\"product not found\"}";

		assertThat(client.buscarPorCodigoBarras(CODIGO)).isEmpty();
	}

	@Test
	void conStatus0DaVacio() {
		cuerpo = "{\"status\":0}";

		assertThat(client.buscarPorCodigoBarras(CODIGO)).isEmpty();
	}

	@Test
	void unProductoSinDatosNutricionalesCompletosDaVacio() {
		cuerpo = producto("Yogur", "", "\"energy-kcal_100g\":61,\"proteins_100g\":3");

		assertThat(client.buscarPorCodigoBarras(CODIGO)).isEmpty();
	}

	@Test
	void unProductoSinNombreDaVacio() {
		cuerpo = producto("   ", "", NUTRIENTES_COMPLETOS);

		assertThat(client.buscarPorCodigoBarras(CODIGO)).isEmpty();
	}

	@Test
	void unValorFueraDeRangoONoNumericoDaVacio() {
		cuerpo = producto("Yogur", "", "\"energy-kcal_100g\":99999,\"proteins_100g\":3,"
				+ "\"carbohydrates_100g\":4,\"fat_100g\":3");
		assertThat(client.buscarPorCodigoBarras(CODIGO)).isEmpty();

		cuerpo = producto("Yogur", "", "\"energy-kcal_100g\":\"mucho\",\"proteins_100g\":3,"
				+ "\"carbohydrates_100g\":4,\"fat_100g\":3");
		assertThat(client.buscarPorCodigoBarras(CODIGO)).isEmpty();

		cuerpo = producto("Yogur", "", "\"energy-kcal_100g\":-5,\"proteins_100g\":3,"
				+ "\"carbohydrates_100g\":4,\"fat_100g\":3");
		assertThat(client.buscarPorCodigoBarras(CODIGO)).isEmpty();
	}

	@Test
	void unNumeroConExponenteExtremoDaVacioSinColgarse() {
		for (String valor : new String[] {"\"1e-999999999\"", "\"1e999999999\"", "\"1e10000000\"", "1e400"}) {
			cuerpo = producto("Yogur", "", "\"energy-kcal_100g\":" + valor + ",\"proteins_100g\":3,"
					+ "\"carbohydrates_100g\":4,\"fat_100g\":3");
			assertTimeoutPreemptively(Duration.ofSeconds(2), () -> assertThat(client.buscarPorCodigoBarras(CODIGO)).isEmpty());
		}
	}

	@Test
	void saneaElNombreYLoLimitaA150Caracteres() {
		cuerpo = producto("Yogur\\u0000\\ncon\\tcontrol " + "x".repeat(200), "", NUTRIENTES_COMPLETOS);

		ProductoExterno p = client.buscarPorCodigoBarras(CODIGO).orElseThrow();

		assertThat(p.nombre()).hasSizeLessThanOrEqualTo(150).doesNotContain("\u0000", "\n", "\t");
		assertThat(p.nombre()).startsWith("Yogur  con control");
	}

	@Test
	void reemplazaLosCaracteresDeFormatoQueInvierteOEscondenElTexto() {
		cuerpo = producto("Yogur\\u202Esolo\\u200Bbien", "", NUTRIENTES_COMPLETOS);

		ProductoExterno p = client.buscarPorCodigoBarras(CODIGO).orElseThrow();

		assertThat(p.nombre()).isEqualTo("Yogur solo bien");
	}

	@Test
	void unaRespuestaMasGrandeQueElTopeDaVacio() {
		cuerpo = producto("Yogur", "", NUTRIENTES_COMPLETOS).replace("\"brands\":\"\"",
				"\"brands\":\"" + "x".repeat(300 * 1024) + "\"");

		assertThat(client.buscarPorCodigoBarras(CODIGO)).isEmpty();
	}

	@Test
	void unErrorDelServidorDaVacioSinLanzar() {
		estado = 500;
		cuerpo = "{\"error\":\"boom\"}";

		assertThat(client.buscarPorCodigoBarras(CODIGO)).isEmpty();
	}

	@Test
	void unaRespuestaQueNoEsJsonDaVacioSinLanzar() {
		cuerpo = "<html>no soy json</html>";

		assertThat(client.buscarPorCodigoBarras(CODIGO)).isEmpty();
	}

	@Test
	void unaRedireccionNoSeSigueYDaVacio() {
		estado = 302;
		cuerpo = "";

		assertThat(client.buscarPorCodigoBarras(CODIGO)).isEmpty();
	}

	@Test
	void siElServidorNoRespondeAntesDelTimeoutDaVacioSinLanzar() {
		cuerpo = producto("Yogur", "", NUTRIENTES_COMPLETOS);
		demoraMs = 1_500;
		OpenFoodFactsHttpClient corto = clienteConTimeout(200);

		long inicio = System.nanoTime();
		Optional<ProductoExterno> resultado = corto.buscarPorCodigoBarras(CODIGO);
		long transcurridoMs = (System.nanoTime() - inicio) / 1_000_000;

		assertThat(resultado).isEmpty();
		assertThat(transcurridoMs).isLessThan(1_200);
	}

	@Test
	void siNoHayNadieEscuchandoDaVacioSinLanzar() {
		servidor.stop(0);

		assertThat(client.buscarPorCodigoBarras(CODIGO)).isEmpty();
	}
}
