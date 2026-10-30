package com.glasser.domain.progreso.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import com.glasser.domain.alumno.entity.Alumno;
import com.glasser.domain.alumno.entity.EstadoAlumno;
import com.glasser.domain.alumno.repository.AlumnoRepository;
import com.glasser.domain.entrenamiento.dto.LimitesEntrenamiento;
import com.glasser.domain.entrenamiento.service.ResultadoDeAlta;
import com.glasser.domain.progreso.dto.FotoProgresoResponse;
import com.glasser.domain.progreso.dto.LimitesProgreso;
import com.glasser.domain.progreso.entity.FotoProgreso;
import com.glasser.domain.progreso.repository.FotoProgresoRepository;
import com.glasser.domain.progreso.storage.AlmacenDeArchivos;
import com.glasser.shared.error.ConsentimientoRequeridoException;
import com.glasser.shared.error.FotoDemasiadoGrandeException;
import com.glasser.shared.error.LimiteDeFotosException;
import com.glasser.shared.error.RecursoNoEncontradoException;
import com.glasser.shared.error.ValidacionException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Fotos de progreso del propio alumno (RF-05). Son datos de salud: el coach no las ve. El {@code alumnoId}
 * sale siempre del token y una foto ajena responde como inexistente. La subida es idempotente (D-10): el id
 * lo genera el dispositivo y repetirlo devuelve los metadatos sin guardar el archivo dos veces.
 */
@Service
public class FotoProgresoService {

	private final AlumnoRepository alumnoRepository;
	private final FotoProgresoRepository fotoRepository;
	private final AlmacenDeArchivos almacen;
	private final ProcesadorDeImagen procesador;
	private final Clock clock;
	private final TransactionTemplate transaccion;

	public FotoProgresoService(AlumnoRepository alumnoRepository, FotoProgresoRepository fotoRepository,
			AlmacenDeArchivos almacen, ProcesadorDeImagen procesador, Clock clock,
			PlatformTransactionManager transactionManager) {
		this.alumnoRepository = alumnoRepository;
		this.fotoRepository = fotoRepository;
		this.almacen = almacen;
		this.procesador = procesador;
		this.clock = clock;
		this.transaccion = new TransactionTemplate(transactionManager);
	}

	/**
	 * Sube una foto. Si el id ya es del alumno devuelve sus metadatos sin tocar nada; si es de otro, 404. Una
	 * foto nueva se valida y se re-codifica a JPEG, se guarda el archivo y después la fila: si la fila falla
	 * se borra el archivo, y si el archivo falla no queda fila. Dos pedidos simultáneos con el mismo id
	 * dejan una sola foto. No es transaccional: decodificar y escribir en disco no tienen que tener tomada una
	 * conexión de la base (D-112), así que hay una transacción corta antes y otra después.
	 */
	public ResultadoDeAlta<FotoProgresoResponse> subir(UUID alumnoId, UUID id, LocalDate fecha, byte[] contenido) {
		ResultadoDeAlta<FotoProgresoResponse> existente = transaccion
				.execute(estado -> validarYBuscarExistente(alumnoId, id, fecha, contenido));
		if (existente != null) {
			return existente;
		}

		byte[] jpeg = procesador.normalizar(contenido);
		UUID archivo = UUID.randomUUID();
		Instant creadoEn = clock.instant().truncatedTo(ChronoUnit.MICROS);
		almacen.guardar(archivo, jpeg);
		try {
			return transaccion.execute(estado -> insertar(alumnoId, id, fecha, archivo, jpeg.length, creadoEn));
		}
		catch (RuntimeException e) {
			almacen.borrar(archivo);
			throw e;
		}
	}

	/** Devuelve el alta ya hecha si el id existe, o {@code null} si hay que procesar la foto. */
	private ResultadoDeAlta<FotoProgresoResponse> validarYBuscarExistente(UUID alumnoId, UUID id, LocalDate fecha,
			byte[] contenido) {
		exigirConsentimiento(alumnoId);
		FotoProgreso existente = fotoRepository.findById(id).orElse(null);
		if (existente != null) {
			if (!alumnoId.equals(existente.getAlumno().getId())) {
				throw new RecursoNoEncontradoException();
			}
			return new ResultadoDeAlta<>(aResponse(existente), false);
		}
		validarFecha(fecha);
		if (contenido == null || contenido.length == 0) {
			throw new ValidacionException("Falta la foto.");
		}
		if (contenido.length > LimitesProgreso.FOTO_BYTES_MAX) {
			throw new FotoDemasiadoGrandeException();
		}
		// Tope blando: dos pedidos simultáneos pueden pasarlo por una foto, que no cambia lo que acota.
		if (fotoRepository.countByAlumnoId(alumnoId) >= LimitesProgreso.FOTOS_POR_ALUMNO_MAX) {
			throw new LimiteDeFotosException();
		}
		return null;
	}

