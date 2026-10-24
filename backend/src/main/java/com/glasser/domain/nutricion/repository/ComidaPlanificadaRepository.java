package com.glasser.domain.nutricion.repository;

import java.util.List;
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
}
