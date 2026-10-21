package com.glasser.domain.rutina.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.glasser.domain.alumno.entity.Alumno;
import com.glasser.domain.alumno.entity.EstadoAlumno;
import com.glasser.domain.alumno.repository.AlumnoRepository;
import com.glasser.domain.ejercicio.entity.Ejercicio;
import com.glasser.domain.ejercicio.repository.EjercicioRepository;
import com.glasser.domain.rutina.dto.DiaRutinaRequest;
import com.glasser.domain.rutina.dto.DiaRutinaResponse;
import com.glasser.domain.rutina.dto.EjercicioRutinaRequest;
import com.glasser.domain.rutina.dto.EjercicioRutinaResponse;
import com.glasser.domain.rutina.dto.GuardarRutinaRequest;
import com.glasser.domain.rutina.dto.LimitesRutina;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Rutinas versionadas (RF-02). Guardar nunca modifica el pasado: cierra la versión vigente y crea una
 * versión nueva completa, con días y ejercicios de ids nuevos, todo en la misma transacción.
 */
@Service
public class RutinaService {

	/** Restricciones únicas que se violan cuando dos guardados del mismo alumno se pisan. */
	private static final Set<String> CONSTRAINTS_DE_CONCURRENCIA = Set.of("uq_rutina_alumno",
			"uq_version_rutina_numero", "uq_version_rutina_vigente");

	/** Última barrera de "nombres de día únicos": la base normaliza mayúsculas distinto que Java. */
	private static final String CONSTRAINT_NOMBRE_DE_DIA = "uq_dia_rutina_nombre";
	private static final String MENSAJE_NOMBRES_REPETIDOS = "Hay dos días con el mismo nombre. Cada día tiene que tener un nombre distinto.";

	private static final Pattern NOMBRE_SIN_CONTROL = Pattern.compile(LimitesRutina.SIN_CARACTERES_DE_CONTROL);
	private static final Pattern NOTA_SIN_CONTROL = Pattern
			.compile(LimitesRutina.SIN_CARACTERES_DE_CONTROL_SALVO_SALTOS);

	private static final int ESCALA_CARGA = 2;

	private final AlumnoRepository alumnoRepository;
	private final RutinaRepository rutinaRepository;
	private final VersionRutinaRepository versionRutinaRepository;
	private final DiaRutinaRepository diaRutinaRepository;
	private final EjercicioRutinaRepository ejercicioRutinaRepository;
	private final EjercicioRepository ejercicioRepository;
	private final Clock clock;

	public RutinaService(AlumnoRepository alumnoRepository, RutinaRepository rutinaRepository,
			VersionRutinaRepository versionRutinaRepository, DiaRutinaRepository diaRutinaRepository,
			EjercicioRutinaRepository ejercicioRutinaRepository, EjercicioRepository ejercicioRepository,
			Clock clock) {
		this.alumnoRepository = alumnoRepository;
		this.rutinaRepository = rutinaRepository;
		this.versionRutinaRepository = versionRutinaRepository;
		this.diaRutinaRepository = diaRutinaRepository;
		this.ejercicioRutinaRepository = ejercicioRutinaRepository;
		this.ejercicioRepository = ejercicioRepository;
		this.clock = clock;
	}

	/**
	 * Rutina vigente de un alumno del coach. Vacío si el alumno todavía no tiene rutina (no es un
	 * error: la API responde 204). Un alumno ajeno, inexistente o dado de baja lanza 404.
	 */
	@Transactional(readOnly = true)
	public Optional<RutinaResponse> vigenteDelCoach(UUID coachId, UUID alumnoId) {
		Alumno alumno = alumnoDelCoach(coachId, alumnoId);
		return vigenteDe(alumno.getId());
	}

	/** Rutina vigente del propio alumno; el {@code alumnoId} sale del token. Vacío si no tiene rutina. */
	@Transactional(readOnly = true)
	public Optional<RutinaResponse> vigentePropia(UUID alumnoId) {
		Alumno alumno = alumnoRepository.findById(alumnoId).filter(RutinaService::noEstaDeBaja)
				.orElseThrow(RecursoNoEncontradoException::new);
		return vigenteDe(alumno.getId());
	}

