package com.glasser.domain.ejercicio.repository;

import java.util.UUID;

import com.glasser.domain.ejercicio.entity.Ejercicio;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EjercicioRepository extends JpaRepository<Ejercicio, UUID> {

	/**
	 * Busca por nombre sin distinguir mayúsculas ni acentos y, opcionalmente, por grupo muscular. El
	 * orden por nombre está fijo en la consulta. Un {@code termino} vacío no filtra; un
	 * {@code grupoMuscularId} nulo tampoco.
	 *
	 * @param termino texto ya recortado; la base lo normaliza con la misma función que la columna
	 */
	@Query(value = """
			select e from Ejercicio e join fetch e.grupoMuscular g
			where (:grupoMuscularId is null or g.id = :grupoMuscularId)
			  and locate(function('normalizar_busqueda', :termino), e.nombreBusqueda) > 0
			order by e.nombre
			""",
			countQuery = """
			select count(e) from Ejercicio e
			where (:grupoMuscularId is null or e.grupoMuscular.id = :grupoMuscularId)
			  and locate(function('normalizar_busqueda', :termino), e.nombreBusqueda) > 0
			""")
	Page<Ejercicio> buscar(@Param("termino") String termino, @Param("grupoMuscularId") UUID grupoMuscularId,
			Pageable pageable);
}
