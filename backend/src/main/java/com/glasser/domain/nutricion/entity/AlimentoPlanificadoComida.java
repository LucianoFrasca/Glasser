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
 * Alimento planificado en una comida: una cantidad de porciones. No guarda macros: se calculan como
 * {@code cantidad × macros de la porción}. Inmutable, sin setters.
 */
@Entity
@Table(name = "alimento_planificado_comida")
public class AlimentoPlanificadoComida {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "comida_planificada_id", nullable = false)
	private ComidaPlanificada comida;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "alimento_id", nullable = false)
	private Alimento alimento;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "porcion_id", nullable = false)
	private PorcionAlimento porcion;

	@Column(nullable = false, precision = 6, scale = 2)
	private BigDecimal cantidad;

	@Column(nullable = false)
	private int orden;

	protected AlimentoPlanificadoComida() {
	}

	public AlimentoPlanificadoComida(ComidaPlanificada comida, Alimento alimento, PorcionAlimento porcion,
			BigDecimal cantidad, int orden) {
		this.comida = comida;
		this.alimento = alimento;
		this.porcion = porcion;
		this.cantidad = cantidad;
		this.orden = orden;
	}

	public UUID getId() {
		return id;
	}

	public ComidaPlanificada getComida() {
		return comida;
	}

	public Alimento getAlimento() {
		return alimento;
	}

	public PorcionAlimento getPorcion() {
		return porcion;
	}

	public BigDecimal getCantidad() {
		return cantidad;
	}

	public int getOrden() {
		return orden;
	}
}
