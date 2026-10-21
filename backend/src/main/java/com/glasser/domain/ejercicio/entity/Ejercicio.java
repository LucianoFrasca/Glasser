package com.glasser.domain.ejercicio.entity;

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

/** Ejercicio del catálogo. Solo lectura: se carga por migración. */
@Entity
@Table(name = "ejercicio")
public class Ejercicio {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	private String nombre;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "grupo_muscular_id", nullable = false)
	private GrupoMuscular grupoMuscular;

	/** Columna generada por la base. La consulta de búsqueda la usa; el código nunca la escribe. */
	@Column(name = "nombre_busqueda", insertable = false, updatable = false)
	private String nombreBusqueda;

	protected Ejercicio() {
	}

	public UUID getId() {
		return id;
	}

	public String getNombre() {
		return nombre;
	}

	public GrupoMuscular getGrupoMuscular() {
		return grupoMuscular;
	}
}
