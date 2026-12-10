package com.chama.backend.modules.content.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Parceiro institucional exibido no rodapé da Home (/). */
@Entity
@Table(name = "partners")
public class Partner {

	@Id
	@Column(name = "id", nullable = false, updatable = false)
	private UUID id;

	@Column(name = "slug", nullable = false, unique = true, length = 64)
	private String slug;

	@Column(name = "name", nullable = false, length = 150)
	private String name;

	@Column(name = "logo_url", length = 500)
	private String logoUrl;

	@Column(name = "website_url", length = 500)
	private String websiteUrl;

	@Column(name = "display_order", nullable = false)
	private int displayOrder;

	@Column(name = "is_active", nullable = false)
	private boolean isActive;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Column(name = "deleted_at")
	private Instant deletedAt;

	protected Partner() {}

	public Partner(String slug, String name, String logoUrl, String websiteUrl, int displayOrder) {
		this.slug = slug;
		this.name = name;
		this.logoUrl = logoUrl;
		this.websiteUrl = websiteUrl;
		this.displayOrder = displayOrder;
		this.isActive = true;
	}

	public void softDelete(Instant now) {
		this.slug = "del-" + this.id;
		this.deletedAt = now;
		this.isActive = false;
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

	public String getSlug() {
		return slug;
	}

	public String getName() {
		return name;
	}

	public String getLogoUrl() {
		return logoUrl;
	}

	public String getWebsiteUrl() {
		return websiteUrl;
	}

	public int getDisplayOrder() {
		return displayOrder;
	}

	public boolean isActive() {
		return isActive;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getDeletedAt() {
		return deletedAt;
	}
}
