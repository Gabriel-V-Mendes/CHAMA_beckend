package com.chama.backend.modules.quiz.dto;

import com.chama.backend.modules.quiz.model.QuizMode;
import java.util.List;
import java.util.UUID;

/**
 * Detalhe de um quiz para preenchimento. Não expõe gabarito (is_correct), explicações ou códigos de
 * trilha antes do envio da tentativa.
 */
public record QuizDetailResponse(
		UUID id,
		String slug,
		QuizMode mode,
		String title,
		String subtitle,
		int xpReward,
		List<QuestionItem> questions) {

	public record QuestionItem(
			UUID id, String prompt, int displayOrder, List<OptionItem> options) {}

	public record OptionItem(UUID id, String label, int displayOrder) {}
}
