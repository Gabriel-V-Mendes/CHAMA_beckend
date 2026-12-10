package com.chama.backend.modules.company.service;

import com.chama.backend.core.dto.PageResponse;
import com.chama.backend.core.dto.PaginationParams;
import com.chama.backend.core.exception.AppException;
import com.chama.backend.modules.company.dto.OpportunityResponse;
import com.chama.backend.modules.company.dto.UpsertOpportunityRequest;
import com.chama.backend.modules.company.model.CompanyVerificationStatus;
import com.chama.backend.modules.company.model.OpportunityStatus;
import com.chama.backend.modules.company.model.OpportunityType;
import com.chama.backend.modules.company.model.PartnerCompany;
import com.chama.backend.modules.company.model.PartnerOpportunity;
import com.chama.backend.modules.company.repository.PartnerCompanyRepository;
import com.chama.backend.modules.company.repository.PartnerOpportunityRepository;
import com.chama.backend.modules.event.mapper.EventMapper;
import com.chama.backend.modules.event.model.EventModality;
import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.model.UserRole;
import com.chama.backend.modules.user.repository.UserRepository;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Regras de negócio, controle BOLA/IDOR e publicação das oportunidades (cursos, eventos e vagas de
 * trabalho) promovidas por empresas parceiras.
 */
@Service
public class PartnerOpportunityService {

	private static final Logger log = LoggerFactory.getLogger(PartnerOpportunityService.class);

	private final PartnerOpportunityRepository opportunityRepository;
	private final PartnerCompanyRepository companyRepository;
	private final UserRepository userRepository;

	public PartnerOpportunityService(
			PartnerOpportunityRepository opportunityRepository,
			PartnerCompanyRepository companyRepository,
			UserRepository userRepository) {
		this.opportunityRepository = opportunityRepository;
		this.companyRepository = companyRepository;
		this.userRepository = userRepository;
	}

