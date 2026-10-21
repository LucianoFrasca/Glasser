package com.glasser.domain.ejercicio.entity;

import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Grupo muscular del catálogo. Solo lectura: se carga por migración. */
@Entity
@Table(name = "grupo_muscular")
public class GrupoMuscular {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	private String nombre;

	protected GrupoMuscular() {
	}

	public UUID getId() {
		return id;
	}

	public String getNombre() {
		return nombre;
	}
}
