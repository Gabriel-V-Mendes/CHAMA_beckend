package com.chama.backend.modules.user.service;

import com.chama.backend.core.dto.PageResponse;
import com.chama.backend.core.dto.PaginationParams;
import com.chama.backend.core.exception.AppException;
import com.chama.backend.core.security.SensitiveDataCryptoService;
import com.chama.backend.modules.auth.repository.RefreshTokenRepository;
import com.chama.backend.modules.company.model.PartnerCompany;
import com.chama.backend.modules.company.repository.PartnerCompanyRepository;
import com.chama.backend.modules.company.repository.PartnerOpportunityRepository;
import com.chama.backend.modules.event.dto.UserEventRegistrationResponse;
import com.chama.backend.modules.event.model.Event;
import com.chama.backend.modules.event.model.EventRegistration;
import com.chama.backend.modules.event.repository.EventRegistrationRepository;
import com.chama.backend.modules.event.repository.EventRepository;
import com.chama.backend.modules.quiz.dto.UserQuizAttemptSummaryResponse;
import com.chama.backend.modules.quiz.repository.QuizAttemptRepository;
import com.chama.backend.modules.user.dto.UpdateUserProfileRequest;
import com.chama.backend.modules.user.dto.UserDataExportResponse;
import com.chama.backend.modules.user.dto.UserDataExportResponse.LegalConsentExport;
import com.chama.backend.modules.user.dto.UserDataExportResponse.PartnerCompanyExport;
import com.chama.backend.modules.user.dto.UserDataExportResponse.StudentProfileExport;
import com.chama.backend.modules.user.dto.UserProfileResponse;
import com.chama.backend.modules.user.model.StudentProfile;
import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.repository.RepositoryCollaboratorRepository;
import com.chama.backend.modules.user.repository.StudentProfileRepository;
import com.chama.backend.modules.user.repository.UserRepository;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Gestão do perfil do usuário autenticado, inscrições e exclusão LGPD (/usuario). */
@Service
public class UserProfileService {

	private static final Logger log = LoggerFactory.getLogger(UserProfileService.class);

	private final UserRepository userRepository;
	private final StudentProfileRepository studentProfileRepository;
	private final EventRepository eventRepository;
	private final EventRegistrationRepository eventRegistrationRepository;
	private final RefreshTokenRepository refreshTokenRepository;
	private final RepositoryCollaboratorRepository repositoryCollaboratorRepository;
	private final PartnerCompanyRepository partnerCompanyRepository;
	private final PartnerOpportunityRepository partnerOpportunityRepository;
	private final QuizAttemptRepository quizAttemptRepository;
	private final SensitiveDataCryptoService cryptoService;

	public UserProfileService(
			UserRepository userRepository,
			StudentProfileRepository studentProfileRepository,
			EventRepository eventRepository,
			EventRegistrationRepository eventRegistrationRepository,
			RefreshTokenRepository refreshTokenRepository,
			RepositoryCollaboratorRepository repositoryCollaboratorRepository,
			PartnerCompanyRepository partnerCompanyRepository,
			PartnerOpportunityRepository partnerOpportunityRepository,
			QuizAttemptRepository quizAttemptRepository,
			SensitiveDataCryptoService cryptoService) {
		this.userRepository = userRepository;
		this.studentProfileRepository = studentProfileRepository;
		this.eventRepository = eventRepository;
		this.eventRegistrationRepository = eventRegistrationRepository;
		this.refreshTokenRepository = refreshTokenRepository;
		this.repositoryCollaboratorRepository = repositoryCollaboratorRepository;
		this.partnerCompanyRepository = partnerCompanyRepository;
		this.partnerOpportunityRepository = partnerOpportunityRepository;
		this.quizAttemptRepository = quizAttemptRepository;
		this.cryptoService = cryptoService;
	}

	/** Retorna o perfil completo seguro do usuário autenticado. */
	@Transactional(readOnly = true)
	public UserProfileResponse getMyProfile(UUID userId) {
		User user = requireActiveUser(userId);
		StudentProfile profile = studentProfileRepository.findByUserId(userId).orElse(null);
		return toProfileResponse(user, profile);
	}

