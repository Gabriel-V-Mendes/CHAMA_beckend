package com.chama.backend.modules.content.dto;

import com.chama.backend.core.validation.SafeHttpUrl;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Payload administrativo para cadastro de depoimento na página inicial (/). */
public record CreateStoryRequest(
		@NotBlank(message = "Nome do estudante é obrigatório")
		@Size(max = 150, message = "Nome do estudante deve ter no máximo 150 caracteres")
		String studentName,

		@NotBlank(message = "Origem (escola ou comunidade) é obrigatória")
		@Size(max = 150, message = "Origem deve ter no máximo 150 caracteres")
		String origin,

		@NotBlank(message = "Depoimento é obrigatório")
		@Size(max = 2000, message = "Depoimento deve ter no máximo 2000 caracteres")
		String quote,

		@Size(max = 500, message = "URL do avatar deve ter no máximo 500 caracteres")
		@SafeHttpUrl(message = "URL do avatar deve ser uma URL HTTP/HTTPS pública válida")
		String avatarUrl,

		@Min(value = 0, message = "Ordem de exibição não pode ser negativa")
		Integer displayOrder) {

	public CreateStoryRequest {
		studentName = studentName != null ? studentName.trim() : null;
		origin = origin != null ? origin.trim() : null;
		quote = quote != null ? quote.trim() : null;
		avatarUrl = avatarUrl != null && !avatarUrl.isBlank() ? avatarUrl.trim() : null;
		displayOrder = displayOrder != null ? displayOrder : 0;
	}
}
