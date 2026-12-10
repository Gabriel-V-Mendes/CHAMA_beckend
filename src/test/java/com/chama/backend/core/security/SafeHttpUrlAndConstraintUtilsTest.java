package com.chama.backend.core.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.chama.backend.core.exception.DatabaseConstraintUtils;
import com.chama.backend.core.validation.SafeHttpUrlValidator;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Testes unitários de regressão para o validador anti-SSRF/XSS {@link SafeHttpUrlValidator} e para
 * a diferenciação de constraints únicas em {@link DatabaseConstraintUtils}.
 */
class SafeHttpUrlAndConstraintUtilsTest {

	private final SafeHttpUrlValidator urlValidator = new SafeHttpUrlValidator();

	/** Garante que domínios públicos iniciados por "fc"/"fd" não sofram falso positivo de ULA IPv6. */
	@Test
	void shouldAllowLegitimatePublicDomainsStartingWithFcOrFd() {
		assertThat(urlValidator.isValid("https://fcbarcelona.com/programa", null)).isTrue();
		assertThat(urlValidator.isValid("https://fdic.gov/education", null)).isTrue();
		assertThat(urlValidator.isValid("https://chama.org.br/eventos", null)).isTrue();
	}

	/** Bloqueia SSRF via IPv4-mapped IPv6, CGNAT, octal/hex, loopback, link-local e credenciais em URL. */
	@Test
	void shouldBlockSsrfBypassVectorsAndUnsafeSchemes() {
		assertThat(urlValidator.isValid("https://[::ffff:127.0.0.1]/admin", null)).isFalse();
		assertThat(urlValidator.isValid("https://[::ffff:169.254.169.254]/latest/meta-data", null))
				.isFalse();
		assertThat(urlValidator.isValid("http://[::1]:8080/health", null)).isFalse();
		assertThat(urlValidator.isValid("http://[fc00::1]/internal", null)).isFalse();
		assertThat(urlValidator.isValid("http://[fe80::1]/internal", null)).isFalse();
		assertThat(urlValidator.isValid("http://100.64.0.1/cgnat", null)).isFalse();
		assertThat(urlValidator.isValid("http://0177.0.0.1/octal", null)).isFalse();
		assertThat(urlValidator.isValid("http://2130706433/decimal", null)).isFalse();
		assertThat(urlValidator.isValid("http://localhost:8080/api", null)).isFalse();
		assertThat(urlValidator.isValid("http://localhost./api", null)).isFalse();
		assertThat(urlValidator.isValid("http://metadata.google.internal./computeMetadata", null))
				.isFalse();
		assertThat(urlValidator.isValid("http://[64:ff9b::169.254.169.254]/latest/meta-data", null))
				.isFalse();
		assertThat(urlValidator.isValid("http://[64:ff9b:1::1]/internal", null)).isFalse();
		assertThat(urlValidator.isValid("http://[2002:7f00:1::1]/loopback-6to4", null)).isFalse();
		assertThat(urlValidator.isValid("http://[2001::1]/teredo", null)).isFalse();
		assertThat(urlValidator.isValid("http://198.18.0.1/benchmark", null)).isFalse();
		assertThat(urlValidator.isValid("javascript:alert(1)", null)).isFalse();
		assertThat(urlValidator.isValid("https://user:pass@exemplo.com", null)).isFalse();
	}

	/** Garante que SQLState 23505 só retorna true para a constraint esperada (evita colisão errada). */
	@Test
	void shouldMatchOnlyExpectedConstraintNameOnSqlState23505() {
		SQLException slugViolation =
				new SQLException(
						"ERROR: duplicate key value violates unique constraint \"uk_partner_companies_slug\"",
						"23505");
		DataIntegrityViolationException ex =
				new DataIntegrityViolationException("could not execute statement", slugViolation);

		assertThat(DatabaseConstraintUtils.isUniqueViolation(ex, "uk_partner_companies_slug"))
				.isTrue();
		assertThat(DatabaseConstraintUtils.isUniqueViolation(ex, "uk_partner_companies_cnpj_hash"))
				.isFalse();
		assertThat(DatabaseConstraintUtils.isUniqueViolation(ex, null)).isTrue();
	}
}
