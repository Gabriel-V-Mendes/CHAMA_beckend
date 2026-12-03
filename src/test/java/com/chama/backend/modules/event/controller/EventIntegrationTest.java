package com.chama.backend.modules.event.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.chama.backend.core.security.JwtTokenService;
import com.chama.backend.modules.event.repository.EventRegistrationRepository;
import com.chama.backend.modules.event.repository.EventRepository;
import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.model.UserRole;
import com.chama.backend.modules.user.repository.UserRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Testes de integração end-to-end da criação de eventos e validações de segurança (Spec 06). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EventIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private EventRepository eventRepository;

	@Autowired
	private EventRegistrationRepository eventRegistrationRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private JwtTokenService jwtTokenService;

	@BeforeEach
	@AfterEach
	void cleanDatabase() {
		eventRegistrationRepository.deleteAll();
		eventRepository.deleteAll();
		userRepository.deleteAll();
	}

	/** Organizador PARTNER consegue criar evento presencial válido com cidade normalizada e status DRAFT. */
	@Test
	void shouldCreatePresencialEventWhenCallerIsPartner() throws Exception {
		String token = accessTokenFor(UserRole.PARTNER);
		Instant startsAt = futureStart();
		Instant endsAt = startsAt.plus(2, ChronoUnit.HOURS);

		String body =
				"""
				{
				  "title": "Workshop de Introdução à Programação",
				  "description": "Workshop gratuito para jovens de Porto Alegre.",
				  "category": "workshop",
				  "modality": "presencial",
				  "city": "porto alegre",
				  "state_uf": "rs",
				  "address": "Rua Exemplo, 123",
				  "starts_at": "%s",
				  "ends_at": "%s",
				  "capacity": 50
				}
				""".formatted(startsAt, endsAt);

		mockMvc
				.perform(
						post("/api/v1/events")
								.header("Authorization", "Bearer " + token)
								.contentType(MediaType.APPLICATION_JSON)
								.content(body))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.title").value("Workshop de Introdução à Programação"))
				.andExpect(jsonPath("$.city").value("Porto Alegre"))
				.andExpect(jsonPath("$.state_uf").value("RS"))
				.andExpect(jsonPath("$.status").value("draft"))
				.andExpect(jsonPath("$.id").isNotEmpty());
	}

	/** Organizador ADMIN também pode criar eventos. */
	@Test
	void shouldCreateEventWhenCallerIsAdmin() throws Exception {
		String token = accessTokenFor(UserRole.ADMIN);
		Instant startsAt = futureStart();
		Instant endsAt = startsAt.plus(1, ChronoUnit.HOURS);

		String body =
				"""
				{
				  "title": "Live de Carreiras Tech",
				  "description": "Bate-papo online sobre vagas em tecnologia.",
				  "category": "palestra",
				  "modality": "online",
				  "online_url": "https://meet.example.org/chama-live",
				  "starts_at": "%s",
				  "ends_at": "%s"
				}
				""".formatted(startsAt, endsAt);

		mockMvc
				.perform(
						post("/api/v1/events")
								.header("Authorization", "Bearer " + token)
								.contentType(MediaType.APPLICATION_JSON)
								.content(body))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.city").doesNotExist())
				.andExpect(jsonPath("$.online_url").value("https://meet.example.org/chama-live"));
	}

	/** Estudante autenticado não pode criar eventos (RBAC restrito a PARTNER/ADMIN). */
	@Test
	void shouldRejectEventCreationWhenCallerIsStudent() throws Exception {
		String token = accessTokenFor(UserRole.STUDENT);

		mockMvc
				.perform(
						post("/api/v1/events")
								.header("Authorization", "Bearer " + token)
								.contentType(MediaType.APPLICATION_JSON)
								.content(minimalPresencialEventBody()))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
	}

	/** Requisição sem token é rejeitada com 401. */
	@Test
	void shouldRejectEventCreationWithoutToken() throws Exception {
		mockMvc
				.perform(
						post("/api/v1/events")
								.contentType(MediaType.APPLICATION_JSON)
								.content(minimalPresencialEventBody()))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
	}

	/** Evento presencial sem cidade/UF é rejeitado com 422 e código de negócio específico. */
	@Test
	void shouldReturnUnprocessableWhenPresencialEventHasNoLocation() throws Exception {
		String token = accessTokenFor(UserRole.PARTNER);
		Instant startsAt = futureStart();
		Instant endsAt = startsAt.plus(2, ChronoUnit.HOURS);
		String body =
				"""
				{
				  "title": "Workshop sem local",
				  "description": "Descrição qualquer.",
				  "category": "workshop",
				  "modality": "presencial",
				  "starts_at": "%s",
				  "ends_at": "%s"
				}
				""".formatted(startsAt, endsAt);

		mockMvc
				.perform(
						post("/api/v1/events")
								.header("Authorization", "Bearer " + token)
								.contentType(MediaType.APPLICATION_JSON)
								.content(body))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.error.code").value("EVENT_LOCATION_REQUIRED"));
	}

	/** Título em branco é rejeitado pela validação de borda (Bean Validation) com 422. */
	@Test
	void shouldReturnValidationErrorForBlankTitle() throws Exception {
		String token = accessTokenFor(UserRole.PARTNER);
		Instant startsAt = futureStart();
		Instant endsAt = startsAt.plus(2, ChronoUnit.HOURS);
		String body =
				"""
				{
				  "title": "",
				  "description": "Descrição qualquer.",
				  "category": "workshop",
				  "modality": "presencial",
				  "city": "Porto Alegre",
				  "state_uf": "RS",
				  "starts_at": "%s",
				  "ends_at": "%s"
				}
				""".formatted(startsAt, endsAt);

		mockMvc
				.perform(
						post("/api/v1/events")
								.header("Authorization", "Bearer " + token)
								.contentType(MediaType.APPLICATION_JSON)
								.content(body))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
	}

	/** Bloqueia esquemas perigosos (javascript:) e alvos SSRF (localhost / metadata IP) em online_url. */
	@Test
	void shouldRejectUnsafeOnlineUrlsForXssAndSsrfProtection() throws Exception {
		String token = accessTokenFor(UserRole.PARTNER);
		Instant startsAt = futureStart();
		Instant endsAt = startsAt.plus(1, ChronoUnit.HOURS);

		for (String badUrl :
				new String[] {
					"javascript:alert(1)",
					"http://localhost:8080/internal",
					"http://169.254.169.254/latest/meta-data/",
					"file:///etc/passwd"
				}) {
			String body =
					"""
					{
					  "title": "Live maliciosa",
					  "description": "Tentativa de XSS/SSRF.",
					  "category": "palestra",
					  "modality": "online",
					  "online_url": "%s",
					  "starts_at": "%s",
					  "ends_at": "%s"
					}
					""".formatted(badUrl, startsAt, endsAt);

			mockMvc
					.perform(
							post("/api/v1/events")
									.header("Authorization", "Bearer " + token)
									.contentType(MediaType.APPLICATION_JSON)
									.content(body))
					.andExpect(status().isUnprocessableContent())
					.andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
		}
	}

	/** Bloqueia UF brasileira inexistente (ex.: XX) na validação de borda. */
	@Test
	void shouldRejectInvalidBrazilianStateUf() throws Exception {
		String token = accessTokenFor(UserRole.PARTNER);
		Instant startsAt = futureStart();
		Instant endsAt = startsAt.plus(2, ChronoUnit.HOURS);
		String body =
				"""
				{
				  "title": "Workshop UF inválida",
				  "description": "Descrição.",
				  "category": "workshop",
				  "modality": "presencial",
				  "city": "Porto Alegre",
				  "state_uf": "XX",
				  "starts_at": "%s",
				  "ends_at": "%s"
				}
				""".formatted(startsAt, endsAt);

		mockMvc
				.perform(
						post("/api/v1/events")
								.header("Authorization", "Bearer " + token)
								.contentType(MediaType.APPLICATION_JSON)
								.content(body))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
	}

	/** Bloqueia registration_closes_at posterior ao início do evento (422 EVENT_INVALID_DATE_RANGE). */
	@Test
	void shouldRejectRegistrationClosesAtAfterEventStart() throws Exception {
		String token = accessTokenFor(UserRole.PARTNER);
		Instant startsAt = futureStart();
		Instant endsAt = startsAt.plus(2, ChronoUnit.HOURS);
		Instant invalidClosesAt = startsAt.plus(1, ChronoUnit.HOURS);
		String body =
				"""
				{
				  "title": "Workshop prazo inválido",
				  "description": "Descrição.",
				  "category": "workshop",
				  "modality": "presencial",
				  "city": "Porto Alegre",
				  "state_uf": "RS",
				  "starts_at": "%s",
				  "ends_at": "%s",
				  "registration_closes_at": "%s"
				}
				""".formatted(startsAt, endsAt, invalidClosesAt);

		mockMvc
				.perform(
						post("/api/v1/events")
								.header("Authorization", "Bearer " + token)
								.contentType(MediaType.APPLICATION_JSON)
								.content(body))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.error.code").value("EVENT_INVALID_DATE_RANGE"));
	}

	/** Campo desconhecido no payload é bloqueado como Mass Assignment (400). */
	@Test
	void shouldRejectMassAssignmentWhenUnknownStatusFieldIsSent() throws Exception {
		String token = accessTokenFor(UserRole.PARTNER);
		Instant startsAt = futureStart();
		Instant endsAt = startsAt.plus(2, ChronoUnit.HOURS);
		String body =
				"""
				{
				  "title": "Workshop",
				  "description": "Descrição qualquer.",
				  "category": "workshop",
				  "modality": "presencial",
				  "city": "Porto Alegre",
				  "state_uf": "RS",
				  "starts_at": "%s",
				  "ends_at": "%s",
				  "status": "published"
				}
				""".formatted(startsAt, endsAt);

		mockMvc
				.perform(
						post("/api/v1/events")
								.header("Authorization", "Bearer " + token)
								.contentType(MediaType.APPLICATION_JSON)
								.content(body))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"));
	}

	private Instant futureStart() {
		return Instant.now().plus(30, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
	}

	private String minimalPresencialEventBody() {
		Instant startsAt = futureStart();
		Instant endsAt = startsAt.plus(2, ChronoUnit.HOURS);
		return """
				{
				  "title": "Workshop de Introdução à Programação",
				  "description": "Workshop gratuito para jovens de Porto Alegre.",
				  "category": "workshop",
				  "modality": "presencial",
				  "city": "Porto Alegre",
				  "state_uf": "RS",
				  "starts_at": "%s",
				  "ends_at": "%s"
				}
				""".formatted(startsAt, endsAt);
	}

	private String accessTokenFor(UserRole role) {
		User user =
				new User(
						role.getValue() + "@chama.org", "hash", role, "2026-11", Instant.now());
		user = userRepository.saveAndFlush(user);
		return jwtTokenService.generateAccessToken(user, Instant.now());
	}
}
