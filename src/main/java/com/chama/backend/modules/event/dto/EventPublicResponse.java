package com.chama.backend.modules.event.dto;

import com.chama.backend.modules.event.model.EventCategory;
import com.chama.backend.modules.event.model.EventModality;
import com.chama.backend.modules.event.model.EventStatus;
import java.time.Instant;
import java.util.UUID;

/** Resposta detalhada de evento para listagem pública (/eventos) e painel (/painel). */
public record EventPublicResponse(
		UUID id,
		UUID organizerId,
		String title,
		String description,
		EventCategory category,
		EventModality modality,
		String city,
		String stateUf,
		String address,
		String onlineUrl,
		String coverImageUrl,
		Instant startsAt,
		Instant endsAt,
		Instant registrationClosesAt,
		Integer capacity,
		long confirmedRegistrations,
		Integer spotsAvailable,
		boolean isRegistrationOpen,
		EventStatus status,
		Instant createdAt) {}
