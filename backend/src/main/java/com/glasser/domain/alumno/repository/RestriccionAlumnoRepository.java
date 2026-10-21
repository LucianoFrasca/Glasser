package com.glasser.domain.alumno.repository;

import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.alumno.entity.RestriccionAlumno;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RestriccionAlumnoRepository extends JpaRepository<RestriccionAlumno, UUID> {

	Optional<RestriccionAlumno> findByAlumnoId(UUID alumnoId);
}
