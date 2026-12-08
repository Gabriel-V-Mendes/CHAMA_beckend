package com.chama.backend.modules.content.service;

import com.chama.backend.core.dto.PageResponse;
import com.chama.backend.core.dto.PaginationParams;
import com.chama.backend.core.exception.AppException;
import com.chama.backend.core.exception.DatabaseConstraintUtils;
import com.chama.backend.modules.content.dto.CreateFaqItemRequest;
import com.chama.backend.modules.content.dto.CreatePartnerRequest;
import com.chama.backend.modules.content.dto.CreateStoryRequest;
import com.chama.backend.modules.content.dto.CreateSupportResourceRequest;
import com.chama.backend.modules.content.dto.FaqItemResponse;
import com.chama.backend.modules.content.dto.ImpactMetricsResponse;
import com.chama.backend.modules.content.dto.ImpactMetricsResponse.HeadlineMetric;
import com.chama.backend.modules.content.dto.LegalDocumentResponse;
import com.chama.backend.modules.content.dto.LegalDocumentResponse.MinorsCallout;
import com.chama.backend.modules.content.dto.LegalDocumentResponse.Section;
import com.chama.backend.modules.content.dto.PartnerResponse;
import com.chama.backend.modules.content.dto.StoryResponse;
import com.chama.backend.modules.content.dto.SupportResourceResponse;
import com.chama.backend.modules.content.model.FaqItem;
import com.chama.backend.modules.content.model.LegalDocument;
import com.chama.backend.modules.content.model.Partner;
import com.chama.backend.modules.content.model.Story;
import com.chama.backend.modules.content.model.SupportResource;
import com.chama.backend.modules.content.repository.FaqItemRepository;
import com.chama.backend.modules.content.repository.LegalDocumentRepository;
import com.chama.backend.modules.content.repository.PartnerRepository;
import com.chama.backend.modules.content.repository.StoryRepository;
import com.chama.backend.modules.content.repository.SupportResourceRepository;
import com.chama.backend.modules.event.model.EventStatus;
import com.chama.backend.modules.event.model.RegistrationStatus;
import com.chama.backend.modules.event.repository.EventRegistrationRepository;
import com.chama.backend.modules.event.repository.EventRepository;
import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.model.UserRole;
import com.chama.backend.modules.user.repository.UserRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Gestão e leitura do conteúdo institucional das páginas /, /apoio, /faq e /privacidade. */
@Service
public class ContentService {

	private static final Logger log = LoggerFactory.getLogger(ContentService.class);
	private static final TypeReference<List<Section>> LEGAL_SECTIONS_TYPE = new TypeReference<>() {};

	private final StoryRepository storyRepository;
	private final PartnerRepository partnerRepository;
	private final SupportResourceRepository supportResourceRepository;
	private final FaqItemRepository faqItemRepository;
	private final LegalDocumentRepository legalDocumentRepository;
	private final UserRepository userRepository;
	private final EventRepository eventRepository;
	private final EventRegistrationRepository registrationRepository;
	private final JsonMapper jsonMapper;

	public ContentService(
			StoryRepository storyRepository,
			PartnerRepository partnerRepository,
			SupportResourceRepository supportResourceRepository,
			FaqItemRepository faqItemRepository,
			LegalDocumentRepository legalDocumentRepository,
			UserRepository userRepository,
			EventRepository eventRepository,
			EventRegistrationRepository registrationRepository,
			JsonMapper jsonMapper) {
		this.storyRepository = storyRepository;
		this.partnerRepository = partnerRepository;
		this.supportResourceRepository = supportResourceRepository;
		this.faqItemRepository = faqItemRepository;
		this.legalDocumentRepository = legalDocumentRepository;
		this.userRepository = userRepository;
		this.eventRepository = eventRepository;
		this.registrationRepository = registrationRepository;
		this.jsonMapper = jsonMapper;
	}

	/** Retorna métricas de impacto institucional e indicadores reais para a página inicial (/). */
	@Transactional(readOnly = true)
	public ImpactMetricsResponse getImpactMetrics() {
		long activeStudents = userRepository.countByRoleAndIsActiveTrueAndDeletedAtIsNull(UserRole.STUDENT);
		long publishedEvents = eventRepository.countByStatusAndDeletedAtIsNull(EventStatus.PUBLISHED);
		long confirmedRegistrations = registrationRepository.countByStatus(RegistrationStatus.CONFIRMED);

		// Baselines históricos do piloto presencial CHAMA somados aos indicadores vivos da plataforma.
		List<HeadlineMetric> highlights =
				List.of(
						new HeadlineMetric(700L + activeStudents, "+", "Jovens alcançados no piloto"),
						new HeadlineMetric(120L, "+", "Inscrições no Geração Caldeira"),
						new HeadlineMetric(2000L, "", "Meta de jovens alcançados em 2027"));

		return new ImpactMetricsResponse(
				highlights, activeStudents, publishedEvents, confirmedRegistrations);
	}

