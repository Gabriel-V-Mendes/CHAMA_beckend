package com.chama.backend.modules.company.service;

import com.chama.backend.core.dto.PageResponse;
import com.chama.backend.core.dto.PaginationParams;
import com.chama.backend.core.exception.AppException;
import com.chama.backend.core.exception.DatabaseConstraintUtils;
import com.chama.backend.core.security.JwtTokenService;
import com.chama.backend.core.security.SensitiveDataCryptoService;
import com.chama.backend.core.validation.ValidCnpjValidator;
import com.chama.backend.modules.auth.model.RefreshToken;
import com.chama.backend.modules.auth.repository.RefreshTokenRepository;
import com.chama.backend.modules.company.dto.PartnerCompanyAuthResponse;
import com.chama.backend.modules.company.dto.PartnerCompanyPrivateResponse;
import com.chama.backend.modules.company.dto.PartnerCompanyPublicResponse;
import com.chama.backend.modules.company.dto.RegisterPartnerCompanyRequest;
import com.chama.backend.modules.company.dto.UpdatePartnerCompanyProfileRequest;
import com.chama.backend.modules.company.model.CompanyVerificationStatus;
import com.chama.backend.modules.company.model.PartnerCompany;
import com.chama.backend.modules.company.repository.PartnerCompanyRepository;
import com.chama.backend.modules.content.repository.LegalDocumentRepository;
import com.chama.backend.modules.event.mapper.EventMapper;
import com.chama.backend.modules.event.repository.EventRegistrationRepository;
import com.chama.backend.modules.event.repository.EventRepository;
import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.model.UserRole;
import com.chama.backend.modules.user.repository.UserRepository;
import com.chama.backend.modules.user.service.UserProfileService;
import jakarta.persistence.criteria.Predicate;
import java.text.Normalizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Regras de negócio, segurança em repouso (AES-256-GCM + HMAC-SHA256) e conformidade LGPD para o
 * cadastro, gestão e vitrine pública de empresas parceiras.
 */
@Service
public class PartnerCompanyService {

	private static final Logger log = LoggerFactory.getLogger(PartnerCompanyService.class);
	/** Slugs reservados que colidiriam com rotas estáticas de /api/v1/partner-companies/*. */
	private static final java.util.Set<String> RESERVED_SLUGS =
			java.util.Set.of("me", "admin", "register");

	private final PartnerCompanyRepository companyRepository;
	private final EventRepository eventRepository;
	private final EventRegistrationRepository eventRegistrationRepository;
	private final UserRepository userRepository;
	private final UserProfileService userProfileService;
	private final RefreshTokenRepository refreshTokenRepository;
	private final LegalDocumentRepository legalDocumentRepository;
	private final PasswordEncoder passwordEncoder;
	private final JwtTokenService jwtTokenService;
	private final SensitiveDataCryptoService cryptoService;

	public PartnerCompanyService(
			PartnerCompanyRepository companyRepository,
			EventRepository eventRepository,
			EventRegistrationRepository eventRegistrationRepository,
			UserRepository userRepository,
			UserProfileService userProfileService,
			RefreshTokenRepository refreshTokenRepository,
			LegalDocumentRepository legalDocumentRepository,
			PasswordEncoder passwordEncoder,
			JwtTokenService jwtTokenService,
			SensitiveDataCryptoService cryptoService) {
		this.companyRepository = companyRepository;
		this.eventRepository = eventRepository;
		this.eventRegistrationRepository = eventRegistrationRepository;
		this.userRepository = userRepository;
		this.userProfileService = userProfileService;
		this.refreshTokenRepository = refreshTokenRepository;
		this.legalDocumentRepository = legalDocumentRepository;
		this.passwordEncoder = passwordEncoder;
		this.jwtTokenService = jwtTokenService;
		this.cryptoService = cryptoService;
	}

