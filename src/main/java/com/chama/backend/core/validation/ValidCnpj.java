package com.chama.backend.core.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Valida CNPJ brasileiro nos formatos numérico tradicional e alfanumérico oficial (IN RFB nº
 * 2.229/2024: 12 caracteres alfanuméricos {@code [0-9A-Z]} + 2 dígitos verificadores numéricos
 * calculados pelo módulo 11 com conversão {@code ASCII - 48}).
 */
@Documented
@Constraint(validatedBy = ValidCnpjValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidCnpj {

	String message() default "CNPJ inválido";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};
}