	/** Lista paginada de depoimentos publicados ordenados por prioridade de exibição. */
	@Transactional(readOnly = true)
	public PageResponse<StoryResponse> listStories(Integer page, Integer pageSize) {
		Pageable pageable = PaginationParams.of(page, pageSize, Sort.unsorted());
		return PageResponse.from(
				storyRepository
						.findAllByIsPublishedTrueAndDeletedAtIsNullOrderByDisplayOrderAsc(pageable)
						.map(this::toStoryResponse));
	}

	/** Cadastra um novo depoimento de estudante na Home (restrito a ADMIN validado no banco). */
	@Transactional
	public StoryResponse createStory(CreateStoryRequest request, UUID callerId) {
		requireAdmin(callerId);
		Story story =
				storyRepository.saveAndFlush(
						new Story(
								request.studentName(),
								request.origin(),
								request.quote(),
								request.avatarUrl(),
								request.displayOrder()));
		log.info("Depoimento criado [story_id={}, caller_id={}]", story.getId(), callerId);
		return toStoryResponse(story);
	}

	/** Remove logicamente (soft delete) um depoimento publicado (restrito a ADMIN). */
	@Transactional
	public void deleteStory(UUID storyId, UUID callerId) {
		requireAdmin(callerId);
		Story story =
				storyRepository
						.findByIdAndDeletedAtIsNull(storyId)
						.orElseThrow(
								() -> AppException.notFound("STORY_NOT_FOUND", "Depoimento não encontrado."));
		story.softDelete(Instant.now());
		storyRepository.saveAndFlush(story);
		log.info("Depoimento removido [story_id={}, caller_id={}]", storyId, callerId);
	}

	/** Lista paginada de parceiros institucionais ativos exibidos na Home. */
	@Transactional(readOnly = true)
	public PageResponse<PartnerResponse> listPartners(Integer page, Integer pageSize) {
		Pageable pageable = PaginationParams.of(page, pageSize, Sort.unsorted());
		return PageResponse.from(
				partnerRepository
						.findAllByIsActiveTrueAndDeletedAtIsNullOrderByDisplayOrderAsc(pageable)
						.map(this::toPartnerResponse));
	}

	/** Cadastra um novo parceiro institucional validando unicidade de slug (inclusive em concorrência). */
	@Transactional
	public PartnerResponse createPartner(CreatePartnerRequest request, UUID callerId) {
		requireAdmin(callerId);
		if (partnerRepository.existsBySlugIgnoreCase(request.slug())) {
			throw AppException.conflict(
					"PARTNER_SLUG_ALREADY_EXISTS", "Já existe um parceiro cadastrado com este slug.");
		}
		Partner partner;
		try {
			partner =
					partnerRepository.saveAndFlush(
							new Partner(
									request.slug(),
									request.name(),
									request.logoUrl(),
									request.websiteUrl(),
									request.displayOrder()));
		} catch (DataIntegrityViolationException ex) {
			if (DatabaseConstraintUtils.isUniqueViolation(ex, "uk_partners_slug")) {
				throw AppException.conflict(
						"PARTNER_SLUG_ALREADY_EXISTS", "Já existe um parceiro cadastrado com este slug.");
			}
			throw ex;
		}
		log.info("Parceiro criado [partner_id={}, caller_id={}]", partner.getId(), callerId);
		return toPartnerResponse(partner);
	}

	/** Remove logicamente (soft delete) um parceiro institucional (restrito a ADMIN). */
	@Transactional
	public void deletePartner(UUID partnerId, UUID callerId) {
		requireAdmin(callerId);
		Partner partner =
				partnerRepository
						.findByIdAndDeletedAtIsNull(partnerId)
						.orElseThrow(
								() -> AppException.notFound("PARTNER_NOT_FOUND", "Parceiro não encontrado."));
		partner.softDelete(Instant.now());
		partnerRepository.saveAndFlush(partner);
		log.info("Parceiro removido [partner_id={}, caller_id={}]", partnerId, callerId);
	}

	/** Lista paginada de guias rápidos e conteúdos de apoio (/apoio). */
	@Transactional(readOnly = true)
	public PageResponse<SupportResourceResponse> listSupportResources(
			Integer page, Integer pageSize) {
		Pageable pageable = PaginationParams.of(page, pageSize, Sort.unsorted());
		return PageResponse.from(
				supportResourceRepository
						.findAllByIsPublishedTrueAndDeletedAtIsNullOrderByDisplayOrderAsc(pageable)
						.map(this::toSupportResourceResponse));
	}

	/** Cadastra um novo guia rápido de apoio (restrito a ADMIN validado no banco). */
	@Transactional
	public SupportResourceResponse createSupportResource(
			CreateSupportResourceRequest request, UUID callerId) {
		requireAdmin(callerId);
		SupportResource resource =
				supportResourceRepository.saveAndFlush(
						new SupportResource(
								request.title(),
								request.description(),
								request.resourceUrl(),
								request.displayOrder()));
		log.info(
				"Recurso de apoio criado [support_resource_id={}, caller_id={}]",
				resource.getId(),
				callerId);
		return toSupportResourceResponse(resource);
	}

