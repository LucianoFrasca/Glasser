package com.glasser.domain.rutina.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

import com.glasser.domain.alumno.entity.Alumno;
import com.glasser.domain.alumno.entity.EstadoAlumno;
import com.glasser.domain.alumno.repository.AlumnoRepository;
import com.glasser.domain.auth.entity.Coach;
import com.glasser.domain.auth.entity.Rol;
import com.glasser.domain.auth.entity.Usuario;
import com.glasser.domain.ejercicio.entity.Ejercicio;
import com.glasser.domain.ejercicio.entity.GrupoMuscular;
import com.glasser.domain.ejercicio.repository.EjercicioRepository;
import com.glasser.domain.rutina.dto.DiaRutinaRequest;
import com.glasser.domain.rutina.dto.EjercicioRutinaRequest;
import com.glasser.domain.rutina.dto.GuardarRutinaRequest;
import com.glasser.domain.rutina.dto.RutinaResponse;
import com.glasser.domain.rutina.entity.DiaRutina;
import com.glasser.domain.rutina.entity.EjercicioRutina;
import com.glasser.domain.rutina.entity.Rutina;
import com.glasser.domain.rutina.entity.VersionRutina;
import com.glasser.domain.rutina.repository.DiaRutinaRepository;
import com.glasser.domain.rutina.repository.EjercicioRutinaRepository;
import com.glasser.domain.rutina.repository.RutinaRepository;
import com.glasser.domain.rutina.repository.VersionRutinaRepository;
import com.glasser.shared.error.ConflictoDeConcurrenciaException;
import com.glasser.shared.error.RecursoNoEncontradoException;
import com.glasser.shared.error.ValidacionException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RutinaServiceTests {

	@Mock
	private AlumnoRepository alumnoRepository;
	@Mock
	private RutinaRepository rutinaRepository;
	@Mock
	private VersionRutinaRepository versionRutinaRepository;
	@Mock
	private DiaRutinaRepository diaRutinaRepository;
	@Mock
	private EjercicioRutinaRepository ejercicioRutinaRepository;
	@Mock
	private EjercicioRepository ejercicioRepository;

	private final Clock clock = Clock.fixed(Instant.parse("2026-10-21T15:00:00Z"), ZoneOffset.UTC);

	private RutinaService service;
	private Coach coach;
	private Alumno alumno;
	private Ejercicio pressBanca;
	private Ejercicio sentadilla;

	@BeforeEach
	void setUp() {
		service = new RutinaService(alumnoRepository, rutinaRepository, versionRutinaRepository, diaRutinaRepository,
				ejercicioRutinaRepository, ejercicioRepository, clock);
		coach = coach();
		alumno = alumno(coach, EstadoAlumno.ACTIVO);
		pressBanca = ejercicio("Press de banca plano con barra", "Pecho");
		sentadilla = ejercicio("Sentadilla con barra", "Piernas");
		when(alumnoRepository.findByIdAndCoachId(alumno.getId(), coach.getId())).thenReturn(Optional.of(alumno));
		when(alumnoRepository.findById(alumno.getId())).thenReturn(Optional.of(alumno));
		when(ejercicioRepository.findAllById(anyIterable())).thenReturn(List.of(pressBanca, sentadilla));
		when(rutinaRepository.saveAndFlush(any(Rutina.class))).thenAnswer(inv -> conId(inv.getArgument(0)));
		when(versionRutinaRepository.saveAndFlush(any(VersionRutina.class)))
				.thenAnswer(inv -> conId(inv.getArgument(0)));
		when(diaRutinaRepository.saveAllAndFlush(anyCollection())).thenAnswer(inv -> conIds(inv.getArgument(0)));
		when(ejercicioRutinaRepository.saveAll(anyCollection())).thenAnswer(inv -> conIds(inv.getArgument(0)));
	}

	// ---- helpers ----

	private static <T> T conId(T entidad) {
		ReflectionTestUtils.setField(entidad, "id", UUID.randomUUID());
		return entidad;
	}

	private static <T> List<T> conIds(Iterable<T> entidades) {
		List<T> resultado = new ArrayList<>();
		entidades.forEach(e -> resultado.add(conId(e)));
		return resultado;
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
		return nuevo;
	}

	private Ejercicio ejercicio(String nombre, String grupo) {
		GrupoMuscular grupoMuscular = BeanUtils.instantiateClass(GrupoMuscular.class);
		ReflectionTestUtils.setField(grupoMuscular, "nombre", grupo);
		Ejercicio ejercicio = BeanUtils.instantiateClass(Ejercicio.class);
		ReflectionTestUtils.setField(ejercicio, "nombre", nombre);
		ReflectionTestUtils.setField(ejercicio, "grupoMuscular", grupoMuscular);
		return conId(ejercicio);
	}

	private EjercicioRutinaRequest ejercicioRequest(Ejercicio ejercicio) {
		return new EjercicioRutinaRequest(ejercicio.getId(), 4, 8, 12, 90, new BigDecimal("60.5"), true, "Bajá controlado");
	}

	private EjercicioRutinaRequest ejercicioRequest(Ejercicio ejercicio, Integer series, Integer repMin, Integer repMax,
			Integer descanso, BigDecimal carga, String nota) {
		return new EjercicioRutinaRequest(ejercicio.getId(), series, repMin, repMax, descanso, carga, true, nota);
	}

	private DiaRutinaRequest dia(String nombre, EjercicioRutinaRequest... ejercicios) {
		return new DiaRutinaRequest(nombre, List.of(ejercicios));
	}

	private GuardarRutinaRequest rutinaDeUnDia() {
		return new GuardarRutinaRequest(List.of(dia("Día 1", ejercicioRequest(pressBanca))));
	}

	private GuardarRutinaRequest rutinaConUnEjercicio(EjercicioRutinaRequest ejercicio) {
		return new GuardarRutinaRequest(List.of(dia("Día 1", ejercicio)));
	}

	private VersionRutina versionVigente(Rutina rutina, int numero) {
		return conId(new VersionRutina(rutina, numero, Instant.parse("2026-10-01T10:00:00Z")));
	}

	private Rutina rutinaExistente() {
		return conId(new Rutina(alumno, Instant.parse("2026-10-01T10:00:00Z")));
	}

	// ---- versionado ----

	@Test
	void primeraCargaCreaLaRutinaYLaVersion1() {
		when(rutinaRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.empty());

		RutinaResponse respuesta = service.guardar(coach.getId(), alumno.getId(), rutinaDeUnDia());

		assertThat(respuesta.version()).isEqualTo(1);
		assertThat(respuesta.fechaInicio()).isEqualTo(clock.instant());
		verify(rutinaRepository).saveAndFlush(any(Rutina.class));
		ArgumentCaptor<VersionRutina> version = ArgumentCaptor.forClass(VersionRutina.class);
		verify(versionRutinaRepository).saveAndFlush(version.capture());
		assertThat(version.getValue().getNumero()).isEqualTo(1);
		assertThat(version.getValue().estaVigente()).isTrue();
		verify(versionRutinaRepository, never()).findFirstByRutinaIdOrderByNumeroDesc(any());
	}

	@Test
	void guardarConRutinaPreviaCierraLaVersionVigenteYCreaLaVersion2() {
		Rutina rutina = rutinaExistente();
		VersionRutina v1 = versionVigente(rutina, 1);
		when(rutinaRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.of(rutina));
		when(versionRutinaRepository.findFirstByRutinaIdOrderByNumeroDesc(rutina.getId())).thenReturn(Optional.of(v1));

		RutinaResponse respuesta = service.guardar(coach.getId(), alumno.getId(), rutinaDeUnDia());

		assertThat(respuesta.version()).isEqualTo(2);
		assertThat(v1.getFechaFin()).isEqualTo(clock.instant());
		ArgumentCaptor<VersionRutina> guardadas = ArgumentCaptor.forClass(VersionRutina.class);
		// La v1 se cierra y se persiste antes de insertar la v2 (si no, chocan con el índice de una sola vigente).
		verify(versionRutinaRepository, times(2)).saveAndFlush(guardadas.capture());
		assertThat(guardadas.getAllValues().get(0)).isSameAs(v1);
		assertThat(guardadas.getAllValues().get(1).getNumero()).isEqualTo(2);
		assertThat(guardadas.getAllValues().get(1).estaVigente()).isTrue();
		verify(rutinaRepository, never()).saveAndFlush(any(Rutina.class));
	}

	@Test
	void cadaGuardadoCreaDiasYEjerciciosNuevosAtadosALaVersionNuevaSinTocarLosDeLaAnterior() {
		Rutina rutina = rutinaExistente();
		VersionRutina v1 = versionVigente(rutina, 1);
		when(rutinaRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.of(rutina));
		when(versionRutinaRepository.findFirstByRutinaIdOrderByNumeroDesc(rutina.getId())).thenReturn(Optional.of(v1));

		RutinaResponse respuesta = service.guardar(coach.getId(), alumno.getId(), rutinaDeUnDia());

		ArgumentCaptor<List<DiaRutina>> dias = ArgumentCaptor.captor();
		ArgumentCaptor<List<EjercicioRutina>> ejercicios = ArgumentCaptor.captor();
		verify(diaRutinaRepository).saveAllAndFlush(dias.capture());
		verify(ejercicioRutinaRepository).saveAll(ejercicios.capture());
		assertThat(dias.getValue()).allSatisfy(d -> assertThat(d.getVersion().getNumero()).isEqualTo(2));
		assertThat(ejercicios.getValue())
				.allSatisfy(e -> assertThat(e.getDia().getVersion().getNumero()).isEqualTo(2));
		assertThat(respuesta.dias().get(0).id()).isNotNull();
		assertThat(respuesta.dias().get(0).ejercicios().get(0).id()).isNotNull();
		verify(diaRutinaRepository, never()).findByVersionIdOrderByOrden(any());
		verify(ejercicioRutinaRepository, never()).findDeLaVersion(any());
	}

	@Test
	void unaVersionCerradaNoSePuedeVolverACerrar() {
		VersionRutina cerrada = versionVigente(rutinaExistente(), 1);
		cerrada.cerrar(clock.instant());

		assertThatThrownBy(() -> cerrada.cerrar(clock.instant().plusSeconds(60)))
				.isInstanceOf(IllegalStateException.class);
		assertThat(cerrada.getFechaFin()).isEqualTo(clock.instant());
	}

	@Test
	void guardarDevuelveLaRutinaOrdenadaConLosParametrosDelCoach() {
		when(rutinaRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.empty());
		GuardarRutinaRequest request = new GuardarRutinaRequest(List.of(
				dia("Día 1", ejercicioRequest(pressBanca), ejercicioRequest(sentadilla)),
				dia("Día 2", ejercicioRequest(sentadilla))));

		RutinaResponse respuesta = service.guardar(coach.getId(), alumno.getId(), request);

		assertThat(respuesta.dias()).extracting("nombre").containsExactly("Día 1", "Día 2");
		assertThat(respuesta.dias().get(0).ejercicios()).extracting("nombre")
				.containsExactly("Press de banca plano con barra", "Sentadilla con barra");
		var primero = respuesta.dias().get(0).ejercicios().get(0);
		assertThat(primero.grupoMuscular()).isEqualTo("Pecho");
		assertThat(primero.ejercicioId()).isEqualTo(pressBanca.getId());
		assertThat(primero.series()).isEqualTo(4);
		assertThat(primero.repeticionesMin()).isEqualTo(8);
		assertThat(primero.repeticionesMax()).isEqualTo(12);
		assertThat(primero.descansoSegundos()).isEqualTo(90);
		assertThat(primero.cargaSugeridaKg()).isEqualByComparingTo("60.50");
		assertThat(primero.pideRir()).isTrue();
		assertThat(primero.nota()).isEqualTo("Bajá controlado");
	}

	// ---- reglas de negocio ----

	@Test
	void diaSinEjerciciosSeRechaza() {
		GuardarRutinaRequest request = new GuardarRutinaRequest(List.of(new DiaRutinaRequest("Día 1", List.of())));

		assertThatThrownBy(() -> service.guardar(coach.getId(), alumno.getId(), request))
				.isInstanceOf(ValidacionException.class).hasMessageContaining("al menos un ejercicio");
		verify(versionRutinaRepository, never()).saveAndFlush(any());
	}

	@Test
	void rutinaSinDiasOConMasDeSieteSeRechaza() {
		GuardarRutinaRequest sinDias = new GuardarRutinaRequest(List.of());
		GuardarRutinaRequest ochoDias = new GuardarRutinaRequest(IntStream.rangeClosed(1, 8)
				.mapToObj(i -> dia("Día " + i, ejercicioRequest(pressBanca))).toList());

		assertThatThrownBy(() -> service.guardar(coach.getId(), alumno.getId(), sinDias))
				.isInstanceOf(ValidacionException.class);
		assertThatThrownBy(() -> service.guardar(coach.getId(), alumno.getId(), ochoDias))
				.isInstanceOf(ValidacionException.class);
	}

	@Test
	void unDiaConMasDeVeinteEjerciciosSeRechaza() {
		List<EjercicioRutinaRequest> veintiuno = IntStream.range(0, 21).mapToObj(i -> ejercicioRequest(pressBanca))
				.toList();
		GuardarRutinaRequest request = new GuardarRutinaRequest(List.of(new DiaRutinaRequest("Día 1", veintiuno)));

		assertThatThrownBy(() -> service.guardar(coach.getId(), alumno.getId(), request))
				.isInstanceOf(ValidacionException.class);
	}

	@Test
	void unDiaConExactamenteVeinteEjerciciosSeAcepta() {
		when(rutinaRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.empty());
		List<EjercicioRutinaRequest> veinte = IntStream.range(0, 20).mapToObj(i -> ejercicioRequest(pressBanca))
				.toList();

		RutinaResponse respuesta = service.guardar(coach.getId(), alumno.getId(),
				new GuardarRutinaRequest(List.of(new DiaRutinaRequest("Día 1", veinte))));

		assertThat(respuesta.dias().get(0).ejercicios()).hasSize(20);
	}

	@Test
	void nombresDeDiaRepetidosSinDistinguirMayusculasSeRechazan() {
		GuardarRutinaRequest request = new GuardarRutinaRequest(List.of(
				dia("Piernas", ejercicioRequest(sentadilla)),
				dia("  PIERNAS ", ejercicioRequest(sentadilla))));

		assertThatThrownBy(() -> service.guardar(coach.getId(), alumno.getId(), request))
				.isInstanceOf(ValidacionException.class).hasMessageContaining("nombre distinto");
	}

	@Test
	void nombreDeDiaVacioOMuyLargoSeRechaza() {
		assertThatThrownBy(() -> service.guardar(coach.getId(), alumno.getId(),
				new GuardarRutinaRequest(List.of(dia("   ", ejercicioRequest(pressBanca))))))
				.isInstanceOf(ValidacionException.class);
		assertThatThrownBy(() -> service.guardar(coach.getId(), alumno.getId(),
				new GuardarRutinaRequest(List.of(dia("x".repeat(61), ejercicioRequest(pressBanca))))))
				.isInstanceOf(ValidacionException.class);
	}

	@ParameterizedTest
	@CsvSource(nullValues = "null", value = {
			"0, 8, 12, 90, 10",
			"11, 8, 12, 90, 10",
			"4, 0, 12, 90, 10",
			"4, 8, 101, 90, 10",
			"4, 8, 12, -1, 10",
			"4, 8, 12, 601, 10",
			"4, 8, 12, 90, -0.5",
			"4, 8, 12, 90, 1000",
			"null, 8, 12, 90, 10" })
	void parametrosFueraDeRangoSeRechazan(Integer series, Integer repMin, Integer repMax, Integer descanso,
			BigDecimal carga) {
		GuardarRutinaRequest request = rutinaConUnEjercicio(
				ejercicioRequest(pressBanca, series, repMin, repMax, descanso, carga, null));

		assertThatThrownBy(() -> service.guardar(coach.getId(), alumno.getId(), request))
				.isInstanceOf(ValidacionException.class);
		verify(versionRutinaRepository, never()).saveAndFlush(any());
	}

	@Test
	void losLimitesDeLosParametrosSeAceptan() {
		when(rutinaRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.empty());

		RutinaResponse respuesta = service.guardar(coach.getId(), alumno.getId(), new GuardarRutinaRequest(List.of(
				dia("Mínimos", ejercicioRequest(pressBanca, 1, 1, 1, 0, BigDecimal.ZERO, null)),
				dia("Máximos", ejercicioRequest(pressBanca, 10, 100, 100, 600, new BigDecimal("999.99"), null)))));

		assertThat(respuesta.dias()).hasSize(2);
	}

	@Test
	void repeticionesMinimasMayoresALasMaximasSeRechazan() {
		GuardarRutinaRequest request = rutinaConUnEjercicio(
				ejercicioRequest(pressBanca, 4, 12, 8, 90, null, null));

		assertThatThrownBy(() -> service.guardar(coach.getId(), alumno.getId(), request))
				.isInstanceOf(ValidacionException.class).hasMessageContaining("mínimas no pueden superar");
	}

	@Test
	void unNumeroFijoDeRepeticionesSeCargaConMinIgualAMax() {
		when(rutinaRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.empty());

		RutinaResponse respuesta = service.guardar(coach.getId(), alumno.getId(),
				rutinaConUnEjercicio(ejercicioRequest(pressBanca, 5, 5, 5, 120, null, null)));

		var ejercicio = respuesta.dias().get(0).ejercicios().get(0);
		assertThat(ejercicio.repeticionesMin()).isEqualTo(5).isEqualTo(ejercicio.repeticionesMax());
	}

	@Test
	void ejercicioInexistenteEnElCatalogoSeRechazaConValidacion() {
		Ejercicio fantasma = ejercicio("No está en el catálogo", "Core");
		when(ejercicioRepository.findAllById(anyIterable())).thenReturn(List.of(pressBanca));
		GuardarRutinaRequest request = new GuardarRutinaRequest(
				List.of(dia("Día 1", ejercicioRequest(pressBanca), ejercicioRequest(fantasma))));

		assertThatThrownBy(() -> service.guardar(coach.getId(), alumno.getId(), request))
				.isInstanceOf(ValidacionException.class).hasMessageContaining("catálogo");
		verify(versionRutinaRepository, never()).saveAndFlush(any());
		verify(rutinaRepository, never()).saveAndFlush(any());
	}

	@Test
	void notaVaciaOEnBlancoSeGuardaComoNullYUnaNotaConEspaciosSeGuardaTrimmeada() {
		when(rutinaRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.empty());

		RutinaResponse respuesta = service.guardar(coach.getId(), alumno.getId(), new GuardarRutinaRequest(List.of(
				dia("Día 1",
						ejercicioRequest(pressBanca, 4, 8, 12, 90, null, ""),
						ejercicioRequest(pressBanca, 4, 8, 12, 90, null, "   "),
						ejercicioRequest(pressBanca, 4, 8, 12, 90, null, null),
						ejercicioRequest(pressBanca, 4, 8, 12, 90, null, "  Pausa abajo  ")))));

		assertThat(respuesta.dias().get(0).ejercicios()).extracting("nota")
				.containsExactly(null, null, null, "Pausa abajo");
	}

	@Test
	void sinCargaSugeridaQuedaNullYNoCero() {
		when(rutinaRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.empty());

		RutinaResponse respuesta = service.guardar(coach.getId(), alumno.getId(), new GuardarRutinaRequest(List.of(
				dia("Día 1",
						ejercicioRequest(pressBanca, 4, 8, 12, 90, null, null),
						ejercicioRequest(pressBanca, 4, 8, 12, 90, BigDecimal.ZERO, null)))));

		var ejercicios = respuesta.dias().get(0).ejercicios();
		assertThat(ejercicios.get(0).cargaSugeridaKg()).isNull();
		assertThat(ejercicios.get(1).cargaSugeridaKg()).isEqualByComparingTo("0");
	}

	@ParameterizedTest
	@ValueSource(strings = { "Día\u00001", "Día\t1", "Día\n1" })
	void unNombreDeDiaConCaracteresDeControlSeRechaza(String nombre) {
		GuardarRutinaRequest request = new GuardarRutinaRequest(List.of(dia(nombre, ejercicioRequest(pressBanca))));

		assertThatThrownBy(() -> service.guardar(coach.getId(), alumno.getId(), request))
				.isInstanceOf(ValidacionException.class).hasMessageContaining("caracteres no permitidos");
	}

	@Test
	void unaNotaConCaracteresDeControlSeRechazaPeroAdmiteSaltosDeLinea() {
		when(rutinaRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.guardar(coach.getId(), alumno.getId(),
				rutinaConUnEjercicio(ejercicioRequest(pressBanca, 4, 8, 12, 90, null, "Bajá\u0000lento"))))
				.isInstanceOf(ValidacionException.class).hasMessageContaining("caracteres no permitidos");
		RutinaResponse respuesta = service.guardar(coach.getId(), alumno.getId(),
				rutinaConUnEjercicio(ejercicioRequest(pressBanca, 4, 8, 12, 90, null, "Bajá lento\r\nPausa abajo")));
		assertThat(respuesta.dias().get(0).ejercicios().get(0).nota()).isEqualTo("Bajá lento\r\nPausa abajo");
	}

	@Test
	void unaNotaDeMasDe200CaracteresSeRechaza() {
		GuardarRutinaRequest request = rutinaConUnEjercicio(
				ejercicioRequest(pressBanca, 4, 8, 12, 90, null, "x".repeat(201)));

		assertThatThrownBy(() -> service.guardar(coach.getId(), alumno.getId(), request))
				.isInstanceOf(ValidacionException.class);
	}

	// ---- aislamiento y estados ----

	@Test
	void guardarSobreElAlumnoDeOtroCoachDaNoEncontradoYNoEscribeNada() {
		Coach otroCoach = coach();

		assertThatThrownBy(() -> service.guardar(otroCoach.getId(), alumno.getId(), rutinaDeUnDia()))
				.isInstanceOf(RecursoNoEncontradoException.class);
		verify(rutinaRepository, never()).saveAndFlush(any());
		verify(versionRutinaRepository, never()).saveAndFlush(any());
		verify(diaRutinaRepository, never()).saveAllAndFlush(anyCollection());
	}

	@Test
	void leerLaRutinaDelAlumnoDeOtroCoachDaNoEncontrado() {
		Coach otroCoach = coach();

		assertThatThrownBy(() -> service.vigenteDelCoach(otroCoach.getId(), alumno.getId()))
				.isInstanceOf(RecursoNoEncontradoException.class);
		verify(versionRutinaRepository, never()).findByRutinaAlumnoIdAndFechaFinIsNull(any());
	}

	@Test
	void unAlumnoInexistenteDaElMismoNoEncontradoQueUnoAjeno() {
		assertThatThrownBy(() -> service.guardar(coach.getId(), UUID.randomUUID(), rutinaDeUnDia()))
				.isInstanceOf(RecursoNoEncontradoException.class)
				.hasMessage(RecursoNoEncontradoException.MENSAJE);
	}

	@Test
	void unAlumnoEnBajaDaNoEncontradoParaElCoachYParaElPropioAlumno() {
		ReflectionTestUtils.setField(alumno, "estado", EstadoAlumno.BAJA);

		assertThatThrownBy(() -> service.guardar(coach.getId(), alumno.getId(), rutinaDeUnDia()))
				.isInstanceOf(RecursoNoEncontradoException.class);
		assertThatThrownBy(() -> service.vigenteDelCoach(coach.getId(), alumno.getId()))
				.isInstanceOf(RecursoNoEncontradoException.class);
		assertThatThrownBy(() -> service.vigentePropia(alumno.getId()))
				.isInstanceOf(RecursoNoEncontradoException.class);
		verify(versionRutinaRepository, never()).saveAndFlush(any());
	}

	@ParameterizedTest
	@EnumSource(value = EstadoAlumno.class, names = { "INVITADO", "ACTIVO", "PAUSADO" })
	void elCoachPuedeCargarRutinaAAlumnosInvitadosActivosOPausados(EstadoAlumno estado) {
		ReflectionTestUtils.setField(alumno, "estado", estado);
		when(rutinaRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.empty());

		RutinaResponse respuesta = service.guardar(coach.getId(), alumno.getId(), rutinaDeUnDia());

		assertThat(respuesta.version()).isEqualTo(1);
	}

	@Test
	void unAlumnoInexistenteNoPuedeLeerRutinaPropia() {
		assertThatThrownBy(() -> service.vigentePropia(UUID.randomUUID()))
				.isInstanceOf(RecursoNoEncontradoException.class);
	}

	// ---- lectura ----

	@Test
	void alumnoSinRutinaDevuelveVacioParaElCoachYParaElPropioAlumno() {
		when(versionRutinaRepository.findByRutinaAlumnoIdAndFechaFinIsNull(alumno.getId()))
				.thenReturn(Optional.empty());

		assertThat(service.vigenteDelCoach(coach.getId(), alumno.getId())).isEmpty();
		assertThat(service.vigentePropia(alumno.getId())).isEmpty();
	}

	@Test
	void laLecturaDevuelveLaVersionVigenteConLosDiasYEjerciciosEnOrden() {
		Rutina rutina = rutinaExistente();
		VersionRutina version = versionVigente(rutina, 3);
		DiaRutina dia1 = conId(new DiaRutina(version, "Día 1", 0));
		DiaRutina dia2 = conId(new DiaRutina(version, "Día 2", 1));
		EjercicioRutina e1 = conId(new EjercicioRutina(dia1, pressBanca, 0, 4, 8, 12, 90, null, false, null));
		EjercicioRutina e2 = conId(new EjercicioRutina(dia1, sentadilla, 1, 3, 10, 10, 60, new BigDecimal("40.00"), true, "Nota"));
		EjercicioRutina e3 = conId(new EjercicioRutina(dia2, sentadilla, 0, 5, 5, 5, 180, null, false, null));
		when(versionRutinaRepository.findByRutinaAlumnoIdAndFechaFinIsNull(alumno.getId()))
				.thenReturn(Optional.of(version));
		when(diaRutinaRepository.findByVersionIdOrderByOrden(version.getId())).thenReturn(List.of(dia1, dia2));
		when(ejercicioRutinaRepository.findDeLaVersion(version.getId())).thenReturn(List.of(e1, e3, e2));

		RutinaResponse respuesta = service.vigentePropia(alumno.getId()).orElseThrow();

		assertThat(respuesta.version()).isEqualTo(3);
		assertThat(respuesta.dias()).extracting("nombre").containsExactly("Día 1", "Día 2");
		assertThat(respuesta.dias().get(0).ejercicios()).extracting("id").containsExactly(e1.getId(), e2.getId());
		assertThat(respuesta.dias().get(1).ejercicios()).extracting("id").containsExactly(e3.getId());
		assertThat(respuesta.dias().get(0).ejercicios().get(0).cargaSugeridaKg()).isNull();
	}

	// ---- concurrencia ----

	@Test
	void unaViolacionDelIndiceDeUnaSolaVigenteSeTraduceAConflicto() {
		Rutina rutina = rutinaExistente();
		when(rutinaRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.of(rutina));
		when(versionRutinaRepository.findFirstByRutinaIdOrderByNumeroDesc(rutina.getId()))
				.thenReturn(Optional.of(versionVigente(rutina, 1)));
		when(versionRutinaRepository.saveAndFlush(any(VersionRutina.class)))
				.thenThrow(violacionDeConstraint("uq_version_rutina_vigente"));

		assertThatThrownBy(() -> service.guardar(coach.getId(), alumno.getId(), rutinaDeUnDia()))
				.isInstanceOf(ConflictoDeConcurrenciaException.class);
	}

	@Test
	void siNoSeObtieneElLockATiempoSeRespondeConflicto() {
		when(rutinaRepository.buscarParaGuardar(alumno.getId()))
				.thenThrow(new PessimisticLockingFailureException("lock timeout"));

		assertThatThrownBy(() -> service.guardar(coach.getId(), alumno.getId(), rutinaDeUnDia()))
				.isInstanceOf(ConflictoDeConcurrenciaException.class);
	}

	@Test
	void siLaBaseRechazaNombresDeDiaRepetidosSeRespondeValidacionYNoUnErrorInterno() {
		when(rutinaRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.empty());
		when(diaRutinaRepository.saveAllAndFlush(anyCollection()))
				.thenThrow(violacionDeConstraint("uq_dia_rutina_nombre"));

		assertThatThrownBy(() -> service.guardar(coach.getId(), alumno.getId(), rutinaDeUnDia()))
				.isInstanceOf(ValidacionException.class).hasMessageContaining("nombre distinto");
		verify(ejercicioRutinaRepository, never()).saveAll(anyCollection());
	}

	@Test
	void unaViolacionDeOtraRestriccionNoSeDisfrazaDeConflicto() {
		when(rutinaRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.empty());
		when(rutinaRepository.saveAndFlush(any(Rutina.class))).thenThrow(violacionDeConstraint("fk_rutina_alumno"));

		assertThatThrownBy(() -> service.guardar(coach.getId(), alumno.getId(), rutinaDeUnDia()))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	private static DataIntegrityViolationException violacionDeConstraint(String nombre) {
		return new DataIntegrityViolationException("violación",
				new ConstraintViolationException("violación", null, nombre));
	}
}
