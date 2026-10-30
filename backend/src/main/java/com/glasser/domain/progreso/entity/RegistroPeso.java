package com.glasser.domain.progreso.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.glasser.domain.alumno.entity.Alumno;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Peso de un alumno en un día (uno por alumno y fecha). Se escribe solo con
 * {@code RegistroPesoRepository.guardar}, un upsert por (alumno, fecha); la entidad se usa para leer.
 */
@Entity
@Table(name = "registro_peso")
public class RegistroPeso {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "alumno_id", nullable = false, updatable = false)
	private Alumno alumno;

	@Column(nullable = false, updatable = false)
	private LocalDate fecha;

	@Column(nullable = false)
	private BigDecimal kg;

	@Column(name = "creado_en", nullable = false, updatable = false)
	private Instant creadoEn;

	@Column(name = "actualizado_en", nullable = false)
	private Instant actualizadoEn;

	protected RegistroPeso() {
	}

	public UUID getId() {
		return id;
	}

	public Alumno getAlumno() {
		return alumno;
	}

	public LocalDate getFecha() {
		return fecha;
	}

	public BigDecimal getKg() {
		return kg;
	}

	public Instant getCreadoEn() {
		return creadoEn;
	}

	public Instant getActualizadoEn() {
		return actualizadoEn;
	}
}
