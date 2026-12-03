package com.chama.backend.modules.event.mapper;

import com.chama.backend.modules.event.dto.CreateEventRequest;
import com.chama.backend.modules.event.dto.EventPublicResponse;
import com.chama.backend.modules.event.dto.EventResponse;
import com.chama.backend.modules.event.model.Event;
import com.chama.backend.modules.event.model.EventStatus;
import com.chama.backend.modules.user.model.User;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Conversor entre DTOs e entidades do domínio de eventos, incluindo normalização de cidade. */
@Component
public class EventMapper {

	private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
	private static final Set<String> LOWERCASE_PREPOSITIONS =
			Set.of("da", "das", "de", "do", "dos", "e");

	/** Converte o payload de criação de evento em entidade JPA pronta para persistência em DRAFT. */
	public Event toEntity(CreateEventRequest request, User organizer) {
		return new Event(
				organizer,
				request.title(),
				request.description(),
				request.category(),
				request.modality(),
				normalizeCity(request.city()),
				request.stateUf(),
				request.address(),
				request.onlineUrl(),
				request.startsAt(),
				request.endsAt(),
				request.registrationClosesAt(),
				request.capacity());
	}

	/** Converte a entidade de evento para o DTO de gestão (criação, edição, publicação e cancelamento). */
	public EventResponse toResponse(Event event) {
		return new EventResponse(
				event.getId(),
				event.getOrganizer().getId(),
				event.getTitle(),
				event.getDescription(),
				event.getCategory(),
				event.getModality(),
				event.getCity(),
				event.getStateUf(),
				event.getAddress(),
				event.getOnlineUrl(),
				event.getCoverImageUrl(),
				event.getStartsAt(),
				event.getEndsAt(),
				event.getRegistrationClosesAt(),
				event.getCapacity(),
				event.getStatus(),
				event.getCreatedAt());
	}

	/** Constrói resposta completa com contagem de inscritos e disponibilidade de vagas. */
	public EventPublicResponse toPublicResponse(
			Event event, long confirmedRegistrations, Instant now) {
		Integer spotsAvailable = null;
		boolean hasCapacity = true;
		if (event.getCapacity() != null) {
			int remaining = (int) Math.max(0L, event.getCapacity() - confirmedRegistrations);
			spotsAvailable = remaining;
			hasCapacity = remaining > 0;
		}
		boolean isOpen =
				event.getStatus() == EventStatus.PUBLISHED
						&& now.isBefore(event.getRegistrationDeadline())
						&& hasCapacity;

		return new EventPublicResponse(
				event.getId(),
				event.getOrganizer().getId(),
				event.getTitle(),
				event.getDescription(),
				event.getCategory(),
				event.getModality(),
				event.getCity(),
				event.getStateUf(),
				event.getAddress(),
				event.getOnlineUrl(),
				event.getCoverImageUrl(),
				event.getStartsAt(),
				event.getEndsAt(),
				event.getRegistrationClosesAt(),
				event.getCapacity(),
				confirmedRegistrations,
				spotsAvailable,
				isOpen,
				event.getStatus(),
				event.getCreatedAt());
	}

	/**
	 * Normaliza nomes de cidade em capitalização consistente (Spec 06, seção 3), preservando
	 * preposições em minúsculas após a primeira palavra (ex.: "são josé dos campos" -> "São José dos
	 * Campos").
	 */
	public static String normalizeCity(String city) {
		if (city == null || city.isBlank()) {
			return null;
		}
		String[] words = city.trim().replaceAll("\\s+", " ").split(" ");
		StringBuilder normalized = new StringBuilder();
		for (int i = 0; i < words.length; i++) {
			if (i > 0) {
				normalized.append(' ');
			}
			String lower = words[i].toLowerCase(PT_BR);
			if (i > 0 && LOWERCASE_PREPOSITIONS.contains(lower)) {
				normalized.append(lower);
			} else if (!lower.isEmpty()) {
				normalized.append(lower.substring(0, 1).toUpperCase(PT_BR)).append(lower.substring(1));
			}
		}
		return normalized.toString();
	}
}
