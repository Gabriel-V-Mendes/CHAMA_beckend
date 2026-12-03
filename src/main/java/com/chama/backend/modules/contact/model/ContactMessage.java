package com.chama.backend.modules.contact.model;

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

/** Mensagem enviada pelo formulário público da página /contato. */
@Entity
@Table(name = "contact_messages")
public class ContactMessage {

	@Id
	@Column(name = "id", nullable = false, updatable = false)
	private UUID id;

	@Column(name = "full_name", nullable = false, length = 150)
	private String fullName;

	@Column(name = "contact", nullable = false, length = 150)
	private String contact;

	@Enumerated(EnumType.STRING)
	@Column(name = "subject", nullable = false, length = 30)
	private ContactSubject subject;

	@Column(name = "message", nullable = false, columnDefinition = "TEXT")
	private String message;

	@Column(name = "privacy_accepted", nullable = false)
	private boolean privacyAccepted;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 20)
	private ContactMessageStatus status;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected ContactMessage() {}

	public ContactMessage(
			String fullName,
			String contact,
			ContactSubject subject,
			String message,
			boolean privacyAccepted) {
		this.fullName = fullName;
		this.contact = contact;
		this.subject = subject;
		this.message = message;
		this.privacyAccepted = privacyAccepted;
		this.status = ContactMessageStatus.NEW;
	}

	public void updateStatus(ContactMessageStatus newStatus) {
		this.status = newStatus;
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

	public String getFullName() {
		return fullName;
	}

	public String getContact() {
		return contact;
	}

	public ContactSubject getSubject() {
		return subject;
	}

	public String getMessage() {
		return message;
	}

	public boolean isPrivacyAccepted() {
		return privacyAccepted;
	}

	public ContactMessageStatus getStatus() {
		return status;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}
}
