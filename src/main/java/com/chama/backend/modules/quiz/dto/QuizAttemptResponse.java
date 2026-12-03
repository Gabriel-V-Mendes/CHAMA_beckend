package com.chama.backend.modules.quiz.dto;

import com.chama.backend.modules.quiz.model.QuizMode;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Resultado consolidado da submissão de um quiz (modo knowledge ou career). */
public record QuizAttemptResponse(
		UUID attemptId,
		String quizSlug,
		QuizMode mode,
		Integer score,
		int totalQuestions,
		String feedbackLevel,
		RecommendedTrack recommendedTrack,
		Map<String, Integer> trackScores,
		int xpAwarded,
		List<QuestionFeedback> details,
		Instant createdAt) {

	public record RecommendedTrack(String code, String title, String summary, String nextStep) {}

	public record QuestionFeedback(
			UUID questionId,
			UUID selectedOptionId,
			UUID correctOptionId,
			boolean isCorrect,
			String explanation) {}
}
