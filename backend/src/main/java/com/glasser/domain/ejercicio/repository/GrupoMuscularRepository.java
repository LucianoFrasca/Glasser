package com.glasser.domain.ejercicio.repository;

import java.util.List;
import java.util.UUID;

import com.glasser.domain.ejercicio.entity.GrupoMuscular;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GrupoMuscularRepository extends JpaRepository<GrupoMuscular, UUID> {

	List<GrupoMuscular> findAllByOrderByNombreAsc();
}
