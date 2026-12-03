package com.chama.backend.modules.company.model;

import com.chama.backend.modules.event.model.EventModality;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Oportunidade promovida por uma empresa parceira (curso, evento ou vaga de trabalho). */
@Entity
@Table(name = "partner_opportunities")
public class PartnerOpportunity {

	@Id
	@Column(name = "id", nullable = false, updatable = false)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "company_id", nullable = false)
	private PartnerCompany company;

	@Enumerated(EnumType.STRING)
	@Column(name = "type", nullable = false, length = 20)
	private OpportunityType type;

	@Column(name = "title", nullable = false, length = 150)
	private String title;

	@Column(name = "description", nullable = false, columnDefinition = "TEXT")
	private String description;

	@Enumerated(EnumType.STRING)
	@Column(name = "modality", nullable = false, length = 20)
	private EventModality modality;

	@Column(name = "city", length = 100)
	private String city;

	@Column(name = "state_uf", length = 2)
	private String stateUf;

	@Column(name = "application_url", length = 500)
	private String applicationUrl;

	@Column(name = "starts_at")
	private Instant startsAt;

	@Column(name = "expires_at")
	private Instant expiresAt;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 20)
	private OpportunityStatus status;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Column(name = "deleted_at")
	private Instant deletedAt;

	protected PartnerOpportunity() {}

	public PartnerOpportunity(
			PartnerCompany company,
			OpportunityType type,
			String title,
			String description,
			EventModality modality,
			String city,
			String stateUf,
			String applicationUrl,
			Instant startsAt,
			Instant expiresAt) {
		this.company = company;
		this.type = type;
		this.title = title;
		this.description = description;
		this.modality = modality;
		this.city = city;
		this.stateUf = stateUf;
		this.applicationUrl = applicationUrl;
		this.startsAt = startsAt;
		this.expiresAt = expiresAt;
		this.status = OpportunityStatus.DRAFT;
	}

	public void updateDetails(
			OpportunityType type,
			String title,
			String description,
			EventModality modality,
			String city,
			String stateUf,
			String applicationUrl,
			Instant startsAt,
			Instant expiresAt) {
		this.type = type;
		this.title = title;
		this.description = description;
		this.modality = modality;
		this.city = city;
		this.stateUf = stateUf;
		this.applicationUrl = applicationUrl;
		this.startsAt = startsAt;
		this.expiresAt = expiresAt;
	}

	public void publish() {
		this.status = OpportunityStatus.PUBLISHED;
	}

	public void close() {
		this.status = OpportunityStatus.CLOSED;
	}

	public void softDelete(Instant now) {
		this.status = OpportunityStatus.ARCHIVED;
		this.deletedAt = now;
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

	public PartnerCompany getCompany() {
		return company;
	}

	public OpportunityType getType() {
		return type;
	}

	public String getTitle() {
		return title;
	}

	public String getDescription() {
		return description;
	}

	public EventModality getModality() {
		return modality;
	}

	public String getCity() {
		return city;
	}

	public String getStateUf() {
		return stateUf;
	}

	public String getApplicationUrl() {
		return applicationUrl;
	}

	public Instant getStartsAt() {
		return startsAt;
	}

	public Instant getExpiresAt() {
		return expiresAt;
	}

	public OpportunityStatus getStatus() {
		return status;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

	public Instant getDeletedAt() {
		return deletedAt;
	}
}
