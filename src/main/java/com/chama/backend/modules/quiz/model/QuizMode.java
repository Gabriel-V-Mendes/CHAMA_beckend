package com.chama.backend.modules.quiz.model;

import com.fasterxml.jackson.annotation.JsonValue;

/** Modos suportados pelos quizzes da página /quizzes. */
public enum QuizMode {
	KNOWLEDGE("knowledge"),
	CAREER("career");

	private final String value;

	QuizMode(String value) {
		this.value = value;
	}

	@JsonValue
	public String getValue() {
		return value;
	}
}
