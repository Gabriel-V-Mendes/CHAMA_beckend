package com.chama.backend.modules.event.service;

import com.chama.backend.core.exception.AppException;
import com.chama.backend.modules.event.dto.CreateEventRequest;
import com.chama.backend.modules.event.dto.EventResponse;
import com.chama.backend.modules.event.mapper.EventMapper;
import com.chama.backend.modules.event.model.Event;
import com.chama.backend.modules.event.model.EventModality;
import com.chama.backend.modules.event.model.EventStatus;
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

/** Regras de negócio de criação e publicação de eventos (Spec 06). */
@Service
public class EventService {

	private static final Logger log = LoggerFactory.getLogger(EventService.class);

	private final EventRepository eventRepository;
	private final UserRepository userRepository;
	private final EventMapper eventMapper;

	public EventService(
			EventRepository eventRepository, UserRepository userRepository, EventMapper eventMapper) {
		this.eventRepository = eventRepository;
		this.userRepository = userRepository;
		this.eventMapper = eventMapper;
	}

	@Transactional
	public EventResponse createEvent(CreateEventRequest request, UUID organizerId) {
		// Evita logar texto livre controlado pelo cliente (request.title) para prevenir Log Injection (CWE-117).
		log.info(
				"Iniciando criação de evento [organizer_id={}, category={}, modality={}]",
				organizerId,
				request.category(),
				request.modality());
		User organizer =
				userRepository
						.findById(organizerId)
						.filter(u -> u.isActive() && u.getDeletedAt() == null)
						.orElseThrow(
								() -> AppException.unauthorized("INVALID_TOKEN", "Conta inativa ou indisponível."));

		// Valida papel diretamente no banco (Spec 06) para impedir escalação via JWT ainda não expirado.
		if (organizer.getRole() != UserRole.PARTNER && organizer.getRole() != UserRole.ADMIN) {
			throw AppException.forbidden(
					"FORBIDDEN", "Apenas parceiros ou administradores podem criar eventos.");
		}

		validateLocationForModality(request);
		validateDateRange(request);

		Event event = eventMapper.toEntity(request, organizer);
		event = eventRepository.save(event);

		log.info("Evento criado [event_id={}, organizer_id={}]", event.getId(), organizerId);
		return eventMapper.toResponse(event);
	}

	/**
	 * Quem não é organizador (com papel PARTNER) nem ADMIN recebe 404, sem revelar que o rascunho
	 * existe (BOLA/IDOR). O papel é lido do banco, não do token, para refletir alterações recentes de
	 * conta.
	 */
	@Transactional
	public EventResponse publishEvent(UUID eventId, UUID callerId) {
		User caller =
				userRepository
						.findById(callerId)
						.filter(u -> u.isActive() && u.getDeletedAt() == null)
						.orElseThrow(
								() -> AppException.unauthorized("INVALID_TOKEN", "Conta inativa ou indisponível."));

		if (caller.getRole() != UserRole.PARTNER && caller.getRole() != UserRole.ADMIN) {
			throw AppException.forbidden(
					"FORBIDDEN", "Apenas parceiros ou administradores podem publicar eventos.");
		}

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

	private void validateLocationForModality(CreateEventRequest request) {
		boolean hasLocation = request.city() != null && request.stateUf() != null;
		if (request.modality() != EventModality.ONLINE && !hasLocation) {
			throw AppException.unprocessable(
					"EVENT_LOCATION_REQUIRED",
					"Cidade e UF são obrigatórias para eventos presenciais ou híbridos.");
		}

		boolean hasOnlineUrl = request.onlineUrl() != null;
		if (request.modality() != EventModality.PRESENCIAL && !hasOnlineUrl) {
			throw AppException.unprocessable(
					"EVENT_ONLINE_URL_REQUIRED",
					"Link de acesso é obrigatório para eventos online ou híbridos.");
		}
	}

	private void validateDateRange(CreateEventRequest request) {
		if (!request.endsAt().isAfter(request.startsAt())) {
			throw AppException.unprocessable(
					"EVENT_INVALID_DATE_RANGE", "A data/hora de término deve ser posterior à de início.");
		}
		if (request.registrationClosesAt() != null) {
			Instant now = Instant.now();
			if (!request.registrationClosesAt().isAfter(now)) {
				throw AppException.unprocessable(
						"EVENT_INVALID_DATE_RANGE",
						"A data/hora de encerramento das inscrições deve estar no futuro.");
			}
			if (request.registrationClosesAt().isAfter(request.startsAt())) {
				throw AppException.unprocessable(
						"EVENT_INVALID_DATE_RANGE",
						"A data/hora de encerramento das inscrições não pode ser posterior ao início do evento.");
			}
		}
	}
}
