package com.chama.backend.modules.event.service;

import com.chama.backend.core.dto.PageResponse;
import com.chama.backend.core.dto.PaginationParams;
import com.chama.backend.core.exception.AppException;
import com.chama.backend.modules.event.dto.EventPublicResponse;
import com.chama.backend.modules.event.mapper.EventMapper;
import com.chama.backend.modules.event.model.Event;
import com.chama.backend.modules.event.model.EventCategory;
import com.chama.backend.modules.event.model.EventModality;
import com.chama.backend.modules.event.model.EventStatus;
import com.chama.backend.modules.event.model.RegistrationStatus;
import com.chama.backend.modules.event.repository.EventRegistrationRepository;
import com.chama.backend.modules.event.repository.EventRepository;
import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.model.UserRole;
import com.chama.backend.modules.user.repository.UserRepository;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Consultas paginadas de eventos públicos (/eventos) e gerenciados (/painel). */
@Service
public class EventQueryService {

	private final EventRepository eventRepository;
	private final EventRegistrationRepository registrationRepository;
	private final UserRepository userRepository;
	private final EventMapper eventMapper;

	public EventQueryService(
			EventRepository eventRepository,
			EventRegistrationRepository registrationRepository,
			UserRepository userRepository,
			EventMapper eventMapper) {
		this.eventRepository = eventRepository;
		this.registrationRepository = registrationRepository;
		this.userRepository = userRepository;
		this.eventMapper = eventMapper;
	}

	/** Lista eventos públicos (status = PUBLISHED e não removidos) com filtros da Spec 06. */
	@Transactional(readOnly = true)
	public PageResponse<EventPublicResponse> listPublicEvents(
			EventCategory category,
			EventModality modality,
			String stateUf,
			String city,
			Instant startsFrom,
			Instant startsTo,
			Integer page,
			Integer pageSize) {
		if (startsFrom != null && startsTo != null && startsTo.isBefore(startsFrom)) {
			throw AppException.unprocessable(
					"EVENT_INVALID_DATE_RANGE",
					"O parâmetro 'starts_to' não pode ser anterior a 'starts_from'.");
		}

		Pageable pageable = PaginationParams.of(page, pageSize, Sort.by(Sort.Direction.ASC, "startsAt"));
		Specification<Event> spec =
				(root, query, cb) -> {
					List<Predicate> predicates = new ArrayList<>();
					predicates.add(cb.isNull(root.get("deletedAt")));
					predicates.add(cb.equal(root.get("status"), EventStatus.PUBLISHED));

					if (category != null) {
						predicates.add(cb.equal(root.get("category"), category));
					}
					if (modality != null) {
						predicates.add(cb.equal(root.get("modality"), modality));
					}
					if (stateUf != null && !stateUf.isBlank()) {
						predicates.add(
								cb.equal(root.get("stateUf"), stateUf.trim().toUpperCase(Locale.ROOT)));
					}
					if (city != null && !city.isBlank()) {
						String pattern = "%" + escapeLike(city.trim().toLowerCase(Locale.ROOT)) + "%";
						predicates.add(cb.like(cb.lower(root.get("city")), pattern, '\\'));
					}
					if (startsFrom != null) {
						predicates.add(cb.greaterThanOrEqualTo(root.get("startsAt"), startsFrom));
					}
					if (startsTo != null) {
						predicates.add(cb.lessThanOrEqualTo(root.get("startsAt"), startsTo));
					}
					return cb.and(predicates.toArray(Predicate[]::new));
				};

		Page<Event> eventsPage = eventRepository.findAll(spec, pageable);
		return mapPageWithCounts(eventsPage);
	}

	/**
	 * Retorna detalhes de um evento. Eventos publicados são visíveis publicamente; rascunhos ou
	 * cancelados só são visíveis ao organizador dono ou ADMIN (BOLA/IDOR -> 404).
	 */
	@Transactional(readOnly = true)
	public EventPublicResponse getEventById(UUID eventId, UUID optionalCallerId) {
		Event event =
				eventRepository
						.findByIdAndDeletedAtIsNull(eventId)
						.orElseThrow(() -> AppException.notFound("EVENT_NOT_FOUND", "Evento não encontrado."));

		if (event.getStatus() != EventStatus.PUBLISHED && !canInspectNonPublicEvent(event, optionalCallerId)) {
			throw AppException.notFound("EVENT_NOT_FOUND", "Evento não encontrado.");
		}

		long confirmed =
				registrationRepository.countByEventIdAndStatus(event.getId(), RegistrationStatus.CONFIRMED);
		return eventMapper.toPublicResponse(event, confirmed, Instant.now());
	}

	/** Lista rascunhos e eventos publicados do organizador (ou todos, se ADMIN) para o /painel. */
	@Transactional(readOnly = true)
	public PageResponse<EventPublicResponse> listManagedEvents(
			UUID callerId, Integer page, Integer pageSize) {
		User caller =
				userRepository
						.findById(callerId)
						.filter(u -> u.isActive() && u.getDeletedAt() == null)
						.orElseThrow(
								() -> AppException.unauthorized("INVALID_TOKEN", "Conta inativa ou indisponível."));

		if (caller.getRole() != UserRole.PARTNER && caller.getRole() != UserRole.ADMIN) {
			throw AppException.forbidden(
					"FORBIDDEN", "Apenas parceiros ou administradores podem acessar o painel de eventos.");
		}

		Pageable pageable =
				PaginationParams.of(page, pageSize, Sort.by(Sort.Direction.DESC, "createdAt"));
		Page<Event> eventsPage =
				caller.getRole() == UserRole.ADMIN
						? eventRepository.findAllByDeletedAtIsNull(pageable)
						: eventRepository.findAllByOrganizerIdAndDeletedAtIsNull(callerId, pageable);

		return mapPageWithCounts(eventsPage);
	}

	private boolean canInspectNonPublicEvent(Event event, UUID callerId) {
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
												&& event.getOrganizer().getId().equals(callerId)))
				.orElse(false);
	}

	private PageResponse<EventPublicResponse> mapPageWithCounts(Page<Event> eventsPage) {
		List<UUID> eventIds = eventsPage.getContent().stream().map(Event::getId).toList();
		Map<UUID, Long> confirmedByEvent = new HashMap<>();
		if (!eventIds.isEmpty()) {
			for (Object[] row :
					registrationRepository.countGroupedByEventIdAndStatus(
							eventIds, RegistrationStatus.CONFIRMED)) {
				confirmedByEvent.put((UUID) row[0], ((Number) row[1]).longValue());
			}
		}

		Instant now = Instant.now();
		Page<EventPublicResponse> mapped =
				eventsPage.map(
						event ->
								eventMapper.toPublicResponse(
										event, confirmedByEvent.getOrDefault(event.getId(), 0L), now));
		return PageResponse.from(mapped);
	}

	/** Escapa caracteres curinga do operador SQL LIKE ('\', '%', '_') para busca literal segura. */
	private static String escapeLike(String raw) {
		return raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
	}
}
