package com.chama.backend.modules.user.dto;

import java.time.Instant;
import java.util.UUID;

/** Visão administrativa segura de um colaborador registrado na allowlist do repositório. */
public record RepositoryCollaboratorResponse(
		Long githubUserId,
		String githubUsername,
		String displayName,
		String repositoryFullName,
		String githubPermission,
		boolean isRepoCollaborator,
		boolean isPlatformAdmin,
		boolean isActive,
		boolean activated,
		UUID linkedUserId,
		Instant activatedAt) {}
