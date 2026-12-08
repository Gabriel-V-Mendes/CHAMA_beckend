package com.chama.backend.modules.company.dto;

import com.chama.backend.core.validation.MaxUtf8Bytes;
import com.chama.backend.core.validation.SafeHttpUrl;
import com.chama.backend.core.validation.ValidCnpj;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;

/**
 * Payload de cadastro de empresa parceira com conta corporativa de login e aceite LGPD. Não aceita
 * role ou verification_status (anti-Mass Assignment).
 */
public record RegisterPartnerCompanyRequest(
		@NotBlank(message = "Nome da empresa é obrigatório")
		@Size(max = 150, message = "Nome da empresa deve ter no máximo 150 caracteres")
		String companyName,

		@NotBlank(message = "CNPJ é obrigatório")
		@ValidCnpj(message = "CNPJ inválido")
		String cnpj,

		@NotBlank(message = "E-mail corporativo é obrigatório")
		@Email(message = "Formato de e-mail corporativo inválido")
		@Size(max = 254, message = "E-mail corporativo deve ter no máximo 254 caracteres")
		String corporateEmail,

		@NotBlank(message = "Senha é obrigatória")
		@Size(min = 8, max = 72, message = "A senha deve ter entre 8 e 72 caracteres")
		@MaxUtf8Bytes(value = 72, message = "A senha deve ter no máximo 72 bytes em UTF-8")
		@Pattern(
				regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{8,72}$",
				message =
						"A senha deve conter letra maiúscula, minúscula, número e caractere especial")
		String password,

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
		String youtubeUrl,

		@AssertTrue(message = "É obrigatório aceitar os Termos de Uso e Política de Privacidade")
		boolean termsAccepted,

		@NotBlank(message = "Versão dos termos é obrigatória")
		@Size(max = 32, message = "Versão dos termos deve ter no máximo 32 caracteres")
		String termsVersion) {

	public RegisterPartnerCompanyRequest {
		companyName = companyName != null ? companyName.trim() : null;
		cnpj = cnpj != null ? cnpj.trim() : null;
		corporateEmail =
				corporateEmail != null ? corporateEmail.trim().toLowerCase(Locale.ROOT) : null;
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
		termsVersion = termsVersion != null ? termsVersion.trim() : null;
	}

	private static String blankToNull(String value) {
		return value != null && !value.isBlank() ? value.trim() : null;
	}
}