	/**
	 * Guarda la rutina completa como una versión nueva. Sin rutina previa crea el contenedor y la v1;
	 * con rutina, cierra la versión vigente y crea la siguiente. El lock sobre la fila de la rutina
	 * serializa guardados concurrentes del mismo alumno; si no se obtiene a tiempo, responde conflicto.
	 */
	@Transactional
	public RutinaResponse guardar(UUID coachId, UUID alumnoId, GuardarRutinaRequest request) {
		Alumno alumno = alumnoDelCoach(coachId, alumnoId);
		validar(request);
		Map<UUID, Ejercicio> catalogo = ejerciciosDelCatalogo(request);

		Instant ahora = clock.instant();
		VersionRutina version;
		try {
			version = abrirNuevaVersion(alumno, ahora);
		}
		catch (PessimisticLockingFailureException e) {
			throw new ConflictoDeConcurrenciaException();
		}
		catch (DataIntegrityViolationException e) {
			if (!CONSTRAINTS_DE_CONCURRENCIA.contains(constraintViolada(e))) {
				throw e;
			}
			throw new ConflictoDeConcurrenciaException();
		}

		List<DiaConEjercicios> contenido = new ArrayList<>();
		for (int i = 0; i < request.dias().size(); i++) {
			DiaRutinaRequest diaRequest = request.dias().get(i);
			DiaRutina dia = new DiaRutina(version, diaRequest.nombre().trim(), i);
			List<EjercicioRutina> ejercicios = new ArrayList<>();
			for (int j = 0; j < diaRequest.ejercicios().size(); j++) {
				ejercicios.add(aEjercicioRutina(dia, diaRequest.ejercicios().get(j), j, catalogo));
			}
			contenido.add(new DiaConEjercicios(dia, ejercicios));
		}
		try {
			diaRutinaRepository.saveAllAndFlush(contenido.stream().map(DiaConEjercicios::dia).toList());
		}
		catch (DataIntegrityViolationException e) {
			if (!CONSTRAINT_NOMBRE_DE_DIA.equals(constraintViolada(e))) {
				throw e;
			}
			throw new ValidacionException(MENSAJE_NOMBRES_REPETIDOS);
		}
		ejercicioRutinaRepository.saveAll(contenido.stream().flatMap(c -> c.ejercicios().stream()).toList());
		return aResponse(version, contenido);
	}

	/**
	 * Cierra la versión vigente (si hay) y crea la siguiente, con flush entre las dos: Hibernate ejecuta
	 * los INSERT antes que los UPDATE, y sin el flush la versión nueva entraría mientras la anterior
	 * sigue abierta y chocaría con el índice de "una sola vigente".
	 */
	private VersionRutina abrirNuevaVersion(Alumno alumno, Instant ahora) {
		Optional<Rutina> existente = rutinaRepository.buscarParaGuardar(alumno.getId());
		if (existente.isEmpty()) {
			Rutina rutina = rutinaRepository.saveAndFlush(new Rutina(alumno, ahora));
			return versionRutinaRepository.saveAndFlush(new VersionRutina(rutina, 1, ahora));
		}
		Rutina rutina = existente.get();
		int numero = 1;
		Optional<VersionRutina> ultima = versionRutinaRepository.findFirstByRutinaIdOrderByNumeroDesc(rutina.getId());
		if (ultima.isPresent()) {
			VersionRutina anterior = ultima.get();
			numero = anterior.getNumero() + 1;
			if (anterior.estaVigente()) {
				anterior.cerrar(ahora);
				versionRutinaRepository.saveAndFlush(anterior);
			}
		}
		return versionRutinaRepository.saveAndFlush(new VersionRutina(rutina, numero, ahora));
	}

	private Optional<RutinaResponse> vigenteDe(UUID alumnoId) {
		return versionRutinaRepository.findByRutinaAlumnoIdAndFechaFinIsNull(alumnoId).map(version -> {
			Map<UUID, List<EjercicioRutina>> ejerciciosPorDia = ejercicioRutinaRepository
					.findDeLaVersion(version.getId()).stream()
					.collect(Collectors.groupingBy(er -> er.getDia().getId(), LinkedHashMap::new,
							Collectors.toList()));
			List<DiaConEjercicios> contenido = diaRutinaRepository.findByVersionIdOrderByOrden(version.getId())
					.stream()
					.map(dia -> new DiaConEjercicios(dia, ejerciciosPorDia.getOrDefault(dia.getId(), List.of())))
					.toList();
			return aResponse(version, contenido);
		});
	}