	/**
	 * Exporta em formato JSON portátil todos os dados pessoais do titular autenticado (LGPD Art. 18,
	 * V), omitindo hashes de senha, tokens de sessão e valores cifrados crus.
	 */
	@Transactional(readOnly = true)
	public UserDataExportResponse exportMyData(UUID userId) {
		User user = requireActiveUser(userId);
		StudentProfile profile = studentProfileRepository.findByUserId(userId).orElse(null);
		PartnerCompany company =
				partnerCompanyRepository.findByOwnerUserIdAndDeletedAtIsNull(userId).orElse(null);

		var registrations =
				eventRegistrationRepository
						.findByUserIdOrderByRegisteredAtDesc(userId, Pageable.unpaged())
						.getContent()
						.stream()
						.map(this::toRegistrationResponse)
						.toList();

		var quizAttempts =
				quizAttemptRepository
						.findByUserIdOrderByCreatedAtDesc(userId, Pageable.unpaged())
						.getContent()
						.stream()
						.map(
								attempt ->
										new UserQuizAttemptSummaryResponse(
												attempt.getId(),
												attempt.getQuiz().getId(),
												attempt.getQuiz().getSlug(),
												attempt.getQuiz().getTitle(),
												attempt.getQuiz().getMode(),
												attempt.getScore(),
												attempt.getTotalQuestions(),
												attempt.getRecommendedTrackCode(),
												attempt.getXpAwarded(),
												attempt.getCreatedAt()))
						.toList();

		StudentProfileExport studentExport =
				profile != null
						? new StudentProfileExport(
								profile.getBirthDate(),
								profile.getCity(),
								profile.getNeighborhood(),
								profile.getGuardianConsentAt())
						: null;

		PartnerCompanyExport companyExport =
				company != null
						? new PartnerCompanyExport(
								company.getId(),
								company.getSlug(),
								company.getCompanyName(),
								cryptoService.maskCnpjFromLast4(company.getCnpjLast4()),
								cryptoService.decrypt(company.getCorporateEmailEncrypted()),
								company.getIndustry(),
								company.getCity(),
								company.getStateUf(),
								company.getVerificationStatus(),
								company.getCreatedAt())
						: null;

		log.info("Exportação portátil de dados gerada (LGPD Art. 18) [user_id={}]", userId);
		return new UserDataExportResponse(
				Instant.now(),
				toProfileResponse(user, profile),
				new LegalConsentExport(user.getTermsVersion(), user.getTermsAcceptedAt()),
				studentExport,
				companyExport,
				registrations,
				quizAttempts);
	}

	/** Atualiza dados editáveis do perfil do próprio usuário (sem escalação de papel ou XP). */
	@Transactional
	public UserProfileResponse updateMyProfile(UUID userId, UpdateUserProfileRequest request) {
		User user = requireActiveUser(userId);
		StudentProfile profile = studentProfileRepository.findByUserId(userId).orElse(null);
		// Evita dessincronização entre users.city e student_profiles.city quando city é omitida no PATCH.
		String resolvedCity =
				request.city() != null ? request.city() : (profile != null ? profile.getCity() : null);

		user.updateProfile(
				request.fullName(),
				request.bio(),
				resolvedCity,
				request.stateUf(),
				request.avatarUrl());
		user = userRepository.saveAndFlush(user);

		if (profile != null) {
			profile.updateProfile(request.fullName(), resolvedCity, request.neighborhood());
			profile = studentProfileRepository.saveAndFlush(profile);
		}

		log.info("Perfil atualizado [user_id={}]", userId);
		return toProfileResponse(user, profile);
	}

	/** Lista inscrições em eventos do usuário autenticado ("Meus eventos" em /usuario). */
	@Transactional(readOnly = true)
	public PageResponse<UserEventRegistrationResponse> listMyRegistrations(
			UUID userId, Integer page, Integer pageSize) {
		requireActiveUser(userId);
		Pageable pageable = PaginationParams.of(page, pageSize, Sort.unsorted());
		Page<EventRegistration> registrations =
				eventRegistrationRepository.findByUserIdOrderByRegisteredAtDesc(userId, pageable);

		return PageResponse.from(registrations.map(this::toRegistrationResponse));
	}

