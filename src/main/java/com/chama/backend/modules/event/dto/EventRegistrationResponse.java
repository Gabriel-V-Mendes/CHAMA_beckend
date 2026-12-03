package com.chama.backend.modules.event.dto;

import com.chama.backend.modules.event.model.RegistrationStatus;
import java.time.Instant;
import java.util.UUID;

/** DTO de resposta retornado ao confirmar a inscrição de um estudante em um evento. */
public record EventRegistrationResponse(
		UUID id, UUID eventId, RegistrationStatus status, Instant registeredAt) {}
