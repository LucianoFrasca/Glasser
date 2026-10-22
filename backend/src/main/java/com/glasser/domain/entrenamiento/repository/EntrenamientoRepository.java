package com.glasser.domain.entrenamiento.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.entrenamiento.entity.EntrenamientoRealizado;
import com.glasser.domain.rutina.repository.RutinaRepository;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

public interface EntrenamientoRepository extends JpaRepository<EntrenamientoRealizado, UUID> {

	/** Misma espera máxima que el guardado de rutinas: ningún lock retiene una conexión del pool sin límite. */
	String ESPERA_DEL_LOCK_MS = RutinaRepository.ESPERA_DEL_LOCK_MS;

	/**
	 * Inserta la sesión EN_CURSO salvo que el id ya exista. Devuelve 1 si la creó y 0 si el id ya estaba:
	 * así dos POST simultáneos con el mismo id no se pisan ni rompen la transacción con una violación de la
	 * PK (en PostgreSQL esa violación deja la transacción abortada y no se podría releer el existente).
	 * Es un INSERT y no un {@code save}: con un id asignado por el cliente, {@code save} hace un merge y
	 * pisaría la sesión de otro.
	 */
	@Modifying
	@Query(value = """
			INSERT INTO entrenamiento_realizado
			    (id, alumno_id, version_rutina_id, dia_rutina_id, estado, iniciado_en, creado_en)
			VALUES (:id, :alumnoId, :versionId, :diaId, 'EN_CURSO', :iniciadoEn, :creadoEn)
			ON CONFLICT (id) DO NOTHING
			""", nativeQuery = true)
	int insertarSiNoExiste(@Param("id") UUID id, @Param("alumnoId") UUID alumnoId,
			@Param("versionId") UUID versionId, @Param("diaId") UUID diaId,
			@Param("iniciadoEn") Instant iniciadoEn, @Param("creadoEn") Instant creadoEn);

	/**
	 * La sesión del alumno con un lock de escritura sobre su fila: registrar series y finalizar de la
	 * misma sesión se serializan, así una serie no entra después de que otro request la finalizó. Filtra
	 * por dueño: una sesión ajena no aparece, igual que una inexistente. La espera tiene tope
	 * ({@link #ESPERA_DEL_LOCK_MS}).
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = ESPERA_DEL_LOCK_MS))
	@Query("select e from EntrenamientoRealizado e where e.id = :id and e.alumno.id = :alumnoId")
	Optional<EntrenamientoRealizado> buscarParaEscribir(@Param("id") UUID id, @Param("alumnoId") UUID alumnoId);

	/** Sesiones del alumno que empiezan dentro del intervalo (extremos incluidos); usa el índice por alumno e inicio. */
	long countByAlumnoIdAndIniciadoEnBetween(UUID alumnoId, Instant desde, Instant hasta);

	/** Sesión del alumno sin lock; el id ajeno no aparece. */
	Optional<EntrenamientoRealizado> findByIdAndAlumnoId(UUID id, UUID alumnoId);

	/** Historial del alumno desde una fecha, con la versión en la misma consulta (sin N+1). */
	@EntityGraph(attributePaths = "version")
	Page<EntrenamientoRealizado> findByAlumnoIdAndIniciadoEnGreaterThanEqual(UUID alumnoId, Instant desde,
			Pageable pageable);
}
