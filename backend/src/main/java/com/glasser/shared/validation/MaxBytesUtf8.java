package com.glasser.shared.validation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

/**
 * El texto no puede ocupar más de {@code value} bytes en UTF-8. BCrypt solo considera los primeros
 * 72 bytes de la contraseña: con caracteres multibyte, 72 caracteres pueden pasarse de ese límite.
 */
@Documented
@Constraint(validatedBy = MaxBytesUtf8Validator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface MaxBytesUtf8 {

	int value();

	String message() default "es demasiado larga";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};
}