	/** Remove logicamente (soft delete) um recurso de apoio (restrito a ADMIN). */
	@Transactional
	public void deleteSupportResource(UUID resourceId, UUID callerId) {
		requireAdmin(callerId);
		SupportResource resource =
				supportResourceRepository
						.findByIdAndDeletedAtIsNull(resourceId)
						.orElseThrow(
								() ->
										AppException.notFound(
												"SUPPORT_RESOURCE_NOT_FOUND", "Recurso de apoio não encontrado."));
		resource.softDelete(Instant.now());
		supportResourceRepository.saveAndFlush(resource);
		log.info(
				"Recurso de apoio removido [support_resource_id={}, caller_id={}]", resourceId, callerId);
	}

	/** Lista paginada de perguntas frequentes (/faq), com filtro opcional por categoria. */
	@Transactional(readOnly = true)
	public PageResponse<FaqItemResponse> listFaqs(String category, Integer page, Integer pageSize) {
		Pageable pageable = PaginationParams.of(page, pageSize, Sort.unsorted());
		Page<FaqItem> result =
				category != null && !category.isBlank()
						? faqItemRepository
								.findAllByIsPublishedTrueAndDeletedAtIsNullAndCategoryIgnoreCaseOrderByDisplayOrderAsc(
										category.trim(), pageable)
						: faqItemRepository.findAllByIsPublishedTrueAndDeletedAtIsNullOrderByDisplayOrderAsc(
								pageable);
		return PageResponse.from(result.map(this::toFaqResponse));
	}

	/** Cadastra um novo item de perguntas frequentes (restrito a ADMIN). */
	@Transactional
	public FaqItemResponse createFaq(CreateFaqItemRequest request, UUID callerId) {
		requireAdmin(callerId);
		FaqItem faq =
				faqItemRepository.saveAndFlush(
						new FaqItem(
								request.question(),
								request.answer(),
								request.category(),
								request.displayOrder()));
		log.info("Item de FAQ criado [faq_id={}, caller_id={}]", faq.getId(), callerId);
		return toFaqResponse(faq);
	}

	/** Remove logicamente (soft delete) um item de perguntas frequentes (restrito a ADMIN). */
	@Transactional
	public void deleteFaq(UUID faqId, UUID callerId) {
		requireAdmin(callerId);
		FaqItem faq =
				faqItemRepository
						.findByIdAndDeletedAtIsNull(faqId)
						.orElseThrow(
								() -> AppException.notFound("FAQ_NOT_FOUND", "Item de FAQ não encontrado."));
		faq.softDelete(Instant.now());
		faqItemRepository.saveAndFlush(faq);
		log.info("Item de FAQ removido [faq_id={}, caller_id={}]", faqId, callerId);
	}

	/** Retorna a versão vigente dos Termos de Compromisso e Política de Privacidade (/privacidade). */
	@Transactional(readOnly = true)
	public LegalDocumentResponse getCurrentLegalDocument() {
		LegalDocument document =
				legalDocumentRepository
						.findFirstByIsCurrentTrueOrderByPublishedAtDesc()
						.orElseThrow(
								() ->
										AppException.notFound(
												"LEGAL_DOCUMENT_NOT_FOUND", "Documento legal vigente não encontrado."));

		List<Section> sections = jsonMapper.readValue(document.getContentJson(), LEGAL_SECTIONS_TYPE);
		return new LegalDocumentResponse(
				document.getVersion(),
				document.getTitle(),
				document.getIntro(),
				new MinorsCallout(document.getMinorsHeading(), document.getMinorsBody()),
				sections,
				document.getPublishedAt());
	}

	private void requireAdmin(UUID callerId) {
		User caller =
				userRepository
						.findById(callerId)
						.filter(u -> u.isActive() && u.getDeletedAt() == null)
						.orElseThrow(
								() -> AppException.unauthorized("INVALID_TOKEN", "Conta inativa ou indisponível."));
		if (caller.getRole() != UserRole.ADMIN) {
			throw AppException.forbidden(
					"FORBIDDEN", "Apenas administradores podem gerenciar conteúdo institucional.");
		}
	}

	private StoryResponse toStoryResponse(Story story) {
		return new StoryResponse(
				story.getId(),
				story.getStudentName(),
				story.getOrigin(),
				story.getQuote(),
				story.getAvatarUrl(),
				story.getDisplayOrder());
	}

	private PartnerResponse toPartnerResponse(Partner partner) {
		return new PartnerResponse(
				partner.getId(),
				partner.getSlug(),
				partner.getName(),
				partner.getLogoUrl(),
				partner.getWebsiteUrl(),
				partner.getDisplayOrder());
	}

	private SupportResourceResponse toSupportResourceResponse(SupportResource resource) {
		return new SupportResourceResponse(
				resource.getId(),
				resource.getTitle(),
				resource.getDescription(),
				resource.getResourceUrl(),
				resource.getDisplayOrder());
	}

	private FaqItemResponse toFaqResponse(FaqItem faq) {
		return new FaqItemResponse(
				faq.getId(), faq.getQuestion(), faq.getAnswer(), faq.getCategory(), faq.getDisplayOrder());
	}
}
