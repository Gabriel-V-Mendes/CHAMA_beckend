package com.chama.backend.modules.user.dto;

import com.chama.backend.modules.user.model.UserRole;
import java.time.Instant;
import java.util.UUID;

/** Resumo administrativo seguro de usuário na plataforma (sem credenciais ou hash de senha). */
public record UserAdminSummaryResponse(
		UUID id,
		String fullName,
		String email,
		UserRole role,
		boolean isRepoCollaborator,
		String githubUsername,
		boolean isActive,
		long xpTotal,
		Instant createdAt) {}
