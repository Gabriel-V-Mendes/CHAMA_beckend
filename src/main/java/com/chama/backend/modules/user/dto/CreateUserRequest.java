package com.chama.backend.modules.user.dto;

import com.chama.backend.core.validation.MaxUtf8Bytes;
import com.chama.backend.modules.user.model.UserRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;

/** Payload de entrada para criação de conta via POST /api/v1/users (Tarefa 1). */
public record CreateUserRequest(
		@NotBlank(message = "Nome completo é obrigatório")
		@Size(min = 2, max = 150, message = "Nome completo deve ter entre 2 e 150 caracteres")
		String fullName,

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

		@Size(max = 500, message = "Bio deve ter no máximo 500 caracteres")
		String bio,

		@Size(max = 100, message = "Cidade deve ter no máximo 100 caracteres")
		String city,

		@Pattern(
				regexp = "^(AC|AL|AP|AM|BA|CE|DF|ES|GO|MA|MT|MS|MG|PA|PB|PR|PE|PI|RJ|RN|RS|RO|RR|SC|SP|SE|TO)$",
				message = "UF deve ser uma sigla válida de estado brasileiro")
		String stateUf,

		@NotNull(message = "Perfil é obrigatório")
		UserRole role) {

	public CreateUserRequest {
		fullName = fullName != null ? fullName.trim() : null;
		email = email != null ? email.trim().toLowerCase(Locale.ROOT) : null;
		bio = bio != null && !bio.isBlank() ? bio.trim() : null;
		city = city != null && !city.isBlank() ? city.trim() : null;
		stateUf = stateUf != null && !stateUf.isBlank() ? stateUf.trim().toUpperCase(Locale.ROOT) : null;
	}
}
