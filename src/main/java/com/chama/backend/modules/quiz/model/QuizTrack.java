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

/** Trilha recomendada como resultado de quizzes no modo CAREER. */
@Entity
@Table(name = "quiz_tracks")
public class QuizTrack {

	@Id
	@Column(name = "id", nullable = false, updatable = false)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "quiz_id", nullable = false)
	private Quiz quiz;

	@Column(name = "code", nullable = false, length = 32)
	private String code;

	@Column(name = "title", nullable = false, length = 150)
	private String title;

	@Column(name = "summary", nullable = false, columnDefinition = "TEXT")
	private String summary;

	@Column(name = "next_step", nullable = false, columnDefinition = "TEXT")
	private String nextStep;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected QuizTrack() {}

	public UUID getId() {
		return id;
	}

	public Quiz getQuiz() {
		return quiz;
	}

	public String getCode() {
		return code;
	}

	public String getTitle() {
		return title;
	}

	public String getSummary() {
		return summary;
	}

	public String getNextStep() {
		return nextStep;
	}
}
