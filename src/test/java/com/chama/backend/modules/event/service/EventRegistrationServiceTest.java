package com.chama.backend.modules.event.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.chama.backend.core.exception.AppException;
import com.chama.backend.modules.event.dto.EventRegistrationResponse;
import com.chama.backend.modules.event.model.Event;
import com.chama.backend.modules.event.model.EventCategory;
import com.chama.backend.modules.event.model.EventModality;
import com.chama.backend.modules.event.model.EventRegistration;
import com.chama.backend.modules.event.model.EventStatus;
import com.chama.backend.modules.event.model.RegistrationStatus;
import com.chama.backend.modules.event.repository.EventRegistrationRepository;
import com.chama.backend.modules.event.repository.EventRepository;
import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.model.UserRole;
import com.chama.backend.modules.user.repository.UserRepository;
import java.sql.SQLException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

/** Testes unitários das regras de inscrição em eventos (Spec 06). */
@ExtendWith(MockitoExtension.class)
class EventRegistrationServiceTest {

	@Mock
	private EventRepository eventRepository;

	@Mock
	private EventRegistrationRepository registrationRepository;

	@Mock
	private UserRepository userRepository;

	private EventRegistrationService service;
	private User student;
	private UUID studentId;
	private UUID eventId;

	@BeforeEach
	void setUp() {
		service = new EventRegistrationService(eventRepository, registrationRepository, userRepository);
		student = new User("aluno@chama.org", "hash", UserRole.STUDENT, "2026-11", Instant.now());
		studentId = UUID.randomUUID();
		ReflectionTestUtils.setField(student, "id", studentId);
		eventId = UUID.randomUUID();
		when(userRepository.findById(studentId)).thenReturn(Optional.of(student));
	}

	/** Inscrição em evento com vaga é confirmada. */
	@Test
	void shouldConfirmRegistrationWhenThereIsCapacity() {
		givenEvent(publishedEvent(2));
		when(registrationRepository.findByEventIdAndUserId(eventId, studentId)).thenReturn(Optional.empty());
		when(registrationRepository.countByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED)).thenReturn(1L);
		when(registrationRepository.saveAndFlush(any(EventRegistration.class))).thenAnswer(inv -> inv.getArgument(0));

		EventRegistrationResponse response = service.register(eventId, studentId);

