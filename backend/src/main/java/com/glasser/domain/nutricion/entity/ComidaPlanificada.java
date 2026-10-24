package com.glasser.domain.nutricion.entity;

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

/** Comida de un día del plan (por ejemplo "Desayuno"). Inmutable: se crea con la versión y no tiene setters. */
@Entity
@Table(name = "comida_planificada")
public class ComidaPlanificada {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "dia_plan_id", nullable = false)
	private DiaPlan dia;

	@Column(nullable = false, length = 60)
	private String nombre;

	@Column(nullable = false)
	private int orden;

	protected ComidaPlanificada() {
	}

	public ComidaPlanificada(DiaPlan dia, String nombre, int orden) {
		this.dia = dia;
		this.nombre = nombre;
		this.orden = orden;
	}

	public UUID getId() {
		return id;
	}

	public DiaPlan getDia() {
		return dia;
	}

	public String getNombre() {
		return nombre;
	}

	public int getOrden() {
		return orden;
	}
}
