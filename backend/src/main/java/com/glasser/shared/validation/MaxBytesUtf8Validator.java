package com.glasser.shared.validation;

import java.nio.charset.StandardCharsets;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class MaxBytesUtf8Validator implements ConstraintValidator<MaxBytesUtf8, String> {

	private int maximo;

	@Override
	public void initialize(MaxBytesUtf8 anotacion) {
		this.maximo = anotacion.value();
	}

	@Override
	public boolean isValid(String valor, ConstraintValidatorContext context) {
		return valor == null || valor.getBytes(StandardCharsets.UTF_8).length <= maximo;
	}
}
