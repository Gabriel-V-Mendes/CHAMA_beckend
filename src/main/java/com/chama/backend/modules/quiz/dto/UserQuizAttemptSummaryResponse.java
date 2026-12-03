package com.chama.backend.modules.quiz.dto;

import com.chama.backend.modules.quiz.model.QuizMode;
import java.time.Instant;
import java.util.UUID;

/** Histórico resumido de tentativas de quiz do usuário autenticado (/usuario). */
public record UserQuizAttemptSummaryResponse(
		UUID attemptId,
		UUID quizId,
		String quizSlug,
		String quizTitle,
		QuizMode quizMode,
		Integer score,
		int totalQuestions,
		String recommendedTrackCode,
		int xpAwarded,
		Instant createdAt) {}
