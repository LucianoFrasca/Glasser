package com.glasser.domain.nutricion.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.nutricion.entity.DiaPlan;
import com.glasser.domain.nutricion.entity.DiaSemana;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DiaPlanRepository extends JpaRepository<DiaPlan, UUID> {

	List<DiaPlan> findByVersionId(UUID versionId);

	Optional<DiaPlan> findByVersionIdAndDiaSemana(UUID versionId, DiaSemana diaSemana);
}
