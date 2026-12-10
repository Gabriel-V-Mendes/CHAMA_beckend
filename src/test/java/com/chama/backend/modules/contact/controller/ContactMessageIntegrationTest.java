package com.chama.backend.modules.contact.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.chama.backend.core.security.JwtTokenService;
import com.chama.backend.modules.contact.repository.ContactMessageRepository;
import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.model.UserRole;
import com.chama.backend.modules.user.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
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

/** Testes de integração do módulo de contato público e triagem administrativa (/contato). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ContactMessageIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ContactMessageRepository contactMessageRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private JwtTokenService jwtTokenService;

	@BeforeEach
	@AfterEach
	void cleanDatabase() {
		contactMessageRepository.deleteAll();
		userRepository.deleteAll();
	}

	/** Envio público cria mensagem, omite PII na resposta e permite triagem apenas por ADMIN. */
	@Test
	void shouldSubmitContactMessagePubliclyAndRestrictTriageToAdmin() throws Exception {
		String body =
				"""
				{
				  "full_name": "Lucas Mendes",
				  "contact": "(51) 99999-9999",
				  "subject": "escola",
				  "message": "Gostaria de levar um ideathon do CHAMA para nossa escola estadual.",
				  "privacy_accepted": true
				}
				""";

		String created =
				mockMvc
						.perform(
								post("/api/v1/contact-messages")
										.with(req -> {
											req.setRemoteAddr("198.51.100.10");
											return req;
										})
										.contentType(MediaType.APPLICATION_JSON)
										.content(body))
						.andExpect(status().isCreated())
						.andExpect(jsonPath("$.id").isNotEmpty())
						.andExpect(jsonPath("$.subject").value("escola"))
						.andExpect(jsonPath("$.status").value("new"))
						.andExpect(jsonPath("$.full_name").doesNotExist())
						.andExpect(jsonPath("$.contact").doesNotExist())
						.andReturn()
						.getResponse()
						.getContentAsString();
		String messageId = JsonPath.read(created, "$.id");

		// Estudante não acessa mensagens administrativas
		String studentToken = tokenFor(UserRole.STUDENT);
		mockMvc
				.perform(
						get("/api/v1/contact-messages").header("Authorization", "Bearer " + studentToken))
				.andExpect(status().isForbidden());

		// Admin lista e atualiza status
		String adminToken = tokenFor(UserRole.ADMIN);
		mockMvc
				.perform(
						get("/api/v1/contact-messages")
								.param("subject", "escola")
								.header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(1))
				.andExpect(jsonPath("$.items[0].full_name").value("Lucas Mendes"));

		mockMvc
				.perform(
						patch("/api/v1/contact-messages/" + messageId + "/status")
								.header("Authorization", "Bearer " + adminToken)
								.contentType(MediaType.APPLICATION_JSON)
								.content("""
										{ "status": "resolved" }
										"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("resolved"));
	}

	/** Exige aceite explícito da Política de Privacidade (LGPD). */
	@Test
	void shouldRejectContactWithoutPrivacyAcceptance() throws Exception {
		String body =
				"""
				{
				  "full_name": "Lucas Mendes",
				  "contact": "lucas@exemplo.org",
				  "subject": "duvida",
				  "message": "Posso participar sem saber programar?",
				  "privacy_accepted": false
				}
				""";

		mockMvc
				.perform(
						post("/api/v1/contact-messages")
								.with(req -> {
									req.setRemoteAddr("198.51.100.11");
									return req;
								})
								.contentType(MediaType.APPLICATION_JSON)
								.content(body))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

		// Omitir privacy_accepted também deve retornar 422 VALIDATION_ERROR com details[]
		String omitted =
				"""
				{
				  "full_name": "Lucas Mendes",
				  "contact": "lucas@exemplo.org",
				  "subject": "duvida",
				  "message": "Posso participar sem saber programar?"
				}
				""";
		mockMvc
				.perform(
						post("/api/v1/contact-messages")
								.with(req -> {
									req.setRemoteAddr("198.51.100.12");
									return req;
								})
								.contentType(MediaType.APPLICATION_JSON)
								.content(omitted))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.error.details").isArray());
	}

	/** Proteção anti-spam: aplica rate limit por IP em POST /api/v1/contact-messages. */
	@Test
	void shouldEnforceRateLimitOnContactEndpoint() throws Exception {
		String body =
				"""
				{
				  "full_name": "Visitante",
				  "contact": "visitante@exemplo.org",
				  "subject": "duvida",
				  "message": "Mensagem de teste.",
				  "privacy_accepted": true
				}
				""";

		String ip = "203.0.113.77";
		boolean hitLimit = false;
		for (int i = 0; i < 65; i++) {
			int status =
					mockMvc
							.perform(
									post("/api/v1/contact-messages")
											.with(req -> {
												req.setRemoteAddr(ip);
												return req;
											})
											.contentType(MediaType.APPLICATION_JSON)
											.content(body))
							.andReturn()
							.getResponse()
							.getStatus();
			if (status == 429) {
				hitLimit = true;
				break;
			}
		}
		org.assertj.core.api.Assertions.assertThat(hitLimit).isTrue();
	}

	private String tokenFor(UserRole role) {
		User user =
				userRepository.saveAndFlush(
						new User(
								"User " + role.getValue(),
								role.getValue() + "-" + UUID.randomUUID() + "@chama.org",
								"hash",
								"Porto Alegre",
								role,
								"2026-11",
								Instant.now()));
		return jwtTokenService.generateAccessToken(user, Instant.now());
	}
}
