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
 * Alimento que el alumno comió en un registro EDITADO o REEMPLAZADO: una cantidad de porciones. No guarda
 * macros: se calculan como {@code cantidad × macros de la porción}. Inmutable, sin setters.
 */
@Entity
@Table(name = "alimento_consumido")
public class AlimentoConsumido {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "registro_comida_id", nullable = false, updatable = false)
	private RegistroComida registro;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "alimento_id", nullable = false, updatable = false)
	private Alimento alimento;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "porcion_id", nullable = false, updatable = false)
	private PorcionAlimento porcion;

	@Column(nullable = false, updatable = false, precision = 6, scale = 2)
	private BigDecimal cantidad;

	@Column(nullable = false, updatable = false)
	private int orden;

	protected AlimentoConsumido() {
	}

	public AlimentoConsumido(RegistroComida registro, Alimento alimento, PorcionAlimento porcion, BigDecimal cantidad,
			int orden) {
		this.registro = registro;
		this.alimento = alimento;
		this.porcion = porcion;
		this.cantidad = cantidad;
		this.orden = orden;
	}

	public UUID getId() {
		return id;
	}

	public RegistroComida getRegistro() {
		return registro;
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
