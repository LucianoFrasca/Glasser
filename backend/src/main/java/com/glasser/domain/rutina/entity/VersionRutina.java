package com.glasser.domain.rutina.entity;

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
 * Una versión de la rutina. La vigente es la que tiene {@code fechaFin} en null. Su contenido (días
 * y ejercicios) se fija al crearla y no se modifica nunca (regla 4): lo único que cambia en toda su
 * vida es que se la cierra una vez, con {@link #cerrar(Instant)}.
 */
@Entity
@Table(name = "version_rutina")
public class VersionRutina {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "rutina_id", nullable = false)
	private Rutina rutina;

	@Column(nullable = false)
	private int numero;

	@Column(name = "fecha_inicio", nullable = false)
	private Instant fechaInicio;

	@Column(name = "fecha_fin")
	private Instant fechaFin;

	protected VersionRutina() {
	}

	public VersionRutina(Rutina rutina, int numero, Instant fechaInicio) {
		this.rutina = rutina;
		this.numero = numero;
		this.fechaInicio = fechaInicio;
	}

	public UUID getId() {
		return id;
	}

	public Rutina getRutina() {
		return rutina;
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
			throw new IllegalStateException("La versión " + numero + " de la rutina ya está cerrada.");
		}
		this.fechaFin = momento;
	}
}
