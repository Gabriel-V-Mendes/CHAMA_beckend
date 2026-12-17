package com.chama.backend.core.config;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Configurações tipadas e validadas de segurança da aplicação (app.security.*). */
@Validated
@ConfigurationProperties(prefix = "app.security")
public record AppSecurityProperties(
		@NotBlank(message = "JWT_SECRET é obrigatório")
		@Size(min = 32, message = "JWT_SECRET deve ter no mínimo 32 caracteres (256 bits)")
		String jwtSecret,

		@NotBlank(message = "DATA_ENCRYPTION_KEY é obrigatória")
		@Size(min = 32, message = "DATA_ENCRYPTION_KEY deve ter no mínimo 32 caracteres (256 bits)")
		String dataEncryptionKey,

		@NotBlank(message = "DATA_HASH_PEPPER é obrigatório")
		@Size(min = 32, message = "DATA_HASH_PEPPER deve ter no mínimo 32 caracteres (256 bits)")
		String dataHashPepper,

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

		List<String> corsAdditionalAllowedOrigins,

		@Positive
		int authRateLimitPerMinute,

		String collaboratorBootstrapToken) {

	/** Garante que JWT_SECRET tenha ao menos 32 bytes reais após trim (evita chaves preenchidas por espaços). */
	@AssertTrue(message = "JWT_SECRET deve possuir ao menos 32 bytes úteis (256 bits)")
	public boolean isJwtSecretEntropySufficient() {
		return hasAtLeast32UsefulBytes(jwtSecret);
	}

	/** Garante entropia mínima para a chave de criptografia em repouso (AES-256-GCM). */
	@AssertTrue(message = "DATA_ENCRYPTION_KEY deve possuir ao menos 32 bytes úteis (256 bits)")
	public boolean isDataEncryptionKeyEntropySufficient() {
		return hasAtLeast32UsefulBytes(dataEncryptionKey);
	}

	/** Garante entropia mínima para o pepper de índices cegos (HMAC-SHA256). */
	@AssertTrue(message = "DATA_HASH_PEPPER deve possuir ao menos 32 bytes úteis (256 bits)")
	public boolean isDataHashPepperEntropySufficient() {
		return hasAtLeast32UsefulBytes(dataHashPepper);
	}

	/** Garante separação criptográfica entre chaves de propósito distinto (NIST SP 800-57). */
	@AssertTrue(
			message =
					"JWT_SECRET, DATA_ENCRYPTION_KEY, DATA_HASH_PEPPER e COLLABORATOR_BOOTSTRAP_TOKEN devem ser chaves distintas")
	public boolean areCryptographicKeysDistinct() {
		if (jwtSecret == null || dataEncryptionKey == null || dataHashPepper == null) {
			return false;
		}
		String jwt = jwtSecret.trim();
		String enc = dataEncryptionKey.trim();
		String pep = dataHashPepper.trim();
		if (jwt.equals(enc) || jwt.equals(pep) || enc.equals(pep)) {
			return false;
		}
		if (collaboratorBootstrapToken != null && !collaboratorBootstrapToken.isBlank()) {
			String boot = collaboratorBootstrapToken.trim();
			return !boot.equals(jwt) && !boot.equals(enc) && !boot.equals(pep);
		}
		return true;
	}

	/** Quando configurado, o token de bootstrap de colaboradores deve ter >= 32 bytes úteis. */
	@AssertTrue(
			message =
					"COLLABORATOR_BOOTSTRAP_TOKEN deve ficar vazio (desabilitado) ou ter ao menos 32 bytes úteis")
	public boolean isCollaboratorBootstrapTokenValidWhenPresent() {
		if (collaboratorBootstrapToken == null || collaboratorBootstrapToken.isBlank()) {
			return true;
		}
		return hasAtLeast32UsefulBytes(collaboratorBootstrapToken);
	}

	/** Garante conformidade com Spec 04: CORS nunca deve aceitar curinga '*' (exato ou parcial). */
	@AssertTrue(message = "FRONTEND_URL / CORS_ALLOWED_ORIGINS deve listar origens explícitas e nunca usar '*'")
	public boolean isCorsExplicitOriginsOnly() {
		boolean primaryValid =
				corsAllowedOrigins != null
						&& corsAllowedOrigins.stream().noneMatch(origin -> origin != null && origin.contains("*"));
		boolean additionalValid =
				corsAdditionalAllowedOrigins == null
						|| corsAdditionalAllowedOrigins.stream()
								.noneMatch(origin -> origin != null && origin.contains("*"));
		return primaryValid && additionalValid;
	}

	/**
	 * Une e normaliza as origens CORS de FRONTEND_URL e CORS_ALLOWED_ORIGINS (remove espaços,
	 * entradas vazias, duplicatas e barras finais excedentes, evitando mismatch com o header Origin).
	 */
	public List<String> normalizedCorsAllowedOrigins() {
		return Stream.concat(
						corsAllowedOrigins != null ? corsAllowedOrigins.stream() : Stream.empty(),
						corsAdditionalAllowedOrigins != null
								? corsAdditionalAllowedOrigins.stream()
								: Stream.empty())
				.filter(origin -> origin != null && !origin.isBlank())
				.map(origin -> origin.trim().replaceAll("/+$", ""))
				.filter(origin -> !origin.isBlank())
				.distinct()
				.toList();
	}

	private boolean hasAtLeast32UsefulBytes(String value) {
		return value != null && value.trim().getBytes(StandardCharsets.UTF_8).length >= 32;
	}
}
