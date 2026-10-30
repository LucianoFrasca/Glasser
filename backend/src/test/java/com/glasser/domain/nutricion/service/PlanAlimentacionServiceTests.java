package com.glasser.domain.nutricion.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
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
import java.util.ArrayList;
import java.util.Collection;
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
import com.glasser.domain.nutricion.dto.AlimentoPlanificadoRequest;
import com.glasser.domain.nutricion.dto.ComidaPlanificadaRequest;
import com.glasser.domain.nutricion.dto.DiaPlanRequest;
import com.glasser.domain.nutricion.dto.GuardarPlanAlimentacionRequest;
import com.glasser.domain.nutricion.dto.PlanAlimentacionResponse;
import com.glasser.domain.nutricion.entity.Alimento;
import com.glasser.domain.nutricion.entity.AlimentoPlanificadoComida;
import com.glasser.domain.nutricion.entity.ComidaPlanificada;
import com.glasser.domain.nutricion.entity.DiaPlan;
import com.glasser.domain.nutricion.entity.DiaSemana;
import com.glasser.domain.nutricion.entity.FuenteAlimento;
import com.glasser.domain.nutricion.entity.PlanAlimentacion;
import com.glasser.domain.nutricion.entity.VersionPlan;
import com.glasser.domain.nutricion.repository.AlimentoPlanificadoComidaRepository;
import com.glasser.domain.nutricion.repository.AlimentoRepository;
import com.glasser.domain.nutricion.repository.ComidaPlanificadaRepository;
import com.glasser.domain.nutricion.repository.DiaPlanRepository;
import com.glasser.domain.nutricion.repository.PlanAlimentacionRepository;
import com.glasser.domain.nutricion.repository.VersionPlanRepository;
import com.glasser.shared.error.ConflictoDeConcurrenciaException;
import com.glasser.shared.error.RecursoNoEncontradoException;
import com.glasser.shared.error.ValidacionException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PlanAlimentacionServiceTests {

	@Mock
	private AlumnoRepository alumnoRepository;
	@Mock
	private PlanAlimentacionRepository planRepository;
	@Mock
	private VersionPlanRepository versionRepository;
	@Mock
	private DiaPlanRepository diaRepository;
	@Mock
	private ComidaPlanificadaRepository comidaRepository;
	@Mock
	private AlimentoPlanificadoComidaRepository alimentoPlanificadoRepository;
	@Mock
	private AlimentoRepository alimentoRepository;

	private final Clock clock = Clock.fixed(Instant.parse("2026-10-23T15:00:00Z"), ZoneOffset.UTC);

	private PlanAlimentacionService service;
	private Coach coach;
	private Alumno alumno;
	private Alimento pollo;
	private Alimento arroz;

	@BeforeEach
	void setUp() {
		service = new PlanAlimentacionService(alumnoRepository, planRepository, versionRepository, diaRepository,
				comidaRepository, alimentoPlanificadoRepository, alimentoRepository, clock);
		coach = coach();
		alumno = alumno(coach, EstadoAlumno.ACTIVO);
		// Por 1 porción: pollo 165 kcal / 31 P / 0 C / 3,6 G; arroz 130 kcal / 2,7 P / 28 C / 0,3 G.
		pollo = alimento("Pechuga de pollo", FuenteAlimento.CURADURIA, null, "100", "165", "31", "0", "3.6");
		arroz = alimento("Arroz blanco cocido", FuenteAlimento.CURADURIA, null, "100", "130", "2.7", "28", "0.3");
		when(alumnoRepository.findByIdAndCoachId(alumno.getId(), coach.getId())).thenReturn(Optional.of(alumno));
		when(alumnoRepository.findById(alumno.getId())).thenReturn(Optional.of(alumno));
		when(alimentoRepository.findVisiblesConPorcionesByIdIn(anyCollection(), eq(usuarioDelCoach())))
				.thenAnswer(inv -> disponibles(inv.getArgument(0), pollo, arroz));
		when(planRepository.saveAndFlush(any(PlanAlimentacion.class))).thenAnswer(inv -> conId(inv.getArgument(0)));
		when(versionRepository.saveAndFlush(any(VersionPlan.class))).thenAnswer(inv -> conId(inv.getArgument(0)));
		when(diaRepository.saveAllAndFlush(anyCollection())).thenAnswer(inv -> conIds(inv.getArgument(0)));
		when(comidaRepository.saveAllAndFlush(anyCollection())).thenAnswer(inv -> conIds(inv.getArgument(0)));
		when(alimentoPlanificadoRepository.saveAll(anyCollection())).thenAnswer(inv -> conIds(inv.getArgument(0)));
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

	private UUID usuarioDelCoach() {
		return coach.getUsuario().getId();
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

	private Alimento alimento(String nombre, FuenteAlimento fuente, UUID creador, String gramos, String kcal,
			String proteinas, String carbohidratos, String grasas) {
		Alimento alimento = new Alimento(nombre, null, null, fuente, creador, clock.instant());
		alimento.agregarPorcionBase("1 porción", new BigDecimal(gramos), new BigDecimal(kcal),
				new BigDecimal(proteinas), new BigDecimal(carbohidratos), new BigDecimal(grasas));
		conId(alimento);
		alimento.getPorciones().forEach(PlanAlimentacionServiceTests::conId);
		return alimento;
	}

	/** Lo que devuelve el repositorio: solo los alimentos conocidos que están en la lista pedida. */
	private static List<Alimento> disponibles(Collection<UUID> ids, Alimento... conocidos) {
		return java.util.Arrays.stream(conocidos).filter(a -> ids.contains(a.getId())).toList();
	}

	private static UUID porcionDe(Alimento alimento) {
		return alimento.getPorciones().get(0).getId();
	}

	private static AlimentoPlanificadoRequest item(Alimento alimento, String cantidad) {
		return new AlimentoPlanificadoRequest(alimento.getId(), porcionDe(alimento), new BigDecimal(cantidad));
	}

	private static ComidaPlanificadaRequest comida(String nombre, AlimentoPlanificadoRequest... items) {
		return new ComidaPlanificadaRequest(nombre, List.of(items));
	}

	private static DiaPlanRequest dia(DiaSemana dia, ComidaPlanificadaRequest... comidas) {
		return new DiaPlanRequest(dia, List.of(comidas));
	}

	private static GuardarPlanAlimentacionRequest plan(DiaPlanRequest... dias) {
		return new GuardarPlanAlimentacionRequest(List.of(dias));
	}

	private GuardarPlanAlimentacionRequest planDeUnDia() {
		return plan(dia(DiaSemana.LUNES, comida("Desayuno", item(pollo, "1"))));
	}

	private PlanAlimentacionResponse guardar(GuardarPlanAlimentacionRequest request) {
		return service.guardar(coach.getId(), usuarioDelCoach(), alumno.getId(), request);
	}

	private PlanAlimentacion planExistente() {
		return conId(new PlanAlimentacion(alumno, Instant.parse("2026-10-01T10:00:00Z")));
	}

	private VersionPlan versionVigente(PlanAlimentacion plan, int numero) {
		return conId(new VersionPlan(plan, numero, Instant.parse("2026-10-01T10:00:00Z")));
	}

	private static DataIntegrityViolationException violacionDeConstraint(String nombre) {
		return new DataIntegrityViolationException("violación", new ConstraintViolationException("violación", null, nombre));
	}

	// ---- versionado ----

	@Test
	void primerGuardadoCreaElPlanYLaVersion1() {
		when(planRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.empty());

		PlanAlimentacionResponse respuesta = guardar(planDeUnDia());

		assertThat(respuesta.version()).isEqualTo(1);
		assertThat(respuesta.versionId()).isNotNull();
		assertThat(respuesta.fechaInicio()).isEqualTo(clock.instant());
		verify(planRepository).saveAndFlush(any(PlanAlimentacion.class));
		ArgumentCaptor<VersionPlan> version = ArgumentCaptor.forClass(VersionPlan.class);
		verify(versionRepository).saveAndFlush(version.capture());
		assertThat(version.getValue().getNumero()).isEqualTo(1);
		assertThat(version.getValue().estaVigente()).isTrue();
		verify(versionRepository, never()).findFirstByPlanIdOrderByNumeroDesc(any());
	}

	@Test
	void guardarConPlanPrevioCierraLaVersionVigenteYCreaLaVersion2() {
		PlanAlimentacion plan = planExistente();
		VersionPlan v1 = versionVigente(plan, 1);
		when(planRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.of(plan));
		when(versionRepository.findFirstByPlanIdOrderByNumeroDesc(plan.getId())).thenReturn(Optional.of(v1));

		PlanAlimentacionResponse respuesta = guardar(planDeUnDia());

		assertThat(respuesta.version()).isEqualTo(2);
		assertThat(v1.getFechaFin()).isEqualTo(clock.instant());
		ArgumentCaptor<VersionPlan> guardadas = ArgumentCaptor.forClass(VersionPlan.class);
		// La v1 se cierra y se persiste antes de insertar la v2 (si no, chocan con el índice de una sola vigente).
		verify(versionRepository, times(2)).saveAndFlush(guardadas.capture());
		assertThat(guardadas.getAllValues().get(0)).isSameAs(v1);
		assertThat(guardadas.getAllValues().get(1).getNumero()).isEqualTo(2);
		assertThat(guardadas.getAllValues().get(1).estaVigente()).isTrue();
		verify(planRepository, never()).saveAndFlush(any(PlanAlimentacion.class));
	}

	@Test
	void cadaGuardadoCreaDiasComidasYAlimentosNuevosAtadosALaVersionNuevaSinTocarLosDeLaAnterior() {
		PlanAlimentacion plan = planExistente();
		VersionPlan v1 = versionVigente(plan, 1);
		when(planRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.of(plan));
		when(versionRepository.findFirstByPlanIdOrderByNumeroDesc(plan.getId())).thenReturn(Optional.of(v1));

		PlanAlimentacionResponse respuesta = guardar(planDeUnDia());

		ArgumentCaptor<Collection<DiaPlan>> dias = captorDeDias();
		verify(diaRepository).saveAllAndFlush(dias.capture());
		assertThat(dias.getValue()).hasSize(1).allSatisfy(d -> {
			assertThat(d.getVersion()).isNotSameAs(v1);
			assertThat(d.getVersion().getNumero()).isEqualTo(2);
		});
		// Nada se actualiza ni se borra: solo se agregan filas.
		verify(diaRepository, never()).deleteAll(any());
		verify(comidaRepository, never()).deleteAll(any());
		verify(alimentoPlanificadoRepository, never()).deleteAll(any());
		assertThat(respuesta.dias().get(0).comidas().get(0).alimentos().get(0).id()).isNotNull();
	}

	// ---- macros y totales ----

	@Test
	void totalesPorDiaSumanCantidadPorMacrosDeLaPorcionConEscala2YHalfUp() {
		when(planRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.empty());
		Alimento raro = alimento("Barra", FuenteAlimento.CURADURIA, null, "30", "33.33", "1.11", "2.22", "0.05");
		when(alimentoRepository.findVisiblesConPorcionesByIdIn(anyCollection(), eq(usuarioDelCoach())))
				.thenAnswer(inv -> disponibles(inv.getArgument(0), pollo, arroz, raro));

		PlanAlimentacionResponse respuesta = guardar(plan(dia(DiaSemana.MIERCOLES,
				comida("Almuerzo", item(pollo, "2"), item(arroz, "1.5")),
				comida("Merienda", item(raro, "1.5")))));

		var almuerzo = respuesta.dias().get(0).comidas().get(0);
		// pollo x2 = 330 / 62 / 0 / 7,20 ; arroz x1,5 = 195 / 4,05 / 42 / 0,45
		assertThat(almuerzo.alimentos().get(0).macros().kcal()).isEqualByComparingTo("330.00");
		assertThat(almuerzo.alimentos().get(1).macros().proteinas()).isEqualByComparingTo("4.05");
		var merienda = respuesta.dias().get(0).comidas().get(1);
		// 33,33 x 1,5 = 49,995 -> 50,00 ; 0,05 x 1,5 = 0,075 -> 0,08 (HALF_UP)
		assertThat(merienda.alimentos().get(0).macros().kcal()).isEqualByComparingTo("50.00");
		assertThat(merienda.alimentos().get(0).macros().grasas()).isEqualByComparingTo("0.08");
		var totales = respuesta.dias().get(0).totales();
		assertThat(totales.kcal()).isEqualByComparingTo("575.00");
		assertThat(totales.proteinas()).isEqualByComparingTo("67.72");
		assertThat(totales.carbohidratos()).isEqualByComparingTo("45.33");
		assertThat(totales.grasas()).isEqualByComparingTo("7.73");
		assertThat(totales.kcal().scale()).isEqualTo(2);
		ArgumentCaptor<Collection<DiaPlan>> dias = captorDeDias();
		verify(diaRepository).saveAllAndFlush(dias.capture());
		DiaPlan guardado = dias.getValue().iterator().next();
		assertThat(guardado.getKcal()).isEqualByComparingTo("575.00");
		assertThat(guardado.getGrasas()).isEqualByComparingTo("7.73");
	}

	@Test
	void unDiaSinComidasQuedaConTotalesEnCeroYNuncaNull() {
		when(planRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.empty());

		PlanAlimentacionResponse respuesta = guardar(plan(
				dia(DiaSemana.LUNES, comida("Desayuno", item(pollo, "1"))),
				dia(DiaSemana.DOMINGO)));

		var descanso = respuesta.dias().get(1);
		assertThat(descanso.diaSemana()).isEqualTo(DiaSemana.DOMINGO);
		assertThat(descanso.comidas()).isEmpty();
		assertThat(descanso.totales().kcal()).isEqualByComparingTo("0");
		assertThat(descanso.totales().proteinas()).isNotNull();
		assertThat(descanso.totales().carbohidratos()).isNotNull();
		assertThat(descanso.totales().grasas()).isNotNull();
	}

	@Test
	void diasDistintosGuardanComidasDistintasYSeDevuelvenEnOrdenDeSemana() {
		when(planRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.empty());

		PlanAlimentacionResponse respuesta = guardar(plan(
				dia(DiaSemana.VIERNES, comida("Cena", item(arroz, "1"))),
				dia(DiaSemana.LUNES, comida("Desayuno", item(pollo, "1")), comida("Almuerzo", item(arroz, "2")))));

		assertThat(respuesta.dias()).extracting(d -> d.diaSemana()).containsExactly(DiaSemana.LUNES, DiaSemana.VIERNES);
		assertThat(respuesta.dias().get(0).comidas()).extracting(c -> c.nombre()).containsExactly("Desayuno", "Almuerzo");
		assertThat(respuesta.dias().get(1).comidas()).extracting(c -> c.nombre()).containsExactly("Cena");
		assertThat(respuesta.dias().get(0).totales().kcal()).isEqualByComparingTo("425.00");
		assertThat(respuesta.dias().get(1).totales().kcal()).isEqualByComparingTo("130.00");
	}

	@Test
	void lasComidasConElMismoNombreEnDiasDistintosSonValidas() {
		when(planRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.empty());

		PlanAlimentacionResponse respuesta = guardar(plan(
				dia(DiaSemana.LUNES, comida("Desayuno", item(pollo, "1"))),
				dia(DiaSemana.MARTES, comida("Desayuno", item(arroz, "1")))));

		assertThat(respuesta.dias()).hasSize(2);
	}

	@Test
	void elNombreDeLaComidaSeGuardaSinEspaciosSobrantes() {
		when(planRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.empty());

		PlanAlimentacionResponse respuesta = guardar(plan(dia(DiaSemana.LUNES, comida("  Desayuno  ", item(pollo, "1")))));

		assertThat(respuesta.dias().get(0).comidas().get(0).nombre()).isEqualTo("Desayuno");
	}

	// ---- reglas de negocio ----

	@Test
	void unDiaRepetidoEnElMismoPlanSeRechazaYNoCierraNada() {
		PlanAlimentacion plan = planExistente();
		when(planRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.of(plan));

		assertThatThrownBy(() -> guardar(plan(
				dia(DiaSemana.LUNES, comida("Desayuno", item(pollo, "1"))),
				dia(DiaSemana.LUNES, comida("Cena", item(arroz, "1"))))))
				.isInstanceOf(ValidacionException.class).hasMessageContaining("repite un día de la semana");

		verifyNoInteractions(versionRepository);
	}

	@Test
	void unPlanSinNingunaComidaEnNingunDiaSeRechaza() {
		assertThatThrownBy(() -> guardar(plan(dia(DiaSemana.LUNES), dia(DiaSemana.MARTES))))
				.isInstanceOf(ValidacionException.class).hasMessageContaining("al menos una comida");
	}

	@Test
	void unPlanSinDiasOConMasDeSieteSeRechaza() {
		assertThatThrownBy(() -> guardar(new GuardarPlanAlimentacionRequest(List.of())))
				.isInstanceOf(ValidacionException.class);
		assertThatThrownBy(() -> guardar(new GuardarPlanAlimentacionRequest(null)))
				.isInstanceOf(ValidacionException.class);
		List<DiaPlanRequest> ocho = IntStream.range(0, 8)
				.mapToObj(i -> dia(DiaSemana.values()[i % 7], comida("Cena", item(pollo, "1")))).toList();
		assertThatThrownBy(() -> guardar(new GuardarPlanAlimentacionRequest(ocho)))
				.isInstanceOf(ValidacionException.class);
	}

	@Test
	void masDeOchoComidasPorDiaSeRechaza() {
		List<ComidaPlanificadaRequest> nueve = IntStream.range(0, 9)
				.mapToObj(i -> comida("Comida " + i, item(pollo, "1"))).toList();

		assertThatThrownBy(() -> guardar(plan(new DiaPlanRequest(DiaSemana.LUNES, nueve))))
				.isInstanceOf(ValidacionException.class).hasMessageContaining("más de 8 comidas");
	}

	@Test
	void ochoComidasPorDiaEsElMaximoValido() {
		when(planRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.empty());
		List<ComidaPlanificadaRequest> ocho = IntStream.range(0, 8)
				.mapToObj(i -> comida("Comida " + i, item(pollo, "1"))).toList();

		PlanAlimentacionResponse respuesta = guardar(plan(new DiaPlanRequest(DiaSemana.LUNES, ocho)));

		assertThat(respuesta.dias().get(0).comidas()).hasSize(8);
	}

	@Test
	void unaComidaConCeroOMasDeVeinteAlimentosSeRechaza() {
		assertThatThrownBy(() -> guardar(plan(dia(DiaSemana.LUNES, new ComidaPlanificadaRequest("Cena", List.of())))))
				.isInstanceOf(ValidacionException.class).hasMessageContaining("al menos un alimento");
		assertThatThrownBy(() -> guardar(plan(dia(DiaSemana.LUNES, new ComidaPlanificadaRequest("Cena", null)))))
				.isInstanceOf(ValidacionException.class);
		List<AlimentoPlanificadoRequest> veintiuno = IntStream.range(0, 21)
				.mapToObj(i -> item(pollo, "1")).toList();
		assertThatThrownBy(() -> guardar(plan(dia(DiaSemana.LUNES, new ComidaPlanificadaRequest("Cena", veintiuno)))))
				.isInstanceOf(ValidacionException.class).hasMessageContaining("más de 20 alimentos");
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "   ", "Cena\u0000", "\tCena", "Ce\nna", "Ce‮na", " ", "  ", " ", "  " })
	void unNombreDeComidaVacioOConCaracteresDeControlODeFormatoSeRechaza(String nombre) {
		assertThatThrownBy(() -> guardar(plan(dia(DiaSemana.LUNES, comida(nombre, item(pollo, "1"))))))
				.isInstanceOf(ValidacionException.class);
	}

	@Test
	void elNombreDeComidaAdmiteHasta60CaracteresYRechazaMas() {
		when(planRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.empty());

		assertThat(guardar(plan(dia(DiaSemana.LUNES, comida("a".repeat(60), item(pollo, "1"))))).dias()).hasSize(1);
		assertThatThrownBy(() -> guardar(plan(dia(DiaSemana.LUNES, comida("a".repeat(61), item(pollo, "1"))))))
				.isInstanceOf(ValidacionException.class);
	}

	@Test
	void dosComidasConElMismoNombreEnUnDiaSeRechazanSinImportarMayusculasNiEspacios() {
		assertThatThrownBy(() -> guardar(plan(dia(DiaSemana.LUNES,
				comida("Desayuno", item(pollo, "1")), comida("  DESAYUNO ", item(arroz, "1"))))))
				.isInstanceOf(ValidacionException.class).hasMessageContaining("mismo nombre");
	}

	@ParameterizedTest
	@ValueSource(strings = { "0", "-1", "0.00", "10000", "9999.991", "1.234" })
	void unaCantidadFueraDeRangoOConMasDeDosDecimalesSeRechaza(String cantidad) {
		assertThatThrownBy(() -> guardar(plan(dia(DiaSemana.LUNES, comida("Cena", item(pollo, cantidad))))))
				.isInstanceOf(ValidacionException.class).hasMessageContaining("cantidad");
	}

	@ParameterizedTest
	@ValueSource(strings = { "0.01", "1.5", "1.50", "9999.99" })
	void lasCantidadesEnRangoSeAceptan(String cantidad) {
		when(planRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.empty());

		assertThat(guardar(plan(dia(DiaSemana.LUNES, comida("Cena", item(pollo, cantidad))))).dias()).hasSize(1);
	}

	@Test
	void unAlimentoRepetidoDentroDeLaMismaComidaSeRechazaPeroPuedeEstarEnOtraComida() {
		when(planRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.empty());

		assertThatThrownBy(() -> guardar(plan(dia(DiaSemana.LUNES, comida("Cena", item(pollo, "1"), item(pollo, "2"))))))
				.isInstanceOf(ValidacionException.class).hasMessageContaining("repite un alimento");
		assertThat(guardar(plan(dia(DiaSemana.LUNES, comida("Almuerzo", item(pollo, "1")),
				comida("Cena", item(pollo, "1"))))).dias()).hasSize(1);
	}

	// ---- alimentos disponibles ----

	@Test
	void unAlimentoInexistenteOManualAjenoDaElMismoErrorDeValidacion() {
		UUID inexistente = UUID.randomUUID();
		Alimento manualAjeno = alimento("Mi receta", FuenteAlimento.MANUAL, UUID.randomUUID(), "100", "1", "1", "1", "1");
		// El repositorio solo devuelve los visibles para el coach: ni el inexistente ni el manual ajeno aparecen.
		ValidacionException porInexistente = catchValidacion(() -> guardar(plan(dia(DiaSemana.LUNES,
				comida("Cena", new AlimentoPlanificadoRequest(inexistente, UUID.randomUUID(), BigDecimal.ONE))))));
		ValidacionException porManualAjeno = catchValidacion(() -> guardar(plan(dia(DiaSemana.LUNES,
				comida("Cena", item(manualAjeno, "1"))))));

		assertThat(porInexistente).isNotNull();
		assertThat(porManualAjeno).isNotNull();
		assertThat(porManualAjeno.getMessage()).isEqualTo(porInexistente.getMessage());
		verifyNoInteractions(versionRepository, planRepository);
	}

	@Test
	void unAlimentoManualDelPropioCoachSeAcepta() {
		when(planRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.empty());
		Alimento propio = alimento("Mi receta", FuenteAlimento.MANUAL, usuarioDelCoach(), "100", "200", "10", "20", "5");
		when(alimentoRepository.findVisiblesConPorcionesByIdIn(anyCollection(), eq(usuarioDelCoach())))
				.thenAnswer(inv -> disponibles(inv.getArgument(0), propio));

		PlanAlimentacionResponse respuesta = guardar(plan(dia(DiaSemana.LUNES, comida("Cena", item(propio, "1")))));

		assertThat(respuesta.dias().get(0).comidas().get(0).alimentos().get(0).nombre()).isEqualTo("Mi receta");
	}

	@Test
	void laVisibilidadDeLosAlimentosSeConsultaConElUsuarioDelTokenYNoConUnIdDelRequest() {
		when(planRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.empty());

		guardar(planDeUnDia());

		verify(alimentoRepository).findVisiblesConPorcionesByIdIn(anyCollection(), eq(usuarioDelCoach()));
	}

	@Test
	void unaPorcionDeOtroAlimentoSeRechaza() {
		AlimentoPlanificadoRequest cruzada = new AlimentoPlanificadoRequest(pollo.getId(), porcionDe(arroz), BigDecimal.ONE);

		assertThatThrownBy(() -> guardar(plan(dia(DiaSemana.LUNES, comida("Cena", cruzada)))))
				.isInstanceOf(ValidacionException.class).hasMessageContaining("porciones");
		verifyNoInteractions(versionRepository, planRepository);
	}

	// ---- aislamiento y estado del alumno ----

	@Test
	void elCoachDeOtroAlumnoRecibeNoEncontradoAlGuardarYAlLeerSinTocarNada() {
		Coach otroCoach = coach();
		UUID coachB = otroCoach.getId();

		assertThatThrownBy(() -> service.guardar(coachB, otroCoach.getUsuario().getId(), alumno.getId(), planDeUnDia()))
				.isInstanceOf(RecursoNoEncontradoException.class);
		assertThatThrownBy(() -> service.vigenteDelCoach(coachB, alumno.getId()))
				.isInstanceOf(RecursoNoEncontradoException.class);

		verifyNoInteractions(planRepository, versionRepository, diaRepository, comidaRepository,
				alimentoPlanificadoRepository, alimentoRepository);
	}

	@Test
	void unAlumnoInexistenteDaElMismoMensajeQueUnoAjeno() {
		Coach otroCoach = coach();
		RecursoNoEncontradoException ajeno = catchNoEncontrado(() -> service.vigenteDelCoach(otroCoach.getId(), alumno.getId()));
		RecursoNoEncontradoException inexistente = catchNoEncontrado(
				() -> service.vigenteDelCoach(coach.getId(), UUID.randomUUID()));

		assertThat(ajeno.getMessage()).isEqualTo(inexistente.getMessage());
	}

	@Test
	void unAlumnoEnBajaSeTrataComoInexistenteParaElCoachYParaElPropioAlumno() {
		ReflectionTestUtils.setField(alumno, "estado", EstadoAlumno.BAJA);

		assertThatThrownBy(() -> guardar(planDeUnDia())).isInstanceOf(RecursoNoEncontradoException.class);
		assertThatThrownBy(() -> service.vigenteDelCoach(coach.getId(), alumno.getId()))
				.isInstanceOf(RecursoNoEncontradoException.class);
		assertThatThrownBy(() -> service.vigentePropio(alumno.getId())).isInstanceOf(RecursoNoEncontradoException.class);
		verifyNoInteractions(planRepository, versionRepository);
	}

	@Test
	void unAlumnoInexistenteNoPuedeLeerPlan() {
		assertThatThrownBy(() -> service.vigentePropio(UUID.randomUUID())).isInstanceOf(RecursoNoEncontradoException.class);
	}

	@ParameterizedTest
	@ValueSource(strings = { "INVITADO", "ACTIVO", "PAUSADO" })
	void unAlumnoInvitadoActivoOPausadoTienePlan(String estado) {
		ReflectionTestUtils.setField(alumno, "estado", EstadoAlumno.valueOf(estado));
		when(planRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.empty());

		assertThat(guardar(planDeUnDia()).version()).isEqualTo(1);
	}

	// ---- lectura ----

	@Test
	void sinPlanLaLecturaDevuelveVacioParaElCoachYParaElAlumno() {
		when(versionRepository.findByPlanAlumnoIdAndFechaFinIsNull(alumno.getId())).thenReturn(Optional.empty());

		assertThat(service.vigenteDelCoach(coach.getId(), alumno.getId())).isEmpty();
		assertThat(service.vigentePropio(alumno.getId())).isEmpty();
	}

	@Test
	void laLecturaDevuelveLaVersionVigenteConMacrosCalculadosYTotalesGuardados() {
		PlanAlimentacion plan = planExistente();
		VersionPlan v2 = versionVigente(plan, 2);
		DiaPlan martes = conId(new DiaPlan(v2, DiaSemana.MARTES, new BigDecimal("130.00"), new BigDecimal("2.70"),
				new BigDecimal("28.00"), new BigDecimal("0.30")));
		DiaPlan lunes = conId(new DiaPlan(v2, DiaSemana.LUNES, new BigDecimal("330.00"), new BigDecimal("62.00"),
				new BigDecimal("0.00"), new BigDecimal("7.20")));
		ComidaPlanificada almuerzo = conId(new ComidaPlanificada(lunes, "Almuerzo", 0));
		AlimentoPlanificadoComida polloX2 = conId(
				new AlimentoPlanificadoComida(almuerzo, pollo, pollo.getPorciones().get(0), new BigDecimal("2.00"), 0));
		when(versionRepository.findByPlanAlumnoIdAndFechaFinIsNull(alumno.getId())).thenReturn(Optional.of(v2));
		when(diaRepository.findByVersionId(v2.getId())).thenReturn(List.of(martes, lunes));
		when(comidaRepository.findDeLaVersion(v2.getId())).thenReturn(List.of(almuerzo));
		when(alimentoPlanificadoRepository.findDeLaVersion(v2.getId())).thenReturn(List.of(polloX2));

		PlanAlimentacionResponse respuesta = service.vigentePropio(alumno.getId()).orElseThrow();

		assertThat(respuesta.version()).isEqualTo(2);
		assertThat(respuesta.versionId()).isEqualTo(v2.getId());
		assertThat(respuesta.dias()).extracting(d -> d.diaSemana()).containsExactly(DiaSemana.LUNES, DiaSemana.MARTES);
		assertThat(respuesta.dias().get(0).totales().kcal()).isEqualByComparingTo("330.00");
		assertThat(respuesta.dias().get(1).comidas()).isEmpty();
		var alimento = respuesta.dias().get(0).comidas().get(0).alimentos().get(0);
		assertThat(alimento.nombre()).isEqualTo("Pechuga de pollo");
		assertThat(alimento.porcionDescripcion()).isEqualTo("1 porción");
		assertThat(alimento.porcionGramos()).isEqualByComparingTo("100");
		assertThat(alimento.cantidad()).isEqualByComparingTo("2");
		assertThat(alimento.macros().kcal()).isEqualByComparingTo("330.00");
		assertThat(alimento.macros().grasas()).isEqualByComparingTo("7.20");
		// pollo x2 = 330 / 7,20: una porción entera son 165 / 3,60
		assertThat(alimento.macrosPorcion().kcal()).isEqualByComparingTo("165.00");
		assertThat(alimento.macrosPorcion().grasas()).isEqualByComparingTo("3.60");
	}

	// ---- concurrencia ----

	@Test
	void siNoSeObtieneElLockATiempoSeRespondeConflicto() {
		when(planRepository.buscarParaGuardar(alumno.getId()))
				.thenThrow(new PessimisticLockingFailureException("lock timeout"));

		assertThatThrownBy(() -> guardar(planDeUnDia())).isInstanceOf(ConflictoDeConcurrenciaException.class);
	}

	@Test
	void siDosGuardadosCreanElPlanAlMismoTiempoElPerdedorRecibeConflicto() {
		when(planRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.empty());
		when(planRepository.saveAndFlush(any(PlanAlimentacion.class)))
				.thenThrow(violacionDeConstraint("uq_plan_alimentacion_alumno"));

		assertThatThrownBy(() -> guardar(planDeUnDia())).isInstanceOf(ConflictoDeConcurrenciaException.class);
	}

	@Test
	void otraViolacionDeIntegridadAlAbrirLaVersionNoSeTraduceAConflicto() {
		when(planRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.empty());
		when(planRepository.saveAndFlush(any(PlanAlimentacion.class))).thenThrow(violacionDeConstraint("otra"));

		assertThatThrownBy(() -> guardar(planDeUnDia())).isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void siLaBaseRechazaNombresDeComidaRepetidosSeRespondeValidacionYNoUnErrorInterno() {
		when(planRepository.buscarParaGuardar(alumno.getId())).thenReturn(Optional.empty());
		when(comidaRepository.saveAllAndFlush(anyCollection()))
				.thenThrow(violacionDeConstraint("uq_comida_planificada_nombre"));

		assertThatThrownBy(() -> guardar(planDeUnDia())).isInstanceOf(ValidacionException.class);
	}

	// ---- utilidades ----

	@SuppressWarnings("unchecked")
	private static ArgumentCaptor<Collection<DiaPlan>> captorDeDias() {
		return (ArgumentCaptor<Collection<DiaPlan>>) (ArgumentCaptor<?>) ArgumentCaptor.forClass(Collection.class);
	}

	private static ValidacionException catchValidacion(Runnable accion) {
		try {
			accion.run();
		}
		catch (ValidacionException e) {
			return e;
		}
		return null;
	}

	private static RecursoNoEncontradoException catchNoEncontrado(Runnable accion) {
		try {
			accion.run();
		}
		catch (RecursoNoEncontradoException e) {
			return e;
		}
		return null;
	}
}
