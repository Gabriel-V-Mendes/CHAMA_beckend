package com.chama.backend.modules.company.model;

import com.chama.backend.modules.user.model.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * Perfil de empresa parceira do CHAMA (tabela partner_companies). CNPJ e e-mail corporativo são
 * armazenados cifrados (AES-256-GCM) e indexados via HMAC-SHA256 com pepper para mitigação contra
 * vazamentos do banco de dados.
 */
@Entity
@Table(name = "partner_companies")
public class PartnerCompany {

	@Id
	@Column(name = "id", nullable = false, updatable = false)
	private UUID id;

	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "owner_user_id", nullable = false, unique = true)
	private User ownerUser;

	@Column(name = "company_name", nullable = false, length = 150)
	private String companyName;

	@Column(name = "slug", nullable = false, unique = true, length = 100)
	private String slug;

	@Column(name = "cnpj_encrypted", nullable = false, columnDefinition = "TEXT")
	private String cnpjEncrypted;

	@Column(name = "cnpj_hash", nullable = false, unique = true, length = 64)
	private String cnpjHash;

	@Column(name = "cnpj_last4", nullable = false, length = 4)
	private String cnpjLast4;

	@Column(name = "corporate_email_encrypted", nullable = false, columnDefinition = "TEXT")
	private String corporateEmailEncrypted;

	@Column(name = "logo_url", length = 500)
	private String logoUrl;

	@Column(name = "description", nullable = false, columnDefinition = "TEXT")
	private String description;

	@Column(name = "what_we_do", nullable = false, columnDefinition = "TEXT")
	private String whatWeDo;

	@Column(name = "industry", nullable = false, length = 100)
	private String industry;

	@Column(name = "city", length = 100)
	private String city;

	@Column(name = "state_uf", length = 2)
	private String stateUf;

	@Column(name = "website_url", length = 500)
	private String websiteUrl;

	@Column(name = "linkedin_url", length = 500)
	private String linkedinUrl;

	@Column(name = "instagram_url", length = 500)
	private String instagramUrl;

	@Column(name = "youtube_url", length = 500)
	private String youtubeUrl;

	@Enumerated(EnumType.STRING)
	@Column(name = "verification_status", nullable = false, length = 20)
	private CompanyVerificationStatus verificationStatus;

	@Column(name = "verified_at")
	private Instant verifiedAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Column(name = "deleted_at")
	private Instant deletedAt;

	protected PartnerCompany() {}

	public PartnerCompany(
			User ownerUser,
			String companyName,
			String slug,
			String cnpjEncrypted,
			String cnpjHash,
			String cnpjLast4,
			String corporateEmailEncrypted,
			String logoUrl,
			String description,
			String whatWeDo,
			String industry,
			String city,
			String stateUf,
			String websiteUrl,
			String linkedinUrl,
			String instagramUrl,
			String youtubeUrl) {
		this.ownerUser = ownerUser;
		this.companyName = companyName;
		this.slug = slug;
		this.cnpjEncrypted = cnpjEncrypted;
		this.cnpjHash = cnpjHash;
		this.cnpjLast4 = cnpjLast4;
		this.corporateEmailEncrypted = corporateEmailEncrypted;
		this.logoUrl = logoUrl;
		this.description = description;
		this.whatWeDo = whatWeDo;
		this.industry = industry;
		this.city = city;
		this.stateUf = stateUf;
		this.websiteUrl = websiteUrl;
		this.linkedinUrl = linkedinUrl;
		this.instagramUrl = instagramUrl;
		this.youtubeUrl = youtubeUrl;
		this.verificationStatus = CompanyVerificationStatus.PENDING_REVIEW;
	}

	/** Atualiza campos públicos editáveis do perfil da empresa. */
	public void updateProfile(
			String companyName,
			String logoUrl,
			String description,
			String whatWeDo,
			String industry,
			String city,
			String stateUf,
			String websiteUrl,
			String linkedinUrl,
			String instagramUrl,
			String youtubeUrl) {
		this.companyName = companyName;
		this.logoUrl = logoUrl;
		this.description = description;
		this.whatWeDo = whatWeDo;
		this.industry = industry;
		this.city = city;
		this.stateUf = stateUf;
		this.websiteUrl = websiteUrl;
		this.linkedinUrl = linkedinUrl;
		this.instagramUrl = instagramUrl;
		this.youtubeUrl = youtubeUrl;
	}

	public void approve(Instant now) {
		this.verificationStatus = CompanyVerificationStatus.APPROVED;
		this.verifiedAt = now;
	}

	public void suspend() {
		this.verificationStatus = CompanyVerificationStatus.SUSPENDED;
	}

	/** Anonimiza dados sensíveis e realiza soft delete (LGPD Art. 18). */
	public void anonymizeAndDelete(String anonymizedCnpjEncrypted, String anonymizedCnpjHash, String anonymizedEmailEncrypted, Instant now) {
		this.companyName = "Empresa removida";
		this.slug = "deleted-" + this.id;
		this.cnpjEncrypted = anonymizedCnpjEncrypted;
		this.cnpjHash = anonymizedCnpjHash;
		this.cnpjLast4 = "0000";
		this.corporateEmailEncrypted = anonymizedEmailEncrypted;
		this.logoUrl = null;
		this.description = "Perfil removido pelo titular.";
		this.whatWeDo = "Perfil removido pelo titular.";
		this.industry = "Removido";
		this.city = null;
		this.stateUf = null;
		this.websiteUrl = null;
		this.linkedinUrl = null;
		this.instagramUrl = null;
		this.youtubeUrl = null;
		this.verificationStatus = CompanyVerificationStatus.SUSPENDED;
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

	public User getOwnerUser() {
		return ownerUser;
	}

	public String getCompanyName() {
		return companyName;
	}

	public String getSlug() {
		return slug;
	}

	public String getCnpjEncrypted() {
		return cnpjEncrypted;
	}

	public String getCnpjHash() {
		return cnpjHash;
	}

	public String getCnpjLast4() {
		return cnpjLast4;
	}

	public String getCorporateEmailEncrypted() {
		return corporateEmailEncrypted;
	}

	public String getLogoUrl() {
		return logoUrl;
	}

	public String getDescription() {
		return description;
	}

	public String getWhatWeDo() {
		return whatWeDo;
	}

	public String getIndustry() {
		return industry;
	}

	public String getCity() {
		return city;
	}

	public String getStateUf() {
		return stateUf;
	}

	public String getWebsiteUrl() {
		return websiteUrl;
	}

	public String getLinkedinUrl() {
		return linkedinUrl;
	}

	public String getInstagramUrl() {
		return instagramUrl;
	}

	public String getYoutubeUrl() {
		return youtubeUrl;
	}

	public CompanyVerificationStatus getVerificationStatus() {
		return verificationStatus;
	}

	public Instant getVerifiedAt() {
		return verifiedAt;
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
