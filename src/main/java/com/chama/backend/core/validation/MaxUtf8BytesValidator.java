package com.chama.backend.core.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.nio.charset.StandardCharsets;

/** Implementação de {@link MaxUtf8Bytes}. Valores nulos são aceitos (delegados a @NotBlank/@NotNull). */
public class MaxUtf8BytesValidator implements ConstraintValidator<MaxUtf8Bytes, String> {

	private int maxBytes;

	@Override
	public void initialize(MaxUtf8Bytes annotation) {
		this.maxBytes = annotation.value();
	}

	@Override
	public boolean isValid(String value, ConstraintValidatorContext context) {
		if (value == null) {
			return true;
		}
		return value.getBytes(StandardCharsets.UTF_8).length <= maxBytes;
	}
}
