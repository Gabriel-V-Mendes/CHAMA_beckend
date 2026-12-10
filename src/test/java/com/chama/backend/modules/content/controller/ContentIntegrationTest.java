package com.chama.backend.modules.content.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.chama.backend.core.security.JwtTokenService;
import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.model.UserRole;
import com.chama.backend.modules.user.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Testes de integração do conteúdo institucional (/, /apoio, /faq e /privacidade). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ContentIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private JwtTokenService jwtTokenService;

	@AfterEach
	void cleanUsers() {
		userRepository.deleteAll();
	}

	/** Endpoints públicos retornam todo o conteúdo institucional carregado na migração V7. */
	@Test
	void shouldServePublicInstitutionalContentForAllPages() throws Exception {
		mockMvc
				.perform(get("/api/v1/impact-metrics"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.highlights.length()").value(3));

		mockMvc
				.perform(get("/api/v1/stories"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(3));

		mockMvc
				.perform(get("/api/v1/partners"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(3));

		mockMvc
				.perform(get("/api/v1/support-resources"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(3));

		mockMvc
				.perform(get("/api/v1/faqs").param("category", "participacao"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(3));

		mockMvc
				.perform(get("/api/v1/legal-documents/current"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value("2026-11"))
				.andExpect(jsonPath("$.sections.length()").value(4));
	}

	/** Gestão de conteúdo institucional (POST/DELETE) é restrita a ADMIN e valida URLs seguras. */
	@Test
	void shouldRestrictContentManagementToAdminAndValidateUrls() throws Exception {
		String studentToken = tokenFor(UserRole.STUDENT);
		String adminToken = tokenFor(UserRole.ADMIN);

		String faqBody =
				"""
				{
				  "question": "Qual o horário dos encontros?",
				  "answer": "Geralmente aos sábados pela manhã ou tarde.",
				  "category": "logistica",
				  "display_order": 99
				}
				""";

		// Estudante não pode criar FAQ
		mockMvc
				.perform(
						post("/api/v1/faqs")
								.header("Authorization", "Bearer " + studentToken)
								.contentType(MediaType.APPLICATION_JSON)
								.content(faqBody))
				.andExpect(status().isForbidden());

		// Admin cria e remove (soft delete)
		String created =
				mockMvc
						.perform(
								post("/api/v1/faqs")
										.header("Authorization", "Bearer " + adminToken)
										.contentType(MediaType.APPLICATION_JSON)
										.content(faqBody))
						.andExpect(status().isCreated())
						.andExpect(jsonPath("$.category").value("logistica"))
						.andReturn()
						.getResponse()
						.getContentAsString();
		String faqId = JsonPath.read(created, "$.id");

		mockMvc
				.perform(delete("/api/v1/faqs/" + faqId).header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isNoContent());

		// Regressão XSS/SSRF em resource_url de /support-resources
		String badResource =
				"""
				{
				  "title": "Guia inválido",
				  "description": "Tentativa de SSRF.",
				  "resource_url": "http://127.0.0.1:8080/internal"
				}
				""";
		mockMvc
				.perform(
						post("/api/v1/support-resources")
								.header("Authorization", "Bearer " + adminToken)
								.contentType(MediaType.APPLICATION_JSON)
								.content(badResource))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

		// Soft delete de parceiro institucional libera o slug para recriação futura
		String partnerBody =
				"""
				{
				  "slug": "parceiro-recriavel",
				  "name": "Instituto Teste",
				  "logo_url": "https://cdn.example.org/logo.png",
				  "website_url": "https://instituto.example.org",
				  "display_order": 50
				}
				""";
		String createdPartner =
				mockMvc
						.perform(
								post("/api/v1/partners")
										.header("Authorization", "Bearer " + adminToken)
										.contentType(MediaType.APPLICATION_JSON)
										.content(partnerBody))
						.andExpect(status().isCreated())
						.andReturn()
						.getResponse()
						.getContentAsString();
		String partnerId = JsonPath.read(createdPartner, "$.id");

		mockMvc
				.perform(delete("/api/v1/partners/" + partnerId).header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isNoContent());

		String recreatedPartner =
				mockMvc
						.perform(
								post("/api/v1/partners")
										.header("Authorization", "Bearer " + adminToken)
										.contentType(MediaType.APPLICATION_JSON)
										.content(partnerBody))
						.andExpect(status().isCreated())
						.andReturn()
						.getResponse()
						.getContentAsString();
		String recreatedId = JsonPath.read(recreatedPartner, "$.id");
		mockMvc
				.perform(delete("/api/v1/partners/" + recreatedId).header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isNoContent());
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
