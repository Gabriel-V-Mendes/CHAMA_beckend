package com.chama.backend.modules.contact.controller;

import com.chama.backend.core.config.OpenApiConfig;
import com.chama.backend.core.dto.PageResponse;
import com.chama.backend.core.security.JwtSubjectExtractor;
import com.chama.backend.modules.contact.dto.ContactMessageAdminResponse;
import com.chama.backend.modules.contact.dto.ContactMessageCreatedResponse;
import com.chama.backend.modules.contact.dto.CreateContactMessageRequest;
import com.chama.backend.modules.contact.dto.UpdateContactMessageStatusRequest;
import com.chama.backend.modules.contact.model.ContactMessageStatus;
import com.chama.backend.modules.contact.model.ContactSubject;
import com.chama.backend.modules.contact.service.ContactMessageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints REST do formulário de contato público e triagem administrativa (/contato).
 *
 * <p>Sugestão de revisão (@akaMaverick, PR #4): "Tava pensando man, tu podes usar o @Operation aqui
 * para exemplificar o uso dessas API's, dai da pra colocar summary e description".
 */
@RestController
@RequestMapping("/api/v1/contact-messages")
@Tag(
		name = "Contato",
		description = "Formulário público de contato (/contato) e triagem administrativa de mensagens.")
public class ContactMessageController {

	private final ContactMessageService contactMessageService;

	public ContactMessageController(ContactMessageService contactMessageService) {
		this.contactMessageService = contactMessageService;
	}

	/** Envio público de mensagem de contato (protegido por rate limit por IP). */
	@PostMapping
	@Operation(
			summary = "Enviar mensagem de contato",
			description =
					"Registra uma mensagem pública enviada pela página /contato (sujeita a rate limit por IP "
							+ "e aceite explícito da Política de Privacidade). Retorna apenas protocolo e status, "
							+ "sem ecoar PII.")
	public ResponseEntity<ContactMessageCreatedResponse> submit(
			@Valid @RequestBody CreateContactMessageRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(contactMessageService.submit(request));
	}

	/** Listagem administrativa de mensagens recebidas com filtros opcionais por status/assunto. */
	@GetMapping
	@PreAuthorize("hasRole('ADMIN')")
	@Operation(
			summary = "Listar mensagens de contato (ADMIN)",
			description =
					"Retorna de forma paginada as mensagens enviadas pelo formulário de contato, com filtros "
							+ "opcionais por status de triagem e assunto.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<PageResponse<ContactMessageAdminResponse>> list(
			@RequestParam(name = "status", required = false) ContactMessageStatus status,
			@RequestParam(name = "subject", required = false) ContactSubject subject,
			@RequestParam(name = "page", required = false) Integer page,
			@RequestParam(name = "page_size", required = false) Integer pageSize,
			@AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(
				contactMessageService.listForAdmin(callerId, status, subject, page, pageSize));
	}

	/** Atualiza o status de triagem de uma mensagem de contato (exclusivo ADMIN). */
	@PatchMapping("/{messageId}/status")
	@PreAuthorize("hasRole('ADMIN')")
	@Operation(
			summary = "Atualizar status de triagem da mensagem (ADMIN)",
			description =
					"Altera o status de atendimento de uma mensagem de contato (new, in_review, resolved ou "
							+ "archived). Acesso exclusivo para administradores.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<ContactMessageAdminResponse> updateStatus(
			@PathVariable UUID messageId,
			@Valid @RequestBody UpdateContactMessageStatusRequest request,
			@AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(contactMessageService.updateStatus(messageId, request, callerId));
	}
}
