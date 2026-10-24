package com.glasser.domain.nutricion.entity;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Día de la semana de una versión del plan, con los totales de sus comidas calculados al guardar. Un día sin
 * comidas (descanso) tiene los totales en 0. Inmutable: se crea con la versión y no tiene setters.
 */
@Entity
@Table(name = "dia_plan")
public class DiaPlan {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "version_plan_id", nullable = false)
	private VersionPlan version;

	@Enumerated(EnumType.STRING)
	@Column(name = "dia_semana", nullable = false)
	private DiaSemana diaSemana;

	@Column(nullable = false, precision = 14, scale = 2)
	private BigDecimal kcal;

	@Column(nullable = false, precision = 14, scale = 2)
	private BigDecimal proteinas;

	@Column(nullable = false, precision = 14, scale = 2)
	private BigDecimal carbohidratos;

	@Column(nullable = false, precision = 14, scale = 2)
	private BigDecimal grasas;

	protected DiaPlan() {
	}

	public DiaPlan(VersionPlan version, DiaSemana diaSemana, BigDecimal kcal, BigDecimal proteinas,
			BigDecimal carbohidratos, BigDecimal grasas) {
		this.version = version;
		this.diaSemana = diaSemana;
		this.kcal = kcal;
		this.proteinas = proteinas;
		this.carbohidratos = carbohidratos;
		this.grasas = grasas;
	}

	public UUID getId() {
		return id;
	}

	public VersionPlan getVersion() {
		return version;
	}

	public DiaSemana getDiaSemana() {
		return diaSemana;
	}

	public BigDecimal getKcal() {
		return kcal;
	}

	public BigDecimal getProteinas() {
		return proteinas;
	}

	public BigDecimal getCarbohidratos() {
		return carbohidratos;
	}

	public BigDecimal getGrasas() {
		return grasas;
	}
}
