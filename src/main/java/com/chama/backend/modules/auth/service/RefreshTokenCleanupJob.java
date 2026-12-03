package com.chama.backend.modules.auth.service;

import com.chama.backend.modules.auth.repository.RefreshTokenRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Rotina agendada de retenção e expurgo de refresh tokens expirados ou revogados antigos (LGPD
 * Art. 15 e Art. 16), executada diariamente sem registrar PII ou valores de tokens em log.
 */
@Component
public class RefreshTokenCleanupJob {

	private static final Logger log = LoggerFactory.getLogger(RefreshTokenCleanupJob.class);
	private static final long REVOKED_RETENTION_DAYS = 30L;

	private final RefreshTokenRepository refreshTokenRepository;

	public RefreshTokenCleanupJob(RefreshTokenRepository refreshTokenRepository) {
		this.refreshTokenRepository = refreshTokenRepository;
	}

	/** Expurga diariamente (03:00 UTC) tokens expirados ou revogados há mais de 30 dias. */
	@Scheduled(cron = "0 0 3 * * *", zone = "UTC")
	@Transactional
	public int purgeStaleTokens() {
		Instant now = Instant.now();
		Instant revokedCutoff = now.minus(REVOKED_RETENTION_DAYS, ChronoUnit.DAYS);
		int deleted = refreshTokenRepository.deleteExpiredOrOldRevoked(now, revokedCutoff);
		if (deleted > 0) {
			log.info("Expurgo periódico de refresh tokens concluído [deleted_count={}]", deleted);
		}
		return deleted;
	}
}
