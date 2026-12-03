package com.chama.backend.modules.user.dto;

import com.chama.backend.modules.user.model.UserRole;
import java.time.Instant;
import java.util.UUID;

/** Perfil completo seguro do usuário autenticado para a página /usuario (sem dados sensíveis). */
public record UserProfileResponse(
		UUID id,
		String fullName,
		String email,
		String bio,
		String city,
		String stateUf,
		String neighborhood,
		String avatarUrl,
		UserRole role,
		boolean isRepoCollaborator,
		String githubUsername,
		long xpTotal,
		Instant emailVerifiedAt,
		Instant createdAt) {}
