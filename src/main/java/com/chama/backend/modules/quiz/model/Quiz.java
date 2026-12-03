package com.chama.backend.modules.quiz.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Entidade principal de um quiz interativo exibido em /quizzes. */
@Entity
@Table(name = "quizzes")
public class Quiz {

	@Id
	@Column(name = "id", nullable = false, updatable = false)
	private UUID id;

	@Column(name = "slug", nullable = false, unique = true, length = 64)
	private String slug;

	@Enumerated(EnumType.STRING)
	@Column(name = "mode", nullable = false, length = 20)
	private QuizMode mode;

	@Column(name = "title", nullable = false, length = 150)
	private String title;

	@Column(name = "subtitle", nullable = false, columnDefinition = "TEXT")
	private String subtitle;

	@Column(name = "xp_reward", nullable = false)
	private int xpReward;

	@Column(name = "is_published", nullable = false)
	private boolean isPublished;

	@Column(name = "display_order", nullable = false)
	private int displayOrder;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected Quiz() {}

	@PrePersist
	void onCreate() {
		Instant now = Instant.now();
		if (this.id == null) {
			this.id = UUID.randomUUID();
		}
		if (this.createdAt == null) {
			this.createdAt = now;
		}
		this.updatedAt = this.createdAt;
	}

	@PreUpdate
	void onUpdate() {
		this.updatedAt = Instant.now();
	}

	public UUID getId() {
		return id;
	}

	public String getSlug() {
		return slug;
	}

	public QuizMode getMode() {
		return mode;
	}

	public String getTitle() {
		return title;
	}

	public String getSubtitle() {
		return subtitle;
	}

	public int getXpReward() {
		return xpReward;
	}

	public boolean isPublished() {
		return isPublished;
	}

	public int getDisplayOrder() {
		return displayOrder;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}
}
