package com.chama.backend.modules.quiz.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Pergunta pertencente a um quiz interativo. */
@Entity
@Table(name = "quiz_questions")
public class QuizQuestion {

	@Id
	@Column(name = "id", nullable = false, updatable = false)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "quiz_id", nullable = false)
	private Quiz quiz;

	@Column(name = "prompt", nullable = false, columnDefinition = "TEXT")
	private String prompt;

	@Column(name = "explanation", columnDefinition = "TEXT")
	private String explanation;

	@Column(name = "display_order", nullable = false)
	private int displayOrder;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected QuizQuestion() {}

	public UUID getId() {
		return id;
	}

	public Quiz getQuiz() {
		return quiz;
	}

	public String getPrompt() {
		return prompt;
	}

	public String getExplanation() {
		return explanation;
	}

	public int getDisplayOrder() {
		return displayOrder;
	}
}
