package com.chama.backend.core.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/** Validador oficial dos dígitos verificadores de CNPJ (Receita Federal — módulo 11). */
public class ValidCnpjValidator implements ConstraintValidator<ValidCnpj, String> {

	private static final int[] FIRST_WEIGHTS = {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
	private static final int[] SECOND_WEIGHTS = {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};

	@Override
	public boolean isValid(String value, ConstraintValidatorContext context) {
		if (value == null || value.isBlank()) {
			return true; // Obrigatoriedade fica a cargo de @NotBlank.
		}
		return isValidCnpj(value);
	}

	/** Remove pontuação e retorna apenas os dígitos numéricos do CNPJ. */
	public static String normalizeDigits(String raw) {
		if (raw == null) {
			return null;
		}
		return raw.replaceAll("\\D", "");
	}

	/** Verifica formato (14 dígitos), rejeita sequências repetidas e confere ambos os dígitos verificadores. */
	public static boolean isValidCnpj(String raw) {
		String digits = normalizeDigits(raw);
		if (digits == null || digits.length() != 14) {
			return false;
		}
		if (allDigitsEqual(digits)) {
			return false;
		}
		int firstDigit = computeCheckDigit(digits, FIRST_WEIGHTS);
		int secondDigit = computeCheckDigit(digits, SECOND_WEIGHTS);
		return (digits.charAt(12) - '0') == firstDigit && (digits.charAt(13) - '0') == secondDigit;
	}

	private static boolean allDigitsEqual(String digits) {
		char first = digits.charAt(0);
		for (int i = 1; i < digits.length(); i++) {
			if (digits.charAt(i) != first) {
				return false;
			}
		}
		return true;
	}

	private static int computeCheckDigit(String digits, int[] weights) {
		int sum = 0;
		for (int i = 0; i < weights.length; i++) {
			sum += (digits.charAt(i) - '0') * weights[i];
		}
		int remainder = sum % 11;
		return remainder < 2 ? 0 : 11 - remainder;
	}
}
