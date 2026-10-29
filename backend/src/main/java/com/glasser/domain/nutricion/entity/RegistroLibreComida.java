package com.glasser.domain.nutricion.entity;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

/** Texto de un registro LIBRE. La comida cuenta como registrada pero no suma macros (null, no 0). */
@Entity
@Table(name = "registro_libre_comida")
public class RegistroLibreComida {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "registro_comida_id", nullable = false, updatable = false, unique = true)
	private RegistroComida registro;

	@Column(nullable = false, updatable = false, length = 300)
	private String descripcion;

	protected RegistroLibreComida() {
	}

	public RegistroLibreComida(RegistroComida registro, String descripcion) {
		this.registro = registro;
		this.descripcion = descripcion;
	}

	public UUID getId() {
		return id;
	}

	public RegistroComida getRegistro() {
		return registro;
	}

	public String getDescripcion() {
		return descripcion;
	}
}
