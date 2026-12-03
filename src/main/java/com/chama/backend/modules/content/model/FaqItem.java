package com.chama.backend.modules.content.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Item de Pergunta Frequente exibido na página /faq. */
@Entity
@Table(name = "faq_items")
public class FaqItem {

	@Id
	@Column(name = "id", nullable = false, updatable = false)
	private UUID id;

	@Column(name = "question", nullable = false, length = 300)
	private String question;

	@Column(name = "answer", nullable = false, columnDefinition = "TEXT")
	private String answer;

	@Column(name = "category", nullable = false, length = 50)
	private String category;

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

	protected FaqItem() {}

	public FaqItem(String question, String answer, String category, int displayOrder) {
		this.question = question;
		this.answer = answer;
		this.category = category;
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

	public String getQuestion() {
		return question;
	}

	public String getAnswer() {
		return answer;
	}

	public String getCategory() {
		return category;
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
