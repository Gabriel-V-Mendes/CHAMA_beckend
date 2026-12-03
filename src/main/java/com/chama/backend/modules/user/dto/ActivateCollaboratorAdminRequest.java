package com.chama.backend.modules.user.dto;

import com.chama.backend.core.validation.MaxUtf8Bytes;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;

/**
 * Payload para ativação segura da conta administrativa de um colaborador registrado na allowlist do
 * repositório. O token de bootstrap é validado em tempo constante contra variável de ambiente.
 */
public record ActivateCollaboratorAdminRequest(
		@NotBlank(message = "Usuário GitHub é obrigatório")
		@Size(min = 1, max = 39, message = "Usuário GitHub deve ter entre 1 e 39 caracteres")
		@Pattern(
				regexp = "^[A-Za-z0-9](?:[A-Za-z0-9]|-(?=[A-Za-z0-9])){0,38}$",
				message = "Formato de usuário GitHub inválido")
		String githubUsername,

		@NotBlank(message = "E-mail é obrigatório")
		@Email(message = "Formato de e-mail inválido")
		@Size(max = 254, message = "E-mail deve ter no máximo 254 caracteres")
		String email,

		@NotBlank(message = "Senha é obrigatória")
		@Size(min = 8, max = 72, message = "A senha deve ter entre 8 e 72 caracteres")
		@MaxUtf8Bytes(value = 72, message = "A senha excede o limite máximo de 72 bytes UTF-8")
		@Pattern(
				regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).+$",
				message = "A senha deve conter letras maiúsculas, minúsculas, número e caractere especial")
		String password,

		@Size(min = 2, max = 150, message = "Nome completo deve ter entre 2 e 150 caracteres")
		String fullName,

		@NotBlank(message = "Versão dos termos é obrigatória")
		@Size(max = 32, message = "Versão dos termos deve ter no máximo 32 caracteres")
		String termsVersion,

		@NotBlank(message = "Token de bootstrap é obrigatório")
		@Size(min = 32, max = 256, message = "Token de bootstrap inválido")
		String bootstrapToken) {

	public ActivateCollaboratorAdminRequest {
		githubUsername = githubUsername != null ? githubUsername.trim() : null;
		email = email != null ? email.trim().toLowerCase(Locale.ROOT) : null;
		fullName = fullName != null && !fullName.isBlank() ? fullName.trim() : null;
		termsVersion = termsVersion != null ? termsVersion.trim() : null;
		bootstrapToken = bootstrapToken != null ? bootstrapToken.trim() : null;
	}
}
