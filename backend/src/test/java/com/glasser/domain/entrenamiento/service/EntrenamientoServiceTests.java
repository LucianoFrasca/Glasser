package com.glasser.domain.entrenamiento.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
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
import com.glasser.domain.ejercicio.entity.Ejercicio;
import com.glasser.domain.ejercicio.repository.EjercicioRepository;
import com.glasser.domain.engagement.entity.TipoEvento;
import com.glasser.domain.engagement.service.EventoActividadService;
import com.glasser.domain.entrenamiento.dto.EntrenamientoResponse;
import com.glasser.domain.entrenamiento.dto.EntrenamientosPaginaResponse;
import com.glasser.domain.entrenamiento.dto.FinalizarEntrenamientoRequest;
import com.glasser.domain.entrenamiento.dto.IniciarEntrenamientoRequest;
import com.glasser.domain.entrenamiento.dto.LimitesEntrenamiento;
import com.glasser.domain.entrenamiento.dto.RegistrarSerieRequest;
import com.glasser.domain.entrenamiento.dto.SerieResponse;
import com.glasser.domain.entrenamiento.entity.EntrenamientoRealizado;
import com.glasser.domain.entrenamiento.entity.EstadoEntrenamiento;
import com.glasser.domain.entrenamiento.entity.SerieRealizada;
import com.glasser.domain.entrenamiento.repository.EntrenamientoRepository;
import com.glasser.domain.entrenamiento.repository.SerieRealizadaRepository;
import com.glasser.domain.rutina.entity.DiaRutina;
import com.glasser.domain.rutina.entity.EjercicioRutina;
import com.glasser.domain.rutina.entity.Rutina;
import com.glasser.domain.rutina.entity.VersionRutina;
import com.glasser.domain.rutina.repository.DiaRutinaRepository;
import com.glasser.domain.rutina.repository.EjercicioRutinaRepository;
import com.glasser.shared.error.ConflictoDeConcurrenciaException;
import com.glasser.shared.error.ConsentimientoRequeridoException;
import com.glasser.shared.error.EntrenamientoFinalizadoException;
import com.glasser.shared.error.LimiteDeEntrenamientosException;
import com.glasser.shared.error.OrdenDeSerieRepetidoException;
import com.glasser.shared.error.RecursoNoEncontradoException;
import com.glasser.shared.error.ValidacionException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EntrenamientoServiceTests {

	@Mock
	private AlumnoRepository alumnoRepository;
	@Mock
	private EntrenamientoRepository entrenamientoRepository;
	@Mock
	private SerieRealizadaRepository serieRepository;
	@Mock
	private DiaRutinaRepository diaRutinaRepository;
	@Mock
	private EjercicioRutinaRepository ejercicioRutinaRepository;
	@Mock
	private EjercicioRepository ejercicioRepository;
	@Mock
	private EventoActividadService eventoService;

	private final Clock clock = Clock.fixed(Instant.parse("2026-10-21T15:00:00Z"), ZoneOffset.UTC);

	private EntrenamientoService service;
	private Alumno alumno;
	private Alumno otroAlumno;
	private VersionRutina version;
	private DiaRutina dia;
	private Ejercicio pressBanca;
	private Ejercicio sentadilla;
	private EjercicioRutina planificado;

	@BeforeEach
	void setUp() {
		service = new EntrenamientoService(alumnoRepository, entrenamientoRepository, serieRepository,
				diaRutinaRepository, ejercicioRutinaRepository, ejercicioRepository, eventoService, clock);
		Coach coach = coach();
		alumno = alumno(coach, EstadoAlumno.ACTIVO);
		otroAlumno = alumno(coach, EstadoAlumno.ACTIVO);
		Rutina rutina = conId(new Rutina(alumno, Instant.parse("2026-10-01T10:00:00Z")));
		version = conId(new VersionRutina(rutina, 2, Instant.parse("2026-10-10T10:00:00Z")));
		dia = conId(new DiaRutina(version, "Día 1", 0));
		pressBanca = conId(BeanUtils.instantiateClass(Ejercicio.class));
		sentadilla = conId(BeanUtils.instantiateClass(Ejercicio.class));
		planificado = conId(new EjercicioRutina(dia, pressBanca, 0, 4, 8, 12, 90, null, true, null));
		when(alumnoRepository.findById(alumno.getId())).thenReturn(Optional.of(alumno));
		when(alumnoRepository.findById(otroAlumno.getId())).thenReturn(Optional.of(otroAlumno));
		when(ejercicioRepository.findById(pressBanca.getId())).thenReturn(Optional.of(pressBanca));
		when(ejercicioRepository.findById(sentadilla.getId())).thenReturn(Optional.of(sentadilla));
		when(diaRutinaRepository.findByIdAndVersionRutinaAlumnoId(dia.getId(), alumno.getId()))
				.thenReturn(Optional.of(dia));
		when(ejercicioRutinaRepository.findByIdAndDiaId(planificado.getId(), dia.getId()))
				.thenReturn(Optional.of(planificado));
		when(entrenamientoRepository.saveAndFlush(any(EntrenamientoRealizado.class)))
				.thenAnswer(inv -> inv.getArgument(0));
		when(serieRepository.saveAndFlush(any(SerieRealizada.class))).thenAnswer(inv -> inv.getArgument(0));
		when(serieRepository.findByEntrenamientoIdOrderByOrden(any())).thenReturn(List.of());
	}

	// ---- helpers ----

	private static <T> T conId(T entidad) {
		ReflectionTestUtils.setField(entidad, "id", UUID.randomUUID());
		return entidad;
	}

	private Coach coach() {
		Usuario usuario = new Usuario("coach@ejemplo.com", "hash", Rol.COACH, "Lucía", clock.instant());
		ReflectionTestUtils.setField(usuario, "id", UUID.randomUUID());
		return conId(new Coach(usuario));
	}

	private Alumno alumno(Coach duenio, EstadoAlumno estado) {
		Usuario usuario = new Usuario("juan@ejemplo.com", "hash", Rol.ALUMNO, "Juan", clock.instant());
		ReflectionTestUtils.setField(usuario, "id", UUID.randomUUID());
		Alumno nuevo = conId(new Alumno(usuario, duenio, clock.instant()));
		ReflectionTestUtils.setField(nuevo, "estado", estado);
		ReflectionTestUtils.setField(nuevo, "consentimientoEn", clock.instant());
		return nuevo;
	}

	private EntrenamientoRealizado entrenamiento(Alumno duenio, EstadoEntrenamiento estado, Instant finalizadoEn) {
		EntrenamientoRealizado e = conId(BeanUtils.instantiateClass(EntrenamientoRealizado.class));
		ReflectionTestUtils.setField(e, "alumno", duenio);
		ReflectionTestUtils.setField(e, "version", version);
		ReflectionTestUtils.setField(e, "dia", dia);
		ReflectionTestUtils.setField(e, "estado", estado);
		ReflectionTestUtils.setField(e, "iniciadoEn", Instant.parse("2026-10-21T14:00:00Z"));
		ReflectionTestUtils.setField(e, "finalizadoEn", finalizadoEn);
		return e;
	}

	/** Una sesión EN_CURSO del alumno, lista para recibir series (el lock devuelve la fila). */
	private EntrenamientoRealizado entrenamientoEnCurso() {
		EntrenamientoRealizado e = entrenamiento(alumno, EstadoEntrenamiento.EN_CURSO, null);
		when(entrenamientoRepository.buscarParaEscribir(e.getId(), alumno.getId())).thenReturn(Optional.of(e));
		when(entrenamientoRepository.findByIdAndAlumnoId(e.getId(), alumno.getId())).thenReturn(Optional.of(e));
		return e;
	}

	private SerieRealizada serie(UUID id, EntrenamientoRealizado entrenamiento, int orden) {
		return new SerieRealizada(id, entrenamiento, pressBanca, planificado, orden, new BigDecimal("80.00"), 10, 2,
				Instant.parse("2026-10-21T14:10:00Z"), clock.instant());
	}

	private IniciarEntrenamientoRequest iniciar(UUID id) {
		return new IniciarEntrenamientoRequest(id, dia.getId(), Instant.parse("2026-10-21T14:00:00Z"));
	}

	private RegistrarSerieRequest serieRequest(UUID id, UUID ejercicioId, UUID ejercicioRutinaId, int orden) {
		return new RegistrarSerieRequest(id, ejercicioId, ejercicioRutinaId, orden, new BigDecimal("80.5"), 10, 2,
				Instant.parse("2026-10-21T14:10:00Z"));
	}

	private RegistrarSerieRequest serieRequest(UUID id) {
		return serieRequest(id, pressBanca.getId(), planificado.getId(), 1);
	}

	// ---- iniciar ----

	@Test
	void iniciarCreaLaSesionEnCursoDerivandoLaVersionDelDia() {
		UUID id = UUID.randomUUID();
		EntrenamientoRealizado creado = entrenamiento(alumno, EstadoEntrenamiento.EN_CURSO, null);
		ReflectionTestUtils.setField(creado, "id", id);
		when(entrenamientoRepository.findByIdAndAlumnoId(id, alumno.getId())).thenReturn(Optional.empty(),
				Optional.of(creado));
		when(entrenamientoRepository.insertarSiNoExiste(any(), any(), any(), any(), any(), any())).thenReturn(1);

		ResultadoDeAlta<EntrenamientoResponse> resultado = service.iniciar(alumno.getId(), iniciar(id));

		assertThat(resultado.creado()).isTrue();
		assertThat(resultado.recurso().id()).isEqualTo(id);
		assertThat(resultado.recurso().diaRutinaId()).isEqualTo(dia.getId());
		assertThat(resultado.recurso().versionRutina()).isEqualTo(2);
		assertThat(resultado.recurso().estado()).isEqualTo(EstadoEntrenamiento.EN_CURSO);
		assertThat(resultado.recurso().finalizadoEn()).isNull();
		// La versión sale del día, y el reloj de creación es el del servidor.
		verify(entrenamientoRepository).insertarSiNoExiste(id, alumno.getId(), version.getId(), dia.getId(),
				Instant.parse("2026-10-21T14:00:00Z"), clock.instant());
	}

	@Test
	void iniciarConUnDiaDeUnaVersionYaCerradaSeAceptaYApuntaALaVersionVieja() {
		VersionRutina v1 = conId(new VersionRutina(version.getRutina(), 1, Instant.parse("2026-10-01T10:00:00Z")));
		v1.cerrar(Instant.parse("2026-10-10T10:00:00Z"));
		DiaRutina diaViejo = conId(new DiaRutina(v1, "Día viejo", 0));
		when(diaRutinaRepository.findByIdAndVersionRutinaAlumnoId(diaViejo.getId(), alumno.getId()))
				.thenReturn(Optional.of(diaViejo));
		UUID id = UUID.randomUUID();
		EntrenamientoRealizado creado = entrenamiento(alumno, EstadoEntrenamiento.EN_CURSO, null);
		ReflectionTestUtils.setField(creado, "version", v1);
		ReflectionTestUtils.setField(creado, "dia", diaViejo);
		when(entrenamientoRepository.findByIdAndAlumnoId(id, alumno.getId())).thenReturn(Optional.empty(),
				Optional.of(creado));
		when(entrenamientoRepository.insertarSiNoExiste(any(), any(), any(), any(), any(), any())).thenReturn(1);

		ResultadoDeAlta<EntrenamientoResponse> resultado = service.iniciar(alumno.getId(),
				new IniciarEntrenamientoRequest(id, diaViejo.getId(), Instant.parse("2026-10-20T10:00:00Z")));

		assertThat(resultado.creado()).isTrue();
		assertThat(resultado.recurso().versionRutina()).isEqualTo(1);
		verify(entrenamientoRepository).insertarSiNoExiste(eq(id), eq(alumno.getId()), eq(v1.getId()),
				eq(diaViejo.getId()), any(), any());
	}

	@Test
	void iniciarConUnIdQueYaExisteDelMismoAlumnoDevuelveElExistenteSinCrearNiModificarNada() {
		EntrenamientoRealizado existente = entrenamiento(alumno, EstadoEntrenamiento.FINALIZADO,
				Instant.parse("2026-10-21T14:50:00Z"));
		when(entrenamientoRepository.findByIdAndAlumnoId(existente.getId(), alumno.getId()))
				.thenReturn(Optional.of(existente));

		// El resto del body es otro día y otra fecha: se ignora.
		ResultadoDeAlta<EntrenamientoResponse> resultado = service.iniciar(alumno.getId(),
				new IniciarEntrenamientoRequest(existente.getId(), UUID.randomUUID(), Instant.parse("2026-10-21T14:30:00Z")));

		assertThat(resultado.creado()).isFalse();
		assertThat(resultado.recurso().id()).isEqualTo(existente.getId());
		assertThat(resultado.recurso().estado()).isEqualTo(EstadoEntrenamiento.FINALIZADO);
		assertThat(resultado.recurso().iniciadoEn()).isEqualTo(Instant.parse("2026-10-21T14:00:00Z"));
		verify(entrenamientoRepository, never()).insertarSiNoExiste(any(), any(), any(), any(), any(), any());
		verify(entrenamientoRepository, never()).saveAndFlush(any());
	}

	@Test
	void iniciarConElIdDeLaSesionDeOtroAlumnoDa404YNoCreaNada() {
		UUID idAjeno = UUID.randomUUID();
		// El id existe pero es de otro alumno: la consulta por dueño no lo ve y el INSERT no inserta nada.
		when(entrenamientoRepository.findByIdAndAlumnoId(idAjeno, alumno.getId())).thenReturn(Optional.empty());
		when(entrenamientoRepository.insertarSiNoExiste(any(), any(), any(), any(), any(), any())).thenReturn(0);

		assertThatThrownBy(() -> service.iniciar(alumno.getId(), iniciar(idAjeno)))
				.isInstanceOf(RecursoNoEncontradoException.class);
		verify(entrenamientoRepository, never()).saveAndFlush(any());
	}

	@Test
	void iniciarDosVecesAlMismoTiempoConElMismoIdDevuelveLaSesionQueCreoElOtroPedido() {
		UUID id = UUID.randomUUID();
		EntrenamientoRealizado delOtroPedido = entrenamiento(alumno, EstadoEntrenamiento.EN_CURSO, null);
		ReflectionTestUtils.setField(delOtroPedido, "id", id);
		when(entrenamientoRepository.findByIdAndAlumnoId(id, alumno.getId())).thenReturn(Optional.empty(),
				Optional.of(delOtroPedido));
		when(entrenamientoRepository.insertarSiNoExiste(any(), any(), any(), any(), any(), any())).thenReturn(0);

		ResultadoDeAlta<EntrenamientoResponse> resultado = service.iniciar(alumno.getId(), iniciar(id));

		assertThat(resultado.creado()).isFalse();
		assertThat(resultado.recurso().id()).isEqualTo(id);
	}

	@Test
	void iniciarConUnDiaDeLaRutinaDeOtroAlumnoDa404() {
		DiaRutina diaAjeno = conId(new DiaRutina(version, "Ajeno", 5));
		// El día existe pero el alumno del token no es el dueño de su rutina: la consulta por dueño no lo trae.
		when(diaRutinaRepository.findByIdAndVersionRutinaAlumnoId(diaAjeno.getId(), otroAlumno.getId()))
				.thenReturn(Optional.empty());
		UUID id = UUID.randomUUID();
		when(entrenamientoRepository.findByIdAndAlumnoId(id, otroAlumno.getId())).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.iniciar(otroAlumno.getId(),
				new IniciarEntrenamientoRequest(id, diaAjeno.getId(), Instant.parse("2026-10-21T14:00:00Z"))))
				.isInstanceOf(RecursoNoEncontradoException.class).hasMessage(RecursoNoEncontradoException.MENSAJE);
		verify(entrenamientoRepository, never()).insertarSiNoExiste(any(), any(), any(), any(), any(), any());
	}

	@Test
	void iniciarConUnDiaInexistenteDaElMismoMensajeQueUnoAjeno() {
		UUID id = UUID.randomUUID();
		when(entrenamientoRepository.findByIdAndAlumnoId(id, alumno.getId())).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.iniciar(alumno.getId(),
				new IniciarEntrenamientoRequest(id, UUID.randomUUID(), Instant.parse("2026-10-21T14:00:00Z"))))
				.isInstanceOf(RecursoNoEncontradoException.class).hasMessage(RecursoNoEncontradoException.MENSAJE);
	}

	@ParameterizedTest
	@EnumSource(value = EstadoAlumno.class, names = { "INVITADO", "ACTIVO", "PAUSADO" })
	void iniciarLoPuedenHacerLosAlumnosInvitadosActivosYPausados(EstadoAlumno estado) {
		ReflectionTestUtils.setField(alumno, "estado", estado);
		UUID id = UUID.randomUUID();
		EntrenamientoRealizado creado = entrenamiento(alumno, EstadoEntrenamiento.EN_CURSO, null);
		when(entrenamientoRepository.findByIdAndAlumnoId(id, alumno.getId())).thenReturn(Optional.empty(),
				Optional.of(creado));
		when(entrenamientoRepository.insertarSiNoExiste(any(), any(), any(), any(), any(), any())).thenReturn(1);

		assertThat(service.iniciar(alumno.getId(), iniciar(id)).creado()).isTrue();
	}

	@Test
	void unAlumnoEnBajaRecibe404EnLosCuatroMetodosYNoTocaNada() {
		ReflectionTestUtils.setField(alumno, "estado", EstadoAlumno.BAJA);
		UUID id = UUID.randomUUID();

		assertThatThrownBy(() -> service.iniciar(alumno.getId(), iniciar(id)))
				.isInstanceOf(RecursoNoEncontradoException.class);
		assertThatThrownBy(() -> service.registrarSerie(alumno.getId(), id, serieRequest(UUID.randomUUID())))
				.isInstanceOf(RecursoNoEncontradoException.class);
		assertThatThrownBy(() -> service.finalizar(alumno.getId(), id,
				new FinalizarEntrenamientoRequest(Instant.parse("2026-10-21T14:50:00Z"))))
				.isInstanceOf(RecursoNoEncontradoException.class);
		assertThatThrownBy(() -> service.historial(alumno.getId(), 0, 20))
				.isInstanceOf(RecursoNoEncontradoException.class);
		verify(entrenamientoRepository, never()).insertarSiNoExiste(any(), any(), any(), any(), any(), any());
		verify(entrenamientoRepository, never()).buscarParaEscribir(any(), any());
		verify(serieRepository, never()).saveAndFlush(any());
	}

	@Test
	void sinConsentimientoNoSeRegistraNingunEntrenamientoNiSerieNiFinalizacion() {
		ReflectionTestUtils.setField(alumno, "consentimientoEn", null);
		UUID id = UUID.randomUUID();

		assertThatThrownBy(() -> service.iniciar(alumno.getId(), iniciar(id)))
				.isInstanceOf(ConsentimientoRequeridoException.class);
		assertThatThrownBy(() -> service.registrarSerie(alumno.getId(), id, serieRequest(UUID.randomUUID())))
				.isInstanceOf(ConsentimientoRequeridoException.class);
		assertThatThrownBy(() -> service.finalizar(alumno.getId(), id,
				new FinalizarEntrenamientoRequest(Instant.parse("2026-10-21T14:50:00Z"))))
				.isInstanceOf(ConsentimientoRequeridoException.class);

		verify(entrenamientoRepository, never()).insertarSiNoExiste(any(), any(), any(), any(), any(), any());
		verify(entrenamientoRepository, never()).buscarParaEscribir(any(), any());
		verify(serieRepository, never()).saveAndFlush(any());
	}

	@Test
	void conConsentimientoElAlumnoRegistraSuEntrenamiento() {
		when(entrenamientoRepository.insertarSiNoExiste(any(), any(), any(), any(), any(), any())).thenReturn(1);
		UUID id = UUID.randomUUID();
		EntrenamientoRealizado creado = entrenamiento(alumno, EstadoEntrenamiento.EN_CURSO, null);
		ReflectionTestUtils.setField(creado, "id", id);
		when(entrenamientoRepository.findByIdAndAlumnoId(id, alumno.getId())).thenReturn(Optional.empty(),
				Optional.of(creado));

		assertThat(service.iniciar(alumno.getId(), iniciar(id)).creado()).isTrue();
	}

	@Test
	void unAlumnoInexistenteRecibe404() {
		UUID desconocido = UUID.randomUUID();
		when(alumnoRepository.findById(desconocido)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.iniciar(desconocido, iniciar(UUID.randomUUID())))
				.isInstanceOf(RecursoNoEncontradoException.class);
	}

	@Test
	void iniciarConUnInicioAMasDeCincoMinutosEnElFuturoSeRechazaPeroConCincoSeAcepta() {
		UUID id = UUID.randomUUID();
		EntrenamientoRealizado creado = entrenamiento(alumno, EstadoEntrenamiento.EN_CURSO, null);
		when(entrenamientoRepository.findByIdAndAlumnoId(id, alumno.getId())).thenReturn(Optional.empty(),
				Optional.of(creado));
		when(entrenamientoRepository.insertarSiNoExiste(any(), any(), any(), any(), any(), any())).thenReturn(1);

		assertThatThrownBy(() -> service.iniciar(alumno.getId(),
				new IniciarEntrenamientoRequest(id, dia.getId(), clock.instant().plusSeconds(5 * 60 + 1))))
				.isInstanceOf(ValidacionException.class).hasMessageContaining("futuro");
		verify(entrenamientoRepository, never()).insertarSiNoExiste(any(), any(), any(), any(), any(), any());

		assertThat(service.iniciar(alumno.getId(),
				new IniciarEntrenamientoRequest(id, dia.getId(), clock.instant().plusSeconds(5 * 60))).creado())
				.isTrue();
	}

	@Test
	void iniciarSinLosCamposObligatoriosSeRechaza() {
		assertThatThrownBy(() -> service.iniciar(alumno.getId(), new IniciarEntrenamientoRequest(null, dia.getId(),
				clock.instant()))).isInstanceOf(ValidacionException.class);
		assertThatThrownBy(() -> service.iniciar(alumno.getId(), new IniciarEntrenamientoRequest(UUID.randomUUID(),
				null, clock.instant()))).isInstanceOf(ValidacionException.class);
		assertThatThrownBy(() -> service.iniciar(alumno.getId(), new IniciarEntrenamientoRequest(UUID.randomUUID(),
				dia.getId(), null))).isInstanceOf(ValidacionException.class);
	}

	@Test
	void iniciarConUnaFechaAnteriorAlPisoSeRechazaPeroConElPisoExactoSeAcepta() {
		UUID id = UUID.randomUUID();
		EntrenamientoRealizado creado = entrenamiento(alumno, EstadoEntrenamiento.EN_CURSO, null);
		when(entrenamientoRepository.findByIdAndAlumnoId(id, alumno.getId())).thenReturn(Optional.empty(),
				Optional.of(creado));
		when(entrenamientoRepository.insertarSiNoExiste(any(), any(), any(), any(), any(), any())).thenReturn(1);

		assertThatThrownBy(() -> service.iniciar(alumno.getId(),
				new IniciarEntrenamientoRequest(id, dia.getId(), Instant.parse("2019-12-31T23:59:59Z"))))
				.isInstanceOf(ValidacionException.class).hasMessageContaining("anterior a 2020");
		verify(entrenamientoRepository, never()).insertarSiNoExiste(any(), any(), any(), any(), any(), any());

		assertThat(service.iniciar(alumno.getId(),
				new IniciarEntrenamientoRequest(id, dia.getId(), Instant.parse("2020-01-01T00:00:00Z"))).creado())
				.isTrue();
	}

	@Test
	void iniciarConElTopeDeSesionesCercanasAlcanzadoSeRechazaYNoCreaNada() {
		UUID id = UUID.randomUUID();
		Instant inicio = Instant.parse("2026-10-21T14:00:00Z");
		when(entrenamientoRepository.findByIdAndAlumnoId(id, alumno.getId())).thenReturn(Optional.empty());
		when(entrenamientoRepository.countByAlumnoIdAndIniciadoEnBetween(alumno.getId(),
				inicio.minus(LimitesEntrenamiento.VENTANA_DEL_TOPE), inicio.plus(LimitesEntrenamiento.VENTANA_DEL_TOPE)))
				.thenReturn((long) LimitesEntrenamiento.SESIONES_EN_LA_VENTANA_MAX);

		assertThatThrownBy(() -> service.iniciar(alumno.getId(), iniciar(id)))
				.isInstanceOf(LimiteDeEntrenamientosException.class);
		verify(entrenamientoRepository, never()).insertarSiNoExiste(any(), any(), any(), any(), any(), any());
	}

	@Test
	void iniciarConUnaSesionMenosQueElTopeSeAcepta() {
		UUID id = UUID.randomUUID();
		EntrenamientoRealizado creado = entrenamiento(alumno, EstadoEntrenamiento.EN_CURSO, null);
		when(entrenamientoRepository.findByIdAndAlumnoId(id, alumno.getId())).thenReturn(Optional.empty(),
				Optional.of(creado));
		when(entrenamientoRepository.countByAlumnoIdAndIniciadoEnBetween(any(), any(), any()))
				.thenReturn((long) LimitesEntrenamiento.SESIONES_EN_LA_VENTANA_MAX - 1);
		when(entrenamientoRepository.insertarSiNoExiste(any(), any(), any(), any(), any(), any())).thenReturn(1);

		assertThat(service.iniciar(alumno.getId(), iniciar(id)).creado()).isTrue();
	}

	@Test
	void elReintentoDeUnaSesionExistenteNoCuentaParaElTope() {
		EntrenamientoRealizado existente = entrenamiento(alumno, EstadoEntrenamiento.EN_CURSO, null);
		when(entrenamientoRepository.findByIdAndAlumnoId(existente.getId(), alumno.getId()))
				.thenReturn(Optional.of(existente));
		when(entrenamientoRepository.countByAlumnoIdAndIniciadoEnBetween(any(), any(), any()))
				.thenReturn((long) LimitesEntrenamiento.SESIONES_EN_LA_VENTANA_MAX);

		assertThat(service.iniciar(alumno.getId(), iniciar(existente.getId())).creado()).isFalse();
	}

	// ---- registrar series ----

	@Test
	void registrarUnaSerieNuevaLaGuardaConElPlanificadoYElPesoConDosDecimales() {
		EntrenamientoRealizado entrenamiento = entrenamientoEnCurso();
		UUID id = UUID.randomUUID();

		ResultadoDeAlta<SerieResponse> resultado = service.registrarSerie(alumno.getId(), entrenamiento.getId(),
				serieRequest(id));

		assertThat(resultado.creado()).isTrue();
		SerieResponse serie = resultado.recurso();
		assertThat(serie.id()).isEqualTo(id);
		assertThat(serie.ejercicioId()).isEqualTo(pressBanca.getId());
		assertThat(serie.ejercicioRutinaId()).isEqualTo(planificado.getId());
		assertThat(serie.orden()).isEqualTo(1);
		assertThat(serie.pesoKg()).isEqualTo(new BigDecimal("80.50"));
		assertThat(serie.repeticiones()).isEqualTo(10);
		assertThat(serie.rir()).isEqualTo(2);
		assertThat(serie.realizadaEn()).isEqualTo(Instant.parse("2026-10-21T14:10:00Z"));
		ArgumentCaptor<SerieRealizada> guardada = ArgumentCaptor.forClass(SerieRealizada.class);
		verify(serieRepository).saveAndFlush(guardada.capture());
		assertThat(guardada.getValue().getEntrenamiento()).isSameAs(entrenamiento);
		assertThat(guardada.getValue().getCreadoEn()).isEqualTo(clock.instant());
	}

	@Test
	void registrarUnaSerieEnLaSesionDeOtroAlumnoDa404YNoGuardaNada() {
		EntrenamientoRealizado delOtro = entrenamiento(otroAlumno, EstadoEntrenamiento.EN_CURSO, null);
		// El lock filtra por dueño: con el id del alumno del token, la sesión ajena no aparece.
		when(entrenamientoRepository.buscarParaEscribir(delOtro.getId(), alumno.getId())).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.registrarSerie(alumno.getId(), delOtro.getId(), serieRequest(UUID.randomUUID())))
				.isInstanceOf(RecursoNoEncontradoException.class);
		verify(serieRepository, never()).saveAndFlush(any());
	}

	@Test
	void repetirElMismoIdDeSerieDevuelveLaExistenteSinGuardarOtra() {
		EntrenamientoRealizado entrenamiento = entrenamientoEnCurso();
		UUID id = UUID.randomUUID();
		SerieRealizada existente = serie(id, entrenamiento, 1);
		when(serieRepository.findById(id)).thenReturn(Optional.of(existente));

		// Mismo id con otro orden y otro peso: gana lo ya guardado.
		ResultadoDeAlta<SerieResponse> resultado = service.registrarSerie(alumno.getId(), entrenamiento.getId(),
				serieRequest(id, sentadilla.getId(), null, 7));

		assertThat(resultado.creado()).isFalse();
		assertThat(resultado.recurso().id()).isEqualTo(id);
		assertThat(resultado.recurso().orden()).isEqualTo(1);
		assertThat(resultado.recurso().ejercicioId()).isEqualTo(pressBanca.getId());
		verify(serieRepository, never()).saveAndFlush(any());
	}

	@Test
	void repetirUnaSerieYaGuardadaEnUnEntrenamientoFinalizadoDevuelve200EnLugarDeConflicto() {
		EntrenamientoRealizado finalizado = entrenamiento(alumno, EstadoEntrenamiento.FINALIZADO,
				Instant.parse("2026-10-21T14:50:00Z"));
		when(entrenamientoRepository.buscarParaEscribir(finalizado.getId(), alumno.getId()))
				.thenReturn(Optional.of(finalizado));
		UUID id = UUID.randomUUID();
		when(serieRepository.findById(id)).thenReturn(Optional.of(serie(id, finalizado, 1)));

		ResultadoDeAlta<SerieResponse> resultado = service.registrarSerie(alumno.getId(), finalizado.getId(),
				serieRequest(id));

		assertThat(resultado.creado()).isFalse();
	}

	@Test
	void unIdDeSerieQueExisteEnOtroEntrenamientoDa404YNoSeToca() {
		EntrenamientoRealizado entrenamiento = entrenamientoEnCurso();
		EntrenamientoRealizado otraSesion = entrenamiento(otroAlumno, EstadoEntrenamiento.EN_CURSO, null);
		UUID idAjeno = UUID.randomUUID();
		when(serieRepository.findById(idAjeno)).thenReturn(Optional.of(serie(idAjeno, otraSesion, 1)));

		assertThatThrownBy(() -> service.registrarSerie(alumno.getId(), entrenamiento.getId(), serieRequest(idAjeno)))
				.isInstanceOf(RecursoNoEncontradoException.class);
		verify(serieRepository, never()).saveAndFlush(any());
	}

	@Test
	void unaSerieNuevaEnUnEntrenamientoFinalizadoDa409() {
		EntrenamientoRealizado finalizado = entrenamiento(alumno, EstadoEntrenamiento.FINALIZADO,
				Instant.parse("2026-10-21T14:50:00Z"));
		when(entrenamientoRepository.buscarParaEscribir(finalizado.getId(), alumno.getId()))
				.thenReturn(Optional.of(finalizado));

		assertThatThrownBy(() -> service.registrarSerie(alumno.getId(), finalizado.getId(),
				serieRequest(UUID.randomUUID()))).isInstanceOf(EntrenamientoFinalizadoException.class);
		verify(serieRepository, never()).saveAndFlush(any());
	}

	@Test
	void unEjercicioQueNoEstaEnElCatalogoSeRechaza() {
		EntrenamientoRealizado entrenamiento = entrenamientoEnCurso();

		assertThatThrownBy(() -> service.registrarSerie(alumno.getId(), entrenamiento.getId(),
				serieRequest(UUID.randomUUID(), UUID.randomUUID(), null, 1)))
				.isInstanceOf(ValidacionException.class).hasMessageContaining("catálogo");
		verify(serieRepository, never()).saveAndFlush(any());
	}

	@Test
	void unEjercicioPlanificadoDeOtroDiaSeRechaza() {
		EntrenamientoRealizado entrenamiento = entrenamientoEnCurso();
		UUID deOtroDia = UUID.randomUUID();
		// findByIdAndDiaId solo trae el ejercicio si es del día del entrenamiento.
		when(ejercicioRutinaRepository.findByIdAndDiaId(deOtroDia, dia.getId())).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.registrarSerie(alumno.getId(), entrenamiento.getId(),
				serieRequest(UUID.randomUUID(), pressBanca.getId(), deOtroDia, 1)))
				.isInstanceOf(ValidacionException.class).hasMessageContaining("día");
		verify(serieRepository, never()).saveAndFlush(any());
	}

	@Test
	void unEjercicioExtraSinPlanificadoSeGuardaConElEjercicioRutinaNull() {
		EntrenamientoRealizado entrenamiento = entrenamientoEnCurso();

		ResultadoDeAlta<SerieResponse> resultado = service.registrarSerie(alumno.getId(), entrenamiento.getId(),
				serieRequest(UUID.randomUUID(), sentadilla.getId(), null, 1));

		assertThat(resultado.creado()).isTrue();
		assertThat(resultado.recurso().ejercicioId()).isEqualTo(sentadilla.getId());
		assertThat(resultado.recurso().ejercicioRutinaId()).isNull();
		verify(ejercicioRutinaRepository, never()).findByIdAndDiaId(any(), any());
	}

	@Test
	void reemplazarUnEjercicioGuardaElRealizadoYElPlanificadoAlQueReemplaza() {
		EntrenamientoRealizado entrenamiento = entrenamientoEnCurso();

		SerieResponse serie = service.registrarSerie(alumno.getId(), entrenamiento.getId(),
				serieRequest(UUID.randomUUID(), sentadilla.getId(), planificado.getId(), 1)).recurso();

		assertThat(serie.ejercicioId()).isEqualTo(sentadilla.getId());
		assertThat(serie.ejercicioRutinaId()).isEqualTo(planificado.getId());
		assertThat(planificado.getEjercicio()).isSameAs(pressBanca);
	}

	@Test
	void unOrdenRepetidoConOtroIdDa409YNoGuardaLaSerie() {
		EntrenamientoRealizado entrenamiento = entrenamientoEnCurso();
		when(serieRepository.existsByEntrenamientoIdAndOrden(entrenamiento.getId(), 3)).thenReturn(true);

		assertThatThrownBy(() -> service.registrarSerie(alumno.getId(), entrenamiento.getId(),
				serieRequest(UUID.randomUUID(), pressBanca.getId(), null, 3)))
				.isInstanceOf(OrdenDeSerieRepetidoException.class);
		verify(serieRepository, never()).saveAndFlush(any());
	}

	@Test
	void elRirNullYElRirCeroSeGuardanDistintos() {
		EntrenamientoRealizado entrenamiento = entrenamientoEnCurso();

		SerieResponse sinRir = service.registrarSerie(alumno.getId(), entrenamiento.getId(), new RegistrarSerieRequest(
				UUID.randomUUID(), pressBanca.getId(), null, 1, new BigDecimal("60"), 10, null,
				Instant.parse("2026-10-21T14:10:00Z"))).recurso();
		SerieResponse rirCero = service.registrarSerie(alumno.getId(), entrenamiento.getId(), new RegistrarSerieRequest(
				UUID.randomUUID(), pressBanca.getId(), null, 2, new BigDecimal("60"), 10, 0,
				Instant.parse("2026-10-21T14:12:00Z"))).recurso();

		assertThat(sinRir.rir()).isNull();
		assertThat(rirCero.rir()).isZero();
	}

	@Test
	void elRirSoloSeValidaPorRangoAunqueElEjercicioPlanificadoNoLoPida() {
		EntrenamientoRealizado entrenamiento = entrenamientoEnCurso();
		// pideRir = false en el planificado de este test; igual se acepta un RIR válido.
		EjercicioRutina sinRir = conId(new EjercicioRutina(dia, pressBanca, 1, 3, 8, 12, 60, null, false, null));
		when(ejercicioRutinaRepository.findByIdAndDiaId(sinRir.getId(), dia.getId())).thenReturn(Optional.of(sinRir));

		SerieResponse serie = service.registrarSerie(alumno.getId(), entrenamiento.getId(), new RegistrarSerieRequest(
				UUID.randomUUID(), pressBanca.getId(), sinRir.getId(), 1, new BigDecimal("60"), 10, 3,
				Instant.parse("2026-10-21T14:10:00Z"))).recurso();

		assertThat(serie.rir()).isEqualTo(3);
	}

	@Test
	void elPesoCeroEsValidoParaElPesoCorporal() {
		EntrenamientoRealizado entrenamiento = entrenamientoEnCurso();

		SerieResponse serie = service.registrarSerie(alumno.getId(), entrenamiento.getId(), new RegistrarSerieRequest(
				UUID.randomUUID(), pressBanca.getId(), null, 1, BigDecimal.ZERO, 12, null,
				Instant.parse("2026-10-21T14:10:00Z"))).recurso();

		assertThat(serie.pesoKg()).isEqualByComparingTo("0");
	}

	@ParameterizedTest
	@CsvSource({
			"-0.01, 10, 2, 1",
			"1000, 10, 2, 1",
			"80, 0, 2, 1",
			"80, 101, 2, 1",
			"80, 10, 6, 1",
			"80, 10, -1, 1",
			"80, 10, 2, 0",
			"80, 10, 2, 201"
	})
	void unaSerieConValoresFueraDeRangoSeRechazaYNoGuardaNada(String peso, int repeticiones, int rir, int orden) {
		EntrenamientoRealizado entrenamiento = entrenamientoEnCurso();

		assertThatThrownBy(() -> service.registrarSerie(alumno.getId(), entrenamiento.getId(),
				new RegistrarSerieRequest(UUID.randomUUID(), pressBanca.getId(), null, orden, new BigDecimal(peso),
						repeticiones, rir, Instant.parse("2026-10-21T14:10:00Z"))))
				.isInstanceOf(ValidacionException.class);
		verify(serieRepository, never()).saveAndFlush(any());
	}

	@Test
	void unaSerieConLosLimitesExactosSeAcepta() {
		EntrenamientoRealizado entrenamiento = entrenamientoEnCurso();

		assertThat(service.registrarSerie(alumno.getId(), entrenamiento.getId(), new RegistrarSerieRequest(
				UUID.randomUUID(), pressBanca.getId(), null, 200, new BigDecimal("999.99"), 100, 5,
				Instant.parse("2026-10-21T14:10:00Z"))).creado()).isTrue();
		assertThat(service.registrarSerie(alumno.getId(), entrenamiento.getId(), new RegistrarSerieRequest(
				UUID.randomUUID(), pressBanca.getId(), null, 1, BigDecimal.ZERO, 1, 0,
				Instant.parse("2026-10-21T14:10:00Z"))).creado()).isTrue();
	}

	@Test
	void unaSerieRealizadaEnElFuturoSeRechaza() {
		EntrenamientoRealizado entrenamiento = entrenamientoEnCurso();

		assertThatThrownBy(() -> service.registrarSerie(alumno.getId(), entrenamiento.getId(),
				new RegistrarSerieRequest(UUID.randomUUID(), pressBanca.getId(), null, 1, new BigDecimal("80"), 10,
						2, clock.instant().plusSeconds(5 * 60 + 1))))
				.isInstanceOf(ValidacionException.class).hasMessageContaining("futuro");
	}

	@Test
	void unaSerieRealizadaAntesDelPisoSeRechaza() {
		EntrenamientoRealizado entrenamiento = entrenamientoEnCurso();

		assertThatThrownBy(() -> service.registrarSerie(alumno.getId(), entrenamiento.getId(),
				new RegistrarSerieRequest(UUID.randomUUID(), pressBanca.getId(), null, 1, new BigDecimal("80"), 10,
						2, Instant.parse("2019-12-31T23:59:59Z"))))
				.isInstanceOf(ValidacionException.class).hasMessageContaining("anterior a 2020");
		verify(serieRepository, never()).saveAndFlush(any());
	}

	@Test
	void siElMismoIdDeSerieGanaEnOtraSesionAlMismoTiempoSeResponde404() {
		EntrenamientoRealizado entrenamiento = entrenamientoEnCurso();
		// Las dos sesiones tienen su propio lock: este pedido no vio la serie y la PK global la rechaza al guardar.
		when(serieRepository.saveAndFlush(any(SerieRealizada.class))).thenThrow(new DataIntegrityViolationException(
				"violación", new ConstraintViolationException("violación", null, "serie_realizada_pkey")));

		assertThatThrownBy(() -> service.registrarSerie(alumno.getId(), entrenamiento.getId(),
				serieRequest(UUID.randomUUID()))).isInstanceOf(RecursoNoEncontradoException.class);
	}

	@Test
	void unaViolacionDeOtraConstraintAlGuardarLaSerieNoSeDisfrazaDe404() {
		EntrenamientoRealizado entrenamiento = entrenamientoEnCurso();
		DataIntegrityViolationException otra = new DataIntegrityViolationException("violación",
				new ConstraintViolationException("violación", null, "fk_serie_ejercicio"));
		when(serieRepository.saveAndFlush(any(SerieRealizada.class))).thenThrow(otra);

		assertThatThrownBy(() -> service.registrarSerie(alumno.getId(), entrenamiento.getId(),
				serieRequest(UUID.randomUUID()))).isSameAs(otra);
	}

	@Test
	void unaSerieSinLosCamposObligatoriosSeRechaza() {
		EntrenamientoRealizado entrenamiento = entrenamientoEnCurso();
		Instant fecha = Instant.parse("2026-10-21T14:10:00Z");

		assertThatThrownBy(() -> service.registrarSerie(alumno.getId(), entrenamiento.getId(),
				new RegistrarSerieRequest(null, pressBanca.getId(), null, 1, BigDecimal.TEN, 10, null, fecha)))
				.isInstanceOf(ValidacionException.class);
		assertThatThrownBy(() -> service.registrarSerie(alumno.getId(), entrenamiento.getId(),
				new RegistrarSerieRequest(UUID.randomUUID(), null, null, 1, BigDecimal.TEN, 10, null, fecha)))
				.isInstanceOf(ValidacionException.class);
		assertThatThrownBy(() -> service.registrarSerie(alumno.getId(), entrenamiento.getId(),
				new RegistrarSerieRequest(UUID.randomUUID(), pressBanca.getId(), null, null, BigDecimal.TEN, 10, null,
						fecha))).isInstanceOf(ValidacionException.class);
		assertThatThrownBy(() -> service.registrarSerie(alumno.getId(), entrenamiento.getId(),
				new RegistrarSerieRequest(UUID.randomUUID(), pressBanca.getId(), null, 1, null, 10, null, fecha)))
				.isInstanceOf(ValidacionException.class);
		assertThatThrownBy(() -> service.registrarSerie(alumno.getId(), entrenamiento.getId(),
				new RegistrarSerieRequest(UUID.randomUUID(), pressBanca.getId(), null, 1, BigDecimal.TEN, null, null,
						fecha))).isInstanceOf(ValidacionException.class);
		assertThatThrownBy(() -> service.registrarSerie(alumno.getId(), entrenamiento.getId(),
				new RegistrarSerieRequest(UUID.randomUUID(), pressBanca.getId(), null, 1, BigDecimal.TEN, 10, null,
						null))).isInstanceOf(ValidacionException.class);
	}

	@Test
	void siElLockDeLaSesionNoSeObtieneATiempoRegistrarUnaSerieDa409() {
		UUID entrenamientoId = UUID.randomUUID();
		when(entrenamientoRepository.buscarParaEscribir(entrenamientoId, alumno.getId()))
				.thenThrow(new CannotAcquireLockException("lock timeout"));

		assertThatThrownBy(() -> service.registrarSerie(alumno.getId(), entrenamientoId,
				serieRequest(UUID.randomUUID()))).isInstanceOf(ConflictoDeConcurrenciaException.class);
		verify(serieRepository, never()).saveAndFlush(any());
	}

	// ---- finalizar ----

	@Test
	void finalizarPasaLaSesionAFinalizadoConLaFechaDelCliente() {
		EntrenamientoRealizado entrenamiento = entrenamientoEnCurso();
		Instant fin = Instant.parse("2026-10-21T14:55:00Z");
		SerieRealizada s1 = serie(UUID.randomUUID(), entrenamiento, 1);
		SerieRealizada s2 = serie(UUID.randomUUID(), entrenamiento, 2);
		when(serieRepository.findByEntrenamientoIdOrderByOrden(entrenamiento.getId())).thenReturn(List.of(s1, s2));

		EntrenamientoResponse respuesta = service.finalizar(alumno.getId(), entrenamiento.getId(),
				new FinalizarEntrenamientoRequest(fin));

		assertThat(respuesta.estado()).isEqualTo(EstadoEntrenamiento.FINALIZADO);
		assertThat(respuesta.finalizadoEn()).isEqualTo(fin);
		assertThat(respuesta.series()).extracting(SerieResponse::orden).containsExactly(1, 2);
		assertThat(entrenamiento.getEstado()).isEqualTo(EstadoEntrenamiento.FINALIZADO);
		verify(entrenamientoRepository).saveAndFlush(entrenamiento);
	}

	@Test
	void finalizarEmiteExactamenteUnEventoDeEntrenamientoConElInstanteDelCliente() {
		EntrenamientoRealizado entrenamiento = entrenamientoEnCurso();
		Instant fin = Instant.parse("2026-10-21T14:55:00Z");

		service.finalizar(alumno.getId(), entrenamiento.getId(), new FinalizarEntrenamientoRequest(fin));

		verify(eventoService, times(1)).registrarEnInstante(alumno.getId(), TipoEvento.ENTRENAMIENTO_FINALIZADO,
				entrenamiento.getId(), fin);
	}

	@Test
	void finalizarDosVecesDevuelveLaMismaSesionSinCambiarElFinalizadoEn() {
		Instant primerFin = Instant.parse("2026-10-21T14:50:00Z");
		EntrenamientoRealizado finalizado = entrenamiento(alumno, EstadoEntrenamiento.FINALIZADO, primerFin);
		when(entrenamientoRepository.buscarParaEscribir(finalizado.getId(), alumno.getId()))
				.thenReturn(Optional.of(finalizado));

		EntrenamientoResponse respuesta = service.finalizar(alumno.getId(), finalizado.getId(),
				new FinalizarEntrenamientoRequest(Instant.parse("2026-10-21T14:58:00Z")));

		assertThat(respuesta.estado()).isEqualTo(EstadoEntrenamiento.FINALIZADO);
		assertThat(respuesta.finalizadoEn()).isEqualTo(primerFin);
		assertThat(finalizado.getFinalizadoEn()).isEqualTo(primerFin);
		verify(entrenamientoRepository, never()).saveAndFlush(any());
		verifyNoInteractions(eventoService);
	}

	@Test
	void finalizarLaSesionDeOtroAlumnoDa404() {
		EntrenamientoRealizado delOtro = entrenamiento(otroAlumno, EstadoEntrenamiento.EN_CURSO, null);
		when(entrenamientoRepository.buscarParaEscribir(delOtro.getId(), alumno.getId())).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.finalizar(alumno.getId(), delOtro.getId(),
				new FinalizarEntrenamientoRequest(Instant.parse("2026-10-21T14:55:00Z"))))
				.isInstanceOf(RecursoNoEncontradoException.class);
		assertThat(delOtro.getEstado()).isEqualTo(EstadoEntrenamiento.EN_CURSO);
		verify(entrenamientoRepository, never()).saveAndFlush(any());
	}

	@Test
	void finalizarConUnaFechaAnteriorAlInicioSeRechazaYNoCambiaLaSesion() {
		EntrenamientoRealizado entrenamiento = entrenamientoEnCurso();

		assertThatThrownBy(() -> service.finalizar(alumno.getId(), entrenamiento.getId(),
				new FinalizarEntrenamientoRequest(Instant.parse("2026-10-21T13:59:59Z"))))
				.isInstanceOf(ValidacionException.class).hasMessageContaining("antes de haber empezado");
		assertThat(entrenamiento.getEstado()).isEqualTo(EstadoEntrenamiento.EN_CURSO);
		verify(entrenamientoRepository, never()).saveAndFlush(any());
	}

	@Test
	void finalizarEnElMismoInstanteDelInicioSeAcepta() {
		EntrenamientoRealizado entrenamiento = entrenamientoEnCurso();

		EntrenamientoResponse respuesta = service.finalizar(alumno.getId(), entrenamiento.getId(),
				new FinalizarEntrenamientoRequest(entrenamiento.getIniciadoEn()));

		assertThat(respuesta.estado()).isEqualTo(EstadoEntrenamiento.FINALIZADO);
	}

	@Test
	void finalizarConUnaFechaAMasDeCincoMinutosEnElFuturoSeRechaza() {
		EntrenamientoRealizado entrenamiento = entrenamientoEnCurso();

		assertThatThrownBy(() -> service.finalizar(alumno.getId(), entrenamiento.getId(),
				new FinalizarEntrenamientoRequest(clock.instant().plusSeconds(5 * 60 + 1))))
				.isInstanceOf(ValidacionException.class).hasMessageContaining("futuro");
		assertThatThrownBy(() -> service.finalizar(alumno.getId(), entrenamiento.getId(),
				new FinalizarEntrenamientoRequest(null))).isInstanceOf(ValidacionException.class);
	}

	@Test
	void siElLockDeLaSesionNoSeObtieneATiempoFinalizarDa409() {
		UUID entrenamientoId = UUID.randomUUID();
		when(entrenamientoRepository.buscarParaEscribir(entrenamientoId, alumno.getId()))
				.thenThrow(new CannotAcquireLockException("lock timeout"));

		assertThatThrownBy(() -> service.finalizar(alumno.getId(), entrenamientoId,
				new FinalizarEntrenamientoRequest(Instant.parse("2026-10-21T14:55:00Z"))))
				.isInstanceOf(ConflictoDeConcurrenciaException.class);
	}

	// ---- historial ----

	@Test
	void elHistorialPideSoloLosUltimos90DiasDelAlumnoDelTokenOrdenadosDelMasRecienteAlMasViejo() {
		when(entrenamientoRepository.findByAlumnoIdAndIniciadoEnGreaterThanEqual(any(), any(), any()))
				.thenReturn(Page.empty());

		service.historial(alumno.getId(), 2, 10);

		ArgumentCaptor<Pageable> pagina = ArgumentCaptor.forClass(Pageable.class);
		verify(entrenamientoRepository).findByAlumnoIdAndIniciadoEnGreaterThanEqual(eq(alumno.getId()),
				eq(Instant.parse("2026-07-23T15:00:00Z")), pagina.capture());
		assertThat(pagina.getValue().getPageNumber()).isEqualTo(2);
		assertThat(pagina.getValue().getPageSize()).isEqualTo(10);
		assertThat(pagina.getValue().getSort().getOrderFor("iniciadoEn").getDirection())
				.isEqualTo(Sort.Direction.DESC);
		verify(serieRepository, never()).findByEntrenamientoIdInOrderByOrden(any());
	}

	@Test
	void elHistorialTraeLasSeriesDeTodaLaPaginaConUnaSolaConsultaYLasAgrupaPorSesion() {
		EntrenamientoRealizado reciente = entrenamiento(alumno, EstadoEntrenamiento.EN_CURSO, null);
		EntrenamientoRealizado viejo = entrenamiento(alumno, EstadoEntrenamiento.FINALIZADO,
				Instant.parse("2026-10-21T14:50:00Z"));
		SerieRealizada deReciente = serie(UUID.randomUUID(), reciente, 1);
		SerieRealizada deViejo1 = serie(UUID.randomUUID(), viejo, 1);
		SerieRealizada deViejo2 = serie(UUID.randomUUID(), viejo, 2);
		when(entrenamientoRepository.findByAlumnoIdAndIniciadoEnGreaterThanEqual(eq(alumno.getId()), any(), any()))
				.thenReturn(new PageImpl<>(List.of(reciente, viejo), PageRequest.of(0, 20), 2));
		when(serieRepository.findByEntrenamientoIdInOrderByOrden(any())).thenReturn(List.of(deReciente, deViejo1, deViejo2));

		EntrenamientosPaginaResponse respuesta = service.historial(alumno.getId(), 0, 20);

		assertThat(respuesta.contenido()).extracting(EntrenamientoResponse::id).containsExactly(reciente.getId(),
				viejo.getId());
		assertThat(respuesta.contenido().get(0).series()).extracting(SerieResponse::id)
				.containsExactly(deReciente.getId());
		assertThat(respuesta.contenido().get(1).series()).extracting(SerieResponse::id)
				.containsExactly(deViejo1.getId(), deViejo2.getId());
		assertThat(respuesta.contenido().get(1).versionRutina()).isEqualTo(2);
		assertThat(respuesta.pagina()).isZero();
		assertThat(respuesta.tamanio()).isEqualTo(20);
		assertThat(respuesta.totalElementos()).isEqualTo(2);
		assertThat(respuesta.totalPaginas()).isEqualTo(1);
		@SuppressWarnings("unchecked")
		ArgumentCaptor<Collection<UUID>> ids = ArgumentCaptor.forClass(Collection.class);
		verify(serieRepository).findByEntrenamientoIdInOrderByOrden(ids.capture());
		assertThat(ids.getValue()).containsExactlyInAnyOrder(reciente.getId(), viejo.getId());
		verify(serieRepository, never()).findByEntrenamientoIdOrderByOrden(any());
	}
}
