package com.chama.backend.core.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Validador oficial dos dígitos verificadores de CNPJ numérico e alfanumérico (Receita Federal —
 * IN RFB nº 2.229/2024, módulo 11 com tabela ASCII - 48).
 *
 * <p>Correção baseada no comentário de revisão do @akaMaverick (PR #4): "Eu tenho impressão que
 * esse validator não está levando em conta os cnpjs alfanumericos atuais. Hoje não é só mais
 * números". Suporta tanto CNPJs exclusivamente numéricos quanto CNPJs alfanuméricos no padrão
 * oficial {@code [0-9A-Z]{12}[0-9]{2}} (12 posições alfanuméricas maiúsculas + 2 dígitos
 * verificadores numéricos).
 */
public class ValidCnpjValidator implements ConstraintValidator<ValidCnpj, String> {

	private static final Pattern FORMATTING_CHARS = Pattern.compile("[./\\-\\s]");
	private static final Pattern ALPHANUMERIC_CNPJ_PATTERN =
			Pattern.compile("^[0-9A-Z]{12}[0-9]{2}$");
	private static final int[] FIRST_WEIGHTS = {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
	private static final int[] SECOND_WEIGHTS = {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};

	@Override
	public boolean isValid(String value, ConstraintValidatorContext context) {
		if (value == null || value.isBlank()) {
			return true; // Obrigatoriedade fica a cargo de @NotBlank.
		}
		return isValidCnpj(value);
	}

	/**
	 * Remove apenas pontuação padrão de máscara ({@code . / -} e espaços) e converte para maiúsculas
	 * (forma canônica para validação, criptografia e blind index HMAC). Caracteres inválidos são
	 * preservados para serem rejeitados pela validação estrutural.
	 */
	public static String normalize(String raw) {
		if (raw == null) {
			return null;
		}
		return FORMATTING_CHARS.matcher(raw).replaceAll("").toUpperCase(Locale.ROOT);
	}

	/**
	 * Verifica o formato oficial ({@code [0-9A-Z]{12}[0-9]{2}}), rejeita sequências repetidas (ex.:
	 * {@code 00000000000000}) e confere ambos os dígitos verificadores pelo módulo 11 ({@code ASCII -
	 * 48}).
	 */
	public static boolean isValidCnpj(String raw) {
		String normalized = normalize(raw);
		if (normalized == null || !ALPHANUMERIC_CNPJ_PATTERN.matcher(normalized).matches()) {
			return false;
		}
		if (allCharsEqual(normalized)) {
			return false;
		}
		int firstDigit = computeCheckDigit(normalized, FIRST_WEIGHTS);
		int secondDigit = computeCheckDigit(normalized, SECOND_WEIGHTS);
		return (normalized.charAt(12) - '0') == firstDigit
				&& (normalized.charAt(13) - '0') == secondDigit;
	}

	private static boolean allCharsEqual(String cnpj) {
		char first = cnpj.charAt(0);
		for (int i = 1; i < cnpj.length(); i++) {
			if (cnpj.charAt(i) != first) {
				return false;
			}
		}
		return true;
	}

	/** Calcula o dígito verificador usando o valor ASCII - 48 ('0'->0..9, 'A'->17..Z->42). */
	private static int computeCheckDigit(String cnpj, int[] weights) {
		int sum = 0;
		for (int i = 0; i < weights.length; i++) {
			sum += (cnpj.charAt(i) - '0') * weights[i];
		}
		int remainder = sum % 11;
		return remainder < 2 ? 0 : 11 - remainder;
	}
}
