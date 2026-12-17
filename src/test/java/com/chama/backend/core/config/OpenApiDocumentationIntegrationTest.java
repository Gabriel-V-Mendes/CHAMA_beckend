package com.chama.backend.core.config;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Valida a exposição da especificação OpenAPI 3 / Swagger UI (incluindo proxy HTTPS via
 * server.forward-headers-strategy=framework) e a união global de CORS entre FRONTEND_URL e
 * CORS_ALLOWED_ORIGINS.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(
		properties = {
			"FRONTEND_URL=https://projeto-chama.vercel.app/",
			"CORS_ALLOWED_ORIGINS=http://localhost:5173/, https://projeto-chama.vercel.app"
		})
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

	@Test
	void shouldPermitSwaggerUiAndRespectForwardedHttpsHeaders() throws Exception {
		mockMvc
				.perform(get("/swagger-ui.html"))
				.andExpect(status().is3xxRedirection())
				.andExpect(header().string("Location", startsWith("/swagger-ui/index.html")));

		mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());

		mockMvc.perform(get("/v3/api-docs/swagger-config")).andExpect(status().isOk());

		mockMvc
				.perform(
						get("/v3/api-docs")
								.header("X-Forwarded-Proto", "https")
								.header("X-Forwarded-Host", "projeto-chama.up.railway.app"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.servers[0].url").value("https://projeto-chama.up.railway.app"));
	}

	@Test
	void shouldAllowMultipleCorsOriginsFromFrontendUrlAndRejectUnknownOrigin() throws Exception {
		mockMvc
				.perform(
						options("/api/v1/events")
								.header("Origin", "http://localhost:5173")
								.header("Access-Control-Request-Method", "GET"))
				.andExpect(status().isOk())
				.andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));

		for (String method : List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")) {
			mockMvc
					.perform(
							options("/api/v1/events")
									.header("Origin", "https://projeto-chama.vercel.app")
									.header("Access-Control-Request-Method", method)
									.header("Access-Control-Request-Headers", "Authorization, Content-Type"))
					.andExpect(status().isOk())
					.andExpect(
							header().string("Access-Control-Allow-Origin", "https://projeto-chama.vercel.app"))
					.andExpect(header().string("Access-Control-Allow-Methods", containsString(method)))
					.andExpect(
							header().string("Access-Control-Allow-Headers", containsString("Authorization")))
					.andExpect(
							header().string("Access-Control-Allow-Headers", containsString("Content-Type")));
		}

		mockMvc
				.perform(
						options("/api/v1/events")
								.header("Origin", "https://evil.example.com")
								.header("Access-Control-Request-Method", "GET"))
				.andExpect(status().isForbidden())
				.andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
	}

	@Test
	void shouldRejectWildcardOriginsInCorsConfiguration() {
		AppSecurityProperties wildcardExact =
				new AppSecurityProperties(
						"jwt-secret-test-value-with-at-least-32-chars",
						"enc-secret-test-value-with-at-least-32-chars",
						"pep-secret-test-value-with-at-least-32-chars",
						"chama-backend",
						900,
						604800,
						12,
						List.of("*"),
						List.of(),
						10,
						"");
		AppSecurityProperties wildcardSubdomain =
				new AppSecurityProperties(
						"jwt-secret-test-value-with-at-least-32-chars",
						"enc-secret-test-value-with-at-least-32-chars",
						"pep-secret-test-value-with-at-least-32-chars",
						"chama-backend",
						900,
						604800,
						12,
						List.of("https://*.vercel.app"),
						List.of(),
						10,
						"");
		AppSecurityProperties wildcardAdditional =
				new AppSecurityProperties(
						"jwt-secret-test-value-with-at-least-32-chars",
						"enc-secret-test-value-with-at-least-32-chars",
						"pep-secret-test-value-with-at-least-32-chars",
						"chama-backend",
						900,
						604800,
						12,
						List.of("https://projeto-chama.vercel.app"),
						List.of("http://localhost:5173", "*"),
						10,
						"");
		AppSecurityProperties explicitOrigin =
				new AppSecurityProperties(
						"jwt-secret-test-value-with-at-least-32-chars",
						"enc-secret-test-value-with-at-least-32-chars",
						"pep-secret-test-value-with-at-least-32-chars",
						"chama-backend",
						900,
						604800,
						12,
						List.of("https://projeto-chama.vercel.app/"),
						List.of("http://localhost:5173/", "https://projeto-chama.vercel.app"),
						10,
						"");

		assertFalse(wildcardExact.isCorsExplicitOriginsOnly());
		assertFalse(wildcardSubdomain.isCorsExplicitOriginsOnly());
		assertFalse(wildcardAdditional.isCorsExplicitOriginsOnly());
		assertTrue(explicitOrigin.isCorsExplicitOriginsOnly());
		assertTrue(
				explicitOrigin
						.normalizedCorsAllowedOrigins()
						.equals(List.of("https://projeto-chama.vercel.app", "http://localhost:5173")));
	}
}
