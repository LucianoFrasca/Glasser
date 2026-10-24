package com.glasser.domain.nutricion.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

/**
 * Alimento de la base. No guarda macros: viven en sus {@link PorcionAlimento}. Los de fuente
 * {@link FuenteAlimento#MANUAL} tienen creador y solo los ve quien los cargó.
 */
@Entity
@Table(name = "alimento")
public class Alimento {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(nullable = false, updatable = false)
	private String nombre;

	@Column(updatable = false)
	private String marca;

	@Column(name = "codigo_barras", updatable = false)
	private String codigoBarras;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false)
	private FuenteAlimento fuente;

	/** Usuario que lo cargó a mano; null en los alimentos globales. */
	@Column(name = "creador_id", updatable = false)
	private UUID creadorId;

	@Column(name = "creado_en", nullable = false, updatable = false)
	private Instant creadoEn;

	/** Columna generada por la base. Las consultas de búsqueda la usan; el código nunca la escribe. */
	@Column(name = "nombre_busqueda", insertable = false, updatable = false)
	private String nombreBusqueda;

	@OneToMany(mappedBy = "alimento", cascade = CascadeType.PERSIST, fetch = FetchType.LAZY)
	private List<PorcionAlimento> porciones = new ArrayList<>();

	protected Alimento() {
	}

	public Alimento(String nombre, String marca, String codigoBarras, FuenteAlimento fuente, UUID creadorId,
			Instant creadoEn) {
		this.nombre = nombre;
		this.marca = marca;
		this.codigoBarras = codigoBarras;
		this.fuente = fuente;
		this.creadorId = creadorId;
		this.creadoEn = creadoEn;
	}

	/** Agrega la porción base del alimento; se guarda junto con él. */
	public void agregarPorcionBase(String descripcion, BigDecimal gramos, BigDecimal kcal, BigDecimal proteinas,
			BigDecimal carbohidratos, BigDecimal grasas) {
		porciones.add(new PorcionAlimento(this, descripcion, gramos, kcal, proteinas, carbohidratos, grasas, true));
	}

	public UUID getId() {
		return id;
	}

	public String getNombre() {
		return nombre;
	}

	public String getMarca() {
		return marca;
	}

	public String getCodigoBarras() {
		return codigoBarras;
	}

	public FuenteAlimento getFuente() {
		return fuente;
	}

	public List<PorcionAlimento> getPorciones() {
		return porciones;
	}
}
