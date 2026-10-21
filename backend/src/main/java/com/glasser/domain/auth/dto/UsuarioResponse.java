package com.glasser.domain.auth.dto;

import java.util.UUID;

import com.glasser.domain.auth.entity.Rol;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Datos públicos del usuario autenticado")
public record UsuarioResponse(
		UUID id,
		String nombre,
		String email,
		Rol rol,
		@Schema(description = "Id del coach; null si el usuario no es coach") UUID coachId,
		@Schema(description = "Id del alumno; null si el usuario no es alumno") UUID alumnoId) {
}
