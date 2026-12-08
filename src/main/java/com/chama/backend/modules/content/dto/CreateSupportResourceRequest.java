package com.chama.backend.modules.content.dto;

import com.chama.backend.core.validation.SafeHttpUrl;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Payload administrativo para cadastro de guia de apoio (/apoio). */
public record CreateSupportResourceRequest(
		@NotBlank(message = "Título é obrigatório")
		@Size(max = 150, message = "Título deve ter no máximo 150 caracteres")
		String title,

		@NotBlank(message = "Descrição é obrigatória")
		@Size(max = 2000, message = "Descrição deve ter no máximo 2000 caracteres")
		String description,

		@Size(max = 500, message = "URL do recurso deve ter no máximo 500 caracteres")
		@SafeHttpUrl(message = "URL do recurso deve ser uma URL HTTP/HTTPS pública válida")
		String resourceUrl,

		@Min(value = 0, message = "Ordem de exibição não pode ser negativa")
		Integer displayOrder) {

	public CreateSupportResourceRequest {
		title = title != null ? title.trim() : null;
		description = description != null ? description.trim() : null;
		resourceUrl = resourceUrl != null && !resourceUrl.isBlank() ? resourceUrl.trim() : null;
		displayOrder = displayOrder != null ? displayOrder : 0;
	}
}
