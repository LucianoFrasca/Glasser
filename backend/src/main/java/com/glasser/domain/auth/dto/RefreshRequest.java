package com.glasser.domain.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Refresh token vigente, el que recibiste en el login o en el último refresh")
public record RefreshRequest(@NotBlank @Size(max = 200) String refreshToken) {
}
