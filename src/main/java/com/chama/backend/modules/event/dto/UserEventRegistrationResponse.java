package com.chama.backend.modules.event.dto;

import com.chama.backend.modules.event.model.EventCategory;
import com.chama.backend.modules.event.model.EventModality;
import com.chama.backend.modules.event.model.EventStatus;
import com.chama.backend.modules.event.model.RegistrationStatus;
import java.time.Instant;
import java.util.UUID;

/** Resumo de inscrição em evento para exibição na área "Meus eventos" (/usuario). */
public record UserEventRegistrationResponse(
		UUID registrationId,
		RegistrationStatus status,
		Instant registeredAt,
		Instant cancelledAt,
		UUID eventId,
		String eventTitle,
		EventCategory eventCategory,
		EventModality eventModality,
		String eventCity,
		String eventStateUf,
		Instant eventStartsAt,
		Instant eventEndsAt,
		EventStatus eventStatus) {}
