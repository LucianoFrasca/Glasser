package com.glasser.domain.nutricion.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.glasser.domain.alumno.entity.Alumno;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Lo que un alumno comió de una comida planificada en una fecha. Su id lo genera el cliente (clave de
 * idempotencia). No guarda macros: se calculan desde las porciones (regla 5). Se inserta con
 * {@code RegistroComidaRepository.insertarSiNoExiste} y no se modifica después.
 */
@Entity
@Table(name = "registro_comida")
public class RegistroComida {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "alumno_id", nullable = false, updatable = false)
	private Alumno alumno;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "comida_planificada_id", nullable = false, updatable = false)
	private ComidaPlanificada comida;

	@Column(nullable = false, updatable = false)
	private LocalDate fecha;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false)
	private ModalidadRegistroComida modalidad;

	@Column(name = "creado_en", nullable = false, updatable = false)
	private Instant creadoEn;

	protected RegistroComida() {
	}

	public UUID getId() {
		return id;
	}

	public Alumno getAlumno() {
		return alumno;
	}

	public ComidaPlanificada getComida() {
		return comida;
	}

	public LocalDate getFecha() {
		return fecha;
	}

	public ModalidadRegistroComida getModalidad() {
		return modalidad;
	}

	public Instant getCreadoEn() {
		return creadoEn;
	}
}
