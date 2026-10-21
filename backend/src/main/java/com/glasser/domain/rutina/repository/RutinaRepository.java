package com.glasser.domain.rutina.repository;

import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.rutina.entity.Rutina;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

public interface RutinaRepository extends JpaRepository<Rutina, UUID> {

	String ESPERA_DEL_LOCK_MS = "3000";

	/**
	 * Toma un lock de escritura sobre la fila de la rutina: dos guardados del mismo alumno se
	 * serializan, así el segundo cierra la versión que dejó el primero en lugar de pisarla. La espera
	 * tiene tope ({@link #ESPERA_DEL_LOCK_MS}): muchos guardados en fila no retienen conexiones sin límite.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = ESPERA_DEL_LOCK_MS))
	@Query("select r from Rutina r where r.alumno.id = :alumnoId")
	Optional<Rutina> buscarParaGuardar(@Param("alumnoId") UUID alumnoId);
}
