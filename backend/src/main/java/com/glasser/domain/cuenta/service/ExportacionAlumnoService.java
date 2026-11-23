package com.glasser.domain.cuenta.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.glasser.domain.alumno.entity.Alumno;
import com.glasser.domain.alumno.entity.EstadoAlumno;
import com.glasser.domain.alumno.repository.AlumnoRepository;
import com.glasser.domain.alumno.repository.RestriccionAlumnoRepository;
import com.glasser.domain.cuenta.dto.AlimentoExportado;
import com.glasser.domain.cuenta.dto.AlumnoExportado;
import com.glasser.domain.cuenta.dto.ExportacionAlumnoResponse;
import com.glasser.domain.cuenta.dto.RegistroComidaExportado;
import com.glasser.domain.cuenta.dto.RestriccionSaludExportada;
import com.glasser.domain.cuenta.repository.DatosDelAlumnoRepository;
import com.glasser.domain.cuenta.repository.LineaDeAlimento;
import com.glasser.domain.cuenta.repository.RegistroComidaGuardado;
import com.glasser.domain.nutricion.dto.MacrosResponse;
import com.glasser.shared.error.RecursoNoEncontradoException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Exportación de todos los datos del alumno (RNF-29). El {@code alumnoId} sale siempre del token. No exige el
 * consentimiento: el alumno puede llevarse sus datos aunque no lo haya dado. Es una lectura consistente (una sola
 * transacción de solo lectura). Nunca incluye el hash de la contraseña ni los refresh tokens, y las fotos van solo
 * como nombres de archivo.
 */
@Service
public class ExportacionAlumnoService {

	private static final BigDecimal CERO = BigDecimal.ZERO.setScale(2);

	private final AlumnoRepository alumnoRepository;
	private final RestriccionAlumnoRepository restriccionRepository;
	private final DatosDelAlumnoRepository datosRepository;
	private final Clock clock;

	public ExportacionAlumnoService(AlumnoRepository alumnoRepository, RestriccionAlumnoRepository restriccionRepository,
			DatosDelAlumnoRepository datosRepository, Clock clock) {
		this.alumnoRepository = alumnoRepository;
		this.restriccionRepository = restriccionRepository;
		this.datosRepository = datosRepository;
		this.clock = clock;
	}

	/** Alumno inexistente o dado de baja: 404. */
	@Transactional(readOnly = true)
	public ExportacionAlumnoResponse exportar(UUID alumnoId) {
		Alumno alumno = alumnoRepository.findById(alumnoId).filter(a -> a.getEstado() != EstadoAlumno.BAJA)
				.orElseThrow(RecursoNoEncontradoException::new);
		return new ExportacionAlumnoResponse(
				clock.instant(),
				new AlumnoExportado(alumno.getUsuario().getNombre(), alumno.getUsuario().getEmail(), alumno.getEstado(),
						alumno.getZonaHoraria(), alumno.getConsentimientoEn(), alumno.getCreadoEn()),
				restriccionRepository.findByAlumnoId(alumnoId)
						.map(r -> new RestriccionSaludExportada(r.getTexto(), r.getCreadoEn())).orElse(null),
				datosRepository.rutina(alumnoId).orElse(null),
				datosRepository.plan(alumnoId).orElse(null),
				datosRepository.entrenamientos(alumnoId),
				registrosDeComida(alumnoId),
				datosRepository.pesos(alumnoId),
				datosRepository.archivosDeFotos(alumnoId),
				datosRepository.eventosDeActividad(alumnoId),
				datosRepository.alertas(alumnoId),
				datosRepository.resumenesSemanales(alumnoId));
	}

	private List<RegistroComidaExportado> registrosDeComida(UUID alumnoId) {
		Map<UUID, List<LineaDeAlimento>> lineas = datosRepository.alimentosDeRegistros(alumnoId);
		return datosRepository.registrosDeComida(alumnoId).stream().map(r -> exportar(r, lineas)).toList();
	}

	/** Regla 5: los macros son cantidad × macros de la porción; en una comida LIBRE son null, nunca 0. */
	private static RegistroComidaExportado exportar(RegistroComidaGuardado registro,
			Map<UUID, List<LineaDeAlimento>> lineas) {
		if ("LIBRE".equals(registro.modalidad())) {
			return new RegistroComidaExportado(registro.id(), registro.fecha(), registro.comida(), registro.modalidad(),
					registro.descripcionLibre(), List.of(), null);
		}
		List<AlimentoExportado> alimentos = lineas.getOrDefault(registro.id(), List.of()).stream()
				.map(LineaDeAlimento::aExportado).toList();
		return new RegistroComidaExportado(registro.id(), registro.fecha(), registro.comida(), registro.modalidad(),
				null, alimentos, total(alimentos));
	}

	private static MacrosResponse total(List<AlimentoExportado> alimentos) {
		MacrosResponse total = new MacrosResponse(CERO, CERO, CERO, CERO);
		for (AlimentoExportado alimento : alimentos) {
			MacrosResponse m = alimento.macros();
			total = new MacrosResponse(total.kcal().add(m.kcal()), total.proteinas().add(m.proteinas()),
					total.carbohidratos().add(m.carbohidratos()), total.grasas().add(m.grasas()));
		}
		return total;
	}
}
