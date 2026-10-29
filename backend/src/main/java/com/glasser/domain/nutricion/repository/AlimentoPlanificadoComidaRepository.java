package com.glasser.domain.nutricion.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import com.glasser.domain.nutricion.entity.AlimentoPlanificadoComida;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AlimentoPlanificadoComidaRepository extends JpaRepository<AlimentoPlanificadoComida, UUID> {

	/**
	 * Todos los alimentos de una versión con su comida, alimento y porción en una sola consulta (sin N+1),
	 * ordenados por su posición dentro de la comida.
	 */
	@Query("""
			select ap from AlimentoPlanificadoComida ap
			join fetch ap.comida c
			join fetch ap.alimento
			join fetch ap.porcion
			where c.dia.version.id = :versionId
			order by ap.orden
			""")
	List<AlimentoPlanificadoComida> findDeLaVersion(@Param("versionId") UUID versionId);

	/** Los alimentos de varias comidas con alimento y porción en una sola consulta, en orden dentro de la comida. */
	@Query("""
			select ap from AlimentoPlanificadoComida ap
			join fetch ap.alimento
			join fetch ap.porcion
			where ap.comida.id in :comidaIds
			order by ap.orden
			""")
	List<AlimentoPlanificadoComida> findDeLasComidas(@Param("comidaIds") Collection<UUID> comidaIds);
}
