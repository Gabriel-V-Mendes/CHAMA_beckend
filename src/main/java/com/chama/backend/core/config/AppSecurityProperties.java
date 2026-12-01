package com.chama.backend.core.config;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Configurações tipadas e validadas de segurança da aplicação (app.security.*). */
@Validated
@ConfigurationProperties(prefix = "app.security")
public record AppSecurityProperties(
		@NotBlank(message = "JWT_SECRET é obrigatório")
		@Size(min = 32, message = "JWT_SECRET deve ter no mínimo 32 caracteres (256 bits)")
		String jwtSecret,

		@NotBlank
		String jwtIssuer,

		@Positive
		long accessTokenTtlSeconds,

		@Positive
		long refreshTokenTtlSeconds,

		@Min(value = 12, message = "BCRYPT_STRENGTH deve ser >= 12 conforme Spec 04")
		int bcryptStrength,

		@NotEmpty
		List<@NotBlank(message = "Origem CORS não pode ser vazia") String> corsAllowedOrigins,

		@Positive
		int authRateLimitPerMinute) {

	/** Garante que JWT_SECRET tenha ao menos 32 bytes reais após trim (evita chaves preenchidas por espaços). */
	@AssertTrue(message = "JWT_SECRET deve possuir ao menos 32 bytes úteis (256 bits)")
	public boolean isJwtSecretEntropySufficient() {
		return jwtSecret != null
				&& jwtSecret.trim().getBytes(StandardCharsets.UTF_8).length >= 32;
	}

	/** Garante conformidade com Spec 04: CORS nunca deve liberar curinga '*'. */
	@AssertTrue(message = "CORS_ALLOWED_ORIGINS deve listar origens explícitas e nunca usar '*'")
	public boolean isCorsExplicitOriginsOnly() {
		return corsAllowedOrigins != null
				&& corsAllowedOrigins.stream().noneMatch(origin -> origin != null && "*".equals(origin.trim()));
	}
}
