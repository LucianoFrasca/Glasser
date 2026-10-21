package com.glasser.domain.alumno.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.alumno.entity.Alumno;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AlumnoRepository extends JpaRepository<Alumno, UUID> {

	Optional<Alumno> findByUsuarioId(UUID usuarioId);

	/** Resuelve el aislamiento: un alumno ajeno al coach no aparece, igual que uno inexistente. */
	Optional<Alumno> findByIdAndCoachId(UUID id, UUID coachId);

	List<Alumno> findAllByCoachId(UUID coachId);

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