	/**
	 * Cadastra nova empresa parceira com conta PARTNER (BCrypt >= 12), cifragem AES-256-GCM do CNPJ e
	 * do e-mail corporativo, blind index HMAC-SHA256 e emissão de tokens de sessão.
	 */
	@Transactional
	public PartnerCompanyAuthResponse register(RegisterPartnerCompanyRequest request) {
		validateCurrentTermsVersion(request.termsVersion());

		String normalizedCnpj = ValidCnpjValidator.normalize(request.cnpj());
		String cnpjHash = cryptoService.blindIndex(normalizedCnpj);

		if (userRepository.existsByEmailIgnoreCase(request.corporateEmail())) {
			throw AppException.conflict(
					"EMAIL_ALREADY_EXISTS", "Já existe uma conta cadastrada com este e-mail corporativo.");
		}
		if (companyRepository.existsByCnpjHash(cnpjHash)) {
			throw AppException.conflict(
					"CNPJ_ALREADY_EXISTS", "Já existe uma empresa cadastrada com este CNPJ.");
		}

		Instant now = Instant.now();
		String normalizedCity = EventMapper.normalizeCity(request.city());

		User ownerUser =
				new User(
						request.companyName(),
						request.corporateEmail(),
						passwordEncoder.encode(request.password()),
						normalizedCity,
						UserRole.PARTNER,
						request.termsVersion(),
						now);
		ownerUser.updateProfile(
				request.companyName(), null, normalizedCity, request.stateUf(), request.logoUrl());
		try {
			ownerUser = userRepository.saveAndFlush(ownerUser);
		} catch (DataIntegrityViolationException ex) {
			if (DatabaseConstraintUtils.isUniqueViolation(ex, "uk_users_email")) {
				throw AppException.conflict(
						"EMAIL_ALREADY_EXISTS", "Já existe uma conta cadastrada com este e-mail corporativo.");
			}
			throw ex;
		}

		String slug = generateUniqueSlug(request.companyName());
		String cnpjEncrypted = cryptoService.encrypt(normalizedCnpj);
		String cnpjLast4 = normalizedCnpj.substring(normalizedCnpj.length() - 4);
		String corporateEmailEncrypted = cryptoService.encrypt(request.corporateEmail());

		PartnerCompany company =
				new PartnerCompany(
						ownerUser,
						request.companyName(),
						slug,
						cnpjEncrypted,
						cnpjHash,
						cnpjLast4,
						corporateEmailEncrypted,
						request.logoUrl(),
						request.description(),
						request.whatWeDo(),
						request.industry(),
						normalizedCity,
						request.stateUf(),
						request.websiteUrl(),
						request.linkedinUrl(),
						request.instagramUrl(),
						request.youtubeUrl());
		try {
			company = companyRepository.saveAndFlush(company);
		} catch (DataIntegrityViolationException ex) {
			if (DatabaseConstraintUtils.isUniqueViolation(ex, "uk_partner_companies_cnpj_hash")) {
				throw AppException.conflict(
						"CNPJ_ALREADY_EXISTS", "Já existe uma empresa cadastrada com este CNPJ.");
			}
			if (DatabaseConstraintUtils.isUniqueViolation(ex, "uk_partner_companies_slug")) {
				throw AppException.conflict(
						"COMPANY_SLUG_CONFLICT",
						"Conflito temporário ao gerar identificador único da empresa. Tente novamente.");
			}
			throw ex;
		}

		String accessToken = jwtTokenService.generateAccessToken(ownerUser, now);
		String rawRefreshToken = jwtTokenService.generateOpaqueRefreshToken();
		String refreshHash = jwtTokenService.hashToken(rawRefreshToken);
		Instant refreshExpiresAt = now.plusSeconds(jwtTokenService.getRefreshTokenTtlSeconds());
		refreshTokenRepository.save(new RefreshToken(ownerUser, refreshHash, refreshExpiresAt));

		// Log sem PII: nunca registra CNPJ, e-mail ou nome da empresa em texto livre.
		log.info(
				"Nova empresa parceira cadastrada [company_id={}, owner_user_id={}, status={}]",
				company.getId(),
				ownerUser.getId(),
				company.getVerificationStatus());

		return PartnerCompanyAuthResponse.bearer(
				accessToken,
				rawRefreshToken,
				jwtTokenService.getAccessTokenTtlSeconds(),
				toPrivateResponse(company));
	}

