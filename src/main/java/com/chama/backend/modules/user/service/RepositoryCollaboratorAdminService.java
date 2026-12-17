package com.chama.backend.modules.user.service;

import com.chama.backend.core.config.AppSecurityProperties;
import com.chama.backend.core.dto.PageResponse;
import com.chama.backend.core.dto.PaginationParams;
import com.chama.backend.core.exception.AppException;
import com.chama.backend.core.exception.DatabaseConstraintUtils;
import com.chama.backend.core.security.JwtTokenService;
import com.chama.backend.modules.auth.dto.AuthResponse;
import com.chama.backend.modules.auth.dto.UserSummaryResponse;
import com.chama.backend.modules.auth.model.RefreshToken;
import com.chama.backend.modules.auth.repository.RefreshTokenRepository;
import com.chama.backend.modules.content.repository.LegalDocumentRepository;
import com.chama.backend.modules.user.dto.ActivateCollaboratorAdminRequest;
import com.chama.backend.modules.user.dto.LinkCollaboratorUserRequest;
import com.chama.backend.modules.user.dto.RepositoryCollaboratorResponse;
import com.chama.backend.modules.user.dto.UserAdminSummaryResponse;
import com.chama.backend.modules.user.model.RepositoryCollaborator;
import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.model.UserRole;
import com.chama.backend.modules.user.repository.RepositoryCollaboratorRepository;
import com.chama.backend.modules.user.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gerencia a allowlist de colaboradores oficiais do repositório e o provisionamento seguro de
 * contas com acesso administrativo total à plataforma.
 */
@Service
public class RepositoryCollaboratorAdminService {

	private static final Logger log =
			LoggerFactory.getLogger(RepositoryCollaboratorAdminService.class);

	private final RepositoryCollaboratorRepository collaboratorRepository;
	private final UserRepository userRepository;
	private final RefreshTokenRepository refreshTokenRepository;
	private final LegalDocumentRepository legalDocumentRepository;
	private final PasswordEncoder passwordEncoder;
	private final JwtTokenService jwtTokenService;
	private final AppSecurityProperties securityProperties;

	public RepositoryCollaboratorAdminService(
			RepositoryCollaboratorRepository collaboratorRepository,
			UserRepository userRepository,
			RefreshTokenRepository refreshTokenRepository,
			LegalDocumentRepository legalDocumentRepository,
			PasswordEncoder passwordEncoder,
			JwtTokenService jwtTokenService,
			AppSecurityProperties securityProperties) {
		this.collaboratorRepository = collaboratorRepository;
		this.userRepository = userRepository;
		this.refreshTokenRepository = refreshTokenRepository;
		this.legalDocumentRepository = legalDocumentRepository;
		this.passwordEncoder = passwordEncoder;
		this.jwtTokenService = jwtTokenService;
		this.securityProperties = securityProperties;
	}

	/**
	 * Ativa a conta administrativa de um colaborador registrado na tabela repository_collaborators.
	 * Exige token de bootstrap via variável de ambiente validado em tempo constante e bloqueia
	 * estritamente qualquer usuário fora da allowlist do repositório.
	 */
	@Transactional
	public AuthResponse activateCollaborator(ActivateCollaboratorAdminRequest request) {
		verifyBootstrapToken(request.bootstrapToken());
		validateCurrentTermsVersion(request.termsVersion());

		RepositoryCollaborator collaborator =
				collaboratorRepository
						.findByGithubUsernameIgnoreCaseForUpdate(request.githubUsername())
						.filter(RepositoryCollaborator::isEligibleForAdminAccess)
						.orElseThrow(
								() -> {
									log.warn("Tentativa de ativação admin bloqueada [reason=not_repo_collaborator]");
									return AppException.forbidden(
											"NOT_REPOSITORY_COLLABORATOR",
											"Apenas colaboradores ativos registrados no repositório oficial podem receber acesso administrativo.");
								});

		if (collaborator.getUser() != null) {
			throw AppException.conflict(
					"COLLABORATOR_ALREADY_ACTIVATED",
					"Este colaborador já possui uma conta administrativa ativada.");
		}

		if (userRepository.existsByEmailIgnoreCase(request.email())) {
			throw AppException.conflict(
					"EMAIL_ALREADY_EXISTS", "Já existe uma conta cadastrada com este e-mail.");
		}

		Instant now = Instant.now();
		String resolvedFullName =
				request.fullName() != null ? request.fullName() : collaborator.getDisplayName();

		User adminUser =
				User.createRepositoryCollaboratorAdmin(
						resolvedFullName,
						request.email(),
						passwordEncoder.encode(request.password()),
						collaborator.getGithubUserId(),
						collaborator.getGithubUsername(),
						request.termsVersion(),
						now);

		try {
			adminUser = userRepository.saveAndFlush(adminUser);
		} catch (DataIntegrityViolationException ex) {
			if (DatabaseConstraintUtils.isUniqueViolation(ex, "uk_users_email")) {
				throw AppException.conflict(
						"EMAIL_ALREADY_EXISTS", "Já existe uma conta cadastrada com este e-mail.");
			}
			if (DatabaseConstraintUtils.isUniqueViolation(ex, "uk_users_github_user_id")
					|| DatabaseConstraintUtils.isUniqueViolation(ex, "uk_users_github_username")) {
				throw AppException.conflict(
						"COLLABORATOR_ALREADY_ACTIVATED",
						"Este colaborador já possui uma conta administrativa ativada.");
			}
			throw ex;
		}

		collaborator.linkUser(adminUser, now);
		collaboratorRepository.saveAndFlush(collaborator);

		log.info(
				"Conta administrativa ativada para colaborador do repositório [github_user_id={}, user_id={}]",
				collaborator.getGithubUserId(),
				adminUser.getId());

		return issueSessionTokens(adminUser, now);
	}

