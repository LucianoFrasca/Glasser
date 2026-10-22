package com.glasser.domain.rutina.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.rutina.entity.EjercicioRutina;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EjercicioRutinaRepository extends JpaRepository<EjercicioRutina, UUID> {

	/** El ejercicio planificado, solo si es del día indicado: uno de otro día no aparece. */
	Optional<EjercicioRutina> findByIdAndDiaId(UUID id, UUID diaId);

	/**
	 * Todos los ejercicios de una versión, con el día, el ejercicio del catálogo y su grupo muscular
	 * en una sola consulta (sin N+1), ordenados por su posición dentro del día.
	 */
	@Query("""
			select er from EjercicioRutina er
			join fetch er.dia d
			join fetch er.ejercicio e
			join fetch e.grupoMuscular
			where d.version.id = :versionId
			order by er.orden
			""")
	List<EjercicioRutina> findDeLaVersion(@Param("versionId") UUID versionId);
}
