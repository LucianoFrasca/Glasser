package com.glasser.domain.auth.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.auth.entity.RefreshToken;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

	/** Con lock de escritura: dos refresh simultáneos con el mismo token se serializan. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<RefreshToken> findByHash(String hash);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("update RefreshToken t set t.revocadoEn = :ahora where t.usuario.id = :usuarioId and t.revocadoEn is null")
	int revocarTodosDelUsuario(@Param("usuarioId") UUID usuarioId, @Param("ahora") Instant ahora);
}
