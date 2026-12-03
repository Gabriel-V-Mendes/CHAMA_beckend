package com.chama.backend.modules.user.model;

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

/** Entidade de credenciais, perfil base, gamificação e papel de acesso do usuário (tabela users). */
@Entity
@Table(name = "users")
public class User {

	@Id
	@Column(name = "id", nullable = false, updatable = false)
	private UUID id;

	@Column(name = "full_name", nullable = false, length = 150)
	private String fullName;

	@Column(name = "email", nullable = false, unique = true, length = 254)
	private String email;

	@Column(name = "password_hash", nullable = false)
	private String passwordHash;

	@Column(name = "bio")
	private String bio;

	@Column(name = "city", length = 100)
	private String city;

	@Column(name = "state_uf", length = 2)
	private String stateUf;

	@Column(name = "avatar_url", length = 500)
	private String avatarUrl;

	@Enumerated(EnumType.STRING)
	@Column(name = "role", nullable = false, length = 20)
	private UserRole role;

	@Column(name = "xp_total", nullable = false)
	private long xpTotal = 0L;

	@Column(name = "email_verified_at")
	private Instant emailVerifiedAt;

	@Column(name = "is_active", nullable = false)
	private boolean isActive = true;

	@Column(name = "terms_version", length = 32)
	private String termsVersion;

	@Column(name = "terms_accepted_at")
	private Instant termsAcceptedAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Column(name = "deleted_at")
	private Instant deletedAt;

	protected User() {}

	/** Construtor para criação direta via POST /api/v1/users (xp_total iniciado em 0). */
	public User(
			String fullName,
			String email,
			String passwordHash,
			String bio,
			String city,
			String stateUf,
			UserRole role) {
		this.fullName = fullName;
		this.email = email;
		this.passwordHash = passwordHash;
		this.bio = bio;
		this.city = city;
		this.stateUf = stateUf;
		this.role = role;
		this.xpTotal = 0L;
	}

	/** Construtor para fluxo de registro com aceite explícito de termos (LGPD). */
	public User(
			String fullName,
			String email,
			String passwordHash,
			String city,
			UserRole role,
			String termsVersion,
			Instant termsAcceptedAt) {
		this.fullName = fullName;
		this.email = email;
		this.passwordHash = passwordHash;
		this.city = city;
		this.role = role;
		this.termsVersion = termsVersion;
		this.termsAcceptedAt = termsAcceptedAt;
		this.xpTotal = 0L;
	}

	/** Construtor de compatibilidade para cenários sem nome/cidade explícitos. */
	public User(
			String email,
			String passwordHash,
			UserRole role,
			String termsVersion,
			Instant termsAcceptedAt) {
		this(email, email, passwordHash, null, role, termsVersion, termsAcceptedAt);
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

	/** Atualiza campos editáveis do perfil pelo próprio titular (/usuario). */
	public void updateProfile(
			String fullName, String bio, String city, String stateUf, String avatarUrl) {
		this.fullName = fullName;
		this.bio = bio;
		this.city = city;
		this.stateUf = stateUf;
		this.avatarUrl = avatarUrl;
	}

	/** Incrementa pontuação de gamificação (XP) preservando invariante >= 0. */
	public void addXp(int xp) {
		if (xp > 0) {
			this.xpTotal += xp;
		}
	}

	/**
	 * Anonimiza PII e desativa a conta em atendimento ao Art. 18 da LGPD (exclusão definitiva pelo
	 * titular), preservando integridade referencial de registros agregados.
	 */
	public void anonymizeAndDeactivate(Instant now) {
		this.fullName = "Usuário anonimizado";
		this.email = "deleted-" + this.id + "@anonymized.invalid";
		this.bio = null;
		this.city = null;
		this.stateUf = null;
		this.avatarUrl = null;
		this.isActive = false;
		this.deletedAt = now;
	}

	public UUID getId() {
		return id;
	}

	public String getFullName() {
		return fullName;
	}

	public String getEmail() {
		return email;
	}

	public String getPasswordHash() {
		return passwordHash;
	}

	public String getBio() {
		return bio;
	}

	public String getCity() {
		return city;
	}

	public String getStateUf() {
		return stateUf;
	}

	public String getAvatarUrl() {
		return avatarUrl;
	}

	public UserRole getRole() {
		return role;
	}

	public long getXpTotal() {
		return xpTotal;
	}

	public Instant getEmailVerifiedAt() {
		return emailVerifiedAt;
	}

	public boolean isActive() {
		return isActive;
	}

	public String getTermsVersion() {
		return termsVersion;
	}

	public Instant getTermsAcceptedAt() {
		return termsAcceptedAt;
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
