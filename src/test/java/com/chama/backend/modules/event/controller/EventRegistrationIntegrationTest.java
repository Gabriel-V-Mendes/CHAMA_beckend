package com.chama.backend.modules.event.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.chama.backend.core.exception.AppException;
import com.jayway.jsonpath.JsonPath;
import com.chama.backend.core.security.JwtTokenService;
import com.chama.backend.modules.event.model.Event;
import com.chama.backend.modules.event.model.EventCategory;
import com.chama.backend.modules.event.model.EventModality;
import com.chama.backend.modules.event.model.RegistrationStatus;
import com.chama.backend.modules.event.repository.EventRegistrationRepository;
import com.chama.backend.modules.event.repository.EventRepository;
import com.chama.backend.modules.event.service.EventRegistrationService;
import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.model.UserRole;
import com.chama.backend.modules.user.repository.UserRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Testes end-to-end da inscrição em eventos, incluindo controle de capacidade sob concorrência. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EventRegistrationIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private EventRepository eventRepository;

	@Autowired
	private EventRegistrationRepository registrationRepository;

	@Autowired
	private EventRegistrationService registrationService;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private JwtTokenService jwtTokenService;

	private static final AtomicInteger TEST_IP_OCTET = new AtomicInteger(10);

	private User organizer;
	private String testClientIp;

	@BeforeEach
	void setUp() {
		cleanDatabase();
		organizer = saveUser("org-" + UUID.randomUUID() + "@chama.org", UserRole.PARTNER);
		testClientIp = "198.51.100." + TEST_IP_OCTET.incrementAndGet();
	}

	@AfterEach
	void cleanDatabase() {
		registrationRepository.deleteAll();
		eventRepository.deleteAll();
		userRepository.deleteAll();
	}

	/** Estudante se inscreve em evento publicado e recebe 201 com status confirmed. */
	@Test
	void shouldRegisterStudentInPublishedEvent() throws Exception {
		Event event = savePublishedEvent(10);
		String token = tokenFor(saveStudent());

		register(event.getId(), token)
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.event_id").value(event.getId().toString()))
				.andExpect(jsonPath("$.status").value("confirmed"))
				.andExpect(jsonPath("$.registered_at").isNotEmpty());
	}

	/** Segunda inscrição do mesmo estudante no mesmo evento é rejeitada com 409. */
	@Test
	void shouldRejectDuplicateRegistration() throws Exception {
		Event event = savePublishedEvent(10);
		String token = tokenFor(saveStudent());

		register(event.getId(), token).andExpect(status().isCreated());
		register(event.getId(), token)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error.code").value("ALREADY_REGISTERED"));
		assertThat(registrationRepository.count()).isEqualTo(1);
	}

	/** Quando a capacidade é atingida, a próxima inscrição recebe 409 EVENT_FULL. */
	@Test
	void shouldRejectRegistrationWhenEventIsFull() throws Exception {
		Event event = savePublishedEvent(1);

		register(event.getId(), tokenFor(saveStudent())).andExpect(status().isCreated());
		register(event.getId(), tokenFor(saveStudent()))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error.code").value("EVENT_FULL"));
	}

	/**
	 * Regressão de overbooking: N estudantes disputam simultaneamente um evento com menos vagas;
	 * exatamente `capacity` inscrições devem ser confirmadas e as demais recusadas com EVENT_FULL.
	 */
	@Test
	void shouldNeverExceedCapacityUnderConcurrentRegistrations() throws Exception {
		int capacity = 5;
		int contenders = 20;
		Event event = savePublishedEvent(capacity);
		List<UUID> studentIds = new ArrayList<>();
		for (int i = 0; i < contenders; i++) {
			studentIds.add(saveStudent().getId());
		}

		ExecutorService pool = Executors.newFixedThreadPool(contenders);
		CountDownLatch start = new CountDownLatch(1);
		AtomicInteger succeeded = new AtomicInteger();
		AtomicInteger full = new AtomicInteger();
		ConcurrentHashMap<String, Integer> unexpected = new ConcurrentHashMap<>();
		try {
			for (UUID studentId : studentIds) {
				pool.submit(
						() -> {
							try {
								start.await();
								registrationService.register(event.getId(), studentId);
								succeeded.incrementAndGet();
							} catch (AppException ex) {
								if ("EVENT_FULL".equals(ex.getCode())) {
									full.incrementAndGet();
								} else {
									unexpected.merge(ex.getCode(), 1, Integer::sum);
								}
							} catch (Exception ex) {
								unexpected.merge(ex.getClass().getSimpleName(), 1, Integer::sum);
							}
							return null;
						});
			}
			start.countDown();
		} finally {
			pool.shutdown();
			assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).isTrue();
		}

		assertThat(unexpected).isEmpty();
		assertThat(succeeded.get()).isEqualTo(capacity);
		assertThat(full.get()).isEqualTo(contenders - capacity);
		assertThat(registrationRepository.countByEventIdAndStatus(event.getId(), RegistrationStatus.CONFIRMED))
				.isEqualTo(capacity);
	}

	/**
	 * Regressão de duplicidade sob concorrência: o mesmo estudante dispara N tentativas simultâneas
	 * para o mesmo evento; exatamente 1 inscrição é confirmada e todas as demais recebem ALREADY_REGISTERED.
	 */
	@Test
	void shouldAllowOnlyOneRegistrationWhenSameUserRegistersConcurrently() throws Exception {
		int concurrentAttempts = 15;
		Event event = savePublishedEvent(50);
		UUID studentId = saveStudent().getId();

		ExecutorService pool = Executors.newFixedThreadPool(concurrentAttempts);
		CountDownLatch start = new CountDownLatch(1);
		AtomicInteger succeeded = new AtomicInteger();
		AtomicInteger alreadyRegistered = new AtomicInteger();
		ConcurrentHashMap<String, Integer> unexpected = new ConcurrentHashMap<>();
		try {
			for (int i = 0; i < concurrentAttempts; i++) {
				pool.submit(
						() -> {
							try {
								start.await();
								registrationService.register(event.getId(), studentId);
								succeeded.incrementAndGet();
							} catch (AppException ex) {
								if ("ALREADY_REGISTERED".equals(ex.getCode())) {
									alreadyRegistered.incrementAndGet();
								} else {
									unexpected.merge(ex.getCode(), 1, Integer::sum);
								}
							} catch (Exception ex) {
								unexpected.merge(ex.getClass().getSimpleName(), 1, Integer::sum);
							}
							return null;
						});
			}
			start.countDown();
		} finally {
			pool.shutdown();
			assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).isTrue();
		}

		assertThat(unexpected).isEmpty();
		assertThat(succeeded.get()).isEqualTo(1);
		assertThat(alreadyRegistered.get()).isEqualTo(concurrentAttempts - 1);
		assertThat(registrationRepository.count()).isEqualTo(1);
		assertThat(registrationRepository.countByEventIdAndStatus(event.getId(), RegistrationStatus.CONFIRMED))
				.isEqualTo(1);
	}

	/** Garante proteção contra rajadas (double-click/spam) com 429 RATE_LIMIT_EXCEEDED na inscrição. */
	@Test
	void shouldEnforceRateLimitOnEventRegistrationEndpoint() throws Exception {
		Event event = savePublishedEvent(10);
		String token = tokenFor(saveStudent());
		String rateLimitedIp = "198.51.100.250";

		mockMvc
				.perform(
						post("/api/v1/events/" + event.getId() + "/registrations")
								.with(remoteIp(rateLimitedIp))
								.header("Authorization", "Bearer " + token))
				.andExpect(status().isCreated());

		for (int i = 1; i < 20; i++) {
			mockMvc
					.perform(
							post("/api/v1/events/" + event.getId() + "/registrations")
									.with(remoteIp(rateLimitedIp))
									.header("Authorization", "Bearer " + token))
					.andExpect(status().isConflict())
					.andExpect(jsonPath("$.error.code").value("ALREADY_REGISTERED"));
		}

		MvcResult rateLimited =
				mockMvc
						.perform(
								post("/api/v1/events/" + event.getId() + "/registrations")
										.with(remoteIp(rateLimitedIp))
										.header("Authorization", "Bearer " + token))
						.andExpect(status().isTooManyRequests())
						.andExpect(header().exists("Retry-After"))
						.andExpect(jsonPath("$.error.code").value("RATE_LIMIT_EXCEEDED"))
						.andReturn();

		long retryAfter = Long.parseLong(rateLimited.getResponse().getHeader("Retry-After"));
		assertThat(retryAfter).isBetween(1L, 60L);
		assertThat(registrationRepository.count()).isEqualTo(1);
	}

	/** Evento sem capacidade definida (NULL) aceita inscrições sem limite. */
	@Test
	void shouldAllowRegistrationWhenCapacityIsUnlimited() throws Exception {
		Event event = savePublishedEvent(null);
		register(event.getId(), tokenFor(saveStudent())).andExpect(status().isCreated());
		register(event.getId(), tokenFor(saveStudent())).andExpect(status().isCreated());
	}

	/** Evento em rascunho é tratado como inexistente (404), sem revelar sua existência. */
	@Test
	void shouldReturnNotFoundForDraftEvent() throws Exception {
		Event draft = eventRepository.saveAndFlush(newEvent(10));

		register(draft.getId(), tokenFor(saveStudent()))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error.code").value("EVENT_NOT_FOUND"));
	}

	/** Evento inexistente retorna 404. */
	@Test
	void shouldReturnNotFoundForUnknownEvent() throws Exception {
		register(UUID.randomUUID(), tokenFor(saveStudent()))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error.code").value("EVENT_NOT_FOUND"));
	}

	/** Id de rota que não é UUID retorna 400 em vez de erro interno. */
	@Test
	void shouldReturnBadRequestForMalformedEventId() throws Exception {
		mockMvc
				.perform(
						post("/api/v1/events/nao-e-uuid/registrations")
								.with(remoteIp(testClientIp))
								.header("Authorization", "Bearer " + tokenFor(saveStudent())))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_PARAMETER"));
	}

	/** Inscrição após o prazo de registration_closes_at é recusada com 422. */
	@Test
	void shouldRejectRegistrationAfterDeadline() throws Exception {
		Instant now = Instant.now();
		Event event =
				new Event(
						organizer,
						"Hackathon",
						"Descrição.",
						EventCategory.HACKATHON,
						EventModality.PRESENCIAL,
						"Porto Alegre",
						"RS",
						null,
						null,
						now.plus(5, ChronoUnit.DAYS),
						now.plus(6, ChronoUnit.DAYS),
						now.minus(1, ChronoUnit.HOURS),
						10);
		event.publish();
		event = eventRepository.saveAndFlush(event);

		register(event.getId(), tokenFor(saveStudent()))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.error.code").value("EVENT_REGISTRATION_CLOSED"));
	}

	/** Apenas estudantes podem se inscrever (RBAC): parceiro recebe 403. */
	@Test
	void shouldRejectRegistrationWhenCallerIsPartner() throws Exception {
		Event event = savePublishedEvent(10);

		register(event.getId(), tokenFor(organizer))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
	}

	/** Sem token, a inscrição é rejeitada com 401. */
	@Test
	void shouldRejectRegistrationWithoutToken() throws Exception {
		Event event = savePublishedEvent(10);

		mockMvc
				.perform(
						post("/api/v1/events/" + event.getId() + "/registrations")
								.with(remoteIp(testClientIp)))
				.andExpect(status().isUnauthorized());
	}

	/** Estudante cancela a própria inscrição (204) e a vaga é liberada para outro estudante. */
	@Test
	void shouldCancelOwnRegistrationAndFreeTheSpot() throws Exception {
		Event event = savePublishedEvent(1);
		String token = tokenFor(saveStudent());
		UUID registrationId = registerAndGetId(event.getId(), token);

		cancel(event.getId(), registrationId, token).andExpect(status().isNoContent());

		var saved = registrationRepository.findById(registrationId).orElseThrow();
		assertThat(saved.getStatus()).isEqualTo(RegistrationStatus.CANCELLED);
		assertThat(saved.getCancelledAt()).isNotNull();
		register(event.getId(), tokenFor(saveStudent())).andExpect(status().isCreated());
	}

	/** Após cancelar, o mesmo estudante pode se inscrever de novo, reaproveitando a mesma linha. */
	@Test
	void shouldAllowReRegistrationAfterCancellation() throws Exception {
		Event event = savePublishedEvent(10);
		String token = tokenFor(saveStudent());
		UUID registrationId = registerAndGetId(event.getId(), token);

		cancel(event.getId(), registrationId, token).andExpect(status().isNoContent());
		register(event.getId(), token)
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(registrationId.toString()))
				.andExpect(jsonPath("$.status").value("confirmed"));
		assertThat(registrationRepository.count()).isEqualTo(1);
	}

	/** Regressão BOLA/IDOR: estudante não cancela inscrição alheia; recebe 404 e nada muda. */
	@Test
	void shouldNotAllowStudentToCancelAnotherStudentsRegistration() throws Exception {
		Event event = savePublishedEvent(10);
		UUID registrationId = registerAndGetId(event.getId(), tokenFor(saveStudent()));

		cancel(event.getId(), registrationId, tokenFor(saveStudent()))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error.code").value("REGISTRATION_NOT_FOUND"));
		assertThat(registrationRepository.findById(registrationId).orElseThrow().getStatus())
				.isEqualTo(RegistrationStatus.CONFIRMED);
	}

	/** Regressão BOLA/IDOR: parceiro que não organiza o evento não cancela inscrições dele. */
	@Test
	void shouldNotAllowOtherPartnerToCancelRegistration() throws Exception {
		Event event = savePublishedEvent(10);
		UUID registrationId = registerAndGetId(event.getId(), tokenFor(saveStudent()));
		User otherPartner = saveUser("org-" + UUID.randomUUID() + "@chama.org", UserRole.PARTNER);

		cancel(event.getId(), registrationId, tokenFor(otherPartner))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error.code").value("REGISTRATION_NOT_FOUND"));
	}

	/** Regressão IDOR: inscrição de um evento não pode ser cancelada pela rota de outro evento. */
	@Test
	void shouldNotCancelRegistrationThroughAnotherEventRoute() throws Exception {
		Event event = savePublishedEvent(10);
		Event otherEvent = savePublishedEvent(10);
		String token = tokenFor(saveStudent());
		UUID registrationId = registerAndGetId(event.getId(), token);

		cancel(otherEvent.getId(), registrationId, token)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error.code").value("REGISTRATION_NOT_FOUND"));
	}

	/** Organizador do evento e ADMIN podem cancelar inscrições de terceiros. */
	@Test
	void shouldAllowOrganizerAndAdminToCancelRegistration() throws Exception {
		Event event = savePublishedEvent(10);
		UUID first = registerAndGetId(event.getId(), tokenFor(saveStudent()));
		UUID second = registerAndGetId(event.getId(), tokenFor(saveStudent()));
		User admin = saveUser("admin-" + UUID.randomUUID() + "@chama.org", UserRole.ADMIN);

		cancel(event.getId(), first, tokenFor(organizer)).andExpect(status().isNoContent());
		cancel(event.getId(), second, tokenFor(admin)).andExpect(status().isNoContent());
	}

	/** Cancelar duas vezes retorna 409 REGISTRATION_ALREADY_CANCELLED. */
	@Test
	void shouldRejectCancellingTwice() throws Exception {
		Event event = savePublishedEvent(10);
		String token = tokenFor(saveStudent());
		UUID registrationId = registerAndGetId(event.getId(), token);

		cancel(event.getId(), registrationId, token).andExpect(status().isNoContent());
		cancel(event.getId(), registrationId, token)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error.code").value("REGISTRATION_ALREADY_CANCELLED"));
	}

	/** Sem token, o cancelamento é rejeitado com 401. */
	@Test
	void shouldRejectCancellationWithoutToken() throws Exception {
		Event event = savePublishedEvent(10);
		UUID registrationId = registerAndGetId(event.getId(), tokenFor(saveStudent()));

		mockMvc
				.perform(delete("/api/v1/events/" + event.getId() + "/registrations/" + registrationId))
				.andExpect(status().isUnauthorized());
	}

	private UUID registerAndGetId(UUID eventId, String token) throws Exception {
		String body = register(eventId, token).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return UUID.fromString(JsonPath.read(body, "$.id"));
	}

	private ResultActions cancel(UUID eventId, UUID registrationId, String token) throws Exception {
		return mockMvc.perform(
				delete("/api/v1/events/" + eventId + "/registrations/" + registrationId)
						.header("Authorization", "Bearer " + token));
	}

	private ResultActions register(UUID eventId, String token) throws Exception {
		return mockMvc.perform(
				post("/api/v1/events/" + eventId + "/registrations")
						.with(remoteIp(testClientIp))
						.header("Authorization", "Bearer " + token));
	}

	private RequestPostProcessor remoteIp(String ip) {
		return request -> {
			request.setRemoteAddr(ip);
			return request;
		};
	}

	private Event savePublishedEvent(Integer capacity) {
		Event event = newEvent(capacity);
		event.publish();
		return eventRepository.saveAndFlush(event);
	}

	private Event newEvent(Integer capacity) {
		Instant startsAt = Instant.now().plus(7, ChronoUnit.DAYS);
		return new Event(
				organizer,
				"Workshop de Programação",
				"Workshop gratuito para jovens.",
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
	}

	private User saveStudent() {
		return saveUser("aluno-" + UUID.randomUUID() + "@chama.org", UserRole.STUDENT);
	}

	private User saveUser(String email, UserRole role) {
		return userRepository.saveAndFlush(new User(email, "hash", role, "2026-11", Instant.now()));
	}

	private String tokenFor(User user) {
		return jwtTokenService.generateAccessToken(user, Instant.now());
	}
}
