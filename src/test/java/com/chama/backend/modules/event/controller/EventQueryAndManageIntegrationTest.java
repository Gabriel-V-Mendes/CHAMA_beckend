package com.chama.backend.modules.event.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.chama.backend.core.security.JwtTokenService;
import com.chama.backend.modules.event.model.Event;
import com.chama.backend.modules.event.model.EventCategory;
import com.chama.backend.modules.event.model.EventModality;
import com.chama.backend.modules.event.model.EventRegistration;
import com.chama.backend.modules.event.repository.EventRegistrationRepository;
import com.chama.backend.modules.event.repository.EventRepository;
import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.model.UserRole;
import com.chama.backend.modules.user.repository.UserRepository;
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

/** Testes de integração da listagem pública (/eventos), painel (/painel), edição e cancelamento. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EventQueryAndManageIntegrationTest {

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

	private User partnerA;
	private User partnerB;
	private User student;
	private User admin;

	@BeforeEach
	void setUp() {
		cleanDatabase();
		partnerA = saveUser(UserRole.PARTNER);
		partnerB = saveUser(UserRole.PARTNER);
		student = saveUser(UserRole.STUDENT);
		admin = saveUser(UserRole.ADMIN);
	}

	@AfterEach
	void cleanDatabase() {
		registrationRepository.deleteAll();
		eventRepository.deleteAll();
		userRepository.deleteAll();
	}

	/** Listagem pública retorna apenas eventos PUBLISHED, suporta filtros e calcula vagas restantes. */
	@Test
	void shouldListOnlyPublishedEventsWithFiltersAndSpotsAvailable() throws Exception {
		Event publishedIdeathon =
				saveEvent(partnerA, "Ideathon CHAMA", EventCategory.IDEATHON, EventModality.PRESENCIAL, 40, true);
		saveEvent(partnerA, "Hackathon Rascunho", EventCategory.HACKATHON, EventModality.PRESENCIAL, 30, false);
		saveEvent(partnerB, "Live Online", EventCategory.PALESTRA, EventModality.ONLINE, null, true);

		registrationRepository.saveAndFlush(
				new EventRegistration(publishedIdeathon, student, Instant.now()));

		mockMvc
				.perform(get("/api/v1/events").param("category", "ideathon").param("state_uf", "rs"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(1))
				.andExpect(jsonPath("$.items[0].id").value(publishedIdeathon.getId().toString()))
				.andExpect(jsonPath("$.items[0].category").value("ideathon"))
				.andExpect(jsonPath("$.items[0].confirmed_registrations").value(1))
				.andExpect(jsonPath("$.items[0].spots_available").value(39))
				.andExpect(jsonPath("$.items[0].is_registration_open").value(true))
				.andExpect(jsonPath("$.meta.page").value(1))
				.andExpect(jsonPath("$.meta.total_items").value(1));
	}

	/** Regressão BOLA/IDOR: rascunho não é exposto a visitantes nem a outro parceiro (404). */
	@Test
	void shouldHideDraftEventFromPublicAndOtherPartners() throws Exception {
		Event draft =
				saveEvent(partnerA, "Rascunho Secreto", EventCategory.WORKSHOP, EventModality.PRESENCIAL, 20, false);

		mockMvc
				.perform(get("/api/v1/events/" + draft.getId()))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error.code").value("EVENT_NOT_FOUND"));

		mockMvc
				.perform(
						get("/api/v1/events/" + draft.getId())
								.header("Authorization", "Bearer " + tokenFor(partnerB)))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error.code").value("EVENT_NOT_FOUND"));

		mockMvc
				.perform(
						get("/api/v1/events/" + draft.getId())
								.header("Authorization", "Bearer " + tokenFor(partnerA)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("draft"));
	}

	/** /events/managed isola eventos por organizador para PARTNER e exibe todos para ADMIN. */
	@Test
	void shouldIsolateManagedEventsByRole() throws Exception {
		saveEvent(partnerA, "Evento Parceiro A", EventCategory.HACKATHON, EventModality.PRESENCIAL, 20, false);
		saveEvent(partnerB, "Evento Parceiro B", EventCategory.PALESTRA, EventModality.ONLINE, null, true);

		mockMvc.perform(get("/api/v1/events/managed")).andExpect(status().isUnauthorized());

		mockMvc
				.perform(
						get("/api/v1/events/managed")
								.header("Authorization", "Bearer " + tokenFor(student)))
				.andExpect(status().isForbidden());

		mockMvc
				.perform(
						get("/api/v1/events/managed")
								.header("Authorization", "Bearer " + tokenFor(partnerA)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(1))
				.andExpect(jsonPath("$.items[0].title").value("Evento Parceiro A"));

		mockMvc
				.perform(
						get("/api/v1/events/managed")
								.header("Authorization", "Bearer " + tokenFor(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(2));
	}

	/** Organizador consegue editar rascunho e cancelar evento, mas não editar evento publicado. */
	@Test
	void shouldUpdateDraftAndCancelEventWithStateGuards() throws Exception {
		Event draft =
				saveEvent(partnerA, "Rascunho Inicial", EventCategory.WORKSHOP, EventModality.PRESENCIAL, 25, false);
		Instant startsAt = Instant.now().plus(20, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
		Instant endsAt = startsAt.plus(3, ChronoUnit.HOURS);

		String updateBody =
				"""
				{
				  "title": "Ideathon Atualizado",
				  "description": "Descrição revisada.",
				  "category": "ideathon",
				  "modality": "presencial",
				  "city": "porto alegre",
				  "state_uf": "rs",
				  "cover_image_url": "https://cdn.example.org/chama-cover.png",
				  "starts_at": "%s",
				  "ends_at": "%s",
				  "capacity": 45
				}
				""".formatted(startsAt, endsAt);

		mockMvc
				.perform(
						patch("/api/v1/events/" + draft.getId())
								.header("Authorization", "Bearer " + tokenFor(partnerA))
								.contentType(MediaType.APPLICATION_JSON)
								.content(updateBody))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.title").value("Ideathon Atualizado"))
				.andExpect(jsonPath("$.category").value("ideathon"))
				.andExpect(jsonPath("$.city").value("Porto Alegre"));

		mockMvc
				.perform(
						post("/api/v1/events/" + draft.getId() + "/cancel")
								.header("Authorization", "Bearer " + tokenFor(partnerA)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("cancelled"));

		// Não permite editar após cancelamento/publicação
		mockMvc
				.perform(
						patch("/api/v1/events/" + draft.getId())
								.header("Authorization", "Bearer " + tokenFor(partnerA))
								.contentType(MediaType.APPLICATION_JSON)
								.content(updateBody))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.error.code").value("EVENT_NOT_EDITABLE"));
	}

	private Event saveEvent(
			User organizer,
			String title,
			EventCategory category,
			EventModality modality,
			Integer capacity,
			boolean publish) {
		Instant startsAt = Instant.now().plus(15, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
		Event event =
				new Event(
						organizer,
						title,
						"Descrição do evento CHAMA.",
						category,
						modality,
						modality == EventModality.ONLINE ? null : "Porto Alegre",
						modality == EventModality.ONLINE ? null : "RS",
						null,
						modality == EventModality.PRESENCIAL ? null : "https://meet.example.org/chama",
						startsAt,
						startsAt.plus(2, ChronoUnit.HOURS),
						null,
						capacity);
		if (publish) {
			event.publish();
		}
		return eventRepository.saveAndFlush(event);
	}

	private User saveUser(UserRole role) {
		return userRepository.saveAndFlush(
				new User(
						"Nome " + role.getValue(),
						role.getValue() + "-" + UUID.randomUUID() + "@chama.org",
						"hash",
						"Porto Alegre",
						role,
						"2026-11",
						Instant.now()));
	}

	private String tokenFor(User user) {
		return jwtTokenService.generateAccessToken(user, Instant.now());
	}
}
