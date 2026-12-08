package com.chama.backend.modules.user.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Registro allowlist de colaboradores oficiais do repositório Gabriel-V-Mendes/CHAMA_beckend com
 * privilégio administrativo total na plataforma (tabela repository_collaborators).
 */
@Entity
@Table(name = "repository_collaborators")
public class RepositoryCollaborator {

	@Id
	@Column(name = "github_user_id", nullable = false, updatable = false)
	private Long githubUserId;

	@Column(name = "github_username", nullable = false, unique = true, length = 39)
	private String githubUsername;

	@Column(name = "display_name", nullable = false, length = 150)
	private String displayName;

	@Column(name = "repository_full_name", nullable = false, length = 150)
	private String repositoryFullName;

	@Column(name = "github_permission", nullable = false, length = 32)
	private String githubPermission;

	@Column(name = "is_repo_collaborator", nullable = false)
	private boolean isRepoCollaborator = true;

	@Column(name = "is_platform_admin", nullable = false)
	private boolean isPlatformAdmin = true;

	@Column(name = "is_active", nullable = false)
	private boolean isActive = true;

	@OneToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "user_id", unique = true)
	private User user;

	@Column(name = "activated_at")
	private Instant activatedAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected RepositoryCollaborator() {}

	@PrePersist
	void onCreate() {
		Instant now = Instant.now();
		if (this.createdAt == null) {
			this.createdAt = now;
		}
		this.updatedAt = this.createdAt;
	}

	@PreUpdate
	void onUpdate() {
		this.updatedAt = Instant.now();
	}

	/** Indica se o colaborador está elegível para receber acesso administrativo total. */
	public boolean isEligibleForAdminAccess() {
		return this.isActive && this.isRepoCollaborator && this.isPlatformAdmin;
	}

	/** Vincula a conta administrativa provisionada ao colaborador oficial do repositório. */
	public void linkUser(User user, Instant now) {
		this.user = user;
		this.activatedAt = now;
	}

	/** Desvincula a conta quando o titular solicita exclusão/anonimização (LGPD Art. 18). */
	public void unlinkUser() {
		this.user = null;
		this.activatedAt = null;
	}

	public Long getGithubUserId() {
		return githubUserId;
	}

	public String getGithubUsername() {
		return githubUsername;
	}

	public String getDisplayName() {
		return displayName;
	}

	public String getRepositoryFullName() {
		return repositoryFullName;
	}

	public String getGithubPermission() {
		return githubPermission;
	}

	public boolean isRepoCollaborator() {
		return isRepoCollaborator;
	}

	public boolean isPlatformAdmin() {
		return isPlatformAdmin;
	}

	public boolean isActive() {
		return isActive;
	}

	public User getUser() {
		return user;
	}

	public Instant getActivatedAt() {
		return activatedAt;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}
}
