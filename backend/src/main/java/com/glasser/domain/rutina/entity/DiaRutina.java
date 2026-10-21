package com.glasser.domain.rutina.entity;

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

/** Día de una versión de rutina. Inmutable: se crea con la versión y no tiene setters. */
@Entity
@Table(name = "dia_rutina")
public class DiaRutina {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "version_rutina_id", nullable = false)
	private VersionRutina version;

	@Column(nullable = false, length = 60)
	private String nombre;

	@Column(nullable = false)
	private int orden;

	protected DiaRutina() {
	}

	public DiaRutina(VersionRutina version, String nombre, int orden) {
		this.version = version;
		this.nombre = nombre;
		this.orden = orden;
	}

	public UUID getId() {
		return id;
	}

	public VersionRutina getVersion() {
		return version;
	}

	public String getNombre() {
		return nombre;
	}

	public int getOrden() {
		return orden;
	}
}
