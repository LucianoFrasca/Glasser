package com.glasser.domain.nutricion.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.alumno.entity.Alumno;
import com.glasser.domain.alumno.entity.EstadoAlumno;
import com.glasser.domain.alumno.repository.AlumnoRepository;
import com.glasser.domain.auth.entity.Coach;
import com.glasser.domain.auth.entity.Rol;
import com.glasser.domain.auth.entity.Usuario;
import com.glasser.domain.engagement.entity.TipoEvento;
import com.glasser.domain.engagement.service.EventoActividadService;
import com.glasser.domain.entrenamiento.service.ResultadoDeAlta;
import com.glasser.domain.nutricion.dto.AlimentoConsumidoRequest;
import com.glasser.domain.nutricion.dto.LimitesRegistroComida;
import com.glasser.domain.nutricion.dto.RegistrarComidaRequest;
import com.glasser.domain.nutricion.dto.RegistroComidaResponse;
import com.glasser.domain.nutricion.dto.RegistrosDelDiaResponse;
import com.glasser.domain.nutricion.entity.Alimento;
import com.glasser.domain.nutricion.entity.AlimentoConsumido;
import com.glasser.domain.nutricion.entity.AlimentoPlanificadoComida;
import com.glasser.domain.nutricion.entity.ComidaPlanificada;
import com.glasser.domain.nutricion.entity.DiaPlan;
import com.glasser.domain.nutricion.entity.DiaSemana;
import com.glasser.domain.nutricion.entity.FuenteAlimento;
import com.glasser.domain.nutricion.entity.ModalidadRegistroComida;
import com.glasser.domain.nutricion.entity.PlanAlimentacion;
import com.glasser.domain.nutricion.entity.RegistroComida;
import com.glasser.domain.nutricion.entity.RegistroLibreComida;
import com.glasser.domain.nutricion.entity.VersionPlan;
import com.glasser.domain.nutricion.repository.AlimentoConsumidoRepository;
import com.glasser.domain.nutricion.repository.AlimentoPlanificadoComidaRepository;
import com.glasser.domain.nutricion.repository.AlimentoRepository;
import com.glasser.domain.nutricion.repository.ComidaPlanificadaRepository;
import com.glasser.domain.nutricion.repository.DiaPlanRepository;
import com.glasser.domain.nutricion.repository.RegistroComidaRepository;
import com.glasser.domain.nutricion.repository.RegistroLibreComidaRepository;
import com.glasser.domain.nutricion.repository.VersionPlanRepository;
import com.glasser.shared.error.ComidaYaRegistradaException;
import com.glasser.shared.error.ConflictoDeConcurrenciaException;
import com.glasser.shared.error.ConsentimientoRequeridoException;
import com.glasser.shared.error.LimiteDeRegistrosDeComidaException;
import com.glasser.shared.error.RecursoNoEncontradoException;
import com.glasser.shared.error.ValidacionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RegistroComidaServiceTests {

	/** Viernes 23 de octubre de 2026; el lunes de esa semana es el 19. */
	private final Clock clock = Clock.fixed(Instant.parse("2026-10-23T15:00:00Z"), ZoneOffset.UTC);
	private static final LocalDate LUNES = LocalDate.of(2026, 10, 19);

	@Mock
	private AlumnoRepository alumnoRepository;
	@Mock
	private RegistroComidaRepository registroRepository;
	@Mock
	private AlimentoConsumidoRepository consumidoRepository;
	@Mock
	private RegistroLibreComidaRepository libreRepository;
	@Mock
	private ComidaPlanificadaRepository comidaRepository;
	@Mock
	private AlimentoPlanificadoComidaRepository planificadoRepository;
	@Mock
	private AlimentoRepository alimentoRepository;
	@Mock
	private VersionPlanRepository versionRepository;
	@Mock
	private DiaPlanRepository diaRepository;
	@Mock
	private EventoActividadService eventoService;

	private RegistroComidaService service;
	private Alumno alumno;
	private Alimento pollo;
	private Alimento arroz;
	private Alimento manzana;
	private VersionPlan version;
	private DiaPlan dia;
	private ComidaPlanificada almuerzo;
	private AlimentoPlanificadoComida planPollo;
	private AlimentoPlanificadoComida planArroz;

	@BeforeEach
	void setUp() {
		service = new RegistroComidaService(alumnoRepository, registroRepository, consumidoRepository, libreRepository,
				comidaRepository, planificadoRepository, alimentoRepository, versionRepository, diaRepository, eventoService, clock);
		Usuario usuario = new Usuario("juan@ejemplo.com", "hash", Rol.ALUMNO, "Juan", clock.instant());
		ReflectionTestUtils.setField(usuario, "id", UUID.randomUUID());
		Usuario usuarioCoach = new Usuario("coach@ejemplo.com", "hash", Rol.COACH, "Lucía", clock.instant());
		ReflectionTestUtils.setField(usuarioCoach, "id", UUID.randomUUID());
		alumno = conId(new Alumno(usuario, conId(new Coach(usuarioCoach)), clock.instant()));
		ReflectionTestUtils.setField(alumno, "estado", EstadoAlumno.ACTIVO);
		ReflectionTestUtils.setField(alumno, "consentimientoEn", clock.instant());

		// Por 1 porción: pollo 165 kcal / 31 P / 0 C / 3,6 G; arroz 130 / 2,7 / 28 / 0,3; manzana 52 / 0,3 / 14 / 0,2.
		pollo = alimento("Pechuga de pollo", "165", "31", "0", "3.6");
		arroz = alimento("Arroz blanco cocido", "130", "2.7", "28", "0.3");
		manzana = alimento("Manzana", "52", "0.3", "14", "0.2");

		PlanAlimentacion plan = conId(new PlanAlimentacion(alumno, clock.instant()));
		version = conId(new VersionPlan(plan, 2, Instant.parse("2026-10-01T10:00:00Z")));
		// Totales del lunes: 2 pollo + 1 arroz y una merienda que el test no usa.
		dia = conId(new DiaPlan(version, DiaSemana.LUNES, new BigDecimal("1800.00"), new BigDecimal("120.00"),
				new BigDecimal("200.00"), new BigDecimal("60.00")));
		almuerzo = conId(new ComidaPlanificada(dia, "Almuerzo", 1));
		planPollo = conId(new AlimentoPlanificadoComida(almuerzo, pollo, pollo.getPorciones().get(0),
				new BigDecimal("2.00"), 0));
		planArroz = conId(new AlimentoPlanificadoComida(almuerzo, arroz, arroz.getPorciones().get(0),
				new BigDecimal("1.00"), 1));

		when(alumnoRepository.findById(alumno.getId())).thenReturn(Optional.of(alumno));
		lenient().when(alumnoRepository.buscarParaRegistrar(alumno.getId())).thenReturn(Optional.of(alumno));
		when(comidaRepository.findDelAlumno(almuerzo.getId(), alumno.getId())).thenReturn(Optional.of(almuerzo));
		when(planificadoRepository.findDeLasComidas(anyCollection())).thenReturn(List.of(planPollo, planArroz));
		when(alimentoRepository.findVisiblesConPorcionesByIdIn(anyCollection(), eq(usuarioId())))
				.thenAnswer(inv -> disponibles(inv.getArgument(0), pollo, arroz, manzana));
		when(consumidoRepository.findDeLosRegistros(anyCollection())).thenReturn(List.of());
		when(libreRepository.findByRegistroIdIn(anyCollection())).thenReturn(List.of());
		when(registroRepository.insertarSiNoExiste(any(), any(), any(), any(), anyString(), any())).thenReturn(1);
	}

	// ---- helpers ----

	private static <T> T conId(T entidad) {
		ReflectionTestUtils.setField(entidad, "id", UUID.randomUUID());
		return entidad;
	}

	private UUID usuarioId() {
		return alumno.getUsuario().getId();
	}

	private Alimento alimento(String nombre, String kcal, String proteinas, String carbohidratos, String grasas) {
		Alimento alimento = new Alimento(nombre, null, null, FuenteAlimento.CURADURIA, null, clock.instant());
		alimento.agregarPorcionBase("1 porción", new BigDecimal("100"), new BigDecimal(kcal), new BigDecimal(proteinas),
				new BigDecimal(carbohidratos), new BigDecimal(grasas));
		conId(alimento);
		alimento.getPorciones().forEach(RegistroComidaServiceTests::conId);
		return alimento;
	}

	private static List<Alimento> disponibles(Collection<UUID> ids, Alimento... conocidos) {
		return Arrays.stream(conocidos).filter(a -> ids.contains(a.getId())).toList();
	}

	private static AlimentoConsumidoRequest item(Alimento alimento, String cantidad) {
		return new AlimentoConsumidoRequest(alimento.getId(), alimento.getPorciones().get(0).getId(),
				new BigDecimal(cantidad));
	}

	private RegistrarComidaRequest request(ModalidadRegistroComida modalidad, List<AlimentoConsumidoRequest> alimentos,
			String descripcion) {
		return new RegistrarComidaRequest(UUID.randomUUID(), almuerzo.getId(), LUNES, modalidad, alimentos, descripcion);
	}

	private RegistrarComidaRequest planCompleto() {
		return request(ModalidadRegistroComida.PLAN_COMPLETO, null, null);
	}

	/** Un registro ya guardado, como lo devuelve el repositorio. */
	private RegistroComida registroGuardado(UUID id, ModalidadRegistroComida modalidad) {
		RegistroComida registro = BeanUtils.instantiateClass(RegistroComida.class);
		ReflectionTestUtils.setField(registro, "id", id);
		ReflectionTestUtils.setField(registro, "alumno", alumno);
		ReflectionTestUtils.setField(registro, "comida", almuerzo);
		ReflectionTestUtils.setField(registro, "fecha", LUNES);
		ReflectionTestUtils.setField(registro, "modalidad", modalidad);
		ReflectionTestUtils.setField(registro, "creadoEn", clock.instant());
		return registro;
	}

	/** El primer findByIdAndAlumnoId no encuentra nada (alta nueva) y el segundo, tras el INSERT, sí. */
	private RegistroComida altaNueva(RegistrarComidaRequest request) {
		RegistroComida registro = registroGuardado(request.id(), request.modalidad());
		when(registroRepository.findByIdAndAlumnoId(request.id(), alumno.getId()))
				.thenReturn(Optional.empty(), Optional.of(registro));
		return registro;
	}

	private ResultadoDeAlta<RegistroComidaResponse> registrar(RegistrarComidaRequest request) {
		return service.registrar(alumno.getId(), usuarioId(), request);
	}

	// ---- PLAN_COMPLETO ----

	@Test
	void comiLoAsignadoConUnPedidoMinimoCreaElRegistroYLoConsumidoEsLoPlanificado() {
		RegistrarComidaRequest request = planCompleto();
		altaNueva(request);

		ResultadoDeAlta<RegistroComidaResponse> resultado = registrar(request);

		assertThat(resultado.creado()).isTrue();
		RegistroComidaResponse r = resultado.recurso();
		assertThat(r.modalidad()).isEqualTo(ModalidadRegistroComida.PLAN_COMPLETO);
		assertThat(r.nombreComida()).isEqualTo("Almuerzo");
		// 2 x pollo (165 / 31 / 0 / 3,6) + 1 x arroz (130 / 2,7 / 28 / 0,3)
		assertThat(r.asignado().kcal()).isEqualByComparingTo("460.00");
		assertThat(r.asignado().proteinas()).isEqualByComparingTo("64.70");
		assertThat(r.asignado().carbohidratos()).isEqualByComparingTo("28.00");
		assertThat(r.asignado().grasas()).isEqualByComparingTo("7.50");
		assertThat(r.consumido()).isEqualTo(r.asignado());
		assertThat(r.alimentos()).hasSize(2);
		verify(registroRepository).insertarSiNoExiste(eq(request.id()), eq(alumno.getId()), eq(almuerzo.getId()),
				eq(LUNES), eq("PLAN_COMPLETO"), any());
		verify(consumidoRepository, never()).saveAll(anyCollection());
		verify(libreRepository, never()).save(any());
		verify(eventoService, times(1)).registrarEnFecha(alumno.getId(), TipoEvento.COMIDA_REGISTRADA, request.id(), LUNES);
	}

	@Test
	void conUnIdYaRegistradoPorElAlumnoDevuelveElExistenteSinCrearOtroNiTocarNada() {
		RegistrarComidaRequest request = planCompleto();
		RegistroComida existente = registroGuardado(request.id(), ModalidadRegistroComida.PLAN_COMPLETO);
		when(registroRepository.findByIdAndAlumnoId(request.id(), alumno.getId())).thenReturn(Optional.of(existente));

		ResultadoDeAlta<RegistroComidaResponse> resultado = registrar(request);

		assertThat(resultado.creado()).isFalse();
		assertThat(resultado.recurso().id()).isEqualTo(request.id());
		verify(registroRepository, never()).insertarSiNoExiste(any(), any(), any(), any(), anyString(), any());
		verify(consumidoRepository, never()).saveAll(anyCollection());
		verifyNoInteractions(eventoService);
	}

	// ---- aislamiento ----

	@Test
	void unaComidaQueNoEsDelPlanDelAlumnoResponde404YNoInserta() {
		UUID comidaAjena = UUID.randomUUID();
		RegistrarComidaRequest request = new RegistrarComidaRequest(UUID.randomUUID(), comidaAjena, LUNES,
				ModalidadRegistroComida.PLAN_COMPLETO, null, null);
		when(registroRepository.findByIdAndAlumnoId(request.id(), alumno.getId())).thenReturn(Optional.empty());
		when(comidaRepository.findDelAlumno(comidaAjena, alumno.getId())).thenReturn(Optional.empty());

		assertThatThrownBy(() -> registrar(request)).isInstanceOf(RecursoNoEncontradoException.class);

		verify(registroRepository, never()).insertarSiNoExiste(any(), any(), any(), any(), anyString(), any());
	}

	@Test
	void unIdQueYaUsoOtroAlumnoResponde404ComoSiNoExistiera() {
		RegistrarComidaRequest request = planCompleto();
		// Para este alumno no existe, pero el INSERT choca con la PK de otro alumno y no inserta nada.
		when(registroRepository.findByIdAndAlumnoId(request.id(), alumno.getId())).thenReturn(Optional.empty());
		when(registroRepository.insertarSiNoExiste(any(), any(), any(), any(), anyString(), any())).thenReturn(0);
		when(registroRepository.existsByAlumnoIdAndComidaIdAndFecha(alumno.getId(), almuerzo.getId(), LUNES))
				.thenReturn(false);

		assertThatThrownBy(() -> registrar(request)).isInstanceOf(RecursoNoEncontradoException.class);
	}

	@Test
	void unAlumnoDadoDeBajaResponde404() {
		ReflectionTestUtils.setField(alumno, "estado", EstadoAlumno.BAJA);

		assertThatThrownBy(() -> registrar(planCompleto())).isInstanceOf(RecursoNoEncontradoException.class);
		assertThatThrownBy(() -> service.delDia(alumno.getId(), LUNES)).isInstanceOf(RecursoNoEncontradoException.class);
	}

	@Test
	void sinConsentimientoNoSeRegistraLaComidaYNoSeEscribeNada() {
		ReflectionTestUtils.setField(alumno, "consentimientoEn", null);

		assertThatThrownBy(() -> registrar(planCompleto())).isInstanceOf(ConsentimientoRequeridoException.class);

		verify(registroRepository, never()).insertarSiNoExiste(any(), any(), any(), any(), any(), any());
		verifyNoInteractions(eventoService);
	}

	@Test
	void conConsentimientoElAlumnoRegistraSuComida() {
		RegistrarComidaRequest request = planCompleto();
		altaNueva(request);

		assertThat(registrar(request).creado()).isTrue();
	}

	@Test
	void unAlumnoInexistenteResponde404() {
		UUID otro = UUID.randomUUID();

		assertThatThrownBy(() -> service.registrar(otro, otro, planCompleto()))
				.isInstanceOf(RecursoNoEncontradoException.class);
		assertThatThrownBy(() -> service.delDia(otro, LUNES)).isInstanceOf(RecursoNoEncontradoException.class);
	}

	// ---- duplicados ----

	@Test
	void noSeRegistraDosVecesLaMismaComidaEnLaMismaFechaConOtroId() {
		RegistrarComidaRequest request = planCompleto();
		when(registroRepository.findByIdAndAlumnoId(request.id(), alumno.getId())).thenReturn(Optional.empty());
		when(registroRepository.existsByAlumnoIdAndComidaIdAndFecha(alumno.getId(), almuerzo.getId(), LUNES))
				.thenReturn(true);

		assertThatThrownBy(() -> registrar(request)).isInstanceOf(ComidaYaRegistradaException.class);

		verify(registroRepository, never()).insertarSiNoExiste(any(), any(), any(), any(), anyString(), any());
	}

	@Test
	void siElInsertNoCreaNadaPorLaCarreraConOtroIdDeLaMismaComidaResponde409() {
		RegistrarComidaRequest request = planCompleto();
		when(registroRepository.findByIdAndAlumnoId(request.id(), alumno.getId())).thenReturn(Optional.empty());
		when(registroRepository.existsByAlumnoIdAndComidaIdAndFecha(alumno.getId(), almuerzo.getId(), LUNES))
				.thenReturn(false, true);
		when(registroRepository.insertarSiNoExiste(any(), any(), any(), any(), anyString(), any())).thenReturn(0);

		assertThatThrownBy(() -> registrar(request)).isInstanceOf(ComidaYaRegistradaException.class);
	}

	@Test
	void dosPedidosConElMismoIdQueSeCruzanDevuelvenElRegistroDelGanadorSinCrearOtro() {
		RegistrarComidaRequest request = planCompleto();
		RegistroComida ganador = registroGuardado(request.id(), ModalidadRegistroComida.PLAN_COMPLETO);
		when(registroRepository.findByIdAndAlumnoId(request.id(), alumno.getId()))
				.thenReturn(Optional.empty(), Optional.of(ganador));
		when(registroRepository.insertarSiNoExiste(any(), any(), any(), any(), anyString(), any())).thenReturn(0);

		ResultadoDeAlta<RegistroComidaResponse> resultado = registrar(request);

		assertThat(resultado.creado()).isFalse();
		assertThat(resultado.recurso().id()).isEqualTo(request.id());
		verifyNoInteractions(eventoService);
	}

	@Test
	void unaFechaConElMaximoDeRegistrosRechazaElSiguiente() {
		RegistrarComidaRequest request = planCompleto();
		when(registroRepository.findByIdAndAlumnoId(request.id(), alumno.getId())).thenReturn(Optional.empty());
		when(registroRepository.countByAlumnoIdAndFecha(alumno.getId(), LUNES))
				.thenReturn((long) LimitesRegistroComida.REGISTROS_POR_FECHA_MAX);

		assertThatThrownBy(() -> registrar(request)).isInstanceOf(LimiteDeRegistrosDeComidaException.class);

		verify(registroRepository, never()).insertarSiNoExiste(any(), any(), any(), any(), anyString(), any());
	}

	// ---- LIBRE ----

	@Test
	void unaComidaLibreCuentaComoRegistradaPeroSusMacrosSonNullYNoCero() {
		RegistrarComidaRequest request = request(ModalidadRegistroComida.LIBRE, null, "  Pizza con amigos  ");
		RegistroComida registro = altaNueva(request);
		RegistroLibreComida libre = new RegistroLibreComida(registro, "Pizza con amigos");
		when(libreRepository.findByRegistroIdIn(anyCollection())).thenReturn(List.of(libre));

		RegistroComidaResponse r = registrar(request).recurso();

		assertThat(r.consumido()).isNull();
		assertThat(r.alimentos()).isEmpty();
		assertThat(r.descripcion()).isEqualTo("Pizza con amigos");
		assertThat(r.asignado()).isNotNull();
		ArgumentCaptor<RegistroLibreComida> captor = ArgumentCaptor.forClass(RegistroLibreComida.class);
		verify(libreRepository).save(captor.capture());
		assertThat(captor.getValue().getDescripcion()).isEqualTo("Pizza con amigos");
		verify(consumidoRepository, never()).saveAll(anyCollection());
	}

	@Test
	void unaComidaLibreSinDescripcionOConAlimentosSeRechaza() {
		assertThatThrownBy(() -> registrar(request(ModalidadRegistroComida.LIBRE, null, "   ")))
				.isInstanceOf(ValidacionException.class);
		assertThatThrownBy(() -> registrar(request(ModalidadRegistroComida.LIBRE, List.of(item(pollo, "1")), "Algo")))
				.isInstanceOf(ValidacionException.class);
	}

	// ---- EDITADO ----

	@Test
	void unaComidaEditadaCalculaLosMacrosConLaCantidadConsumidaPorLosMacrosDeLaPorcion() {
		RegistrarComidaRequest request = request(ModalidadRegistroComida.EDITADO,
				List.of(item(pollo, "1.5"), item(arroz, "1")), null);
		RegistroComida registro = altaNueva(request);
		when(consumidoRepository.findDeLosRegistros(anyCollection())).thenReturn(List.of(
				new AlimentoConsumido(registro, pollo, pollo.getPorciones().get(0), new BigDecimal("1.50"), 0),
				new AlimentoConsumido(registro, arroz, arroz.getPorciones().get(0), new BigDecimal("1.00"), 1)));

		RegistroComidaResponse r = registrar(request).recurso();

		// 1,5 x pollo (165 / 31 / 0 / 3,6) + 1 x arroz (130 / 2,7 / 28 / 0,3)
		assertThat(r.consumido().kcal()).isEqualByComparingTo("377.50");
		assertThat(r.consumido().proteinas()).isEqualByComparingTo("49.20");
		assertThat(r.consumido().carbohidratos()).isEqualByComparingTo("28.00");
		assertThat(r.consumido().grasas()).isEqualByComparingTo("5.70");
		assertThat(r.asignado().kcal()).isEqualByComparingTo("460.00");
		ArgumentCaptor<Iterable<AlimentoConsumido>> filas = ArgumentCaptor.forClass(Iterable.class);
		verify(consumidoRepository).saveAll(filas.capture());
		assertThat(filas.getValue()).hasSize(2);
	}

	@Test
	void unaComidaEditadaPuedeOmitirUnAlimentoDelPlan() {
		RegistrarComidaRequest request = request(ModalidadRegistroComida.EDITADO, List.of(item(pollo, "2")), null);
		altaNueva(request);

		assertThat(registrar(request).creado()).isTrue();
	}

	@Test
	void unaComidaEditadaIgualAlPlanSeRechazaPorqueEsComiLoAsignado() {
		RegistrarComidaRequest request = request(ModalidadRegistroComida.EDITADO,
				List.of(item(pollo, "2"), item(arroz, "1")), null);

		assertThatThrownBy(() -> registrar(request)).isInstanceOf(ValidacionException.class)
				.hasMessageContaining("lo asignado");
	}

	@Test
	void unaComidaEditadaConUnAlimentoQueNoEstaEnElPlanSeRechazaPorqueEsReemplazada() {
		RegistrarComidaRequest request = request(ModalidadRegistroComida.EDITADO,
				List.of(item(pollo, "1"), item(manzana, "1")), null);

		assertThatThrownBy(() -> registrar(request)).isInstanceOf(ValidacionException.class)
				.hasMessageContaining("reemplazada");
	}

	// ---- REEMPLAZADO ----

	@Test
	void unaComidaReemplazadaGuardaLosAlimentosQueElAlumnoComioEnOrden() {
		RegistrarComidaRequest request = request(ModalidadRegistroComida.REEMPLAZADO,
				List.of(item(manzana, "2"), item(arroz, "1")), null);
		RegistroComida registro = altaNueva(request);
		when(consumidoRepository.findDeLosRegistros(anyCollection())).thenReturn(List.of(
				new AlimentoConsumido(registro, manzana, manzana.getPorciones().get(0), new BigDecimal("2.00"), 0),
				new AlimentoConsumido(registro, arroz, arroz.getPorciones().get(0), new BigDecimal("1.00"), 1)));

		RegistroComidaResponse r = registrar(request).recurso();

		// 2 x manzana (52 / 0,3 / 14 / 0,2) + 1 x arroz
		assertThat(r.consumido().kcal()).isEqualByComparingTo("234.00");
		assertThat(r.alimentos()).extracting(a -> a.nombre()).containsExactly("Manzana", "Arroz blanco cocido");
		ArgumentCaptor<Iterable<AlimentoConsumido>> filas = ArgumentCaptor.forClass(Iterable.class);
		verify(consumidoRepository).saveAll(filas.capture());
		List<AlimentoConsumido> guardadas = new ArrayList<>();
		filas.getValue().forEach(guardadas::add);
		assertThat(guardadas).extracting(AlimentoConsumido::getOrden).containsExactly(0, 1);
	}

	@Test
	void unaComidaReemplazadaConSoloAlimentosDelPlanSeRechaza() {
		RegistrarComidaRequest request = request(ModalidadRegistroComida.REEMPLAZADO, List.of(item(pollo, "1")), null);

		assertThatThrownBy(() -> registrar(request)).isInstanceOf(ValidacionException.class);
	}

	@Test
	void unAlimentoNoDisponibleParaElAlumnoSeRechaza() {
		Alimento ajeno = alimento("Manual de otro", "100", "1", "1", "1");
		RegistrarComidaRequest request = request(ModalidadRegistroComida.REEMPLAZADO, List.of(item(ajeno, "1")), null);

		assertThatThrownBy(() -> registrar(request)).isInstanceOf(ValidacionException.class)
				.hasMessageContaining("no existe o no está disponible");
	}


	@Test
	void unAlimentoManualDelCoachAsignadoEnElPlanSePuedeEditarAunqueNoSeaVisibleParaElAlumno() {
		Alimento delCoach = alimento("Manual del coach", "80", "4", "10", "2");
		AlimentoPlanificadoComida planManual = conId(new AlimentoPlanificadoComida(almuerzo, delCoach,
				delCoach.getPorciones().get(0), new BigDecimal("2.00"), 2));
		when(planificadoRepository.findDeLasComidas(anyCollection()))
				.thenReturn(List.of(planPollo, planArroz, planManual));
		RegistrarComidaRequest request = request(ModalidadRegistroComida.EDITADO,
				List.of(item(pollo, "2"), item(arroz, "1"), item(delCoach, "1")), null);
		altaNueva(request);

		assertThat(registrar(request).creado()).isTrue();
		verify(consumidoRepository).saveAll(anyIterable());
	}

	@Test
	void unAlimentoManualAjenoQueNoEstaEnLaComidaDelPlanSigueSiendoNoDisponible() {
		Alimento delCoach = alimento("Manual del coach", "80", "4", "10", "2");
		AlimentoPlanificadoComida planManual = conId(new AlimentoPlanificadoComida(almuerzo, delCoach,
				delCoach.getPorciones().get(0), new BigDecimal("2.00"), 2));
		Alimento otroManual = alimento("Manual de otro", "80", "4", "10", "2");
		when(planificadoRepository.findDeLasComidas(anyCollection()))
				.thenReturn(List.of(planPollo, planArroz, planManual));
		RegistrarComidaRequest request = request(ModalidadRegistroComida.REEMPLAZADO,
				List.of(item(delCoach, "1"), item(otroManual, "1")), null);

		assertThatThrownBy(() -> registrar(request)).isInstanceOf(ValidacionException.class)
				.hasMessageContaining("no existe o no está disponible");
	}
	@Test
	void unaPorcionQueNoEsDelAlimentoSeRechaza() {
		AlimentoConsumidoRequest conPorcionAjena = new AlimentoConsumidoRequest(manzana.getId(),
				arroz.getPorciones().get(0).getId(), BigDecimal.ONE);
		RegistrarComidaRequest request = request(ModalidadRegistroComida.REEMPLAZADO, List.of(conPorcionAjena), null);

		assertThatThrownBy(() -> registrar(request)).isInstanceOf(ValidacionException.class)
				.hasMessageContaining("porciones");
	}

	// ---- validaciones ----

	@Test
	void laDescripcionOLosAlimentosEnPlanCompletoSeRechazan() {
		assertThatThrownBy(() -> registrar(request(ModalidadRegistroComida.PLAN_COMPLETO, List.of(item(pollo, "1")), null)))
				.isInstanceOf(ValidacionException.class);
		assertThatThrownBy(() -> registrar(request(ModalidadRegistroComida.PLAN_COMPLETO, null, "Algo")))
				.isInstanceOf(ValidacionException.class);
	}

	@Test
	void losAlimentosRepetidosOConCantidadInvalidaSeRechazan() {
		assertThatThrownBy(() -> registrar(request(ModalidadRegistroComida.REEMPLAZADO,
				List.of(item(manzana, "1"), item(manzana, "2")), null))).isInstanceOf(ValidacionException.class);
		assertThatThrownBy(() -> registrar(request(ModalidadRegistroComida.REEMPLAZADO, List.of(item(manzana, "0")), null)))
				.isInstanceOf(ValidacionException.class);
		assertThatThrownBy(() -> registrar(request(ModalidadRegistroComida.REEMPLAZADO, List.of(item(manzana, "1.234")),
				null))).isInstanceOf(ValidacionException.class);
		assertThatThrownBy(() -> registrar(request(ModalidadRegistroComida.REEMPLAZADO, List.of(), null)))
				.isInstanceOf(ValidacionException.class);
	}

	@Test
	void laFechaNoPuedeSerFuturaNiAnteriorA2020NiDeOtroDiaDeLaSemana() {
		RegistrarComidaRequest futura = new RegistrarComidaRequest(UUID.randomUUID(), almuerzo.getId(),
				LocalDate.of(2026, 10, 26), ModalidadRegistroComida.PLAN_COMPLETO, null, null);
		RegistrarComidaRequest vieja = new RegistrarComidaRequest(UUID.randomUUID(), almuerzo.getId(),
				LocalDate.of(2019, 12, 30), ModalidadRegistroComida.PLAN_COMPLETO, null, null);
		RegistrarComidaRequest martes = new RegistrarComidaRequest(UUID.randomUUID(), almuerzo.getId(),
				LUNES.plusDays(1), ModalidadRegistroComida.PLAN_COMPLETO, null, null);

		assertThatThrownBy(() -> registrar(futura)).isInstanceOf(ValidacionException.class)
				.hasMessageContaining("futuro");
		assertThatThrownBy(() -> registrar(vieja)).isInstanceOf(ValidacionException.class)
				.hasMessageContaining("2020");
		assertThatThrownBy(() -> registrar(martes)).isInstanceOf(ValidacionException.class)
				.hasMessageContaining("día de la semana");
	}

	@Test
	void noSePuedeRegistrarUnaComidaDeHaceMasDeNoventaDias() {
		// 91 días antes del 2026-10-23 del reloj: el lunes 2026-07-20.
		RegistrarComidaRequest antigua = new RegistrarComidaRequest(UUID.randomUUID(), almuerzo.getId(),
				LocalDate.of(2026, 7, 20), ModalidadRegistroComida.PLAN_COMPLETO, null, null);

		assertThatThrownBy(() -> registrar(antigua)).isInstanceOf(ValidacionException.class)
				.hasMessageContaining("90 días");

		verify(registroRepository, never()).insertarSiNoExiste(any(), any(), any(), any(), anyString(), any());
	}

	@Test
	void unLockVencidoDelAlumnoResponde409() {
		when(alumnoRepository.buscarParaRegistrar(alumno.getId()))
				.thenThrow(new PessimisticLockingFailureException("lock"));

		assertThatThrownBy(() -> registrar(planCompleto())).isInstanceOf(ConflictoDeConcurrenciaException.class);
	}

	@Test
	void faltandoCamposObligatoriosSeRechaza() {
		assertThatThrownBy(() -> registrar(new RegistrarComidaRequest(null, almuerzo.getId(), LUNES,
				ModalidadRegistroComida.PLAN_COMPLETO, null, null))).isInstanceOf(ValidacionException.class);
		assertThatThrownBy(() -> registrar(null)).isInstanceOf(ValidacionException.class);
	}

	// ---- consulta del día y comparativo ----

	@Test
	void elComparativoDelDiaSumaLoConsumidoNoCuentaLasLibresYMuestraLoAsignadoPorElPlan() {
		RegistroComida completo = registroGuardado(UUID.randomUUID(), ModalidadRegistroComida.PLAN_COMPLETO);
		ComidaPlanificada cena = conId(new ComidaPlanificada(dia, "Cena", 2));
		RegistroComida libre = registroGuardado(UUID.randomUUID(), ModalidadRegistroComida.LIBRE);
		ReflectionTestUtils.setField(libre, "comida", cena);
		when(registroRepository.findDelDia(alumno.getId(), LUNES)).thenReturn(List.of(completo, libre));
		when(libreRepository.findByRegistroIdIn(anyCollection()))
				.thenReturn(List.of(new RegistroLibreComida(libre, "Milanesa")));

		RegistrosDelDiaResponse r = service.delDia(alumno.getId(), LUNES);

		assertThat(r.registros()).hasSize(2);
		assertThat(r.registros().get(1).consumido()).isNull();
		assertThat(r.comparativo().consumido().kcal()).isEqualByComparingTo("460.00");
		assertThat(r.comparativo().asignado().kcal()).isEqualByComparingTo("1800.00");
		assertThat(r.comparativo().asignado().proteinas()).isEqualByComparingTo("120.00");
		assertThat(r.comparativo().asignado().carbohidratos()).isEqualByComparingTo("200.00");
		assertThat(r.comparativo().asignado().grasas()).isEqualByComparingTo("60.00");
	}

	@Test
	void sinRegistrosElDiaVieneVacioConConsumidoEnCeroYLoAsignadoDeLaVersionQueRegiaEnEsaFecha() {
		when(registroRepository.findDelDia(alumno.getId(), LUNES)).thenReturn(List.of());
		when(versionRepository.findFirstByPlanAlumnoIdAndFechaInicioLessThanOrderByNumeroDesc(alumno.getId(),
				Instant.parse("2026-10-20T00:00:00Z"))).thenReturn(Optional.of(version));
		when(diaRepository.findByVersionIdAndDiaSemana(version.getId(), DiaSemana.LUNES)).thenReturn(Optional.of(dia));

		RegistrosDelDiaResponse r = service.delDia(alumno.getId(), LUNES);

		assertThat(r.registros()).isEmpty();
		assertThat(r.comparativo().consumido().kcal()).isEqualByComparingTo("0");
		assertThat(r.comparativo().asignado().kcal()).isEqualByComparingTo("1800.00");
	}

	@Test
	void sinPlanParaEsaFechaLoAsignadoEsNull() {
		when(registroRepository.findDelDia(alumno.getId(), LUNES)).thenReturn(List.of());
		when(versionRepository.findFirstByPlanAlumnoIdAndFechaInicioLessThanOrderByNumeroDesc(any(), any()))
				.thenReturn(Optional.empty());

		RegistrosDelDiaResponse r = service.delDia(alumno.getId(), LUNES);

		assertThat(r.comparativo().asignado()).isNull();
	}

	@Test
	void consultarSinFechaOConFechaFuturaSeRechaza() {
		assertThatThrownBy(() -> service.delDia(alumno.getId(), null)).isInstanceOf(ValidacionException.class);
		assertThatThrownBy(() -> service.delDia(alumno.getId(), LocalDate.of(2026, 12, 1)))
				.isInstanceOf(ValidacionException.class);
	}
}
