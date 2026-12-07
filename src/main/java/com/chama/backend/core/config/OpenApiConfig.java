package com.chama.backend.core.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuração da especificação OpenAPI 3 / Swagger UI (habilitada apenas em desenvolvimento).
 *
 * <p>Adicionada a partir da sugestão de revisão do @akaMaverick (PR #4): "Tava pensando man, tu
 * podes usar o @Operation aqui para exemplificar o uso dessas API's, dai da pra colocar summary e
 * description".
 */
@Configuration
public class OpenApiConfig {

	public static final String BEARER_AUTH_SCHEME = "bearerAuth";

	/** Metadados da API CHAMA e esquema de autenticação Bearer JWT para o Swagger UI. */
	@Bean
	public OpenAPI chamaOpenApi() {
		return new OpenAPI()
				.info(
						new Info()
								.title("CHAMA Backend API")
								.version("v1")
								.description(
										"API REST do projeto CHAMA — autenticação JWT, eventos, quizzes, contato, "
												+ "conteúdo institucional, empresas parceiras e oportunidades com "
												+ "hardening OWASP e conformidade LGPD.")
								.contact(new Contact().name("Equipe CHAMA")))
				.components(
						new Components()
								.addSecuritySchemes(
										BEARER_AUTH_SCHEME,
										new SecurityScheme()
												.name(BEARER_AUTH_SCHEME)
												.type(SecurityScheme.Type.HTTP)
												.scheme("bearer")
												.bearerFormat("JWT")
												.description("Token JWT de acesso emitido por /api/v1/auth/login ou /register.")));
	}
}
