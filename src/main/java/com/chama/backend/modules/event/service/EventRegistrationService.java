package com.chama.backend.modules.event.service;

import com.chama.backend.core.exception.AppException;
import com.chama.backend.core.exception.DatabaseConstraintUtils;
import com.chama.backend.modules.event.dto.EventRegistrationResponse;
import com.chama.backend.modules.event.model.Event;
import com.chama.backend.modules.event.model.EventRegistration;
import com.chama.backend.modules.event.model.EventStatus;
import com.chama.backend.modules.event.model.RegistrationStatus;
import com.chama.backend.modules.event.repository.EventRegistrationRepository;
import com.chama.backend.modules.event.repository.EventRepository;
import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.model.UserRole;
import com.chama.backend.modules.user.repository.UserRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Regras de negócio de inscrição e cancelamento em eventos (Spec 06). */
@Service
public class EventRegistrationService {

	private static final Logger log = LoggerFactory.getLogger(EventRegistrationService.class);

	private final EventRepository eventRepository;
	private final EventRegistrationRepository registrationRepository;
	private final UserRepository userRepository;

	public EventRegistrationService(
			EventRepository eventRepository,
			EventRegistrationRepository registrationRepository,
			UserRepository userRepository) {
		this.eventRepository = eventRepository;
		this.registrationRepository = registrationRepository;
		this.userRepository = userRepository;
	}

	/** Inscreve estudante ou administrador em um evento publicado, sob lock pessimista contra overbooking. */
	@Transactional
	public EventRegistrationResponse register(UUID eventId, UUID userId) {
		User user =
				userRepository
						.findById(userId)
						.filter(u -> u.isActive() && u.getDeletedAt() == null)
						.orElseThrow(
								() -> AppException.unauthorized("INVALID_TOKEN", "Conta inativa ou indisponível."));

		// Valida papel diretamente no banco (Spec 06) para impedir inscrições com JWT desatualizado.
		if (user.getRole() != UserRole.STUDENT && user.getRole() != UserRole.ADMIN) {
			throw AppException.forbidden(
					"FORBIDDEN", "Apenas estudantes ou administradores podem se inscrever em eventos.");
		}

		// Rascunhos são tratados como inexistentes para não revelar eventos ainda não publicados.
		Event event =
				eventRepository
						.findActiveByIdForUpdate(eventId)
						.filter(e -> e.getStatus() != EventStatus.DRAFT)
						.orElseThrow(() -> AppException.notFound("EVENT_NOT_FOUND", "Evento não encontrado."));

		Instant now = Instant.now();
		if (event.getStatus() != EventStatus.PUBLISHED
				|| !now.isBefore(event.getRegistrationDeadline())
				|| !now.isBefore(event.getStartsAt())) {
			throw AppException.unprocessable(
					"EVENT_REGISTRATION_CLOSED", "As inscrições para este evento estão encerradas.");
		}

		Optional<EventRegistration> existing =
				registrationRepository.findByEventIdAndUserId(eventId, userId);
		if (existing.isPresent() && existing.get().getStatus() == RegistrationStatus.CONFIRMED) {
			throw AppException.conflict("ALREADY_REGISTERED", "Você já está inscrito neste evento.");
		}

		if (event.getCapacity() != null) {
			long confirmed =
					registrationRepository.countByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED);
			if (confirmed >= event.getCapacity()) {
				throw AppException.conflict(
						"EVENT_FULL", "O evento atingiu o número máximo de participantes.");
			}
		}

		EventRegistration registration;
		if (existing.isPresent()) {
			registration = existing.get();
			registration.reconfirm(now);
		} else {
			registration = new EventRegistration(event, user, now);
		}

		try {
			registration = registrationRepository.saveAndFlush(registration);
		} catch (DataIntegrityViolationException ex) {
			// Rede de segurança: apenas violação de unicidade (SQLState 23505) vira 409 ALREADY_REGISTERED.
			if (DatabaseConstraintUtils.isUniqueViolation(ex, "uq_event_registrations_event_user")) {
				throw AppException.conflict("ALREADY_REGISTERED", "Você já está inscrito neste evento.");
			}
			throw ex;
		}

		log.info(
				"Inscrição confirmada [registration_id={}, event_id={}, user_id={}]",
				registration.getId(),
				eventId,
				userId);
		return new EventRegistrationResponse(
				registration.getId(), eventId, registration.getStatus(), registration.getRegisteredAt());
	}

	/**
	 * Quem não pode gerenciar a inscrição recebe 404, sem revelar que ela existe (BOLA/IDOR). O lock
	 * do evento serializa o cancelamento com inscrições concorrentes.
	 */
	@Transactional
	public void cancel(UUID eventId, UUID registrationId, UUID callerId) {
		User caller =
				userRepository
						.findById(callerId)
						.filter(u -> u.isActive() && u.getDeletedAt() == null)
						.orElseThrow(
								() -> AppException.unauthorized("INVALID_TOKEN", "Conta inativa ou indisponível."));

		Event event =
				eventRepository.findActiveByIdForUpdate(eventId).orElseThrow(this::registrationNotFound);

		EventRegistration registration =
				registrationRepository
						.findByIdAndEventId(registrationId, eventId)
						.filter(r -> canManage(caller, event, r))
						.orElseThrow(this::registrationNotFound);

		if (registration.getStatus() == RegistrationStatus.CANCELLED) {
			throw AppException.conflict(
					"REGISTRATION_ALREADY_CANCELLED", "Esta inscrição já foi cancelada.");
		}

		Instant now = Instant.now();
		if (event.getStatus() != EventStatus.PUBLISHED || !now.isBefore(event.getStartsAt())) {
			throw AppException.unprocessable(
					"REGISTRATION_CANCELLATION_CLOSED",
					"Não é mais possível cancelar a inscrição: o evento já começou ou foi encerrado.");
		}

		registration.cancel(now);
		registrationRepository.saveAndFlush(registration);

		log.info(
				"Inscrição cancelada [registration_id={}, event_id={}, caller_id={}]",
				registrationId,
				eventId,
				callerId);
	}

	private static boolean canManage(User caller, Event event, EventRegistration registration) {
		UUID callerId = caller.getId();
		return caller.getRole() == UserRole.ADMIN
				|| registration.getUser().getId().equals(callerId)
				|| (caller.getRole() == UserRole.PARTNER && event.getOrganizer().getId().equals(callerId));
	}

	private AppException registrationNotFound() {
		return AppException.notFound("REGISTRATION_NOT_FOUND", "Inscrição não encontrada.");
	}
}
