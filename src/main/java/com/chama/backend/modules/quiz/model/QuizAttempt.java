package com.chama.backend.modules.quiz.model;

import com.chama.backend.modules.user.model.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Registro de tentativa concluída de quiz (anônima ou associada ao usuário autenticado). */
@Entity
@Table(name = "quiz_attempts")
public class QuizAttempt {

	@Id
	@Column(name = "id", nullable = false, updatable = false)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "quiz_id", nullable = false)
	private Quiz quiz;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "user_id")
	private User user;

	@Column(name = "score")
	private Integer score;

	@Column(name = "total_questions", nullable = false)
	private int totalQuestions;

	@Column(name = "recommended_track_code", length = 32)
	private String recommendedTrackCode;

	@Column(name = "xp_awarded", nullable = false)
	private int xpAwarded;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected QuizAttempt() {}

	public QuizAttempt(
			Quiz quiz,
			User user,
			Integer score,
			int totalQuestions,
			String recommendedTrackCode,
			int xpAwarded) {
		this.quiz = quiz;
		this.user = user;
		this.score = score;
		this.totalQuestions = totalQuestions;
		this.recommendedTrackCode = recommendedTrackCode;
		this.xpAwarded = xpAwarded;
	}

	@PrePersist
	void onCreate() {
		if (this.id == null) {
			this.id = UUID.randomUUID();
		}
		if (this.createdAt == null) {
			this.createdAt = Instant.now();
		}
	}

	public UUID getId() {
		return id;
	}

	public Quiz getQuiz() {
		return quiz;
	}

	public User getUser() {
		return user;
	}

	public Integer getScore() {
		return score;
	}

	public int getTotalQuestions() {
		return totalQuestions;
	}

	public String getRecommendedTrackCode() {
		return recommendedTrackCode;
	}

	public int getXpAwarded() {
		return xpAwarded;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}
