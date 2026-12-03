package com.chama.backend.modules.contact.dto;

import com.chama.backend.modules.contact.model.ContactMessageStatus;
import jakarta.validation.constraints.NotNull;

/** Payload administrativo para alterar o status de triagem de uma mensagem de contato. */
public record UpdateContactMessageStatusRequest(
		@NotNull(message = "Status é obrigatório") ContactMessageStatus status) {}
