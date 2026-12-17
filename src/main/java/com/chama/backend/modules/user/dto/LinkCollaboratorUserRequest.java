package com.chama.backend.modules.user.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import java.util.UUID;

/**
 * Payload para vincular e promover uma conta existente a colaborador ADMIN oficial do repositório.
 * Aceita {@code user_id} ou {@code email} (exatamente um dos dois deve ser informado).
 */
public record LinkCollaboratorUserRequest(
		UUID userId,

		@Email(message = "Formato de e-mail inválido")
		@Size(max = 254, message = "E-mail deve ter no máximo 254 caracteres")
		String email) {

	public LinkCollaboratorUserRequest {
		email = email != null && !email.isBlank() ? email.trim().toLowerCase(Locale.ROOT) : null;
	}

	/** Exige exatamente um identificador (user_id ou email) para evitar ambiguidade na promoção. */
	@JsonIgnore
	@Schema(hidden = true)
	@AssertTrue(message = "Informe exatamente um identificador: user_id ou email")
	public boolean isSingleTargetIdentifierProvided() {
		return (userId != null) ^ (email != null);
	}
}