	private Alumno alumnoDelCoach(UUID coachId, UUID alumnoId) {
		return alumnoRepository.findByIdAndCoachId(alumnoId, coachId).filter(RutinaService::noEstaDeBaja)
				.orElseThrow(RecursoNoEncontradoException::new);
	}

	/** Un alumno dado de baja se trata como inexistente; INVITADO, ACTIVO y PAUSADO tienen rutina. */
	private static boolean noEstaDeBaja(Alumno alumno) {
		return alumno.getEstado() != EstadoAlumno.BAJA;
	}

	private Map<UUID, Ejercicio> ejerciciosDelCatalogo(GuardarRutinaRequest request) {
		Set<UUID> ids = request.dias().stream().flatMap(d -> d.ejercicios().stream())
				.map(EjercicioRutinaRequest::ejercicioId).collect(Collectors.toCollection(LinkedHashSet::new));
		Map<UUID, Ejercicio> catalogo = ejercicioRepository.findAllById(ids).stream()
				.collect(Collectors.toMap(Ejercicio::getId, Function.identity()));
		if (!catalogo.keySet().containsAll(ids)) {
			throw new ValidacionException("Alguno de los ejercicios elegidos no existe en el catálogo.");
		}
		return catalogo;
	}

	private static EjercicioRutina aEjercicioRutina(DiaRutina dia, EjercicioRutinaRequest request, int orden,
			Map<UUID, Ejercicio> catalogo) {
		BigDecimal carga = request.cargaSugeridaKg() == null ? null
				: request.cargaSugeridaKg().setScale(ESCALA_CARGA, RoundingMode.HALF_UP);
		return new EjercicioRutina(dia, catalogo.get(request.ejercicioId()), orden, request.series(),
				request.repeticionesMin(), request.repeticionesMax(), request.descansoSegundos(), carga,
				request.pideRir(), notaLimpia(request.nota()));
	}

	/** Se guarda trimmeada; una nota vacía o en blanco es null. */
	private static String notaLimpia(String nota) {
		if (nota == null || nota.isBlank()) {
			return null;
		}
		return nota.trim();
	}

	// ---- Reglas de negocio (RF-02) ----

	private static void validar(GuardarRutinaRequest request) {
		List<DiaRutinaRequest> dias = request == null ? null : request.dias();
		if (dias == null || dias.size() < LimitesRutina.DIAS_MIN || dias.size() > LimitesRutina.DIAS_MAX) {
			throw new ValidacionException("La rutina tiene que tener entre " + LimitesRutina.DIAS_MIN + " y "
					+ LimitesRutina.DIAS_MAX + " días.");
		}
		Set<String> nombresVistos = new HashSet<>();
		for (int i = 0; i < dias.size(); i++) {
			DiaRutinaRequest dia = dias.get(i);
			int numeroDeDia = i + 1;
			if (dia == null) {
				throw new ValidacionException("El día " + numeroDeDia + " está vacío.");
			}
			validarDia(dia, numeroDeDia, nombresVistos);
		}
	}

	private static void validarDia(DiaRutinaRequest dia, int numeroDeDia, Set<String> nombresVistos) {
		String nombre = dia.nombre() == null ? "" : dia.nombre().trim();
		if (nombre.isEmpty() || nombre.length() > LimitesRutina.NOMBRE_DIA_MAX) {
			throw new ValidacionException("El nombre del día " + numeroDeDia + " tiene que tener entre 1 y "
					+ LimitesRutina.NOMBRE_DIA_MAX + " caracteres.");
		}
		if (!NOMBRE_SIN_CONTROL.matcher(nombre).matches()) {
			throw new ValidacionException("El nombre del día " + numeroDeDia + " tiene caracteres no permitidos.");
		}
		if (!nombresVistos.add(nombre.toLowerCase(Locale.ROOT))) {
			throw new ValidacionException("Hay dos días con el nombre \"" + nombre + "\". Cada día tiene que tener un nombre distinto.");
		}
		List<EjercicioRutinaRequest> ejercicios = dia.ejercicios();
		if (ejercicios == null || ejercicios.isEmpty()) {
			throw new ValidacionException("El día " + numeroDeDia + " tiene que tener al menos un ejercicio.");
		}
		if (ejercicios.size() > LimitesRutina.EJERCICIOS_POR_DIA_MAX) {
			throw new ValidacionException("El día " + numeroDeDia + " no puede tener más de "
					+ LimitesRutina.EJERCICIOS_POR_DIA_MAX + " ejercicios.");
		}
		for (int j = 0; j < ejercicios.size(); j++) {
			validarEjercicio(ejercicios.get(j), numeroDeDia, j + 1);
		}
	}