	/** Listagem pública paginada apenas de empresas parceiras aprovadas (sem PII/CNPJ). */
	@Transactional(readOnly = true)
	public PageResponse<PartnerCompanyPublicResponse> listPublicCompanies(
			String industry, String stateUf, String city, String queryText, Integer page, Integer pageSize) {
		Pageable pageable =
				PaginationParams.of(page, pageSize, Sort.by(Sort.Direction.ASC, "companyName"));
		Specification<PartnerCompany> spec =
				(root, query, cb) -> {
					List<Predicate> predicates = new ArrayList<>();
					predicates.add(cb.isNull(root.get("deletedAt")));
					predicates.add(cb.equal(root.get("verificationStatus"), CompanyVerificationStatus.APPROVED));

					if (industry != null && !industry.isBlank()) {
						predicates.add(
								cb.like(
										cb.lower(root.get("industry")),
										"%" + escapeLike(industry.trim().toLowerCase(Locale.ROOT)) + "%",
										'\\'));
					}
					if (stateUf != null && !stateUf.isBlank()) {
						predicates.add(
								cb.equal(root.get("stateUf"), stateUf.trim().toUpperCase(Locale.ROOT)));
					}
					if (city != null && !city.isBlank()) {
						predicates.add(
								cb.like(
										cb.lower(root.get("city")),
										"%" + escapeLike(city.trim().toLowerCase(Locale.ROOT)) + "%",
										'\\'));
					}
					if (queryText != null && !queryText.isBlank()) {
						predicates.add(
								cb.like(
										cb.lower(root.get("companyName")),
										"%" + escapeLike(queryText.trim().toLowerCase(Locale.ROOT)) + "%",
										'\\'));
					}
					return cb.and(predicates.toArray(Predicate[]::new));
				};

		Page<PartnerCompany> result = companyRepository.findAll(spec, pageable);
		return PageResponse.from(result.map(this::toPublicResponse));
	}

	/** Detalhes públicos de uma empresa parceira aprovada pelo slug. */
	@Transactional(readOnly = true)
	public PartnerCompanyPublicResponse getPublicBySlug(String slug) {
		PartnerCompany company =
				companyRepository
						.findBySlugIgnoreCaseAndDeletedAtIsNull(slug)
						.filter(c -> c.getVerificationStatus() == CompanyVerificationStatus.APPROVED)
						.orElseThrow(
								() -> AppException.notFound("COMPANY_NOT_FOUND", "Empresa parceira não encontrada."));
		return toPublicResponse(company);
	}

	/** Retorna o perfil privado da empresa do usuário autenticado (PARTNER). */
	@Transactional(readOnly = true)
	public PartnerCompanyPrivateResponse getMyCompany(UUID callerId) {
		requireActivePartner(callerId);
		PartnerCompany company =
				companyRepository
						.findByOwnerUserIdAndDeletedAtIsNull(callerId)
						.orElseThrow(
								() -> AppException.notFound("COMPANY_NOT_FOUND", "Perfil de empresa não encontrado."));
		return toPrivateResponse(company);
	}

	/** Atualiza os campos editáveis do perfil da própria empresa parceira e sincroniza a conta base. */
	@Transactional
	public PartnerCompanyPrivateResponse updateMyCompany(
			UUID callerId, UpdatePartnerCompanyProfileRequest request) {
		User owner = requireActivePartner(callerId);
		PartnerCompany company =
				companyRepository
						.findByOwnerUserIdAndDeletedAtIsNull(callerId)
						.orElseThrow(
								() -> AppException.notFound("COMPANY_NOT_FOUND", "Perfil de empresa não encontrado."));

		String normalizedCity = EventMapper.normalizeCity(request.city());
		company.updateProfile(
				request.companyName(),
				request.logoUrl(),
				request.description(),
				request.whatWeDo(),
				request.industry(),
				normalizedCity,
				request.stateUf(),
				request.websiteUrl(),
				request.linkedinUrl(),
				request.instagramUrl(),
				request.youtubeUrl());
		company = companyRepository.saveAndFlush(company);

		owner.updateProfile(
				request.companyName(), owner.getBio(), normalizedCity, request.stateUf(), request.logoUrl());
		userRepository.saveAndFlush(owner);

		log.info("Perfil da empresa atualizado [company_id={}, caller_id={}]", company.getId(), callerId);
		return toPrivateResponse(company);
	}

