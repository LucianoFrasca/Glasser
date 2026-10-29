package com.glasser.domain.nutricion.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import com.glasser.domain.nutricion.entity.RegistroLibreComida;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegistroLibreComidaRepository extends JpaRepository<RegistroLibreComida, UUID> {

	List<RegistroLibreComida> findByRegistroIdIn(Collection<UUID> registroIds);
}
