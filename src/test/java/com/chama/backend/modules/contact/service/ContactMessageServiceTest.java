package com.chama.backend.modules.contact.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.chama.backend.core.exception.AppException;
import com.chama.backend.modules.contact.dto.ContactMessageCreatedResponse;
import com.chama.backend.modules.contact.dto.CreateContactMessageRequest;
import com.chama.backend.modules.contact.model.ContactMessage;
import com.chama.backend.modules.contact.model.ContactMessageStatus;
import com.chama.backend.modules.contact.model.ContactSubject;
import com.chama.backend.modules.contact.repository.ContactMessageRepository;
import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.model.UserRole;
import com.chama.backend.modules.user.repository.UserRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

/** Testes unitários das regras de negócio e autorização do módulo de contato. */
@ExtendWith(MockitoExtension.class)
class ContactMessageServiceTest {

	@Mock
	private ContactMessageRepository contactMessageRepository;

	@Mock
	private UserRepository userRepository;

	private ContactMessageService service;

	@BeforeEach
	void setUp() {
		service = new ContactMessageService(contactMessageRepository, userRepository);
	}

	/** Registra mensagem pública e retorna resposta mínima sem ecoar PII (LGPD). */
	@Test
	void shouldCreateContactMessageWithoutEchoingPii() {
		CreateContactMessageRequest request =
				new CreateContactMessageRequest(
						"Joana Silva",
						"joana@escola.gov.br",
						ContactSubject.ESCOLA,
						"Gostaríamos de levar o CHAMA para nossa escola pública.",
						true);

		when(contactMessageRepository.saveAndFlush(any(ContactMessage.class)))
				.thenAnswer(
						inv -> {
							ContactMessage msg = inv.getArgument(0);
							ReflectionTestUtils.setField(msg, "id", UUID.randomUUID());
							ReflectionTestUtils.setField(msg, "createdAt", Instant.now());
							return msg;
						});

		ContactMessageCreatedResponse response = service.submit(request);

		assertThat(response.id()).isNotNull();
		assertThat(response.subject()).isEqualTo(ContactSubject.ESCOLA);
		assertThat(response.status()).isEqualTo(ContactMessageStatus.NEW);
	}

	/** Bloqueia listagem administrativa de mensagens por usuários sem papel ADMIN. */
	@Test
	void shouldRejectNonAdminListingContactMessages() {
		UUID studentId = UUID.randomUUID();
		User student =
				new User("estudante@chama.org", "hash", UserRole.STUDENT, "2026-11", Instant.now());
		ReflectionTestUtils.setField(student, "id", studentId);
		when(userRepository.findById(studentId)).thenReturn(Optional.of(student));

		assertThatThrownBy(() -> service.listForAdmin(studentId, null, null, 1, 20))
				.isInstanceOf(AppException.class)
				.satisfies(
						ex -> {
							AppException appEx = (AppException) ex;
							assertThat(appEx.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
							assertThat(appEx.getCode()).isEqualTo("FORBIDDEN");
						});
	}
}
