package com.chama.backend.core.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Garante que URLs externas usem apenas esquemas HTTP(S) com host público válido, bloqueando
 * vetores de XSS armazenado (javascript:, data:), file:// e SSRF (localhost, IPs privados/link-local).
 */
@Documented
@Constraint(validatedBy = SafeHttpUrlValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface SafeHttpUrl {

	String message() default "Link deve ser uma URL HTTP/HTTPS válida com host público";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};
}
