package com.chama.backend.modules.event.service;

import com.chama.backend.core.exception.AppException;
import com.chama.backend.modules.company.model.CompanyVerificationStatus;
import com.chama.backend.modules.company.repository.PartnerCompanyRepository;
import com.chama.backend.modules.event.dto.CreateEventRequest;
import com.chama.backend.modules.event.dto.EventResponse;
import com.chama.backend.modules.event.dto.UpdateEventRequest;
import com.chama.backend.modules.event.mapper.EventMapper;
import com.chama.backend.modules.event.model.Event;
import com.chama.backend.modules.event.model.EventModality;
import com.chama.backend.modules.event.model.EventStatus;
import com.chama.backend.modules.event.repository.EventRegistrationRepository;
import com.chama.backend.modules.event.repository.EventRepository;
import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.model.UserRole;
import com.chama.backend.modules.user.repository.UserRepository;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Regras de negócio de criação, edição, publicação e cancelamento de eventos (Spec 06). */
@Service
public class EventService {

	private static final Logger log = LoggerFactory.getLogger(EventService.class);

	private final EventRepository eventRepository;
	private final EventRegistrationRepository eventRegistrationRepository;
	private final UserRepository userRepository;
	private final PartnerCompanyRepository partnerCompanyRepository;
	private final EventMapper eventMapper;

	public EventService(
			EventRepository eventRepository,
			EventRegistrationRepository eventRegistrationRepository,
			UserRepository userRepository,
			PartnerCompanyRepository partnerCompanyRepository,
			EventMapper eventMapper) {
		this.eventRepository = eventRepository;
		this.eventRegistrationRepository = eventRegistrationRepository;
		this.userRepository = userRepository;
		this.partnerCompanyRepository = partnerCompanyRepository;
		this.eventMapper = eventMapper;
	}

	/** Cria um novo evento em status DRAFT após validar papel no banco, modalidade e datas. */
	@Transactional
	public EventResponse createEvent(CreateEventRequest request, UUID organizerId) {
		// Evita logar texto livre controlado pelo cliente (request.title) para prevenir Log Injection (CWE-117).
		log.info(
				"Iniciando criação de evento [organizer_id={}, category={}, modality={}]",
				organizerId,
				request.category(),
				request.modality());
		User organizer = requireOrganizerOrAdmin(organizerId, "criar");

		validateLocationForModality(request);
		validateDateRange(request);

		Event event = eventMapper.toEntity(request, organizer);
		event = eventRepository.save(event);

		log.info("Evento criado [event_id={}, organizer_id={}]", event.getId(), organizerId);
		return eventMapper.toResponse(event);
	}

	/**
	 * Publica evento em rascunho. Quem não é organizador (com papel PARTNER) nem ADMIN recebe 404,
	 * sem revelar que o rascunho existe (BOLA/IDOR). Contas vinculadas a empresas parceiras exigem
	 * status APPROVED (moderação anti-spam/phishing da Spec 07) antes da publicação pública.
	 */
	@Transactional
	public EventResponse publishEvent(UUID eventId, UUID callerId) {
		User caller = requireOrganizerOrAdmin(callerId, "publicar");

		// Carrega e valida titularidade (BOLA/IDOR -> 404) ANTES de checar moderação da empresa.
		Event event =
				eventRepository
						.findActiveByIdForUpdate(eventId)
						.filter(
								e ->
										caller.getRole() == UserRole.ADMIN
												|| e.getOrganizer().getId().equals(callerId))
						.orElseThrow(() -> AppException.notFound("EVENT_NOT_FOUND", "Evento não encontrado."));

		// Se o organizador do evento possuir empresa cadastrada, exige aprovação ativa (inclusive para ADMIN).
		partnerCompanyRepository
				.findByOwnerUserId(event.getOrganizer().getId())
				.ifPresent(
						company -> {
							if (company.getDeletedAt() != null
									|| company.getVerificationStatus() != CompanyVerificationStatus.APPROVED) {
								throw AppException.forbidden(
										"COMPANY_NOT_APPROVED",
										"A empresa precisa estar aprovada pela equipe CHAMA antes de publicar eventos.");
							}
						});

		if (event.getStatus() != EventStatus.DRAFT) {
			throw AppException.unprocessable(
					"EVENT_INVALID_STATUS_TRANSITION", "Apenas eventos em rascunho podem ser publicados.");
		}
		if (!Instant.now().isBefore(event.getStartsAt())) {
			throw AppException.unprocessable(
					"EVENT_ALREADY_STARTED", "Não é possível publicar um evento que já começou.");
		}

		event.publish();
		event = eventRepository.saveAndFlush(event);

		log.info("Evento publicado [event_id={}, caller_id={}]", eventId, callerId);
		return eventMapper.toResponse(event);
	}

