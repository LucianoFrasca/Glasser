package com.glasser.domain.entrenamiento.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import com.glasser.domain.entrenamiento.entity.SerieRealizada;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SerieRealizadaRepository extends JpaRepository<SerieRealizada, UUID> {

	boolean existsByEntrenamientoIdAndOrden(UUID entrenamientoId, int orden);

	List<SerieRealizada> findByEntrenamientoIdOrderByOrden(UUID entrenamientoId);

	/** Las series de varias sesiones en una sola consulta; dentro de cada sesión, por su posición. */
	List<SerieRealizada> findByEntrenamientoIdInOrderByOrden(Collection<UUID> entrenamientoIds);
}
