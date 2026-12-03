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

/** Alternativa de resposta de uma pergunta de quiz. */
@Entity
@Table(name = "quiz_options")
public class QuizOption {

	@Id
	@Column(name = "id", nullable = false, updatable = false)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "question_id", nullable = false)
	private QuizQuestion question;

	@Column(name = "label", nullable = false, length = 300)
	private String label;

	@Column(name = "is_correct", nullable = false)
	private boolean isCorrect;

	@Column(name = "track_code", length = 32)
	private String trackCode;

	@Column(name = "display_order", nullable = false)
	private int displayOrder;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected QuizOption() {}

	public UUID getId() {
		return id;
	}

	public QuizQuestion getQuestion() {
		return question;
	}

	public String getLabel() {
		return label;
	}

	public boolean isCorrect() {
		return isCorrect;
	}

	public String getTrackCode() {
		return trackCode;
	}

	public int getDisplayOrder() {
		return displayOrder;
	}
}
