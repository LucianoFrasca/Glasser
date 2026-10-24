package com.glasser.domain.nutricion.repository;

import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.nutricion.entity.PlanAlimentacion;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

public interface PlanAlimentacionRepository extends JpaRepository<PlanAlimentacion, UUID> {

	String ESPERA_DEL_LOCK_MS = "3000";

	/**
	 * Toma un lock de escritura sobre la fila del plan: dos guardados del mismo alumno se serializan, así el
	 * segundo cierra la versión que dejó el primero en lugar de pisarla. La espera tiene tope
	 * ({@link #ESPERA_DEL_LOCK_MS}): muchos guardados en fila no retienen conexiones sin límite.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = ESPERA_DEL_LOCK_MS))
	@Query("select p from PlanAlimentacion p where p.alumno.id = :alumnoId")
	Optional<PlanAlimentacion> buscarParaGuardar(@Param("alumnoId") UUID alumnoId);
}
