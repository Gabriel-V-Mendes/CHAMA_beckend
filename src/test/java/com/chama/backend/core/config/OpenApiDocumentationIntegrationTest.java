package com.chama.backend.core.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Valida a geração da especificação OpenAPI 3 com as anotações @Operation (summary e description)
 * quando habilitada no ambiente de desenvolvimento (sugestão de revisão do @akaMaverick, PR #4).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(
		properties = {"springdoc.api-docs.enabled=true", "springdoc.swagger-ui.enabled=true"})
class OpenApiDocumentationIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void shouldExposeOpenApiSpecWithOperationSummaryAndDescriptionWhenEnabled() throws Exception {
		mockMvc
				.perform(get("/v3/api-docs"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.info.title").value("CHAMA Backend API"))
				.andExpect(
						jsonPath("$.paths['/api/v1/contact-messages'].post.summary")
								.value("Enviar mensagem de contato"))
				.andExpect(jsonPath("$.paths['/api/v1/contact-messages'].post.description").isNotEmpty())
				.andExpect(
						jsonPath("$.paths['/api/v1/opportunities'].post.summary")
								.value("Criar oportunidade em rascunho (PARTNER)"))
				.andExpect(
						jsonPath("$.paths['/api/v1/users'].post.summary")
								.value("Criar usuário administrativamente (ADMIN)"))
				.andExpect(
						jsonPath("$.paths['/api/v1/auth/register'].post.summary")
								.value("Cadastrar estudante e iniciar sessão"));
	}
}
