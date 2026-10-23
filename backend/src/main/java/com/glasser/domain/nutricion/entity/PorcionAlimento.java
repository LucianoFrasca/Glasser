package com.glasser.domain.nutricion.entity;

import java.math.BigDecimal;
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
 * Porción de un alimento (por ejemplo "100 g" o "1 feta"). Es el único lugar donde se guardan macros:
 * los de una cantidad se calculan como {@code cantidad × macros de la porción}.
 */
@Entity
@Table(name = "porcion_alimento")
public class PorcionAlimento {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "alimento_id", nullable = false, updatable = false)
	private Alimento alimento;

	@Column(nullable = false, updatable = false)
	private String descripcion;

	@Column(nullable = false, updatable = false, precision = 7, scale = 2)
	private BigDecimal gramos;

	@Column(nullable = false, updatable = false, precision = 7, scale = 2)
	private BigDecimal kcal;

	@Column(nullable = false, updatable = false, precision = 7, scale = 2)
	private BigDecimal proteinas;

	@Column(nullable = false, updatable = false, precision = 7, scale = 2)
	private BigDecimal carbohidratos;

	@Column(nullable = false, updatable = false, precision = 7, scale = 2)
	private BigDecimal grasas;

	@Column(name = "es_base", nullable = false, updatable = false)
	private boolean base;

	protected PorcionAlimento() {
	}

	PorcionAlimento(Alimento alimento, String descripcion, BigDecimal gramos, BigDecimal kcal, BigDecimal proteinas,
			BigDecimal carbohidratos, BigDecimal grasas, boolean base) {
		this.alimento = alimento;
		this.descripcion = descripcion;
		this.gramos = gramos;
		this.kcal = kcal;
		this.proteinas = proteinas;
		this.carbohidratos = carbohidratos;
		this.grasas = grasas;
		this.base = base;
	}

	public UUID getId() {
		return id;
	}

	public String getDescripcion() {
		return descripcion;
	}

	public BigDecimal getGramos() {
		return gramos;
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

	public boolean isBase() {
		return base;
	}
}
