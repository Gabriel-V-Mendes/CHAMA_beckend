package com.chama.backend.modules.content.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Guia rápido / material de apoio exibido na página /apoio. */
@Entity
@Table(name = "support_resources")
public class SupportResource {

	@Id
	@Column(name = "id", nullable = false, updatable = false)
	private UUID id;

	@Column(name = "title", nullable = false, length = 150)
	private String title;

	@Column(name = "description", nullable = false, columnDefinition = "TEXT")
	private String description;

	@Column(name = "resource_url", length = 500)
	private String resourceUrl;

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

	protected SupportResource() {}

	public SupportResource(String title, String description, String resourceUrl, int displayOrder) {
		this.title = title;
		this.description = description;
		this.resourceUrl = resourceUrl;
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

	public String getTitle() {
		return title;
	}

	public String getDescription() {
		return description;
	}

	public String getResourceUrl() {
		return resourceUrl;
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
