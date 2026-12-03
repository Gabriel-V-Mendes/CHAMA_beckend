package com.chama.backend.modules.content.dto;

import com.chama.backend.core.validation.SafeHttpUrl;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;

/** Payload administrativo para cadastro de parceiro exibido na Home (/). */
public record CreatePartnerRequest(
		@NotBlank(message = "Slug é obrigatório")
		@Size(max = 64, message = "Slug deve ter no máximo 64 caracteres")
		@Pattern(
				regexp = "^[a-z0-9]+(?:-[a-z0-9]+)*$",
				message = "Slug deve usar apenas letras minúsculas, números e hífens")
		String slug,

		@NotBlank(message = "Nome do parceiro é obrigatório")
		@Size(max = 150, message = "Nome deve ter no máximo 150 caracteres")
		String name,

		@Size(max = 500, message = "URL da logo deve ter no máximo 500 caracteres")
		@SafeHttpUrl(message = "URL da logo deve ser uma URL HTTP/HTTPS pública válida")
		String logoUrl,

		@Size(max = 500, message = "URL do site deve ter no máximo 500 caracteres")
		@SafeHttpUrl(message = "URL do site deve ser uma URL HTTP/HTTPS pública válida")
		String websiteUrl,

		@Min(value = 0, message = "Ordem de exibição não pode ser negativa")
		Integer displayOrder) {

	public CreatePartnerRequest {
		slug = slug != null ? slug.trim().toLowerCase(Locale.ROOT) : null;
		name = name != null ? name.trim() : null;
		logoUrl = logoUrl != null && !logoUrl.isBlank() ? logoUrl.trim() : null;
		websiteUrl = websiteUrl != null && !websiteUrl.isBlank() ? websiteUrl.trim() : null;
		displayOrder = displayOrder != null ? displayOrder : 0;
	}
}