	/** Lista todos os colaboradores registrados na allowlist do repositório (exclusivo ADMIN). */
	@Transactional(readOnly = true)
	public List<RepositoryCollaboratorResponse> listCollaborators(UUID callerId) {
		requireActiveAdmin(callerId);
		return collaboratorRepository.findAllByOrderByGithubUsernameAsc().stream()
				.map(this::toResponse)
				.toList();
	}

	/**
	 * Vincula e promove uma conta existente a ADMIN + is_repo_collaborator = true. Permitido apenas
	 * para um colaborador já ativo do repositório e estritamente para logins presentes na allowlist.
	 */
	@Transactional
	public RepositoryCollaboratorResponse linkExistingUser(
			String githubUsername, LinkCollaboratorUserRequest request, UUID callerId) {
		User caller = requireActiveAdmin(callerId);
		if (!caller.isRepoCollaborator()) {
			throw AppException.forbidden(
					"REPO_COLLABORATOR_REQUIRED",
					"Apenas colaboradores oficiais do repositório podem vincular contas administrativas.");
		}

		RepositoryCollaborator collaborator =
				collaboratorRepository
						.findByGithubUsernameIgnoreCaseForUpdate(githubUsername.trim())
						.filter(RepositoryCollaborator::isEligibleForAdminAccess)
						.orElseThrow(
								() ->
										AppException.forbidden(
												"NOT_REPOSITORY_COLLABORATOR",
												"Apenas colaboradores ativos registrados no repositório oficial podem receber acesso administrativo."));

		if (collaborator.getUser() != null) {
			throw AppException.conflict(
					"COLLABORATOR_ALREADY_ACTIVATED",
					"Este colaborador já possui uma conta administrativa vinculada.");
		}

		User target = resolveTargetUserForUpdate(request);

		if (target.isRepoCollaborator()) {
			throw AppException.conflict(
					"USER_ALREADY_LINKED_COLLABORATOR",
					"Esta conta já está vinculada a um colaborador do repositório.");
		}

		Instant now = Instant.now();
		target.grantRepositoryCollaboratorAdmin(
				collaborator.getGithubUserId(), collaborator.getGithubUsername());
		try {
			userRepository.saveAndFlush(target);

			collaborator.linkUser(target, now);
			collaborator = collaboratorRepository.saveAndFlush(collaborator);
		} catch (DataIntegrityViolationException ex) {
			if (DatabaseConstraintUtils.isUniqueViolation(ex, "uk_repo_collaborators_user_id")
					|| DatabaseConstraintUtils.isUniqueViolation(ex, "uk_users_github_user_id")
					|| DatabaseConstraintUtils.isUniqueViolation(ex, "uk_users_github_username")) {
				throw AppException.conflict(
						"USER_ALREADY_LINKED_COLLABORATOR",
						"Esta conta ou colaborador já está vinculada no repositório.");
			}
			throw ex;
		}

		// Revoga refresh tokens antigos para que a nova sessão emita claims ADMIN atualizadas.
		refreshTokenRepository.revokeAllActiveByUserId(target.getId(), now);

		log.info(
				"Conta promovida a ADMIN de colaborador do repositório [github_user_id={}, target_user_id={}, caller_id={}]",
				collaborator.getGithubUserId(),
				target.getId(),
				callerId);

		return toResponse(collaborator);
	}

	/** Lista usuários ativos da plataforma para gestão administrativa (exclusivo ADMIN). */
	@Transactional(readOnly = true)
	public PageResponse<UserAdminSummaryResponse> listUsers(
			UUID callerId, UserRole roleFilter, Integer page, Integer pageSize) {
		requireActiveAdmin(callerId);
		Pageable pageable = PaginationParams.of(page, pageSize, Sort.unsorted());
		Page<User> users =
				roleFilter != null
						? userRepository.findByRoleAndIsActiveTrueAndDeletedAtIsNullOrderByCreatedAtDesc(
								roleFilter, pageable)
						: userRepository.findByIsActiveTrueAndDeletedAtIsNullOrderByCreatedAtDesc(pageable);

		return PageResponse.from(
				users.map(
						u ->
								new UserAdminSummaryResponse(
										u.getId(),
										u.getFullName(),
										u.getEmail(),
										u.getRole(),
										u.isRepoCollaborator(),
										u.getGithubUsername(),
										u.isActive(),
										u.getXpTotal(),
										u.getCreatedAt())));
	}