	private ResultadoDeAlta<FotoProgresoResponse> insertar(UUID alumnoId, UUID id, LocalDate fecha, UUID archivo,
			int bytes, Instant creadoEn) {
		borrarArchivoSiNoSeConfirma(archivo);
		int insertadas = fotoRepository.insertarSiNoExiste(id, alumnoId, fecha, archivo, bytes, creadoEn);
		if (insertadas == 1) {
			return new ResultadoDeAlta<>(new FotoProgresoResponse(id, fecha, creadoEn), true);
		}
		// El id ya existía: lo ganó otro pedido igual (200) o es de otro alumno (404). Sobra el archivo recién guardado.
		// Si es de otro alumno se lanza 404 y el archivo lo borra el rollback.
		FotoProgreso ganadora = fotoRepository.findByIdAndAlumnoId(id, alumnoId)
				.orElseThrow(RecursoNoEncontradoException::new);
		almacen.borrar(archivo);
		return new ResultadoDeAlta<>(aResponse(ganadora), false);
	}

	/** Si la transacción no llega a confirmarse (rollback, también por un fallo en el commit) el archivo queda sin dueño. */
	private void borrarArchivoSiNoSeConfirma(UUID archivo) {
		if (!TransactionSynchronizationManager.isSynchronizationActive()) {
			return;
		}
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCompletion(int estado) {
				if (estado == STATUS_ROLLED_BACK) {
					almacen.borrar(archivo);
				}
			}
		});
	}

	/** Metadatos de las fotos del alumno, la más reciente primero. No incluye ninguna ruta. */
	@Transactional(readOnly = true)
	public List<FotoProgresoResponse> listar(UUID alumnoId) {
		exigirAlumnoNoDadoDeBaja(alumnoId);
		return fotoRepository.findByAlumnoIdOrderByFechaDescCreadoEnDesc(alumnoId).stream()
				.map(FotoProgresoService::aResponse).toList();
	}

	/** El JPEG de una foto del alumno; ajena, inexistente o sin archivo responde 404. */
	@Transactional(readOnly = true)
	public byte[] archivo(UUID alumnoId, UUID id) {
		exigirAlumnoNoDadoDeBaja(alumnoId);
		FotoProgreso foto = fotoRepository.findByIdAndAlumnoId(id, alumnoId)
				.orElseThrow(RecursoNoEncontradoException::new);
		return almacen.leer(foto.getArchivo()).orElseThrow(RecursoNoEncontradoException::new);
	}

	/**
	 * Borra la foto (RNF-29): la fila y el archivo. Si el archivo no se puede borrar se revierte la fila, así
	 * nunca queda un archivo sin dueño.
	 */
	@Transactional
	public void borrar(UUID alumnoId, UUID id) {
		exigirAlumnoNoDadoDeBaja(alumnoId);
		FotoProgreso foto = fotoRepository.findByIdAndAlumnoId(id, alumnoId)
				.orElseThrow(RecursoNoEncontradoException::new);
		fotoRepository.delete(foto);
		fotoRepository.flush();
		almacen.borrar(foto.getArchivo());
	}

	private void validarFecha(LocalDate fecha) {
		if (fecha == null) {
			throw new ValidacionException("Indicá la fecha de la foto.");
		}
		LocalDate maxima = LocalDate.ofInstant(clock.instant().plus(LimitesEntrenamiento.TOLERANCIA_FUTURO), ZoneOffset.UTC);
		if (fecha.isAfter(maxima)) {
			throw new ValidacionException("La fecha de la foto no puede estar en el futuro.");
		}
		if (fecha.isBefore(LimitesProgreso.FECHA_MINIMA)) {
			throw new ValidacionException("La fecha de la foto no puede ser anterior a 2020.");
		}
	}

	/** Un alumno dado de baja se trata como inexistente; sin consentimiento no se guardan datos de salud (RNF-27). */
	private void exigirConsentimiento(UUID alumnoId) {
		Alumno alumno = alumnoRepository.findById(alumnoId).filter(a -> a.getEstado() != EstadoAlumno.BAJA)
				.orElseThrow(RecursoNoEncontradoException::new);
		if (alumno.getConsentimientoEn() == null) {
			throw new ConsentimientoRequeridoException();
		}
	}

	private void exigirAlumnoNoDadoDeBaja(UUID alumnoId) {
		alumnoRepository.findById(alumnoId).filter(a -> a.getEstado() != EstadoAlumno.BAJA)
				.orElseThrow(RecursoNoEncontradoException::new);
	}

	private static FotoProgresoResponse aResponse(FotoProgreso foto) {
		return new FotoProgresoResponse(foto.getId(), foto.getFecha(), foto.getCreadoEn());
	}
}
