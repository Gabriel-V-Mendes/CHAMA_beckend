package com.chama.backend.core.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Valida o tamanho máximo em bytes UTF-8 de uma string (ex.: limite de 72 bytes do BCrypt no Spring
 * Security 7 para senhas com acentos ou emojis).
 */
@Documented
@Constraint(validatedBy = MaxUtf8BytesValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface MaxUtf8Bytes {

	int value();

	String message() default "Valor excede o tamanho máximo permitido em bytes UTF-8";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};
}
