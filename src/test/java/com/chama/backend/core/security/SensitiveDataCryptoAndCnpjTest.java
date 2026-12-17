package com.chama.backend.core.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.chama.backend.core.config.AppSecurityProperties;
import com.chama.backend.core.validation.ValidCnpjValidator;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Testes unitários da criptografia AES-256-GCM, blind index HMAC-SHA256 e validador de CNPJ. */
class SensitiveDataCryptoAndCnpjTest {

	private SensitiveDataCryptoService cryptoService;

	@BeforeEach
	void setUp() {
		AppSecurityProperties props =
				new AppSecurityProperties(
						"jwt-secret-key-with-at-least-32-bytes-for-unit-test",
						"aes-encryption-key-with-at-least-32-bytes-for-test",
						"hmac-pepper-secret-with-at-least-32-bytes-for-test",
						"chama-backend",
						900,
						604800,
						12,
						List.of("http://localhost:5173"),
						List.of(),
						10,
						"");
		cryptoService = new SensitiveDataCryptoService(props);
	}

	/** Cifra com IV aleatório único (ciphertexts distintos para mesmo texto) e decifra com fidelidade. */
	@Test
	void shouldEncryptWithRandomIvAndDecryptSafely() {
		String cnpj = "11222333000181";
		String enc1 = cryptoService.encrypt(cnpj);
		String enc2 = cryptoService.encrypt(cnpj);

		assertThat(enc1).startsWith("v1:");
		assertThat(enc1).isNotEqualTo(enc2);
		assertThat(enc1).doesNotContain(cnpj);
		assertThat(cryptoService.decrypt(enc1)).isEqualTo(cnpj);
		assertThat(cryptoService.decrypt(enc2)).isEqualTo(cnpj);
	}

	/** Detecta adulteração de ciphertext via tag de autenticação GCM. */
	@Test
	void shouldRejectTamperedCiphertext() {
		String encrypted = cryptoService.encrypt("11222333000181");
		String tampered = encrypted.substring(0, encrypted.length() - 2) + "AA";

		assertThatThrownBy(() -> cryptoService.decrypt(tampered))
				.isInstanceOf(IllegalStateException.class);
	}

	/** Blind index HMAC-SHA256 é determinístico (64 chars hex) e mascara CNPJ preservando apenas 4 caracteres finais. */
	@Test
	void shouldGenerateDeterministicBlindIndexAndSafeMask() {
		String hash1 = cryptoService.blindIndex("11222333000181");
		String hash2 = cryptoService.blindIndex("11222333000181");
		String other = cryptoService.blindIndex("11444777000161");

		assertThat(hash1).hasSize(64).isEqualTo(hash2).isNotEqualTo(other);
		assertThat(cryptoService.maskCnpjFromLast4("0181")).isEqualTo("**.***.***/**01-81");
		assertThat(cryptoService.maskCnpjFromLast4("DE35")).isEqualTo("**.***.***/**DE-35");
		assertThat(cryptoService.maskCnpjFromLast4("12AB")).isEqualTo("**.***.***/****-**");

		String alphaFormatted = ValidCnpjValidator.normalize("12.ABC.345/01DE-35");
		String alphaLower = ValidCnpjValidator.normalize("12.abc.345/01de-35");
		assertThat(alphaFormatted).isEqualTo("12ABC34501DE35").isEqualTo(alphaLower);
		assertThat(cryptoService.blindIndex(alphaFormatted))
				.isEqualTo(cryptoService.blindIndex(alphaLower));
	}

	/**
	 * Valida dígitos verificadores oficiais de CNPJ numérico e alfanumérico (IN RFB nº 2.229/2024) e
	 * rejeita sequências ou caracteres inválidos.
	 */
	@Test
	void shouldValidateOfficialBrazilianNumericAndAlphanumericCnpjCheckDigits() {
		// CNPJs numéricos tradicionais
		assertThat(ValidCnpjValidator.isValidCnpj("11.222.333/0001-81")).isTrue();
		assertThat(ValidCnpjValidator.isValidCnpj("11222333000181")).isTrue();
		assertThat(ValidCnpjValidator.isValidCnpj("11.444.777/0001-61")).isTrue();

		// CNPJs alfanuméricos oficiais (exemplo SERPRO/RFB: 12.ABC.345/01DE-35)
		assertThat(ValidCnpjValidator.isValidCnpj("12.ABC.345/01DE-35")).isTrue();
		assertThat(ValidCnpjValidator.isValidCnpj("12ABC34501DE35")).isTrue();
		assertThat(ValidCnpjValidator.isValidCnpj("12.abc.345/01de-35")).isTrue();

		// Rejeições (DVs inválidos, letras nos DVs, caracteres inválidos, sequências repetidas)
		assertThat(ValidCnpjValidator.isValidCnpj("11.222.333/0001-82")).isFalse();
		assertThat(ValidCnpjValidator.isValidCnpj("12.ABC.345/01DE-36")).isFalse();
		assertThat(ValidCnpjValidator.isValidCnpj("12.ABC.345/01DE-3A")).isFalse();
		assertThat(ValidCnpjValidator.isValidCnpj("12$ABC.345/01DE-35")).isFalse();
		assertThat(ValidCnpjValidator.isValidCnpj("12.ÁBC.345/01DE-35")).isFalse();
		assertThat(ValidCnpjValidator.isValidCnpj("00.000.000/0000-00")).isFalse();
		assertThat(ValidCnpjValidator.isValidCnpj("11111111111111")).isFalse();
		assertThat(ValidCnpjValidator.isValidCnpj("123456")).isFalse();
	}
}
