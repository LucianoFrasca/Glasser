package com.glasser.domain.engagement.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

import com.glasser.domain.alumno.entity.Alumno;
import com.glasser.domain.alumno.repository.AlumnoRepository;
import com.glasser.domain.engagement.dto.AlertaResponse;
import com.glasser.domain.engagement.dto.AlumnoTableroResponse;
import com.glasser.domain.engagement.entity.TipoEvento;
import com.glasser.domain.engagement.repository.AlertaInactividadRepository;
import com.glasser.domain.engagement.repository.EventoActividadRepository;
import com.glasser.domain.engagement.repository.EventoActividadRepository.ActividadDelDia;
import com.glasser.domain.engagement.service.ReglasDeAlertas.Candidata;
import com.glasser.domain.engagement.service.ReglasDeAlertas.Situacion;
import com.glasser.domain.nutricion.entity.DiaSemana;
import com.glasser.domain.nutricion.repository.ComidaPlanificadaRepository;
import com.glasser.domain.nutricion.repository.ComidaPlanificadaRepository.ComidasDelDia;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tablero del coach. El {@code coachId} sale siempre del token y las consultas filtran por él. Leerlo también
 * genera las alertas que correspondan (D-159), por eso la transacción es de escritura. Todo se resuelve con una
 * cantidad fija de consultas agregadas para todos los alumnos (alumnos, actividad, comidas del plan, alta de
 * alertas y alertas abiertas), no una por alumno.
 */
@Service
public class TableroService {

	/**
	 * Ventana de actividad que lee el tablero, en días hacia atrás desde hoy (UTC). Cubre la racha más larga que el
	 * tablero muestra y deja margen para la diferencia de hasta un día entre UTC y la zona de cualquier alumno (D-162).
	 */
	static final int VENTANA_EN_DIAS = 400;

	private final AlumnoRepository alumnoRepository;
	private final EventoActividadRepository eventoRepository;
	private final ComidaPlanificadaRepository comidaRepository;
	private final AlertaInactividadRepository alertaRepository;
	private final Clock clock;

	public TableroService(AlumnoRepository alumnoRepository, EventoActividadRepository eventoRepository,
			ComidaPlanificadaRepository comidaRepository, AlertaInactividadRepository alertaRepository, Clock clock) {
		this.alumnoRepository = alumnoRepository;
		this.eventoRepository = eventoRepository;
		this.comidaRepository = comidaRepository;
		this.alertaRepository = alertaRepository;
		this.clock = clock;
	}

	/** Lo que se calculó de un alumno antes de armar su fila. */
	private record Evaluado(Alumno alumno, int entrenamientosSemana, Double adherencia, int rachaActual,
			LocalDate ultimaActividad, boolean inactivo) {
	}

	/** Alertas candidatas de todos los alumnos, con el alumno de cada una en la misma posición. */
	private record Candidatas(List<UUID> alumnoIds, List<Candidata> candidatas) {
	}

	@Transactional
	public List<AlumnoTableroResponse> tablero(UUID coachId) {
		List<Alumno> alumnos = alumnoRepository.findActivosConConsentimientoDelCoach(coachId);
		if (alumnos.isEmpty()) {
			return List.of();
		}
		List<UUID> ids = alumnos.stream().map(Alumno::getId).toList();
		Map<UUID, List<ActividadDelDia>> actividad = eventoRepository
				.resumenPorDia(ids, EngagementAlumnoService.TIPOS_QUE_CUENTAN,
						LocalDate.now(clock).minusDays(VENTANA_EN_DIAS))
				.stream()
				.collect(Collectors.groupingBy(ActividadDelDia::alumnoId));
		Map<UUID, Map<DiaSemana, Long>> comidasAsignadas = comidasPorDia(ids);

		List<Evaluado> evaluados = new ArrayList<>();
		Candidatas candidatas = new Candidatas(new ArrayList<>(), new ArrayList<>());
		for (Alumno alumno : alumnos) {
			ZoneId zona = ZoneId.of(alumno.getZonaHoraria());
			LocalDate hoy = LocalDate.now(clock.withZone(zona));
			List<ActividadDelDia> dias = actividad.getOrDefault(alumno.getId(), List.of()).stream()
					.filter(a -> !a.fecha().isAfter(hoy)).toList();
			evaluados.add(evaluar(alumno, zona, hoy, dias, comidasAsignadas.getOrDefault(alumno.getId(), Map.of()),
					candidatas));
		}
		generarAlertas(candidatas);

		Map<UUID, List<AlertaResponse>> abiertas = alertaRepository.findAbiertasDe(ids).stream()
				.collect(Collectors.groupingBy(a -> a.getAlumno().getId(),
						Collectors.mapping(AlertaResponse::de, Collectors.toList())));
		return evaluados.stream()
				.map(e -> new AlumnoTableroResponse(e.alumno().getId(), e.alumno().getUsuario().getNombre(),
						e.entrenamientosSemana(), e.adherencia(), e.rachaActual(), e.ultimaActividad(), e.inactivo(),
						abiertas.getOrDefault(e.alumno().getId(), List.of())))
				.sorted(Comparator.comparing(AlumnoTableroResponse::nombre, String.CASE_INSENSITIVE_ORDER)
						.thenComparing(AlumnoTableroResponse::alumnoId))
				.toList();
	}

