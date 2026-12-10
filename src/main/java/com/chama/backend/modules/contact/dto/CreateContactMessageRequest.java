package com.chama.backend.modules.contact.dto;

import com.chama.backend.modules.contact.model.ContactSubject;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Payload público do formulário da página /contato. */
public record CreateContactMessageRequest(
		@NotBlank(message = "Nome completo é obrigatório")
		@Size(max = 150, message = "Nome completo deve ter no máximo 150 caracteres")
		String fullName,

		@NotBlank(message = "Canal de contato (WhatsApp ou e-mail) é obrigatório")
		@Size(max = 150, message = "Contato deve ter no máximo 150 caracteres")
		String contact,

		@NotNull(message = "Assunto é obrigatório")
		ContactSubject subject,

		@NotBlank(message = "Mensagem é obrigatória")
		@Size(max = 2000, message = "Mensagem deve ter no máximo 2000 caracteres")
		String message,

		@NotNull(message = "Aceite da Política de Privacidade é obrigatório")
		@AssertTrue(message = "É obrigatório aceitar a Política de Privacidade para enviar a mensagem")
		Boolean privacyAccepted) {

	public CreateContactMessageRequest {
		fullName = fullName != null ? fullName.trim() : null;
		contact = contact != null ? contact.trim() : null;
		message = message != null ? message.trim() : null;
	}
}
