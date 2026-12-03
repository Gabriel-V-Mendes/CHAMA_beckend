package com.chama.backend.modules.contact.dto;

import com.chama.backend.modules.contact.model.ContactMessageStatus;
import com.chama.backend.modules.contact.model.ContactSubject;
import java.time.Instant;
import java.util.UUID;

/** Visão administrativa completa de uma mensagem de contato (restrita a ADMIN). */
public record ContactMessageAdminResponse(
		UUID id,
		String fullName,
		String contact,
		ContactSubject subject,
		String message,
		ContactMessageStatus status,
		Instant createdAt,
		Instant updatedAt) {}
