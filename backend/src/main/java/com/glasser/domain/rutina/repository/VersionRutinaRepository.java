package com.glasser.domain.rutina.repository;

import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.rutina.entity.VersionRutina;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VersionRutinaRepository extends JpaRepository<VersionRutina, UUID> {

	/** La versión vigente del alumno: la que no tiene fecha de fin. */
	Optional<VersionRutina> findByRutinaAlumnoIdAndFechaFinIsNull(UUID alumnoId);

	/** La última versión de la rutina, vigente o no. */
	Optional<VersionRutina> findFirstByRutinaIdOrderByNumeroDesc(UUID rutinaId);
}
