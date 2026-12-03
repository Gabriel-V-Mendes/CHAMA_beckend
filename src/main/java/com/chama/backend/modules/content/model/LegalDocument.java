package com.chama.backend.modules.content.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Documento legal versionado (Termos e Privacidade / LGPD) da página /privacidade. */
@Entity
@Table(name = "legal_documents")
public class LegalDocument {

	@Id
	@Column(name = "id", nullable = false, updatable = false)
	private UUID id;

	@Column(name = "version", nullable = false, unique = true, length = 32)
	private String version;

	@Column(name = "title", nullable = false, length = 200)
	private String title;

	@Column(name = "intro", nullable = false, columnDefinition = "TEXT")
	private String intro;

	@Column(name = "minors_heading", nullable = false, length = 200)
	private String minorsHeading;

	@Column(name = "minors_body", nullable = false, columnDefinition = "TEXT")
	private String minorsBody;

	@Column(name = "content_json", nullable = false, columnDefinition = "TEXT")
	private String contentJson;

	@Column(name = "is_current", nullable = false)
	private boolean isCurrent;

	@Column(name = "published_at", nullable = false)
	private Instant publishedAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected LegalDocument() {}

	public UUID getId() {
		return id;
	}

	public String getVersion() {
		return version;
	}

	public String getTitle() {
		return title;
	}

	public String getIntro() {
		return intro;
	}

	public String getMinorsHeading() {
		return minorsHeading;
	}

	public String getMinorsBody() {
		return minorsBody;
	}

	public String getContentJson() {
		return contentJson;
	}

	public boolean isCurrent() {
		return isCurrent;
	}

	public Instant getPublishedAt() {
		return publishedAt;
	}
}