	/**
	 * Exclusão/anonimização definitiva da empresa parceira, delegando ao fluxo unificado de
	 * anonimização LGPD Art. 18 (arquiva oportunidades, cancela eventos futuros e inscrições,
	 * anonimiza empresa e conta de login e revoga todos os refresh tokens ativos).
	 */
	@Transactional
	public void deleteMyCompany(UUID callerId) {
		requireActivePartner(callerId);
		PartnerCompany company =
				companyRepository
						.findByOwnerUserIdAndDeletedAtIsNull(callerId)
						.orElseThrow(
								() -> AppException.notFound("COMPANY_NOT_FOUND", "Perfil de empresa não encontrado."));

		userProfileService.deleteMyAccount(callerId);
		log.info(
				"Empresa parceira anonimizada e encerrada pelo titular (LGPD) [company_id={}, caller_id={}]",
				company.getId(),
				callerId);
	}

	/** Listagem administrativa de empresas parceiras com filtro opcional por status de verificação. */
	@Transactional(readOnly = true)
	public PageResponse<PartnerCompanyPrivateResponse> listForAdmin(
			UUID callerId, CompanyVerificationStatus status, Integer page, Integer pageSize) {
		requireActiveAdmin(callerId);
		Pageable pageable =
				PaginationParams.of(page, pageSize, Sort.by(Sort.Direction.DESC, "createdAt"));

		Specification<PartnerCompany> spec =
				(root, query, cb) -> {
					List<Predicate> predicates = new ArrayList<>();
					predicates.add(cb.isNull(root.get("deletedAt")));
					if (status != null) {
						predicates.add(cb.equal(root.get("verificationStatus"), status));
					}
					return cb.and(predicates.toArray(Predicate[]::new));
				};

		Page<PartnerCompany> result = companyRepository.findAll(spec, pageable);
		return PageResponse.from(result.map(this::toPrivateResponse));
	}

	/** Aprova uma empresa parceira para aparecer na vitrine pública e publicar oportunidades (ADMIN). */
	@Transactional
	public PartnerCompanyPrivateResponse approveCompany(UUID companyId, UUID callerId) {
		requireActiveAdmin(callerId);
		PartnerCompany company =
				companyRepository
						.findByIdAndDeletedAtIsNull(companyId)
						.orElseThrow(
								() -> AppException.notFound("COMPANY_NOT_FOUND", "Empresa parceira não encontrada."));
		company.approve(Instant.now());
		company = companyRepository.saveAndFlush(company);

		log.info("Empresa parceira aprovada [company_id={}, caller_id={}]", companyId, callerId);
		return toPrivateResponse(company);
	}

	/**
	 * Suspende uma empresa parceira removendo-a imediatamente da vitrine pública e cancelando seus
	 * eventos futuros ainda ativos (ADMIN).
	 */
	@Transactional
	public PartnerCompanyPrivateResponse suspendCompany(UUID companyId, UUID callerId) {
		requireActiveAdmin(callerId);
		PartnerCompany company =
				companyRepository
						.findByIdAndDeletedAtIsNull(companyId)
						.orElseThrow(
								() -> AppException.notFound("COMPANY_NOT_FOUND", "Empresa parceira não encontrada."));
		Instant now = Instant.now();
		company.suspend();
		company = companyRepository.saveAndFlush(company);

		UUID ownerUserId = company.getOwnerUser().getId();
		eventRegistrationRepository.cancelAllConfirmedFutureByEventOrganizerId(ownerUserId, now);
		eventRepository.cancelAllActiveFutureByOrganizerId(ownerUserId, now);

		log.info("Empresa parceira suspensa [company_id={}, caller_id={}]", companyId, callerId);
		return toPrivateResponse(company);
	}

