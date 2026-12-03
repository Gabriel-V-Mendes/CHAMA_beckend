package com.chama.backend.modules.contact.dto;

import com.chama.backend.modules.contact.model.ContactMessageStatus;
import com.chama.backend.modules.contact.model.ContactSubject;
import java.time.Instant;
import java.util.UUID;

/** Resposta enxuta para envio público de contato (minimização de PII na resposta). */
public record ContactMessageCreatedResponse(
		UUID id, ContactSubject subject, ContactMessageStatus status, Instant createdAt) {}
