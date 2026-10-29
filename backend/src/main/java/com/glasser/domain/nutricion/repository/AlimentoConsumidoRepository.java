package com.glasser.domain.nutricion.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import com.glasser.domain.nutricion.entity.AlimentoConsumido;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AlimentoConsumidoRepository extends JpaRepository<AlimentoConsumido, UUID> {

	/** Los alimentos de varios registros con alimento y porción en una sola consulta, en orden de carga. */
	@Query("""
			select ac from AlimentoConsumido ac
			join fetch ac.alimento
			join fetch ac.porcion
			where ac.registro.id in :registroIds
			order by ac.orden
			""")
	List<AlimentoConsumido> findDeLosRegistros(@Param("registroIds") Collection<UUID> registroIds);
}
