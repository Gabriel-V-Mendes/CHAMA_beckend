package com.chama.backend.modules.content.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Depoimento de participante exibido na seção "Histórias" da página inicial (/). */
@Entity
@Table(name = "stories")
public class Story {

	@Id
	@Column(name = "id", nullable = false, updatable = false)
	private UUID id;

	@Column(name = "student_name", nullable = false, length = 150)
	private String studentName;

	@Column(name = "origin", nullable = false, length = 150)
	private String origin;

	@Column(name = "quote", nullable = false, columnDefinition = "TEXT")
	private String quote;

	@Column(name = "avatar_url", length = 500)
	private String avatarUrl;

	@Column(name = "display_order", nullable = false)
	private int displayOrder;

	@Column(name = "is_published", nullable = false)
	private boolean isPublished;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Column(name = "deleted_at")
	private Instant deletedAt;

	protected Story() {}

	public Story(String studentName, String origin, String quote, String avatarUrl, int displayOrder) {
		this.studentName = studentName;
		this.origin = origin;
		this.quote = quote;
		this.avatarUrl = avatarUrl;
		this.displayOrder = displayOrder;
		this.isPublished = true;
	}

	public void softDelete(Instant now) {
		this.deletedAt = now;
		this.isPublished = false;
	}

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

	public String getStudentName() {
		return studentName;
	}

	public String getOrigin() {
		return origin;
	}

	public String getQuote() {
		return quote;
	}

	public String getAvatarUrl() {
		return avatarUrl;
	}

	public int getDisplayOrder() {
		return displayOrder;
	}

	public boolean isPublished() {
		return isPublished;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getDeletedAt() {
		return deletedAt;
	}
}