	private User requireActivePartner(UUID callerId) {
		User caller =
				userRepository
						.findById(callerId)
						.filter(u -> u.isActive() && u.getDeletedAt() == null)
						.orElseThrow(
								() -> AppException.unauthorized("INVALID_TOKEN", "Conta inativa ou indisponível."));
		if (caller.getRole() != UserRole.PARTNER) {
			throw AppException.forbidden(
					"FORBIDDEN", "Apenas contas de empresas parceiras podem acessar este recurso.");
		}
		return caller;
	}

	private void requireActiveAdmin(UUID callerId) {
		User caller =
				userRepository
						.findById(callerId)
						.filter(u -> u.isActive() && u.getDeletedAt() == null)
						.orElseThrow(
								() -> AppException.unauthorized("INVALID_TOKEN", "Conta inativa ou indisponível."));
		if (caller.getRole() != UserRole.ADMIN) {
			throw AppException.forbidden(
					"FORBIDDEN", "Apenas administradores podem moderar empresas parceiras.");
		}
	}

	private String generateUniqueSlug(String companyName) {
		String normalized =
				Normalizer.normalize(companyName, Normalizer.Form.NFD)
						.replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
						.toLowerCase(Locale.ROOT)
						.replaceAll("[^a-z0-9]+", "-")
						.replaceAll("^-+|-+$", "");
		if (normalized.isBlank()) {
			normalized = "empresa";
		}
		String base = normalized.length() > 80 ? normalized.substring(0, 80).replaceAll("-+$", "") : normalized;
		if (base.isBlank()) {
			base = "empresa";
		}
		String candidate = RESERVED_SLUGS.contains(base) ? base + "-empresa" : base;
		while (RESERVED_SLUGS.contains(candidate) || companyRepository.existsBySlugIgnoreCase(candidate)) {
			String suffix = UUID.randomUUID().toString().substring(0, 6);
			candidate = base + "-" + suffix;
		}
		return candidate;
	}

	/** Garante que a versão dos termos aceita no cadastro corresponda ao documento legal vigente. */
	private void validateCurrentTermsVersion(String requestedVersion) {
		legalDocumentRepository
				.findFirstByIsCurrentTrueOrderByPublishedAtDesc()
				.ifPresent(
						currentDoc -> {
							if (!currentDoc.getVersion().equals(requestedVersion)) {
								throw AppException.unprocessable(
										"OUTDATED_TERMS_VERSION",
										"A versão dos termos informada não corresponde à versão vigente ("
												+ currentDoc.getVersion()
												+ ").");
							}
						});
	}

	/** Escapa curingas do operador SQL LIKE ('\', '%', '_') para busca literal segura. */
	private static String escapeLike(String raw) {
		return raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
	}

	private PartnerCompanyPublicResponse toPublicResponse(PartnerCompany company) {
		return new PartnerCompanyPublicResponse(
				company.getId(),
				company.getSlug(),
				company.getCompanyName(),
				company.getLogoUrl(),
				company.getDescription(),
				company.getWhatWeDo(),
				company.getIndustry(),
				company.getCity(),
				company.getStateUf(),
				company.getWebsiteUrl(),
				company.getLinkedinUrl(),
				company.getInstagramUrl(),
				company.getYoutubeUrl(),
				company.getCreatedAt());
	}

	private PartnerCompanyPrivateResponse toPrivateResponse(PartnerCompany company) {
		String decryptedEmail = cryptoService.decrypt(company.getCorporateEmailEncrypted());
		return new PartnerCompanyPrivateResponse(
				company.getId(),
				company.getSlug(),
				company.getCompanyName(),
				cryptoService.maskCnpjFromLast4(company.getCnpjLast4()),
				decryptedEmail,
				company.getLogoUrl(),
				company.getDescription(),
				company.getWhatWeDo(),
				company.getIndustry(),
				company.getCity(),
				company.getStateUf(),
				company.getWebsiteUrl(),
				company.getLinkedinUrl(),
				company.getInstagramUrl(),
				company.getYoutubeUrl(),
				company.getVerificationStatus(),
				company.getVerifiedAt(),
				company.getCreatedAt());
	}
}
