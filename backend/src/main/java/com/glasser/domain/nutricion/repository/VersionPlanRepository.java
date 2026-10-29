package com.glasser.domain.nutricion.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.nutricion.entity.VersionPlan;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VersionPlanRepository extends JpaRepository<VersionPlan, UUID> {

	/** La versión vigente del alumno: la que no tiene fecha de fin. */
	Optional<VersionPlan> findByPlanAlumnoIdAndFechaFinIsNull(UUID alumnoId);

	/** La última versión del plan, vigente o no. */
	Optional<VersionPlan> findFirstByPlanIdOrderByNumeroDesc(UUID planId);

	/** La última versión del plan del alumno que empezó antes del instante dado. */
	Optional<VersionPlan> findFirstByPlanAlumnoIdAndFechaInicioLessThanOrderByNumeroDesc(UUID alumnoId,
			Instant antesDe);
}
