package com.chama.backend.modules.user.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** Payload para vincular e promover uma conta existente a colaborador ADMIN oficial do repositório. */
public record LinkCollaboratorUserRequest(
		@NotNull(message = "Identificador do usuário é obrigatório") UUID userId) {}
