package com.chama.backend.modules.quiz.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/** Payload de submissão de respostas de um quiz (/quizzes). */
public record SubmitQuizAttemptRequest(
		@NotEmpty(message = "Envie ao menos uma resposta para o quiz")
		@Size(max = 100, message = "Número máximo de respostas excedido")
		@Valid
		List<@NotNull(message = "Item de resposta não pode ser nulo") AnswerItem> answers) {

	public record AnswerItem(
			@NotNull(message = "question_id é obrigatório") UUID questionId,
			@NotNull(message = "option_id é obrigatório") UUID optionId) {}
}
