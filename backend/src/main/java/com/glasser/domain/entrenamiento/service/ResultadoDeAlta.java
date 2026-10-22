package com.glasser.domain.entrenamiento.service;

/**
 * Resultado de una creación idempotente (D-10): el recurso y si se creó recién (el controller responde
 * 201) o ya existía para ese alumno y se devolvió tal cual (200).
 */
public record ResultadoDeAlta<T>(T recurso, boolean creado) {
}
