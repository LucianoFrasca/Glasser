package com.glasser.domain.nutricion.entity;

import java.time.Instant;
import java.util.UUID;

import com.glasser.domain.alumno.entity.Alumno;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

/**
 * Contenedor 1:1 de las versiones del plan de alimentación de un alumno. No tiene contenido propio: el
 * contenido vive en {@link VersionPlan}.
 */
@Entity
@Table(name = "plan_alimentacion")
public class PlanAlimentacion {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "alumno_id", nullable = false, unique = true)
	private Alumno alumno;

	@Column(name = "creado_en", nullable = false)
	private Instant creadoEn;

	protected PlanAlimentacion() {
	}

	public PlanAlimentacion(Alumno alumno, Instant creadoEn) {
		this.alumno = alumno;
		this.creadoEn = creadoEn;
	}

	public UUID getId() {
		return id;
	}

	public Alumno getAlumno() {
		return alumno;
	}

	public Instant getCreadoEn() {
		return creadoEn;
	}
}