	private static void validarEjercicio(EjercicioRutinaRequest e, int numeroDeDia, int numeroDeEjercicio) {
		String donde = "ejercicio " + numeroDeEjercicio + " del día " + numeroDeDia;
		if (e == null || e.ejercicioId() == null || e.pideRir() == null) {
			throw new ValidacionException("Completá los datos del " + donde + ".");
		}
		enRango(e.series(), LimitesRutina.SERIES_MIN, LimitesRutina.SERIES_MAX, "series", donde);
		enRango(e.repeticionesMin(), LimitesRutina.REPETICIONES_MIN, LimitesRutina.REPETICIONES_MAX,
				"repeticiones mínimas", donde);
		enRango(e.repeticionesMax(), LimitesRutina.REPETICIONES_MIN, LimitesRutina.REPETICIONES_MAX,
				"repeticiones máximas", donde);
		if (e.repeticionesMin() > e.repeticionesMax()) {
			throw new ValidacionException("En el " + donde
					+ " las repeticiones mínimas no pueden superar a las máximas.");
		}
		enRango(e.descansoSegundos(), LimitesRutina.DESCANSO_SEGUNDOS_MIN, LimitesRutina.DESCANSO_SEGUNDOS_MAX,
				"descanso", donde);
		BigDecimal carga = e.cargaSugeridaKg();
		if (carga != null && (carga.signum() < 0 || carga.compareTo(new BigDecimal(LimitesRutina.CARGA_KG_MAX)) > 0)) {
			throw new ValidacionException("La carga sugerida del " + donde + " tiene que estar entre 0 y "
					+ LimitesRutina.CARGA_KG_MAX + " kg, o quedar vacía.");
		}
		if (e.nota() != null && e.nota().trim().length() > LimitesRutina.NOTA_MAX) {
			throw new ValidacionException("La nota del " + donde + " no puede pasar de " + LimitesRutina.NOTA_MAX
					+ " caracteres.");
		}
		if (e.nota() != null && !NOTA_SIN_CONTROL.matcher(e.nota()).matches()) {
			throw new ValidacionException("La nota del " + donde + " tiene caracteres no permitidos.");
		}
	}

	private static void enRango(Integer valor, int min, int max, String campo, String donde) {
		if (valor == null || valor < min || valor > max) {
			throw new ValidacionException("El valor de " + campo + " del " + donde + " tiene que estar entre " + min
					+ " y " + max + ".");
		}
	}

	/** Nombre de la restricción violada, o null si la base no lo informa. */
	private static String constraintViolada(DataIntegrityViolationException e) {
		return e.getCause() instanceof ConstraintViolationException cve ? cve.getConstraintName() : null;
	}

	// ---- Mapeo a DTO ----

	/** Un día con sus ejercicios, ya ordenados; evita navegar colecciones lazy de las entidades. */
	private record DiaConEjercicios(DiaRutina dia, List<EjercicioRutina> ejercicios) {
	}

	private static RutinaResponse aResponse(VersionRutina version, List<DiaConEjercicios> contenido) {
		List<DiaRutinaResponse> dias = contenido.stream()
				.map(c -> new DiaRutinaResponse(c.dia().getId(), c.dia().getNombre(),
						c.ejercicios().stream().map(RutinaService::aResponse).toList()))
				.toList();
		return new RutinaResponse(version.getNumero(), version.getFechaInicio(), dias);
	}

	private static EjercicioRutinaResponse aResponse(EjercicioRutina er) {
		Ejercicio ejercicio = er.getEjercicio();
		return new EjercicioRutinaResponse(er.getId(), ejercicio.getId(), ejercicio.getNombre(),
				ejercicio.getGrupoMuscular().getNombre(), er.getSeries(), er.getRepeticionesMin(),
				er.getRepeticionesMax(), er.getDescansoSegundos(), er.getCargaSugeridaKg(), er.isPideRir(),
				er.getNota());
	}
}
