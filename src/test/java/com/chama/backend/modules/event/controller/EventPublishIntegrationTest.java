package com.chama.backend.modules.event.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.chama.backend.core.security.JwtTokenService;
import com.chama.backend.modules.event.model.Event;
import com.chama.backend.modules.event.model.EventCategory;
import com.chama.backend.modules.event.model.EventModality;
import com.chama.backend.modules.event.repository.EventRegistrationRepository;
import com.chama.backend.modules.event.repository.EventRepository;
import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.model.UserRole;
import com.chama.backend.modules.user.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Testes end-to-end da publicação de eventos (DRAFT -> PUBLISHED) e da proteção BOLA/IDOR. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EventPublishIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private EventRepository eventRepository;

	@Autowired
	private EventRegistrationRepository registrationRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private JwtTokenService jwtTokenService;

	private User owner;

	@BeforeEach
	void setUp() {
		cleanDatabase();
		owner = saveUser(UserRole.PARTNER);
	}

	@AfterEach
	void cleanDatabase() {
		registrationRepository.deleteAll();
		eventRepository.deleteAll();
		userRepository.deleteAll();
	}

	/** Fluxo completo pela API: parceiro cria, publica e um estudante consegue se inscrever. */
	@Test
	void shouldCreatePublishAndAllowStudentRegistration() throws Exception {
		String ownerToken = tokenFor(owner);
		Instant startsAt = Instant.now().plus(30, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
		Instant endsAt = startsAt.plus(2, ChronoUnit.HOURS);
		String body =
				"""
				{
				  "title": "Workshop de Programação",
				  "description": "Workshop gratuito para jovens.",
				  "category": "workshop",
				  "modality": "presencial",
				  "city": "Porto Alegre",
				  "state_uf": "RS",
				  "starts_at": "%s",
				  "ends_at": "%s",
				  "capacity": 30
				}
				""".formatted(startsAt, endsAt);
		String created =
				mockMvc
						.perform(
								post("/api/v1/events")
										.header("Authorization", "Bearer " + ownerToken)
										.contentType(MediaType.APPLICATION_JSON)
										.content(body))
						.andExpect(status().isCreated())
						.andReturn()
						.getResponse()
						.getContentAsString();
		String eventId = JsonPath.read(created, "$.id");
		String studentToken = tokenFor(saveUser(UserRole.STUDENT));

		// Antes de publicar, o rascunho é invisível para inscrição.
		mockMvc
				.perform(
						post("/api/v1/events/" + eventId + "/registrations")
								.header("Authorization", "Bearer " + studentToken))
				.andExpect(status().isNotFound());

		publish(UUID.fromString(eventId), ownerToken)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(eventId))
				.andExpect(jsonPath("$.status").value("published"));

		mockMvc
				.perform(
						post("/api/v1/events/" + eventId + "/registrations")
								.header("Authorization", "Bearer " + studentToken))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("confirmed"));
	}

	/** ADMIN pode publicar evento de qualquer organizador. */
	@Test
	void shouldAllowAdminToPublishAnyEvent() throws Exception {
		Event draft = saveDraft(owner, Instant.now().plus(7, ChronoUnit.DAYS));

		publish(draft.getId(), tokenFor(saveUser(UserRole.ADMIN)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("published"));
	}

	/** Regressão BOLA/IDOR: parceiro não publica evento de outro parceiro (404, sem revelar o rascunho). */
	@Test
	void shouldNotAllowPartnerToPublishAnotherPartnersEvent() throws Exception {
		Event draft = saveDraft(owner, Instant.now().plus(7, ChronoUnit.DAYS));

		publish(draft.getId(), tokenFor(saveUser(UserRole.PARTNER)))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error.code").value("EVENT_NOT_FOUND"));
	}

	/** Estudante não pode publicar eventos (RBAC). */
	@Test
	void shouldRejectPublishWhenCallerIsStudent() throws Exception {
		Event draft = saveDraft(owner, Instant.now().plus(7, ChronoUnit.DAYS));

		publish(draft.getId(), tokenFor(saveUser(UserRole.STUDENT)))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
	}

	/** Publicar um evento já publicado é uma transição inválida (422). */
	@Test
	void shouldRejectPublishingAlreadyPublishedEvent() throws Exception {
		Event draft = saveDraft(owner, Instant.now().plus(7, ChronoUnit.DAYS));
		String token = tokenFor(owner);

		publish(draft.getId(), token).andExpect(status().isOk());
		publish(draft.getId(), token)
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.error.code").value("EVENT_INVALID_STATUS_TRANSITION"));
	}

	/** Evento cuja data de início já passou não pode ser publicado (422). */
	@Test
	void shouldRejectPublishingEventThatAlreadyStarted() throws Exception {
		Event draft = saveDraft(owner, Instant.now().minus(1, ChronoUnit.HOURS));

		publish(draft.getId(), tokenFor(owner))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.error.code").value("EVENT_ALREADY_STARTED"));
	}

	/** Evento já encerrado no passado não pode ser cancelado (422 EVENT_ALREADY_COMPLETED). */
	@Test
	void shouldRejectCancellingAlreadyCompletedEvent() throws Exception {
		Event pastEvent = saveDraft(owner, Instant.now().minus(5, ChronoUnit.HOURS));
		pastEvent.publish();
		pastEvent = eventRepository.saveAndFlush(pastEvent);

		mockMvc
				.perform(
						post("/api/v1/events/" + pastEvent.getId() + "/cancel")
								.header("Authorization", "Bearer " + tokenFor(owner)))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.error.code").value("EVENT_ALREADY_COMPLETED"));
	}

	/** Evento inexistente retorna 404. */
	@Test
	void shouldReturnNotFoundWhenPublishingUnknownEvent() throws Exception {
		publish(UUID.randomUUID(), tokenFor(owner))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error.code").value("EVENT_NOT_FOUND"));
	}

	/** Sem token, a publicação é rejeitada com 401. */
	@Test
	void shouldRejectPublishWithoutToken() throws Exception {
		Event draft = saveDraft(owner, Instant.now().plus(7, ChronoUnit.DAYS));

		mockMvc.perform(post("/api/v1/events/" + draft.getId() + "/publish")).andExpect(status().isUnauthorized());
	}

	private ResultActions publish(UUID eventId, String token) throws Exception {
		return mockMvc.perform(
				post("/api/v1/events/" + eventId + "/publish").header("Authorization", "Bearer " + token));
	}

	private Event saveDraft(User organizer, Instant startsAt) {
		return eventRepository.saveAndFlush(
				new Event(
						organizer,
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
						10));
	}

	private User saveUser(UserRole role) {
		return userRepository.saveAndFlush(
				new User(role.getValue() + "-" + UUID.randomUUID() + "@chama.org", "hash", role, "2026-11", Instant.now()));
	}

	private String tokenFor(User user) {
		return jwtTokenService.generateAccessToken(user, Instant.now());
	}
}