		assertThat(response.status()).isEqualTo(RegistrationStatus.CONFIRMED);
		assertThat(response.eventId()).isEqualTo(eventId);
	}

	/** Evento lotado rejeita nova inscrição sem persistir nada. */
	@Test
	void shouldRejectWhenEventIsFull() {
		givenEvent(publishedEvent(2));
		when(registrationRepository.findByEventIdAndUserId(eventId, studentId)).thenReturn(Optional.empty());
		when(registrationRepository.countByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED)).thenReturn(2L);

		assertThatThrownBy(() -> service.register(eventId, studentId))
				.isInstanceOfSatisfying(
						AppException.class,
						ex -> {
							assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
							assertThat(ex.getCode()).isEqualTo("EVENT_FULL");
						});
		verify(registrationRepository, never()).saveAndFlush(any());
	}

	/** Inscrição já confirmada para o mesmo usuário e evento retorna 409 sem persistir nada. */
	@Test
	void shouldRejectDuplicateConfirmedRegistration() {
		Event event = publishedEvent(5);
		givenEvent(event);
		EventRegistration existing = new EventRegistration(event, student, Instant.now());
		when(registrationRepository.findByEventIdAndUserId(eventId, studentId))
				.thenReturn(Optional.of(existing));

		assertThatThrownBy(() -> service.register(eventId, studentId))
				.isInstanceOfSatisfying(
						AppException.class,
						ex -> {
							assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
							assertThat(ex.getCode()).isEqualTo("ALREADY_REGISTERED");
						});
		verify(registrationRepository, never()).saveAndFlush(any());
	}

	/** Violação da constraint UNIQUE (event_id, user_id) no banco é traduzida em 409 ALREADY_REGISTERED. */
	@Test
	void shouldTranslateUniqueConstraintViolationIntoAlreadyRegisteredConflict() {
		givenEvent(publishedEvent(5));
		when(registrationRepository.findByEventIdAndUserId(eventId, studentId)).thenReturn(Optional.empty());
		when(registrationRepository.countByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED)).thenReturn(0L);
		SQLException sqlEx = new SQLException("duplicate key value violates unique constraint", "23505");
		ConstraintViolationException hibernateEx =
				new ConstraintViolationException("unique violation", sqlEx, "uq_event_registrations_event_user");
		when(registrationRepository.saveAndFlush(any(EventRegistration.class)))
				.thenThrow(new DataIntegrityViolationException("constraint violation", hibernateEx));

		assertThatThrownBy(() -> service.register(eventId, studentId))
				.isInstanceOfSatisfying(
						AppException.class,
						ex -> {
							assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
							assertThat(ex.getCode()).isEqualTo("ALREADY_REGISTERED");
						});
	}

	/** Erros de integridade não relacionados à unicidade (ex.: NOT NULL/CHECK) não são mascarados como 409. */
	@Test
	void shouldRethrowNonUniqueDataIntegrityViolation() {
		givenEvent(publishedEvent(5));
		when(registrationRepository.findByEventIdAndUserId(eventId, studentId)).thenReturn(Optional.empty());
		when(registrationRepository.countByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED)).thenReturn(0L);
		SQLException sqlEx = new SQLException("check constraint failed", "23514");
		DataIntegrityViolationException integrityEx =
				new DataIntegrityViolationException("check failed", sqlEx);
		when(registrationRepository.saveAndFlush(any(EventRegistration.class))).thenThrow(integrityEx);

		assertThatThrownBy(() -> service.register(eventId, studentId)).isSameAs(integrityEx);
	}

	/** Inscrição cancelada é reativada na mesma linha, respeitando a capacidade. */
	@Test
	void shouldReconfirmCancelledRegistration() {
		Event event = publishedEvent(5);
		givenEvent(event);
		EventRegistration cancelled = new EventRegistration(event, student, Instant.now());
		ReflectionTestUtils.setField(cancelled, "status", RegistrationStatus.CANCELLED);
		when(registrationRepository.findByEventIdAndUserId(eventId, studentId)).thenReturn(Optional.of(cancelled));
		when(registrationRepository.countByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED)).thenReturn(0L);
		when(registrationRepository.saveAndFlush(cancelled)).thenReturn(cancelled);

		service.register(eventId, studentId);

		assertThat(cancelled.getStatus()).isEqualTo(RegistrationStatus.CONFIRMED);
		assertThat(cancelled.getCancelledAt()).isNull();
	}

	/** Evento cancelado não aceita inscrições. */
	@Test
	void shouldRejectWhenEventIsCancelled() {
		Event event = publishedEvent(5);
		ReflectionTestUtils.setField(event, "status", EventStatus.CANCELLED);
		givenEvent(event);

		assertThatThrownBy(() -> service.register(eventId, studentId))
				.isInstanceOfSatisfying(
						AppException.class, ex -> assertThat(ex.getCode()).isEqualTo("EVENT_REGISTRATION_CLOSED"));
	}

	/** Bloqueia inscrição de usuário que não tem papel STUDENT no banco (JWT desatualizado). */
	@Test
	void shouldRejectRegistrationWhenDatabaseRoleIsNotStudent() {
		ReflectionTestUtils.setField(student, "role", UserRole.PARTNER);

		assertThatThrownBy(() -> service.register(eventId, studentId))
				.isInstanceOfSatisfying(
						AppException.class,
						ex -> {
							assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
							assertThat(ex.getCode()).isEqualTo("FORBIDDEN");
						});
	}

	/** Usuário inativo não consegue se inscrever. */
	@Test
	void shouldRejectInactiveUser() {
		ReflectionTestUtils.setField(student, "isActive", false);

		assertThatThrownBy(() -> service.register(eventId, studentId))
				.isInstanceOfSatisfying(
						AppException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));
	}

	/** Dono da inscrição cancela: status vira cancelled e cancelled_at é preenchido. */
	@Test
	void shouldCancelOwnRegistration() {
		Event event = publishedEvent(5);
		givenEvent(event);
		EventRegistration registration = givenRegistration(event, student);

		service.cancel(eventId, registration.getId(), studentId);

		assertThat(registration.getStatus()).isEqualTo(RegistrationStatus.CANCELLED);
		assertThat(registration.getCancelledAt()).isNotNull();
		verify(registrationRepository).saveAndFlush(registration);
	}

	/** BOLA/IDOR: estudante não pode cancelar inscrição de outro estudante (404, sem revelar existência). */
	@Test
	void shouldNotCancelRegistrationOfAnotherUser() {
		Event event = publishedEvent(5);
		ReflectionTestUtils.setField(event, "organizer", newUser(UserRole.PARTNER));
		givenEvent(event);
		EventRegistration registration = givenRegistration(event, newUser(UserRole.STUDENT));

		assertThatThrownBy(() -> service.cancel(eventId, registration.getId(), studentId))
				.isInstanceOfSatisfying(
						AppException.class,
						ex -> {
							assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
							assertThat(ex.getCode()).isEqualTo("REGISTRATION_NOT_FOUND");
						});
		assertThat(registration.getStatus()).isEqualTo(RegistrationStatus.CONFIRMED);
		verify(registrationRepository, never()).saveAndFlush(any());
	}

	/** Inscrição já cancelada retorna 409. */
	@Test
	void shouldRejectCancellingAlreadyCancelledRegistration() {
		Event event = publishedEvent(5);
		givenEvent(event);
		EventRegistration registration = givenRegistration(event, student);
		registration.cancel(Instant.now());

		assertThatThrownBy(() -> service.cancel(eventId, registration.getId(), studentId))
				.isInstanceOfSatisfying(
						AppException.class,
						ex -> assertThat(ex.getCode()).isEqualTo("REGISTRATION_ALREADY_CANCELLED"));
	}

	/** Depois que o evento começou não é mais possível cancelar. */
	@Test
	void shouldRejectCancellationAfterEventStarted() {
		Event event = publishedEvent(5);
		ReflectionTestUtils.setField(event, "startsAt", Instant.now().minus(1, ChronoUnit.HOURS));
		givenEvent(event);
		EventRegistration registration = givenRegistration(event, student);

		assertThatThrownBy(() -> service.cancel(eventId, registration.getId(), studentId))
				.isInstanceOfSatisfying(
						AppException.class,
						ex -> assertThat(ex.getCode()).isEqualTo("REGISTRATION_CANCELLATION_CLOSED"));
		assertThat(registration.getStatus()).isEqualTo(RegistrationStatus.CONFIRMED);
	}

	private EventRegistration givenRegistration(Event event, User owner) {
		EventRegistration registration = new EventRegistration(event, owner, Instant.now());
		UUID registrationId = UUID.randomUUID();
		ReflectionTestUtils.setField(registration, "id", registrationId);
		when(registrationRepository.findByIdAndEventId(registrationId, eventId)).thenReturn(Optional.of(registration));
		return registration;
	}

	private User newUser(UserRole role) {
		User user = new User(UUID.randomUUID() + "@chama.org", "hash", role, "2026-11", Instant.now());
		ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
		return user;
	}

	private void givenEvent(Event event) {
		when(eventRepository.findActiveByIdForUpdate(eventId)).thenReturn(Optional.of(event));
	}

	private Event publishedEvent(Integer capacity) {
		Instant startsAt = Instant.now().plus(7, ChronoUnit.DAYS);
		Event event =
				new Event(
						newUser(UserRole.PARTNER),
						"Workshop",
						"Descrição.",
						EventCategory.WORKSHOP,
						EventModality.PRESENCIAL,
						"Porto Alegre",
						"RS",
						null,
						null,
						startsAt,
						startsAt.plus(2, ChronoUnit.HOURS),
						null,
						capacity);
		event.publish();
		ReflectionTestUtils.setField(event, "id", eventId);
		return event;
	}
}