	/**
	 * Exclui/anonimiza definitivamente a conta do titular e revoga todas as sessões ativas (LGPD Art.
	 * 18 / Spec 04).
	 */
	@Transactional
	public void deleteMyAccount(UUID userId) {
		User user = requireActiveUser(userId);
		Instant now = Instant.now();

		repositoryCollaboratorRepository
				.findByUserId(userId)
				.ifPresent(
						collaborator -> {
							collaborator.unlinkUser();
							repositoryCollaboratorRepository.saveAndFlush(collaborator);
						});

		user.anonymizeAndDeactivate(now);
		userRepository.saveAndFlush(user);

		studentProfileRepository
				.findByUserId(userId)
				.ifPresent(
						profile -> {
							profile.anonymize();
							studentProfileRepository.saveAndFlush(profile);
						});

		// Garante consistência LGPD Art. 18 se uma conta PARTNER excluir-se via /api/v1/users/me:
		// anonimiza dados sensíveis da empresa e arquiva oportunidades publicadas.
		partnerCompanyRepository
				.findByOwnerUserIdAndDeletedAtIsNull(userId)
				.ifPresent(
						company -> {
							partnerOpportunityRepository.archiveAllByCompanyId(company.getId(), now);
							String anonToken = "deleted-" + company.getId();
							company.anonymizeAndDelete(
									cryptoService.encrypt(anonToken),
									cryptoService.blindIndex(anonToken),
									cryptoService.encrypt(anonToken + "@anonymized.invalid"),
									now);
							partnerCompanyRepository.saveAndFlush(company);
						});

		// Cancela eventos futuros organizados pela conta excluída e suas respectivas inscrições.
		eventRegistrationRepository.cancelAllConfirmedFutureByEventOrganizerId(userId, now);
		eventRepository.cancelAllActiveFutureByOrganizerId(userId, now);

		// Libera vagas de eventos futuros ocupadas pelo titular excluído sem distorcer eventos passados.
		eventRegistrationRepository.cancelAllConfirmedFutureByUserId(userId, now);

		refreshTokenRepository.revokeAllActiveByUserId(userId, now);
		log.info("Conta anonimizada e desativada pelo titular (LGPD) [user_id={}]", userId);
	}

	private User requireActiveUser(UUID userId) {
		return userRepository
				.findById(userId)
				.filter(u -> u.isActive() && u.getDeletedAt() == null)
				.orElseThrow(
						() -> AppException.unauthorized("INVALID_TOKEN", "Conta inativa ou indisponível."));
	}

	private UserProfileResponse toProfileResponse(User user, StudentProfile profile) {
		String fullName =
				user.getFullName() != null && !user.getFullName().isBlank()
						? user.getFullName()
						: (profile != null ? profile.getFullName() : "");
		String city = user.getCity() != null ? user.getCity() : (profile != null ? profile.getCity() : null);
		String neighborhood = profile != null ? profile.getNeighborhood() : null;
		return new UserProfileResponse(
				user.getId(),
				fullName,
				user.getEmail(),
				user.getBio(),
				city,
				user.getStateUf(),
				neighborhood,
				user.getAvatarUrl(),
				user.getRole(),
				user.isRepoCollaborator(),
				user.getGithubUsername(),
				user.getXpTotal(),
				user.getEmailVerifiedAt(),
				user.getCreatedAt());
	}

	private UserEventRegistrationResponse toRegistrationResponse(EventRegistration registration) {
		Event event = registration.getEvent();
		return new UserEventRegistrationResponse(
				registration.getId(),
				registration.getStatus(),
				registration.getRegisteredAt(),
				registration.getCancelledAt(),
				event.getId(),
				event.getTitle(),
				event.getCategory(),
				event.getModality(),
				event.getCity(),
				event.getStateUf(),
				event.getStartsAt(),
				event.getEndsAt(),
				event.getStatus());
	}
}
