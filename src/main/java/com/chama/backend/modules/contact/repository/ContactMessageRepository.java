package com.chama.backend.modules.contact.repository;

import com.chama.backend.modules.contact.model.ContactMessage;
import com.chama.backend.modules.contact.model.ContactMessageStatus;
import com.chama.backend.modules.contact.model.ContactSubject;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Repositório de mensagens enviadas pela página de contato (/contato) para triagem administrativa. */
public interface ContactMessageRepository extends JpaRepository<ContactMessage, UUID> {

	Page<ContactMessage> findAllByStatus(ContactMessageStatus status, Pageable pageable);

	Page<ContactMessage> findAllBySubject(ContactSubject subject, Pageable pageable);

	Page<ContactMessage> findAllByStatusAndSubject(
			ContactMessageStatus status, ContactSubject subject, Pageable pageable);
}
