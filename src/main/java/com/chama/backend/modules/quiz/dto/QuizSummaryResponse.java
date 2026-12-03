package com.chama.backend.modules.quiz.dto;

import com.chama.backend.modules.quiz.model.QuizMode;
import java.util.UUID;

/** Resumo de quiz publicado para seleção na página /quizzes. */
public record QuizSummaryResponse(
		UUID id,
		String slug,
		QuizMode mode,
		String title,
		String subtitle,
		int xpReward,
		long questionCount) {}
