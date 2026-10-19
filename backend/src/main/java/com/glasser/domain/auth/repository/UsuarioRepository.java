package com.glasser.domain.auth.repository;

import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.auth.entity.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UsuarioRepository extends JpaRepository<Usuario, UUID> {

	/**
	 * Búsqueda sin distinguir mayúsculas. El cast a citext es necesario: Hibernate envía el parámetro
	 * como varchar y PostgreSQL compararía como texto, distinguiendo mayúsculas.
	 */
	@Query(value = "SELECT * FROM usuario WHERE email = CAST(:email AS citext)", nativeQuery = true)
	Optional<Usuario> findByEmail(@Param("email") String email);
}
