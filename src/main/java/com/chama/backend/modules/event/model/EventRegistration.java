package com.chama.backend.modules.event.model;

import com.chama.backend.modules.user.model.User;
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
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;

/** Entidade JPA de inscrição de participante em evento com chave única (event_id, user_id). */
@Entity
@Table(
		name = "event_registrations",
		uniqueConstraints =
				@UniqueConstraint(
						name = "uq_event_registrations_event_user",
						columnNames = {"event_id", "user_id"}))
public class EventRegistration {

	@Id
	@Column(name = "id", nullable = false, updatable = false)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "event_id", nullable = false, updatable = false)
	private Event event;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false, updatable = false)
	private User user;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 20)
	private RegistrationStatus status;

	@Column(name = "registered_at", nullable = false)
	private Instant registeredAt;

	@Column(name = "cancelled_at")
	private Instant cancelledAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected EventRegistration() {}

	public EventRegistration(Event event, User user, Instant registeredAt) {
		this.event = event;
		this.user = user;
		this.status = RegistrationStatus.CONFIRMED;
		this.registeredAt = registeredAt;
	}

	/** Reativa uma inscrição cancelada, reaproveitando a mesma linha (UNIQUE event_id, user_id). */
	public void reconfirm(Instant now) {
		this.status = RegistrationStatus.CONFIRMED;
		this.registeredAt = now;
		this.cancelledAt = null;
	}

	public void cancel(Instant now) {
		this.status = RegistrationStatus.CANCELLED;
		this.cancelledAt = now;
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
		this.updatedAt = now;
	}

	@PreUpdate
	void onUpdate() {
		this.updatedAt = Instant.now();
	}

	public UUID getId() {
		return id;
	}

	public Event getEvent() {
		return event;
	}

	public User getUser() {
		return user;
	}

	public RegistrationStatus getStatus() {
		return status;
	}

	public Instant getRegisteredAt() {
		return registeredAt;
	}

	public Instant getCancelledAt() {
		return cancelledAt;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}
}