	/** Listagem pública paginada de oportunidades publicadas de empresas parceiras aprovadas. */
	@Transactional(readOnly = true)
	public PageResponse<OpportunityResponse> listPublicOpportunities(
			OpportunityType type,
			EventModality modality,
			String industry,
			String stateUf,
			String city,
			String companySlug,
			Integer page,
			Integer pageSize) {
		Pageable pageable =
				PaginationParams.of(page, pageSize, Sort.by(Sort.Direction.DESC, "createdAt"));
		Instant now = Instant.now();

		Specification<PartnerOpportunity> spec =
				(root, query, cb) -> {
					Join<PartnerOpportunity, PartnerCompany> companyJoin;
					if (query != null && !Long.class.equals(query.getResultType())) {
						@SuppressWarnings("unchecked")
						Join<PartnerOpportunity, PartnerCompany> fetchedJoin =
								(Join<PartnerOpportunity, PartnerCompany>)
										(Object) root.fetch("company", JoinType.INNER);
						companyJoin = fetchedJoin;
					} else {
						companyJoin = root.join("company", JoinType.INNER);
					}

					List<Predicate> predicates = new ArrayList<>();
					predicates.add(cb.isNull(root.get("deletedAt")));
					predicates.add(cb.equal(root.get("status"), OpportunityStatus.PUBLISHED));
					predicates.add(cb.isNull(companyJoin.get("deletedAt")));
					predicates.add(
							cb.equal(companyJoin.get("verificationStatus"), CompanyVerificationStatus.APPROVED));
					predicates.add(
							cb.or(
									cb.isNull(root.get("expiresAt")),
									cb.greaterThan(root.get("expiresAt"), now)));

					if (type != null) {
						predicates.add(cb.equal(root.get("type"), type));
					}
					if (modality != null) {
						predicates.add(cb.equal(root.get("modality"), modality));
					}
					if (industry != null && !industry.isBlank()) {
						predicates.add(
								cb.like(
										cb.lower(companyJoin.get("industry")),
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
					if (companySlug != null && !companySlug.isBlank()) {
						predicates.add(
								cb.equal(
										cb.lower(companyJoin.get("slug")),
										companySlug.trim().toLowerCase(Locale.ROOT)));
					}
					return cb.and(predicates.toArray(Predicate[]::new));
				};

		Page<PartnerOpportunity> result = opportunityRepository.findAll(spec, pageable);
		return PageResponse.from(result.map(this::toResponse));
	}

	/** Lista oportunidades publicadas de uma empresa específica pelo slug (vitrine da empresa). */
	@Transactional(readOnly = true)
	public PageResponse<OpportunityResponse> listPublicByCompanySlug(
			String slug, OpportunityType type, Integer page, Integer pageSize) {
		PartnerCompany company =
				companyRepository
						.findBySlugIgnoreCaseAndDeletedAtIsNull(slug)
						.filter(c -> c.getVerificationStatus() == CompanyVerificationStatus.APPROVED)
						.orElseThrow(
								() -> AppException.notFound("COMPANY_NOT_FOUND", "Empresa parceira não encontrada."));

		return listPublicOpportunities(type, null, null, null, null, company.getSlug(), page, pageSize);
	}

	/** Detalhes de oportunidade (pública se PUBLISHED + empresa APPROVED; senão BOLA/IDOR -> 404). */
	@Transactional(readOnly = true)
	public OpportunityResponse getById(UUID opportunityId, UUID optionalCallerId) {
		PartnerOpportunity opportunity =
				opportunityRepository
						.findByIdAndDeletedAtIsNull(opportunityId)
						.orElseThrow(
								() -> AppException.notFound("OPPORTUNITY_NOT_FOUND", "Oportunidade não encontrada."));

		PartnerCompany company = opportunity.getCompany();
		Instant now = Instant.now();
		boolean notExpired = opportunity.getExpiresAt() == null || opportunity.getExpiresAt().isAfter(now);
		boolean isPublic =
				opportunity.getStatus() == OpportunityStatus.PUBLISHED
						&& notExpired
						&& company.getDeletedAt() == null
						&& company.getVerificationStatus() == CompanyVerificationStatus.APPROVED;

		if (!isPublic && !canManageOpportunity(opportunity, optionalCallerId)) {
			throw AppException.notFound("OPPORTUNITY_NOT_FOUND", "Oportunidade não encontrada.");
		}
		return toResponse(opportunity);
	}

	/** Lista todas as oportunidades da própria empresa (PARTNER) ou de todas (ADMIN). */
	@Transactional(readOnly = true)
	public PageResponse<OpportunityResponse> listManaged(
			UUID callerId, Integer page, Integer pageSize) {
		User caller = requirePartnerOrAdmin(callerId);
		Pageable pageable =
				PaginationParams.of(page, pageSize, Sort.by(Sort.Direction.DESC, "createdAt"));

		if (caller.getRole() == UserRole.ADMIN) {
			Specification<PartnerOpportunity> spec =
					(root, query, cb) -> {
						if (query != null && !Long.class.equals(query.getResultType())) {
							root.fetch("company", JoinType.INNER);
						}
						return cb.isNull(root.get("deletedAt"));
					};
			return PageResponse.from(opportunityRepository.findAll(spec, pageable).map(this::toResponse));
		}

		PartnerCompany company = requireOwnedCompany(callerId);
		return PageResponse.from(
				opportunityRepository
						.findAllByCompanyIdAndDeletedAtIsNullOrderByCreatedAtDesc(company.getId(), pageable)
						.map(this::toResponse));
	}

	/**
	 * Cria uma nova oportunidade em status DRAFT vinculada exclusivamente à empresa do titular
	 * autenticado (apenas PARTNER; ADMIN gerencia/modera oportunidades já criadas pelas empresas).
	 *
	 * <p>Correção baseada no comentário de revisão do @akaMaverick (PR #4): "Um ponto aqui é que na
	 * Controller permite o uso do Admin, mas nesse método, ele vai jogar exceção se o callerId não
	 * bater com o da empresa". Aplicada a Opção A: criação restrita ao papel PARTNER (rejeita ADMIN
	 * com 403 FORBIDDEN de forma explícita, sem ambiguidade de 404 COMPANY_NOT_FOUND).
	 */
	@Transactional
	public OpportunityResponse create(UpsertOpportunityRequest request, UUID callerId) {
		requirePartner(callerId);
		PartnerCompany company = requireOwnedCompany(callerId);
		if (company.getVerificationStatus() == CompanyVerificationStatus.SUSPENDED) {
			throw AppException.forbidden(
					"COMPANY_NOT_APPROVED",
					"Empresas suspensas não podem criar novas oportunidades.");
		}

		validateOpportunityRules(request);

		PartnerOpportunity opportunity =
				new PartnerOpportunity(
						company,
						request.type(),
						request.title(),
						request.description(),
						request.modality(),
						EventMapper.normalizeCity(request.city()),
						request.stateUf(),
						request.applicationUrl(),
						request.startsAt(),
						request.expiresAt());
		opportunity = opportunityRepository.saveAndFlush(opportunity);

		log.info(
				"Oportunidade criada [opportunity_id={}, company_id={}, type={}]",
				opportunity.getId(),
				company.getId(),
				opportunity.getType());
		return toResponse(opportunity);
	}

	/** Atualiza uma oportunidade da própria empresa (ou qualquer uma se ADMIN). */
	@Transactional
	public OpportunityResponse update(
			UUID opportunityId, UpsertOpportunityRequest request, UUID callerId) {
		User caller = requirePartnerOrAdmin(callerId);
		PartnerOpportunity opportunity = requireManagedOpportunity(opportunityId, caller);

		if (opportunity.getStatus() == OpportunityStatus.ARCHIVED
				|| opportunity.getStatus() == OpportunityStatus.CLOSED) {
			throw AppException.unprocessable(
					"OPPORTUNITY_NOT_EDITABLE",
					"Oportunidades encerradas ou arquivadas não podem ser editadas.");
		}
		if (caller.getRole() != UserRole.ADMIN
				&& opportunity.getCompany().getVerificationStatus() == CompanyVerificationStatus.SUSPENDED) {
			throw AppException.forbidden(
					"COMPANY_NOT_APPROVED",
					"Empresas suspensas não podem alterar oportunidades.");
		}
		validateOpportunityRules(request);
		if (opportunity.getStatus() == OpportunityStatus.PUBLISHED
				&& request.expiresAt() != null
				&& !request.expiresAt().isAfter(Instant.now())) {
			throw AppException.unprocessable(
					"OPPORTUNITY_EXPIRED",
					"Uma oportunidade publicada não pode receber prazo de expiração no passado.");
		}

		opportunity.updateDetails(
				request.type(),
				request.title(),
				request.description(),
				request.modality(),
				EventMapper.normalizeCity(request.city()),
				request.stateUf(),
				request.applicationUrl(),
				request.startsAt(),
				request.expiresAt());
		opportunity = opportunityRepository.saveAndFlush(opportunity);

		log.info("Oportunidade atualizada [opportunity_id={}, caller_id={}]", opportunityId, callerId);
		return toResponse(opportunity);
	}

	/**
	 * Publica oportunidade em rascunho. Exige que a empresa já esteja APPROVED (governança anti-spam
	 * e proteção dos jovens contra links não verificados).
	 */
	@Transactional
	public OpportunityResponse publish(UUID opportunityId, UUID callerId) {
		User caller = requirePartnerOrAdmin(callerId);
		PartnerOpportunity opportunity = requireManagedOpportunity(opportunityId, caller);

		if (opportunity.getCompany().getVerificationStatus() != CompanyVerificationStatus.APPROVED) {
			throw AppException.forbidden(
					"COMPANY_NOT_APPROVED",
					"A empresa precisa estar aprovada pela equipe CHAMA antes de publicar oportunidades.");
		}
		if (opportunity.getStatus() != OpportunityStatus.DRAFT) {
			throw AppException.unprocessable(
					"OPPORTUNITY_INVALID_STATUS_TRANSITION",
					"Apenas oportunidades em rascunho podem ser publicadas.");
		}
		if (opportunity.getExpiresAt() != null && !opportunity.getExpiresAt().isAfter(Instant.now())) {
			throw AppException.unprocessable(
					"OPPORTUNITY_EXPIRED",
					"Não é possível publicar uma oportunidade com prazo já encerrado.");
		}

		opportunity.publish();
		opportunity = opportunityRepository.saveAndFlush(opportunity);

		log.info("Oportunidade publicada [opportunity_id={}, caller_id={}]", opportunityId, callerId);
		return toResponse(opportunity);
	}

	/** Encerra uma oportunidade publicada (dono da empresa ou ADMIN). */
	@Transactional
	public OpportunityResponse close(UUID opportunityId, UUID callerId) {
		User caller = requirePartnerOrAdmin(callerId);
		PartnerOpportunity opportunity = requireManagedOpportunity(opportunityId, caller);

		if (opportunity.getStatus() != OpportunityStatus.PUBLISHED) {
			throw AppException.unprocessable(
					"OPPORTUNITY_INVALID_STATUS_TRANSITION",
					"Apenas oportunidades publicadas podem ser encerradas.");
		}

		opportunity.close();
		opportunity = opportunityRepository.saveAndFlush(opportunity);

		log.info("Oportunidade encerrada [opportunity_id={}, caller_id={}]", opportunityId, callerId);
		return toResponse(opportunity);
	}

	/** Remove logicamente (soft delete) uma oportunidade (dono da empresa ou ADMIN). */
	@Transactional
	public void delete(UUID opportunityId, UUID callerId) {
		User caller = requirePartnerOrAdmin(callerId);
		PartnerOpportunity opportunity = requireManagedOpportunity(opportunityId, caller);

		opportunity.softDelete(Instant.now());
		opportunityRepository.saveAndFlush(opportunity);

		log.info("Oportunidade removida [opportunity_id={}, caller_id={}]", opportunityId, callerId);
	}

	private void validateOpportunityRules(UpsertOpportunityRequest request) {
		boolean hasLocation = request.city() != null && request.stateUf() != null;
		if (request.modality() != EventModality.ONLINE && !hasLocation) {
			throw AppException.unprocessable(
					"OPPORTUNITY_LOCATION_REQUIRED",
					"Cidade e UF são obrigatórias para oportunidades presenciais ou híbridas.");
		}
		if (request.startsAt() != null
				&& request.expiresAt() != null
				&& request.expiresAt().isBefore(request.startsAt())) {
			throw AppException.unprocessable(
					"OPPORTUNITY_INVALID_DATE_RANGE",
					"A data de encerramento não pode ser anterior à data de início.");
		}
	}

	private User requirePartner(UUID callerId) {
		User caller =
				userRepository
						.findById(callerId)
						.filter(u -> u.isActive() && u.getDeletedAt() == null)
						.orElseThrow(
								() -> AppException.unauthorized("INVALID_TOKEN", "Conta inativa ou indisponível."));
		if (caller.getRole() != UserRole.PARTNER) {
			throw AppException.forbidden(
					"FORBIDDEN", "Apenas contas de empresas parceiras podem criar novas oportunidades.");
		}
		return caller;
	}

	private User requirePartnerOrAdmin(UUID callerId) {
		User caller =
				userRepository
						.findById(callerId)
						.filter(u -> u.isActive() && u.getDeletedAt() == null)
						.orElseThrow(
								() -> AppException.unauthorized("INVALID_TOKEN", "Conta inativa ou indisponível."));
		if (caller.getRole() != UserRole.PARTNER && caller.getRole() != UserRole.ADMIN) {
			throw AppException.forbidden(
					"FORBIDDEN", "Apenas empresas parceiras ou administradores podem gerenciar oportunidades.");
		}
		return caller;
	}

	private PartnerCompany requireOwnedCompany(UUID ownerUserId) {
		return companyRepository
				.findByOwnerUserIdAndDeletedAtIsNull(ownerUserId)
				.orElseThrow(
						() ->
								AppException.notFound(
										"COMPANY_NOT_FOUND",
										"Cadastre o perfil da empresa parceira antes de criar oportunidades."));
	}

	private PartnerOpportunity requireManagedOpportunity(UUID opportunityId, User caller) {
		return opportunityRepository
				.findByIdAndDeletedAtIsNull(opportunityId)
				.filter(
						opp ->
								caller.getRole() == UserRole.ADMIN
										|| opp.getCompany().getOwnerUser().getId().equals(caller.getId()))
				.orElseThrow(
						() -> AppException.notFound("OPPORTUNITY_NOT_FOUND", "Oportunidade não encontrada."));
	}

	private boolean canManageOpportunity(PartnerOpportunity opportunity, UUID callerId) {
		if (callerId == null) {
			return false;
		}
		return userRepository
				.findById(callerId)
				.filter(u -> u.isActive() && u.getDeletedAt() == null)
				.map(
						caller ->
								caller.getRole() == UserRole.ADMIN
										|| (caller.getRole() == UserRole.PARTNER
												&& opportunity.getCompany().getOwnerUser().getId().equals(callerId)))
				.orElse(false);
	}

	private OpportunityResponse toResponse(PartnerOpportunity opportunity) {
		PartnerCompany company = opportunity.getCompany();
		return new OpportunityResponse(
				opportunity.getId(),
				company.getId(),
				company.getSlug(),
				company.getCompanyName(),
				company.getLogoUrl(),
				opportunity.getType(),
				opportunity.getTitle(),
				opportunity.getDescription(),
				opportunity.getModality(),
				opportunity.getCity(),
				opportunity.getStateUf(),
				opportunity.getApplicationUrl(),
				opportunity.getStartsAt(),
				opportunity.getExpiresAt(),
				opportunity.getStatus(),
				opportunity.getCreatedAt());
	}

	/** Escapa curingas do operador SQL LIKE ('\', '%', '_') para busca literal segura. */
	private static String escapeLike(String raw) {
		return raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
	}
}
