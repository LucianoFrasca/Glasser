package com.glasser.domain.rutina.repository;

import java.util.List;
import java.util.UUID;

import com.glasser.domain.rutina.entity.DiaRutina;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DiaRutinaRepository extends JpaRepository<DiaRutina, UUID> {

	List<DiaRutina> findByVersionIdOrderByOrden(UUID versionId);
}
