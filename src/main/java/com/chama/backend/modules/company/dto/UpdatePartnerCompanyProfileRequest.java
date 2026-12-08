package com.chama.backend.modules.company.dto;

import com.chama.backend.core.validation.SafeHttpUrl;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;

/**
 * Payload de atualização do perfil da própria empresa parceira. Não aceita CNPJ, status de
 * verificação ou owner_user_id (anti-Mass Assignment).
 */
public record UpdatePartnerCompanyProfileRequest(
		@NotBlank(message = "Nome da empresa é obrigatório")
		@Size(max = 150, message = "Nome da empresa deve ter no máximo 150 caracteres")
		String companyName,

		@Size(max = 500, message = "URL da logo deve ter no máximo 500 caracteres")
		@SafeHttpUrl(message = "URL da logo deve ser uma URL HTTP/HTTPS pública válida")
		String logoUrl,

		@NotBlank(message = "Descrição da empresa é obrigatória")
		@Size(max = 4000, message = "Descrição deve ter no máximo 4000 caracteres")
		String description,

		@NotBlank(message = "Descrição do que a empresa faz é obrigatória")
		@Size(max = 4000, message = "Descrição das atividades deve ter no máximo 4000 caracteres")
		String whatWeDo,

		@NotBlank(message = "Ramo de atuação é obrigatório")
		@Size(max = 100, message = "Ramo de atuação deve ter no máximo 100 caracteres")
		String industry,

		@Size(max = 100, message = "Cidade deve ter no máximo 100 caracteres")
		String city,

		@Pattern(
				regexp = "^(AC|AL|AP|AM|BA|CE|DF|ES|GO|MA|MT|MS|MG|PA|PB|PR|PE|PI|RJ|RN|RS|RO|RR|SC|SP|SE|TO)$",
				message = "UF deve ser uma sigla válida de estado brasileiro")
		String stateUf,

		@Size(max = 500, message = "URL do site deve ter no máximo 500 caracteres")
		@SafeHttpUrl(message = "URL do site deve ser uma URL HTTP/HTTPS pública válida")
		String websiteUrl,

		@Size(max = 500, message = "URL do LinkedIn deve ter no máximo 500 caracteres")
		@SafeHttpUrl(message = "URL do LinkedIn deve ser uma URL HTTP/HTTPS pública válida")
		String linkedinUrl,

		@Size(max = 500, message = "URL do Instagram deve ter no máximo 500 caracteres")
		@SafeHttpUrl(message = "URL do Instagram deve ser uma URL HTTP/HTTPS pública válida")
		String instagramUrl,

		@Size(max = 500, message = "URL do YouTube deve ter no máximo 500 caracteres")
		@SafeHttpUrl(message = "URL do YouTube deve ser uma URL HTTP/HTTPS pública válida")
		String youtubeUrl) {

	public UpdatePartnerCompanyProfileRequest {
		companyName = companyName != null ? companyName.trim() : null;
		logoUrl = blankToNull(logoUrl);
		description = description != null ? description.trim() : null;
		whatWeDo = whatWeDo != null ? whatWeDo.trim() : null;
		industry = industry != null ? industry.trim() : null;
		city = blankToNull(city);
		stateUf = stateUf != null && !stateUf.isBlank() ? stateUf.trim().toUpperCase(Locale.ROOT) : null;
		websiteUrl = blankToNull(websiteUrl);
		linkedinUrl = blankToNull(linkedinUrl);
		instagramUrl = blankToNull(instagramUrl);
		youtubeUrl = blankToNull(youtubeUrl);
	}

	private static String blankToNull(String value) {
		return value != null && !value.isBlank() ? value.trim() : null;
	}
}
