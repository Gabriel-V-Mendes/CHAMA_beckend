package com.chama.backend.core.security;

import com.chama.backend.core.exception.AppException;
import java.util.UUID;
import org.springframework.security.oauth2.jwt.Jwt;

/** Extrai o UUID do subject (sub) do JWT convertendo falhas de formato em 401 INVALID_TOKEN. */
public final class JwtSubjectExtractor {

	private JwtSubjectExtractor() {}

	/** Extrai e valida o UUID do usuário a partir da claim {@code sub}, lançando 401 se ausente ou inválido. */
	public static UUID requireUserId(Jwt jwt) {
		if (jwt == null || jwt.getSubject() == null || jwt.getSubject().isBlank()) {
			throw AppException.unauthorized("INVALID_TOKEN", "Token sem identificador de usuário válido.");
		}
		try {
			return UUID.fromString(jwt.getSubject());
		} catch (IllegalArgumentException ex) {
			throw AppException.unauthorized("INVALID_TOKEN", "Token com identificador de usuário inválido.");
		}
	}
}
