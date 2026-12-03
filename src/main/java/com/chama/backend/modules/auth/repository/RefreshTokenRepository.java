package com.chama.backend.modules.auth.repository;

import com.chama.backend.modules.auth.model.RefreshToken;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repositório de controle de refresh tokens emitidos e revogados. */
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

	Optional<RefreshToken> findByTokenHash(String tokenHash);

	/**
	 * Carrega o refresh token com SELECT ... FOR UPDATE para serializar rotações concorrentes e
	 * impedir replay em condição de corrida (TOCTOU).
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select r from RefreshToken r where r.tokenHash = :tokenHash")
	Optional<RefreshToken> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

	/** Revoga todos os refresh tokens ativos de um usuário (logout global, reuso detectado ou exclusão LGPD). */
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("update RefreshToken r set r.revokedAt = :revokedAt where r.user.id = :userId and r.revokedAt is null")
	int revokeAllActiveByUserId(@Param("userId") UUID userId, @Param("revokedAt") Instant revokedAt);

	/**
	 * Remove fisicamente refresh tokens expirados ou revogados acima da janela de retenção (LGPD
	 * Art. 15/16), evitando crescimento indefinido da tabela de sessões.
	 */
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query(
			"delete from RefreshToken r where r.expiresAt < :now "
					+ "or (r.revokedAt is not null and r.revokedAt < :revokedBefore)")
	int deleteExpiredOrOldRevoked(
			@Param("now") Instant now, @Param("revokedBefore") Instant revokedBefore);
}
