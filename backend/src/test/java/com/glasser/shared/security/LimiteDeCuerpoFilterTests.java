package com.glasser.shared.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.UUID;

import jakarta.servlet.ServletException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

/**
 * El tope general es de 256 KB (D-43); la única ruta con otro tope es la subida de una foto de progreso
 * (D-113), y solo con PUT.
 */
class LimiteDeCuerpoFilterTests {

	private static final String RUTA_DE_FOTO = "/api/alumno/fotos-progreso/" + UUID.randomUUID();

	private final LimiteDeCuerpoFilter filter = new LimiteDeCuerpoFilter(JsonMapper.builder().build());

	private MockHttpServletResponse enviar(String metodo, String ruta, long largo) throws ServletException, IOException {
		MockHttpServletRequest request = new MockHttpServletRequest(metodo, ruta);
		request.setContent(new byte[(int) largo]);
		MockHttpServletResponse response = new MockHttpServletResponse();
		filter.doFilter(request, response, new MockFilterChain());
		return response;
	}

	@Test
	void unCuerpoDeHasta256KbPasaEnCualquierRuta() throws Exception {
		assertThat(enviar("POST", "/api/alumno/entrenamientos", LimiteDeCuerpoFilter.MAX_BYTES).getStatus()).isEqualTo(200);
	}

	@Test
	void unCuerpoDeMasDe256KbEnUnaRutaComunDa413() throws Exception {
		MockHttpServletResponse response = enviar("PUT", "/api/alumno/registros-peso/2026-10-30",
				LimiteDeCuerpoFilter.MAX_BYTES + 1);

		assertThat(response.getStatus()).isEqualTo(413);
		assertThat(response.getContentAsString()).contains("CUERPO_DEMASIADO_GRANDE");
	}

	@Test
	void laSubidaDeUnaFotoPasaConSuTopeDeCincoMbMasElSobrecostoDelMultipart() throws Exception {
		assertThat(enviar("PUT", RUTA_DE_FOTO, 5L * 1024 * 1024).getStatus()).isEqualTo(200);
		assertThat(enviar("PUT", RUTA_DE_FOTO, LimiteDeCuerpoFilter.MAX_BYTES_FOTO).getStatus()).isEqualTo(200);
	}

	@Test
	void laSubidaDeUnaFotoQuePasaSuTopeDa413() throws Exception {
		MockHttpServletResponse response = enviar("PUT", RUTA_DE_FOTO, LimiteDeCuerpoFilter.MAX_BYTES_FOTO + 1);

		assertThat(response.getStatus()).isEqualTo(413);
		assertThat(response.getContentAsString()).contains("CUERPO_DEMASIADO_GRANDE");
	}

	@Test
	void elTopeDeFotoNoSeRelajaParaOtrasRutasNiOtrosMetodosNiIdsQueNoSonUuid() throws Exception {
		long enTresMb = 3L * 1024 * 1024;

		assertThat(enviar("POST", RUTA_DE_FOTO, enTresMb).getStatus()).isEqualTo(413);
		assertThat(enviar("PUT", "/api/alumno/fotos-progreso/no-es-un-uuid", enTresMb).getStatus()).isEqualTo(413);
		assertThat(enviar("PUT", RUTA_DE_FOTO + "/archivo", enTresMb).getStatus()).isEqualTo(413);
		assertThat(enviar("PUT", "/api/alumno/entrenamientos/" + UUID.randomUUID(), enTresMb).getStatus()).isEqualTo(413);
	}

	@Test
	void unCuerpoChunkedSinContentLengthDa411TambienEnLaRutaDeFotos() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("PUT", RUTA_DE_FOTO);
		request.addHeader("Transfer-Encoding", "chunked");
		MockHttpServletResponse response = new MockHttpServletResponse();

		filter.doFilter(request, response, new MockFilterChain());

		assertThat(response.getStatus()).isEqualTo(411);
	}
}