	private User resolveTargetUserForUpdate(LinkCollaboratorUserRequest request) {
		if (request.userId() != null && request.email() != null) {
			throw AppException.unprocessable(
					"AMBIGUOUS_LINK_TARGET", "Informe apenas um identificador: user_id ou email.");
		}
		if (request.userId() != null) {
			return userRepository
					.findActiveByIdForUpdate(request.userId())
					.orElseThrow(() -> AppException.notFound("USER_NOT_FOUND", "Usuário não encontrado."));
		}
		if (request.email() != null) {
			return userRepository
					.findActiveByEmailIgnoreCaseForUpdate(request.email())
					.orElseThrow(() -> AppException.notFound("USER_NOT_FOUND", "Usuário não encontrado."));
		}
		throw AppException.unprocessable(
				"INVALID_LINK_TARGET", "Informe exatamente um identificador: user_id ou email.");
	}

	private void verifyBootstrapToken(String providedToken) {
		String configuredToken = securityProperties.collaboratorBootstrapToken();
		if (configuredToken == null || configuredToken.isBlank()) {
			log.warn("Ativação de colaborador rejeitada [reason=bootstrap_disabled]");
			throw AppException.forbidden(
					"COLLABORATOR_ACTIVATION_DISABLED",
					"A ativação automática de colaboradores está desabilitada neste ambiente.");
		}

		// Compara digests SHA-256 em tempo constante para não vazar tamanho ou prefixo do token.
		byte[] expectedDigest = sha256(configuredToken.trim());
		byte[] actualDigest = sha256(providedToken != null ? providedToken.trim() : "");
		if (!MessageDigest.isEqual(expectedDigest, actualDigest)) {
			log.warn("Ativação de colaborador rejeitada [reason=invalid_bootstrap_token]");
			throw AppException.forbidden(
					"INVALID_BOOTSTRAP_TOKEN", "Token de ativação administrativa inválido.");
		}
	}

	private User requireActiveAdmin(UUID callerId) {
		User caller =
				userRepository
						.findById(callerId)
						.filter(u -> u.isActive() && u.getDeletedAt() == null)
						.orElseThrow(
								() -> AppException.unauthorized("INVALID_TOKEN", "Conta inativa ou indisponível."));
		if (caller.getRole() != UserRole.ADMIN) {
			throw AppException.forbidden(
					"FORBIDDEN", "Acesso restrito a administradores da plataforma.");
		}
		if (caller.isRepoCollaborator()
				&& collaboratorRepository
						.findByUserId(callerId)
						.filter(RepositoryCollaborator::isEligibleForAdminAccess)
						.isEmpty()) {
			throw AppException.forbidden(
					"FORBIDDEN", "Acesso administrativo do colaborador do repositório foi revogado.");
		}
		return caller;
	}

	private AuthResponse issueSessionTokens(User user, Instant now) {
		String accessToken = jwtTokenService.generateAccessToken(user, now);
		String rawRefreshToken = jwtTokenService.generateOpaqueRefreshToken();
		String refreshTokenHash = jwtTokenService.hashToken(rawRefreshToken);

		Instant refreshExpiresAt = now.plusSeconds(jwtTokenService.getRefreshTokenTtlSeconds());
		refreshTokenRepository.save(new RefreshToken(user, refreshTokenHash, refreshExpiresAt));

		UserSummaryResponse summary =
				new UserSummaryResponse(
						user.getId(),
						user.getEmail(),
						user.getFullName(),
						user.getRole(),
						user.isRepoCollaborator(),
						user.getCity());
		return AuthResponse.bearer(
				accessToken, rawRefreshToken, jwtTokenService.getAccessTokenTtlSeconds(), summary);
	}

	private RepositoryCollaboratorResponse toResponse(RepositoryCollaborator collaborator) {
		UUID linkedUserId = collaborator.getUser() != null ? collaborator.getUser().getId() : null;
		return new RepositoryCollaboratorResponse(
				collaborator.getGithubUserId(),
				collaborator.getGithubUsername(),
				collaborator.getDisplayName(),
				collaborator.getRepositoryFullName(),
				collaborator.getGithubPermission(),
				collaborator.isRepoCollaborator(),
				collaborator.isPlatformAdmin(),
				collaborator.isActive(),
				linkedUserId != null,
				linkedUserId,
				collaborator.getActivatedAt());
	}

	/** Garante que a versão dos termos aceita na ativação corresponda ao documento legal vigente. */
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

	private byte[] sha256(String value) {
		try {
			return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
		} catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("Algoritmo SHA-256 indisponível na JVM", ex);
		}
	}
}
