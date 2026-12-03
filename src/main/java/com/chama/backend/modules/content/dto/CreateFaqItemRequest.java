package com.chama.backend.modules.content.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Locale;

/** Payload administrativo para cadastro de item de FAQ (/faq). */
public record CreateFaqItemRequest(
		@NotBlank(message = "Pergunta é obrigatória")
		@Size(max = 300, message = "Pergunta deve ter no máximo 300 caracteres")
		String question,

		@NotBlank(message = "Resposta é obrigatória")
		@Size(max = 4000, message = "Resposta deve ter no máximo 4000 caracteres")
		String answer,

		@Size(max = 50, message = "Categoria deve ter no máximo 50 caracteres")
		String category,

		@Min(value = 0, message = "Ordem de exibição não pode ser negativa")
		Integer displayOrder) {

	public CreateFaqItemRequest {
		question = question != null ? question.trim() : null;
		answer = answer != null ? answer.trim() : null;
		category =
				category != null && !category.isBlank()
						? category.trim().toLowerCase(Locale.ROOT)
						: "geral";
		displayOrder = displayOrder != null ? displayOrder : 0;
	}
}
