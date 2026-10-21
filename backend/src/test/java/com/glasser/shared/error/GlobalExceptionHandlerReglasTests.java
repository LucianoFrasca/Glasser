package com.glasser.shared.error;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Mapeo de las excepciones de reglas de negocio, concurrencia y acceso denegado desde un controller. */
class GlobalExceptionHandlerReglasTests {

	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.standaloneSetup(new ControllerDePrueba())
				.setControllerAdvice(new GlobalExceptionHandler())
				.build();
	}

	@Test
	void validacionDeNegocioResponde400ConCodigoValidacionYElMensajeDelUsuario() throws Exception {
		mockMvc.perform(get("/prueba/validacion"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("VALIDACION"))
				.andExpect(jsonPath("$.mensaje").value("Armá al menos un día."));
	}

	@Test
	void conflictoDeConcurrenciaResponde409() throws Exception {
		mockMvc.perform(get("/prueba/conflicto"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.codigo").value("CONFLICTO_CONCURRENCIA"))
				.andExpect(jsonPath("$.mensaje").value(ConflictoDeConcurrenciaException.MENSAJE));
	}

	@Test
	void accesoDenegadoDesdeUnControllerResponde403ConElCuerpoDeSinPermisoYNoUn500() throws Exception {
		mockMvc.perform(get("/prueba/denegado"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
	}

	@RestController
	static class ControllerDePrueba {

		@GetMapping("/prueba/validacion")
		void validacion() {
			throw new ValidacionException("Armá al menos un día.");
		}

		@GetMapping("/prueba/conflicto")
		void conflicto() {
			throw new ConflictoDeConcurrenciaException();
		}

		@GetMapping("/prueba/denegado")
		void denegado() {
			throw new AccessDeniedException("detalle-interno");
		}
	}
}
