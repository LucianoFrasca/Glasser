package com.glasser.domain.rutina.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.rutina.entity.DiaRutina;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DiaRutinaRepository extends JpaRepository<DiaRutina, UUID> {

	List<DiaRutina> findByVersionIdOrderByOrden(UUID versionId);

	/**
	 * El día de cualquier versión (vigente o cerrada) de la rutina del alumno. Un día de otro alumno no
	 * aparece, igual que uno inexistente.
	 */
	Optional<DiaRutina> findByIdAndVersionRutinaAlumnoId(UUID id, UUID alumnoId);
}