	private Evaluado evaluar(Alumno alumno, ZoneId zona, LocalDate hoy, List<ActividadDelDia> dias,
			Map<DiaSemana, Long> comidasAsignadas, Candidatas candidatas) {
		LocalDate lunes = ReglasDeAlertas.lunesDe(hoy);
		List<LocalDate> diasConActividad = new ArrayList<>(
				dias.stream().map(ActividadDelDia::fecha).collect(Collectors.toCollection(TreeSet::new)));
		CalculadoraDeRacha.Racha racha = CalculadoraDeRacha.calcular(diasConActividad, hoy);
		LocalDate ultima = racha.ultimaActividad();
		// La última racha, cortada o no, se mide como si hoy fuera su último día.
		int largoUltimaRacha = ultima == null ? 0 : CalculadoraDeRacha.calcular(diasConActividad, ultima).actual();

		int entrenamientos = (int) cantidadDeLaSemana(dias, TipoEvento.ENTRENAMIENTO_FINALIZADO, lunes);
		long comidas = cantidadDeLaSemana(dias, TipoEvento.COMIDA_REGISTRADA, lunes);
		Situacion situacion = new Situacion(hoy, ultima, LocalDate.ofInstant(alumno.getConsentimientoEn(), zona),
				entrenamientos, largoUltimaRacha);
		for (Candidata candidata : ReglasDeAlertas.evaluar(situacion)) {
			candidatas.candidatas().add(candidata);
			candidatas.alumnoIds().add(alumno.getId());
		}
		return new Evaluado(alumno, entrenamientos, adherencia(comidas, comidasAsignadas, hoy), racha.actual(), ultima,
				ReglasDeAlertas.inactivo(situacion));
	}

	private static long cantidadDeLaSemana(List<ActividadDelDia> dias, TipoEvento tipo, LocalDate lunes) {
		return dias.stream().filter(a -> a.tipo() == tipo && !a.fecha().isBefore(lunes))
				.mapToLong(ActividadDelDia::cantidad).sum();
	}

	/** Registradas sobre asignadas de lunes a hoy, tope 1; null si el plan no asigna nada en ese tramo. */
	private static Double adherencia(long registradas, Map<DiaSemana, Long> asignadasPorDia, LocalDate hoy) {
		long asignadas = 0;
		for (int dia = 0; dia < hoy.getDayOfWeek().getValue(); dia++) {
			asignadas += asignadasPorDia.getOrDefault(DiaSemana.values()[dia], 0L);
		}
		if (asignadas == 0) {
			return null;
		}
		return Math.round(Math.min(1.0, (double) registradas / asignadas) * 100) / 100.0;
	}

	private Map<UUID, Map<DiaSemana, Long>> comidasPorDia(List<UUID> ids) {
		Map<UUID, Map<DiaSemana, Long>> porAlumno = new HashMap<>();
		for (ComidasDelDia fila : comidaRepository.contarPorDiaDelPlanVigente(ids)) {
			porAlumno.computeIfAbsent(fila.alumnoId(), k -> new EnumMap<>(DiaSemana.class)).put(fila.diaSemana(),
					fila.cantidad());
		}
		return porAlumno;
	}

	/** Inserta las candidatas que todavía no existen en una sola sentencia; las ya creadas (vistas o no) no se tocan. */
	private void generarAlertas(Candidatas candidatas) {
		int n = candidatas.candidatas().size();
		if (n == 0) {
			return;
		}
		UUID[] nuevosIds = new UUID[n];
		String[] tipos = new String[n];
		LocalDate[] semanas = new LocalDate[n];
		Integer[] valores = new Integer[n];
		for (int i = 0; i < n; i++) {
			Candidata c = candidatas.candidatas().get(i);
			nuevosIds[i] = UUID.randomUUID();
			tipos[i] = c.tipo().name();
			semanas[i] = c.semanaInicio();
			valores[i] = c.valor();
		}
		alertaRepository.insertarSiNoExisten(nuevosIds, candidatas.alumnoIds().toArray(new UUID[0]), tipos, semanas,
				valores, clock.instant().truncatedTo(ChronoUnit.MICROS));
	}
}
