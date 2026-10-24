package com.glasser.domain.nutricion.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import com.glasser.domain.nutricion.entity.Alimento;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Todas las consultas filtran por visibilidad: los alimentos globales (CURADURIA y OPEN_FOOD_FACTS) y
 * los MANUAL del usuario. Los MANUAL de otros no salen nunca.
 */
public interface AlimentoRepository extends JpaRepository<Alimento, UUID> {

	/**
	 * Busca por nombre o marca sin distinguir mayúsculas ni acentos, ordenado por nombre.
	 *
	 * @param termino texto con {@code %}, {@code _} y {@code !} ya escapados con {@code !}; la base lo
	 *                normaliza con la misma función que la columna
	 */
	@Query(value = """
			select a from Alimento a
			where (a.fuente <> com.glasser.domain.nutricion.entity.FuenteAlimento.MANUAL
			       or a.creadorId = :usuarioId)
			  and a.nombreBusqueda like concat('%', function('normalizar_busqueda', :termino), '%') escape '!'
			order by a.nombre, a.id
			""",
			countQuery = """
			select count(a) from Alimento a
			where (a.fuente <> com.glasser.domain.nutricion.entity.FuenteAlimento.MANUAL
			       or a.creadorId = :usuarioId)
			  and a.nombreBusqueda like concat('%', function('normalizar_busqueda', :termino), '%') escape '!'
			""")
	Page<Alimento> buscar(@Param("usuarioId") UUID usuarioId, @Param("termino") String termino, Pageable pageable);

	/** Trae las porciones de los alimentos de una página con una sola consulta (sin N+1). */
	@Query("select distinct a from Alimento a left join fetch a.porciones where a.id in :ids")
	List<Alimento> findConPorcionesByIdIn(@Param("ids") Collection<UUID> ids);

	/**
	 * Los alimentos de la lista que el usuario puede ver (globales y MANUAL propios), con sus porciones. Un
	 * MANUAL ajeno o un id inexistente simplemente no aparecen.
	 */
	@Query("""
			select distinct a from Alimento a left join fetch a.porciones
			where a.id in :ids
			  and (a.fuente <> com.glasser.domain.nutricion.entity.FuenteAlimento.MANUAL
			       or a.creadorId = :usuarioId)
			""")
	List<Alimento> findVisiblesConPorcionesByIdIn(@Param("ids") Collection<UUID> ids,
			@Param("usuarioId") UUID usuarioId);

	/** El alimento global con ese código y, si lo hay, el MANUAL propio. Nunca el de otro usuario. */
	@Query("""
			select distinct a from Alimento a left join fetch a.porciones
			where a.codigoBarras = :codigo
			  and (a.fuente <> com.glasser.domain.nutricion.entity.FuenteAlimento.MANUAL
			       or a.creadorId = :usuarioId)
			""")
	List<Alimento> findVisiblesPorCodigoBarras(@Param("codigo") String codigo, @Param("usuarioId") UUID usuarioId);
}
