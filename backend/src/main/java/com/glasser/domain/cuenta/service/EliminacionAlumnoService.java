package com.glasser.domain.cuenta.service;

import java.util.List;
import java.util.UUID;

import com.glasser.domain.alumno.repository.AlumnoRepository;
import com.glasser.domain.cuenta.repository.DatosDelAlumnoRepository;
import com.glasser.domain.progreso.storage.AlmacenDeArchivos;
import com.glasser.shared.error.RecursoNoEncontradoException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Eliminación de la cuenta del alumno y de todos sus datos (RNF-29). El {@code alumnoId} sale siempre del token.
 * No exige el consentimiento. La base se borra de forma atómica con la función {@code eliminar_datos_alumno}; los
 * archivos de las fotos se borran recién después del commit, así un fallo de la transacción no pierde fotos de una
 * cuenta que sigue existiendo. Si un archivo no se puede borrar la cuenta igual queda eliminada y
 * {@code BarridoDeFotosHuerfanas} lo limpia después.
 */
@Service
public class EliminacionAlumnoService {

	private static final Logger log = LoggerFactory.getLogger(EliminacionAlumnoService.class);

	private final AlumnoRepository alumnoRepository;
	private final DatosDelAlumnoRepository datosRepository;
	private final AlmacenDeArchivos almacen;

	public EliminacionAlumnoService(AlumnoRepository alumnoRepository, DatosDelAlumnoRepository datosRepository,
			AlmacenDeArchivos almacen) {
		this.alumnoRepository = alumnoRepository;
		this.datosRepository = datosRepository;
		this.almacen = almacen;
	}

	/** Alumno inexistente: 404. */
	@Transactional
	public void eliminar(UUID alumnoId) {
		if (!alumnoRepository.existsById(alumnoId)) {
			throw new RecursoNoEncontradoException();
		}
		List<UUID> archivos = datosRepository.archivosDeFotos(alumnoId);
		datosRepository.eliminarDatos(alumnoId);
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				borrarArchivos(archivos);
			}
		});
	}

	/** Un fallo no se propaga (la cuenta ya está eliminada) y solo se loguea cuántos, nunca nombres ni ids. */
	private void borrarArchivos(List<UUID> archivos) {
		int fallidos = 0;
		for (UUID archivo : archivos) {
			try {
				almacen.borrar(archivo);
			}
			catch (RuntimeException e) {
				fallidos++;
			}
		}
		if (fallidos > 0) {
			log.warn("No se pudieron borrar {} archivos de fotos de una cuenta eliminada; el barrido los limpia", fallidos);
		}
	}
}
