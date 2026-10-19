package com.glasser.domain.auth.repository;

import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.auth.entity.Coach;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CoachRepository extends JpaRepository<Coach, UUID> {

	Optional<Coach> findByUsuarioId(UUID usuarioId);
}
