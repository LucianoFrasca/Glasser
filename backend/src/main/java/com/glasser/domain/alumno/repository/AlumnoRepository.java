package com.glasser.domain.alumno.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.alumno.entity.Alumno;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

public interface AlumnoRepository extends JpaRepository<Alumno, UUID> {

	String ESPERA_DEL_LOCK_MS = "3000";

	Optional<Alumno> findByUsuarioId(UUID usuarioId);

	/**
	 * Lock de escritura sobre la fila del alumno: los registros de comida del mismo alumno se serializan, así el
	 * conteo del tope por fecha es exacto. La espera tiene tope ({@link #ESPERA_DEL_LOCK_MS}).
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = ESPERA_DEL_LOCK_MS))
	@Query("select a from Alumno a where a.id = :alumnoId")
	Optional<Alumno> buscarParaRegistrar(@Param("alumnoId") UUID alumnoId);

	/** Resuelve el aislamiento: un alumno ajeno al coach no aparece, igual que uno inexistente. */
	Optional<Alumno> findByIdAndCoachId(UUID id, UUID coachId);

	List<Alumno> findAllByCoachId(UUID coachId);

	/**
	 * Alumnos del coach que entran al tablero y a las alertas: ACTIVOS y con el consentimiento aceptado. Los
	 * pausados, dados de baja e invitados quedan afuera. Trae el usuario (nombre) en la misma consulta.
	 */
	@Query("""
			select a from Alumno a
			join fetch a.usuario
			where a.coach.id = :coachId and a.estado = com.glasser.domain.alumno.entity.EstadoAlumno.ACTIVO
			and a.consentimientoEn is not null
			""")
	List<Alumno> findActivosConConsentimientoDelCoach(@Param("coachId") UUID coachId);

	/**
	 * Un alumno del coach en las condiciones del tablero: ACTIVO y con el consentimiento aceptado. Uno ajeno, inexistente
	 * o en otro estado no aparece.
	 */
	@Query("""
			select a from Alumno a
			where a.id = :alumnoId and a.coach.id = :coachId
			and a.estado = com.glasser.domain.alumno.entity.EstadoAlumno.ACTIVO
			and a.consentimientoEn is not null
			""")
	Optional<Alumno> findActivoConConsentimientoDelCoach(@Param("alumnoId") UUID alumnoId,
			@Param("coachId") UUID coachId);

	/**
	 * UPDATE condicional (RNF-27): la inmutabilidad del consentimiento no depende de un {@code if} en
	 * el service, la garantiza la base. Devuelve la cantidad de filas afectadas: 0 si ya había
	 * consentimiento, incluso si dos requests concurrentes (ej. reintentos del outbox) llegan a la
	 * vez, porque la condición {@code consentimiento_en IS NULL} solo deja pasar a una. Si el alumno
	 * estaba INVITADO pasa a ACTIVO; cualquier otro estado queda igual.
	 */
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query(value = "UPDATE alumno SET consentimiento_en = :momento, "
			+ "estado = CASE WHEN estado = 'INVITADO' THEN 'ACTIVO' ELSE estado END "
			+ "WHERE id = :alumnoId AND consentimiento_en IS NULL", nativeQuery = true)
	int marcarConsentimientoAceptado(@Param("alumnoId") UUID alumnoId, @Param("momento") Instant momento);
}
