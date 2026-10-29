package com.glasser.domain.nutricion.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.nutricion.entity.ComidaPlanificada;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ComidaPlanificadaRepository extends JpaRepository<ComidaPlanificada, UUID> {

	/** Todas las comidas de una versión con su día, en una sola consulta, ordenadas por posición dentro del día. */
	@Query("""
			select c from ComidaPlanificada c
			join fetch c.dia d
			where d.version.id = :versionId
			order by c.orden
			""")
	List<ComidaPlanificada> findDeLaVersion(@Param("versionId") UUID versionId);

	/**
	 * La comida del plan del alumno, de la versión vigente o de una cerrada (el alumno puede registrar sin
	 * conexión con la versión anterior). Una comida de otro alumno no aparece, igual que una inexistente.
	 */
	@Query("""
			select c from ComidaPlanificada c
			join fetch c.dia d
			join fetch d.version v
			where c.id = :id and v.plan.alumno.id = :alumnoId
			""")
	Optional<ComidaPlanificada> findDelAlumno(@Param("id") UUID id, @Param("alumnoId") UUID alumnoId);
}
