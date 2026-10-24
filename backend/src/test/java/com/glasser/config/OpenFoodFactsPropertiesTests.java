package com.glasser.config;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class OpenFoodFactsPropertiesTests {

	private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

	@ParameterizedTest
	@ValueSource(strings = {"https://world.openfoodfacts.org", "http://127.0.0.1:8080", "http://localhost"})
	void aceptaHttpsYHttpSoloParaLocalhost(String url) {
		assertThat(validator.validate(new OpenFoodFactsProperties(url, 3000))).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "http://world.openfoodfacts.org", "ftp://localhost", "http://localhost.evil.com"})
	void rechazaHttpFueraDeLocalhostYOtrosEsquemas(String url) {
		assertThat(validator.validate(new OpenFoodFactsProperties(url, 3000))).hasSize(1);
	}
}
