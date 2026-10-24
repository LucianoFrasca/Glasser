package com.glasser.domain.nutricion.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Una versión del plan de alimentación. La vigente es la que tiene {@code fechaFin} en null. Su contenido
 * (días, comidas y alimentos) se fija al crearla y no se modifica nunca (regla 4): lo único que cambia en
 * toda su vida es que se la cierra una vez, con {@link #cerrar(Instant)}.
 */
@Entity
@Table(name = "version_plan")
public class VersionPlan {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "plan_id", nullable = false)
	private PlanAlimentacion plan;

	@Column(nullable = false)
	private int numero;

	@Column(name = "fecha_inicio", nullable = false)
	private Instant fechaInicio;

	@Column(name = "fecha_fin")
	private Instant fechaFin;

	protected VersionPlan() {
	}

	public VersionPlan(PlanAlimentacion plan, int numero, Instant fechaInicio) {
		this.plan = plan;
		this.numero = numero;
		this.fechaInicio = fechaInicio;
	}

	public UUID getId() {
		return id;
	}

	public PlanAlimentacion getPlan() {
		return plan;
	}

	public int getNumero() {
		return numero;
	}

	public Instant getFechaInicio() {
		return fechaInicio;
	}

	public Instant getFechaFin() {
		return fechaFin;
	}

	public boolean estaVigente() {
		return fechaFin == null;
	}

	/** Cierra la versión vigente. Una versión ya cerrada no se puede volver a cerrar ni reabrir. */
	public void cerrar(Instant momento) {
		if (fechaFin != null) {
			throw new IllegalStateException("La versión " + numero + " del plan ya está cerrada.");
		}
		this.fechaFin = momento;
	}
}
