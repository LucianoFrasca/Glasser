package com.glasser.shared.error;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

class GlobalExceptionHandlerTests {

	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.standaloneSetup(new ControllerDePrueba())
				.setControllerAdvice(new GlobalExceptionHandler())
				.build();
	}

	@Test
	void bodyInvalidoResponde400ConDetallePorCampo() throws Exception {
		mockMvc.perform(post("/prueba/validacion").contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"))
				.andExpect(jsonPath("$.detalles[0].campo").value("nombre"))
				.andExpect(jsonPath("$.detalles[0].mensaje").isNotEmpty());
	}

	@Test
	void jsonMalFormadoResponde400SinFiltrarElError() throws Exception {
		mockMvc.perform(post("/prueba/validacion").contentType(MediaType.APPLICATION_JSON).content("{nombre:"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("JSON_INVALIDO"))
				.andExpect(jsonPath("$.detalles").isEmpty())
				.andExpect(content().string(not(containsString("Exception"))));
	}

	@Test
	void recursoNoEncontradoResponde404ConMensajeUnico() throws Exception {
		mockMvc.perform(get("/prueba/no-encontrado"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.codigo").value("NO_ENCONTRADO"))
				.andExpect(jsonPath("$.mensaje").value(RecursoNoEncontradoException.MENSAJE));
	}

	@Test
	void excepcionGenericaResponde500SinDatosInternos() throws Exception {
		mockMvc.perform(get("/prueba/error"))
				.andExpect(status().isInternalServerError())
				.andExpect(jsonPath("$.codigo").value("ERROR_INTERNO"))
				.andExpect(content().string(not(containsString("secreto-interno"))));
	}

	@Test
	void errorDelFrameworkUsaElMismoFormato() throws Exception {
		mockMvc.perform(post("/prueba/no-encontrado"))
				.andExpect(status().isMethodNotAllowed())
				.andExpect(jsonPath("$.codigo").value("METHOD_NOT_ALLOWED"));
	}

	@RestController
	static class ControllerDePrueba {

		record Request(@NotBlank String nombre) {
		}

		@PostMapping("/prueba/validacion")
		void validar(@Valid @RequestBody Request request) {
		}

		@GetMapping("/prueba/no-encontrado")
		void noEncontrado() {
			throw new RecursoNoEncontradoException();
		}

		@GetMapping("/prueba/error")
		void error() {
			throw new IllegalStateException("secreto-interno");
		}
	}
}
