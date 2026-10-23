package com.glasser.domain.nutricion.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Semaphore;

import com.glasser.domain.nutricion.client.OpenFoodFactsClient;
import com.glasser.domain.nutricion.client.ProductoExterno;
import com.glasser.domain.nutricion.dto.AlimentoResponse;
import com.glasser.domain.nutricion.dto.AlimentosPaginaResponse;
import com.glasser.domain.nutricion.dto.CrearAlimentoRequest;
import com.glasser.domain.nutricion.dto.PorcionRequest;
import com.glasser.domain.nutricion.entity.Alimento;
import com.glasser.domain.nutricion.entity.FuenteAlimento;
import com.glasser.domain.nutricion.repository.AlimentoRepository;
import com.glasser.shared.error.RecursoNoEncontradoException;
import com.glasser.shared.error.ValidacionException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AlimentoServiceTests {

	private static final String CODIGO = "7790742001234";
	private static final Instant AHORA = Instant.parse("2026-10-23T12:00:00Z");

	private final UUID usuarioA = UUID.randomUUID();
	private final UUID usuarioB = UUID.randomUUID();

	@Mock
	private AlimentoRepository alimentoRepository;
	@Mock
	private OpenFoodFactsClient openFoodFactsClient;

	private AlimentoService service;

	@BeforeEach
	void armarService() {
		service = new AlimentoService(alimentoRepository, openFoodFactsClient, Clock.fixed(AHORA, ZoneOffset.UTC));
	}

	private static Alimento alimento(String nombre, FuenteAlimento fuente, UUID creadorId, String codigo) {
		Alimento alimento = new Alimento(nombre, null, codigo, fuente, creadorId, AHORA);
		ReflectionTestUtils.setField(alimento, "id", UUID.randomUUID());
		alimento.agregarPorcionBase("100 g", new BigDecimal("100.00"), new BigDecimal("52.00"),
				new BigDecimal("0.30"), new BigDecimal("14.00"), new BigDecimal("0.20"));
		return alimento;
	}

	private static CrearAlimentoRequest pedido(String nombre, String marca, String codigo) {
		return new CrearAlimentoRequest(nombre, marca, codigo, new PorcionRequest("1 feta (30 g)",
				new BigDecimal("30"), new BigDecimal("90.5"), new BigDecimal("6"), new BigDecimal("1.5"),
				new BigDecimal("7")));
	}

	private static DataIntegrityViolationException violacion(String constraint) {
		return new DataIntegrityViolationException("uq",
				new ConstraintViolationException("duplicado", new SQLException("duplicate key"), constraint));
	}

	// buscar

	@Test
	void buscarDevuelveLaPaginaConLasPorcionesYEnElOrdenDeLaConsulta() {
		Alimento manzana = alimento("Manzana", FuenteAlimento.CURADURIA, null, null);
		Alimento pera = alimento("Pera", FuenteAlimento.MANUAL, usuarioA, null);
		when(alimentoRepository.buscar(eq(usuarioA), eq("man"), any(Pageable.class)))
				.thenReturn(new PageImpl<>(List.of(manzana, pera), PageRequest.of(0, 50), 2));
		// la consulta de porciones no garantiza orden: el service tiene que respetar el de la página
		when(alimentoRepository.findConPorcionesByIdIn(List.of(manzana.getId(), pera.getId())))
				.thenReturn(List.of(pera, manzana));

		AlimentosPaginaResponse pagina = service.buscar(usuarioA, " man ", 0);

		assertThat(pagina.contenido()).extracting(AlimentoResponse::nombre).containsExactly("Manzana", "Pera");
		assertThat(pagina.contenido().get(0).porciones()).hasSize(1);
		assertThat(pagina.contenido().get(0).porciones().get(0).kcal()).isEqualByComparingTo("52.00");
		assertThat(pagina.tamanio()).isEqualTo(AlimentoService.TAMANIO_PAGINA);
		assertThat(pagina.totalElementos()).isEqualTo(2);
	}

	@Test
	void buscarSiempreFiltraPorElUsuarioDelTokenYNoConsultaPorcionesSiNoHayResultados() {
		when(alimentoRepository.buscar(eq(usuarioB), anyString(), any(Pageable.class)))
				.thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 50), 0));

		AlimentosPaginaResponse pagina = service.buscar(usuarioB, null, 0);

		assertThat(pagina.contenido()).isEmpty();
		verify(alimentoRepository).buscar(eq(usuarioB), eq(""), any(Pageable.class));
		verify(alimentoRepository, never()).findConPorcionesByIdIn(any());
	}

	@Test
	void buscarEscapaLosComodinesDelTextoDelUsuario() {
		when(alimentoRepository.buscar(any(), anyString(), any(Pageable.class)))
				.thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 50), 0));

		service.buscar(usuarioA, "100%_!", 0);

		ArgumentCaptor<String> termino = ArgumentCaptor.forClass(String.class);
		verify(alimentoRepository).buscar(eq(usuarioA), termino.capture(), any(Pageable.class));
		assertThat(termino.getValue()).isEqualTo("100!%!_!!");
	}

	@Test
	void buscarPideLaPaginaIndicadaConTamanioFijo() {
		when(alimentoRepository.buscar(any(), anyString(), any(Pageable.class)))
				.thenReturn(new PageImpl<>(List.of(), PageRequest.of(3, 50), 0));

		service.buscar(usuarioA, "", 3);

		ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
		verify(alimentoRepository).buscar(eq(usuarioA), eq(""), pageable.capture());
		assertThat(pageable.getValue().getPageNumber()).isEqualTo(3);
		assertThat(pageable.getValue().getPageSize()).isEqualTo(50);
	}

	// código de barras

	@Test
	void porCodigoDeBarrasDevuelveElAlimentoLocalSinConsultarOpenFoodFacts() {
		Alimento local = alimento("Yogur", FuenteAlimento.CURADURIA, null, CODIGO);
		when(alimentoRepository.findVisiblesPorCodigoBarras(CODIGO, usuarioA)).thenReturn(List.of(local));

		AlimentoResponse respuesta = service.buscarPorCodigoBarras(usuarioA, CODIGO);

		assertThat(respuesta.id()).isEqualTo(local.getId());
		verifyNoInteractions(openFoodFactsClient);
		verify(alimentoRepository, never()).saveAndFlush(any());
	}

	@Test
	void porCodigoDeBarrasPrefiereElGlobalAlManualPropioConElMismoCodigo() {
		Alimento manual = alimento("Mi yogur", FuenteAlimento.MANUAL, usuarioA, CODIGO);
		Alimento global = alimento("Yogur", FuenteAlimento.OPEN_FOOD_FACTS, null, CODIGO);
		when(alimentoRepository.findVisiblesPorCodigoBarras(CODIGO, usuarioA)).thenReturn(List.of(manual, global));

		assertThat(service.buscarPorCodigoBarras(usuarioA, CODIGO).id()).isEqualTo(global.getId());
	}

	@Test
	void unManualAjenoSeTrataComoInexistenteAlBuscarPorCodigoDeBarras() {
		// El repositorio solo devuelve globales y los MANUAL del usuario que consulta: B no ve el de A.
		when(alimentoRepository.findVisiblesPorCodigoBarras(CODIGO, usuarioB)).thenReturn(List.of());
		when(openFoodFactsClient.buscarPorCodigoBarras(CODIGO)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.buscarPorCodigoBarras(usuarioB, CODIGO))
				.isInstanceOf(RecursoNoEncontradoException.class);

		verify(alimentoRepository).findVisiblesPorCodigoBarras(CODIGO, usuarioB);
		verify(alimentoRepository, never()).findVisiblesPorCodigoBarras(CODIGO, usuarioA);
	}

	@Test
	void siNoEstaLocalConsultaOpenFoodFactsYLoGuardaComoGlobalConLaPorcionDe100g() {
		when(alimentoRepository.findVisiblesPorCodigoBarras(CODIGO, usuarioA)).thenReturn(List.of());
		when(openFoodFactsClient.buscarPorCodigoBarras(CODIGO)).thenReturn(Optional.of(new ProductoExterno(
				"Yogur natural", "Marca", new BigDecimal("61.00"), new BigDecimal("3.50"), new BigDecimal("4.70"),
				new BigDecimal("3.30"))));
		when(alimentoRepository.saveAndFlush(any(Alimento.class))).thenAnswer(i -> i.getArgument(0));

		AlimentoResponse respuesta = service.buscarPorCodigoBarras(usuarioA, CODIGO);

		ArgumentCaptor<Alimento> guardado = ArgumentCaptor.forClass(Alimento.class);
		verify(alimentoRepository).saveAndFlush(guardado.capture());
		assertThat(guardado.getValue().getFuente()).isEqualTo(FuenteAlimento.OPEN_FOOD_FACTS);
		assertThat(ReflectionTestUtils.getField(guardado.getValue(), "creadorId")).isNull();
		assertThat(respuesta.codigoBarras()).isEqualTo(CODIGO);
		assertThat(respuesta.marca()).isEqualTo("Marca");
		assertThat(respuesta.porciones()).hasSize(1);
		assertThat(respuesta.porciones().get(0).descripcion()).isEqualTo("100 g");
		assertThat(respuesta.porciones().get(0).gramos()).isEqualByComparingTo("100");
		assertThat(respuesta.porciones().get(0).kcal()).isEqualByComparingTo("61.00");
		assertThat(respuesta.porciones().get(0).base()).isTrue();
	}

	@Test
	void siOpenFoodFactsNoLoConoceOFallaResponde404YNoGuardaNada() {
		when(alimentoRepository.findVisiblesPorCodigoBarras(CODIGO, usuarioA)).thenReturn(List.of());
		when(openFoodFactsClient.buscarPorCodigoBarras(CODIGO)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.buscarPorCodigoBarras(usuarioA, CODIGO))
				.isInstanceOf(RecursoNoEncontradoException.class);

		verify(alimentoRepository, never()).saveAndFlush(any());
	}

	@Test
	void unCodigoQueOpenFoodFactsNoDevolvioNoSeVuelveAConsultarEnLaVigencia() {
		when(alimentoRepository.findVisiblesPorCodigoBarras(CODIGO, usuarioA)).thenReturn(List.of());
		when(openFoodFactsClient.buscarPorCodigoBarras(CODIGO)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.buscarPorCodigoBarras(usuarioA, CODIGO))
				.isInstanceOf(RecursoNoEncontradoException.class);
		assertThatThrownBy(() -> service.buscarPorCodigoBarras(usuarioB, CODIGO))
				.isInstanceOf(RecursoNoEncontradoException.class);

		verify(openFoodFactsClient, times(1)).buscarPorCodigoBarras(CODIGO);
	}

	@Test
	void conTodasLasConsultasAOpenFoodFactsOcupadasRespondeNoEncontradoSinConsultarNiRecordar() {
		Semaphore cupo = (Semaphore) ReflectionTestUtils.getField(service, "cupoOpenFoodFacts");
		cupo.acquireUninterruptibly(AlimentoService.CONSULTAS_SIMULTANEAS);
		when(alimentoRepository.findVisiblesPorCodigoBarras(CODIGO, usuarioA)).thenReturn(List.of());

		assertThatThrownBy(() -> service.buscarPorCodigoBarras(usuarioA, CODIGO))
				.isInstanceOf(RecursoNoEncontradoException.class);
		verifyNoInteractions(openFoodFactsClient);

		cupo.release(AlimentoService.CONSULTAS_SIMULTANEAS);
		when(openFoodFactsClient.buscarPorCodigoBarras(CODIGO)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> service.buscarPorCodigoBarras(usuarioA, CODIGO))
				.isInstanceOf(RecursoNoEncontradoException.class);
		verify(openFoodFactsClient).buscarPorCodigoBarras(CODIGO);
	}

	@Test
	void siDosPedidosGuardanElMismoCodigoALaVezDevuelveElQueYaSeGuardo() {
		Alimento guardadoPorElOtro = alimento("Yogur", FuenteAlimento.OPEN_FOOD_FACTS, null, CODIGO);
		when(alimentoRepository.findVisiblesPorCodigoBarras(CODIGO, usuarioA))
				.thenReturn(List.of())
				.thenReturn(List.of(guardadoPorElOtro));
		when(openFoodFactsClient.buscarPorCodigoBarras(CODIGO)).thenReturn(Optional.of(new ProductoExterno(
				"Yogur", null, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE)));
		when(alimentoRepository.saveAndFlush(any(Alimento.class))).thenThrow(violacion("uq_alimento_codigo_global"));

		assertThat(service.buscarPorCodigoBarras(usuarioA, CODIGO).id()).isEqualTo(guardadoPorElOtro.getId());
	}

	@Test
	void unaViolacionDeIntegridadQueNoEsElCodigoGlobalSePropaga() {
		when(alimentoRepository.findVisiblesPorCodigoBarras(CODIGO, usuarioA)).thenReturn(List.of());
		when(openFoodFactsClient.buscarPorCodigoBarras(CODIGO)).thenReturn(Optional.of(new ProductoExterno(
				"Yogur", null, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE)));
		when(alimentoRepository.saveAndFlush(any(Alimento.class))).thenThrow(violacion("ck_porcion_kcal"));

		assertThatThrownBy(() -> service.buscarPorCodigoBarras(usuarioA, CODIGO))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = { "", "1234567", "123456789012345", "77907420012a4", "../../etc", "7790742 01234",
			"7790742001234\n" })
	void unCodigoQueNoSonDe8a14DigitosSeRechazaSinConsultarNada(String codigo) {
		assertThatThrownBy(() -> service.buscarPorCodigoBarras(usuarioA, codigo))
				.isInstanceOf(ValidacionException.class);

		verifyNoInteractions(openFoodFactsClient, alimentoRepository);
	}

	// crear

	@Test
	void crearGuardaUnManualConElCreadorDelTokenYUnaPorcionBase() {
		when(alimentoRepository.saveAndFlush(any(Alimento.class))).thenAnswer(i -> i.getArgument(0));

		AlimentoResponse respuesta = service.crear(usuarioA, pedido("  Queso cremoso ", "  ", CODIGO));

		ArgumentCaptor<Alimento> guardado = ArgumentCaptor.forClass(Alimento.class);
		verify(alimentoRepository).saveAndFlush(guardado.capture());
		assertThat(guardado.getValue().getFuente()).isEqualTo(FuenteAlimento.MANUAL);
		assertThat(ReflectionTestUtils.getField(guardado.getValue(), "creadorId")).isEqualTo(usuarioA);
		assertThat(respuesta.nombre()).isEqualTo("Queso cremoso");
		assertThat(respuesta.marca()).isNull();
		assertThat(respuesta.fuente()).isEqualTo(FuenteAlimento.MANUAL);
		assertThat(respuesta.porciones()).hasSize(1);
		assertThat(respuesta.porciones().get(0).base()).isTrue();
		assertThat(respuesta.porciones().get(0).kcal()).isEqualByComparingTo("90.5");
		assertThat(respuesta.porciones().get(0).proteinas()).isEqualByComparingTo("6");
	}

	@Test
	void crearConDosUsuariosGuardaCadaManualConSuPropioCreador() {
		when(alimentoRepository.saveAndFlush(any(Alimento.class))).thenAnswer(i -> i.getArgument(0));

		service.crear(usuarioA, pedido("Queso", null, null));
		service.crear(usuarioB, pedido("Queso", null, null));

		ArgumentCaptor<Alimento> guardados = ArgumentCaptor.forClass(Alimento.class);
		verify(alimentoRepository, org.mockito.Mockito.times(2)).saveAndFlush(guardados.capture());
		assertThat(guardados.getAllValues())
				.extracting(a -> ReflectionTestUtils.getField(a, "creadorId"))
				.containsExactly(usuarioA, usuarioB);
	}

	@Test
	void crearConUnCodigoQueElUsuarioYaCargoResponde400() {
		when(alimentoRepository.saveAndFlush(any(Alimento.class))).thenThrow(violacion("uq_alimento_codigo_manual"));

		assertThatThrownBy(() -> service.crear(usuarioA, pedido("Queso", null, CODIGO)))
				.isInstanceOf(ValidacionException.class)
				.hasMessage("Ya cargaste un alimento con ese código de barras.");
	}

	@Test
	void crearPropagaUnaViolacionDeIntegridadQueNoEsElCodigoManual() {
		when(alimentoRepository.saveAndFlush(any(Alimento.class))).thenThrow(violacion("ck_porcion_gramos"));

		assertThatThrownBy(() -> service.crear(usuarioA, pedido("Queso", null, null)))
				.isInstanceOf(DataIntegrityViolationException.class);
	}
}
