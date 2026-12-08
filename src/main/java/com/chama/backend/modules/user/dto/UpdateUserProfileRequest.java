package com.chama.backend.modules.user.dto;

import com.chama.backend.core.validation.SafeHttpUrl;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;

/**
 * Payload de atualização do próprio perfil (/usuario). Não aceita role, xp_total ou is_active
 * (proteção contra Mass Assignment).
 */
public record UpdateUserProfileRequest(
		@NotBlank(message = "Nome completo é obrigatório")
		@Size(min = 2, max = 150, message = "Nome completo deve ter entre 2 e 150 caracteres")
		String fullName,

		@Size(max = 1000, message = "Bio deve ter no máximo 1000 caracteres")
		String bio,

		@Size(max = 100, message = "Cidade deve ter no máximo 100 caracteres")
		String city,

		@Pattern(
				regexp = "^(AC|AL|AP|AM|BA|CE|DF|ES|GO|MA|MT|MS|MG|PA|PB|PR|PE|PI|RJ|RN|RS|RO|RR|SC|SP|SE|TO)$",
				message = "UF deve ser uma sigla válida de estado brasileiro")
		String stateUf,

		@Size(max = 100, message = "Bairro deve ter no máximo 100 caracteres")
		String neighborhood,

		@Size(max = 500, message = "URL do avatar deve ter no máximo 500 caracteres")
		@SafeHttpUrl(message = "URL do avatar deve ser uma URL HTTP/HTTPS pública válida")
		String avatarUrl) {

	public UpdateUserProfileRequest {
		fullName = fullName != null ? fullName.trim() : null;
		bio = bio != null && !bio.isBlank() ? bio.trim() : null;
		city = city != null && !city.isBlank() ? city.trim() : null;
		stateUf = stateUf != null && !stateUf.isBlank() ? stateUf.trim().toUpperCase(Locale.ROOT) : null;
		neighborhood = neighborhood != null && !neighborhood.isBlank() ? neighborhood.trim() : null;
		avatarUrl = avatarUrl != null && !avatarUrl.isBlank() ? avatarUrl.trim() : null;
	}
}