	/** Atualiza os detalhes de um evento ainda em rascunho (dono PARTNER ou ADMIN). */
	@Transactional
	public EventResponse updateEvent(UUID eventId, UpdateEventRequest request, UUID callerId) {
		User caller = requireOrganizerOrAdmin(callerId, "atualizar");

		Event event =
				eventRepository
						.findActiveByIdForUpdate(eventId)
						.filter(
								e ->
										caller.getRole() == UserRole.ADMIN
												|| e.getOrganizer().getId().equals(callerId))
						.orElseThrow(() -> AppException.notFound("EVENT_NOT_FOUND", "Evento não encontrado."));

		if (event.getStatus() != EventStatus.DRAFT) {
			throw AppException.unprocessable(
					"EVENT_NOT_EDITABLE", "Apenas eventos em rascunho podem ser editados.");
		}

		validateLocationForModality(request.modality(), request.city(), request.stateUf(), request.onlineUrl());
		validateDateRange(request.startsAt(), request.endsAt(), request.registrationClosesAt());

		event.updateDetails(
				request.title(),
				request.description(),
				request.category(),
				request.modality(),
				EventMapper.normalizeCity(request.city()),
				request.stateUf(),
				request.address(),
				request.onlineUrl(),
				request.coverImageUrl(),
				request.startsAt(),
				request.endsAt(),
				request.registrationClosesAt(),
				request.capacity());
		event = eventRepository.saveAndFlush(event);

		log.info("Evento atualizado [event_id={}, caller_id={}]", eventId, callerId);
		return eventMapper.toResponse(event);
	}

	/** Cancela um evento em rascunho ou publicado (dono PARTNER ou ADMIN). */
	@Transactional
	public EventResponse cancelEvent(UUID eventId, UUID callerId) {
		User caller = requireOrganizerOrAdmin(callerId, "cancelar");

		Event event =
				eventRepository
						.findActiveByIdForUpdate(eventId)
						.filter(
								e ->
										caller.getRole() == UserRole.ADMIN
												|| e.getOrganizer().getId().equals(callerId))
						.orElseThrow(() -> AppException.notFound("EVENT_NOT_FOUND", "Evento não encontrado."));

		if (event.getStatus() == EventStatus.CANCELLED || event.getStatus() == EventStatus.COMPLETED) {
			throw AppException.unprocessable(
					"EVENT_INVALID_STATUS_TRANSITION",
					"Eventos já cancelados ou encerrados não podem ser cancelados.");
		}
		Instant now = Instant.now();
		if (!now.isBefore(event.getEndsAt())) {
			throw AppException.unprocessable(
					"EVENT_ALREADY_COMPLETED",
					"Não é possível cancelar um evento que já foi encerrado.");
		}

		event.cancel();
		event = eventRepository.saveAndFlush(event);
		eventRegistrationRepository.cancelAllConfirmedByEventId(eventId, now);

		log.info("Evento cancelado [event_id={}, caller_id={}]", eventId, callerId);
		return eventMapper.toResponse(event);
	}

	private User requireOrganizerOrAdmin(UUID callerId, String action) {
		User caller =
				userRepository
						.findById(callerId)
						.filter(u -> u.isActive() && u.getDeletedAt() == null)
						.orElseThrow(
								() -> AppException.unauthorized("INVALID_TOKEN", "Conta inativa ou indisponível."));

		if (caller.getRole() != UserRole.PARTNER && caller.getRole() != UserRole.ADMIN) {
			throw AppException.forbidden(
					"FORBIDDEN", "Apenas parceiros ou administradores podem " + action + " eventos.");
		}
		return caller;
	}

	private void validateLocationForModality(CreateEventRequest request) {
		validateLocationForModality(
				request.modality(), request.city(), request.stateUf(), request.onlineUrl());
	}

	private void validateLocationForModality(
			EventModality modality, String city, String stateUf, String onlineUrl) {
		boolean hasLocation = city != null && stateUf != null;
		if (modality != EventModality.ONLINE && !hasLocation) {
			throw AppException.unprocessable(
					"EVENT_LOCATION_REQUIRED",
					"Cidade e UF são obrigatórias para eventos presenciais ou híbridos.");
		}

		boolean hasOnlineUrl = onlineUrl != null;
		if (modality != EventModality.PRESENCIAL && !hasOnlineUrl) {
			throw AppException.unprocessable(
					"EVENT_ONLINE_URL_REQUIRED",
					"Link de acesso é obrigatório para eventos online ou híbridos.");
		}
	}

	private void validateDateRange(CreateEventRequest request) {
		validateDateRange(request.startsAt(), request.endsAt(), request.registrationClosesAt());
	}

	private void validateDateRange(
			Instant startsAt, Instant endsAt, Instant registrationClosesAt) {
		if (!endsAt.isAfter(startsAt)) {
			throw AppException.unprocessable(
					"EVENT_INVALID_DATE_RANGE", "A data/hora de término deve ser posterior à de início.");
		}
		if (registrationClosesAt != null) {
			Instant now = Instant.now();
			if (!registrationClosesAt.isAfter(now)) {
				throw AppException.unprocessable(
						"EVENT_INVALID_DATE_RANGE",
						"A data/hora de encerramento das inscrições deve estar no futuro.");
			}
			if (registrationClosesAt.isAfter(startsAt)) {
				throw AppException.unprocessable(
						"EVENT_INVALID_DATE_RANGE",
						"A data/hora de encerramento das inscrições não pode ser posterior ao início do evento.");
			}
		}
	}
}
