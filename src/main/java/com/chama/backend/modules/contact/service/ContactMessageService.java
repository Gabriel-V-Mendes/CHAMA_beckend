package com.chama.backend.modules.contact.service;

import com.chama.backend.core.dto.PageResponse;
import com.chama.backend.core.dto.PaginationParams;
import com.chama.backend.core.exception.AppException;
import com.chama.backend.modules.contact.dto.ContactMessageAdminResponse;
import com.chama.backend.modules.contact.dto.ContactMessageCreatedResponse;
import com.chama.backend.modules.contact.dto.CreateContactMessageRequest;
import com.chama.backend.modules.contact.dto.UpdateContactMessageStatusRequest;
import com.chama.backend.modules.contact.model.ContactMessage;
import com.chama.backend.modules.contact.model.ContactMessageStatus;
import com.chama.backend.modules.contact.model.ContactSubject;
import com.chama.backend.modules.contact.repository.ContactMessageRepository;
import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.model.UserRole;
import com.chama.backend.modules.user.repository.UserRepository;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Regras de negócio das mensagens públicas de contato e triagem administrativa (/contato). */
@Service
public class ContactMessageService {

	private static final Logger log = LoggerFactory.getLogger(ContactMessageService.class);

	private final ContactMessageRepository contactMessageRepository;
	private final UserRepository userRepository;

	public ContactMessageService(
			ContactMessageRepository contactMessageRepository, UserRepository userRepository) {
		this.contactMessageRepository = contactMessageRepository;
		this.userRepository = userRepository;
	}

	/** Registra uma nova mensagem de contato sem logar PII (nome, contato ou conteúdo). */
	@Transactional
	public ContactMessageCreatedResponse submit(CreateContactMessageRequest request) {
		ContactMessage entity =
				new ContactMessage(
						request.fullName(),
						request.contact(),
						request.subject(),
						request.message(),
						Boolean.TRUE.equals(request.privacyAccepted()));
		entity = contactMessageRepository.saveAndFlush(entity);

		log.info(
				"Mensagem de contato recebida [contact_message_id={}, subject={}]",
				entity.getId(),
				entity.getSubject());
		return new ContactMessageCreatedResponse(
				entity.getId(), entity.getSubject(), entity.getStatus(), entity.getCreatedAt());
	}

	/** Lista mensagens paginadas para triagem exclusiva pela equipe ADMIN. */
	@Transactional(readOnly = true)
	public PageResponse<ContactMessageAdminResponse> listForAdmin(
			UUID callerId,
			ContactMessageStatus status,
			ContactSubject subject,
			Integer page,
			Integer pageSize) {
		requireAdmin(callerId);
		Pageable pageable =
				PaginationParams.of(page, pageSize, Sort.by(Sort.Direction.DESC, "createdAt"));

		Page<ContactMessage> result;
		if (status != null && subject != null) {
			result = contactMessageRepository.findAllByStatusAndSubject(status, subject, pageable);
		} else if (status != null) {
			result = contactMessageRepository.findAllByStatus(status, pageable);
		} else if (subject != null) {
			result = contactMessageRepository.findAllBySubject(subject, pageable);
		} else {
			result = contactMessageRepository.findAll(pageable);
		}

		return PageResponse.from(result.map(this::toAdminResponse));
	}

	/** Atualiza o status de triagem de uma mensagem de contato (exclusivo ADMIN). */
	@Transactional
	public ContactMessageAdminResponse updateStatus(
			UUID messageId, UpdateContactMessageStatusRequest request, UUID callerId) {
		requireAdmin(callerId);
		ContactMessage entity =
				contactMessageRepository
						.findById(messageId)
						.orElseThrow(
								() ->
										AppException.notFound(
												"CONTACT_MESSAGE_NOT_FOUND", "Mensagem de contato não encontrada."));

		entity.updateStatus(request.status());
		entity = contactMessageRepository.saveAndFlush(entity);

		log.info(
				"Status da mensagem de contato atualizado [contact_message_id={}, status={}, caller_id={}]",
				messageId,
				entity.getStatus(),
				callerId);
		return toAdminResponse(entity);
	}

	private void requireAdmin(UUID callerId) {
		User caller =
				userRepository
						.findById(callerId)
						.filter(u -> u.isActive() && u.getDeletedAt() == null)
						.orElseThrow(
								() -> AppException.unauthorized("INVALID_TOKEN", "Conta inativa ou indisponível."));
		if (caller.getRole() != UserRole.ADMIN) {
			throw AppException.forbidden(
					"FORBIDDEN", "Apenas administradores podem gerenciar mensagens de contato.");
		}
	}

	private ContactMessageAdminResponse toAdminResponse(ContactMessage entity) {
		return new ContactMessageAdminResponse(
				entity.getId(),
				entity.getFullName(),
				entity.getContact(),
				entity.getSubject(),
				entity.getMessage(),
				entity.getStatus(),
				entity.getCreatedAt(),
				entity.getUpdatedAt());
	}
}
