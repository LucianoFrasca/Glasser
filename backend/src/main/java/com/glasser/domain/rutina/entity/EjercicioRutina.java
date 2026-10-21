package com.glasser.domain.rutina.entity;

import java.math.BigDecimal;
import java.util.UUID;

import com.glasser.domain.ejercicio.entity.Ejercicio;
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
 * Ejercicio planificado de un día, con sus parámetros. Su id es estable dentro de la versión: los
 * entrenamientos (parte 9) lo van a referenciar. Inmutable, sin setters.
 */
@Entity
@Table(name = "ejercicio_rutina")
public class EjercicioRutina {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "dia_rutina_id", nullable = false)
	private DiaRutina dia;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "ejercicio_id", nullable = false)
	private Ejercicio ejercicio;

	@Column(nullable = false)
	private int orden;

	@Column(nullable = false)
	private int series;

	@Column(name = "repeticiones_min", nullable = false)
	private int repeticionesMin;

	@Column(name = "repeticiones_max", nullable = false)
	private int repeticionesMax;

	@Column(name = "descanso_segundos", nullable = false)
	private int descansoSegundos;

	/** null cuando el coach no sugiere carga; no es lo mismo que 0 kg. */
	@Column(name = "carga_sugerida_kg")
	private BigDecimal cargaSugeridaKg;

	@Column(name = "pide_rir", nullable = false)
	private boolean pideRir;

	@Column(length = 200)
	private String nota;

	protected EjercicioRutina() {
	}

	public EjercicioRutina(DiaRutina dia, Ejercicio ejercicio, int orden, int series, int repeticionesMin,
			int repeticionesMax, int descansoSegundos, BigDecimal cargaSugeridaKg, boolean pideRir, String nota) {
		this.dia = dia;
		this.ejercicio = ejercicio;
		this.orden = orden;
		this.series = series;
		this.repeticionesMin = repeticionesMin;
		this.repeticionesMax = repeticionesMax;
		this.descansoSegundos = descansoSegundos;
		this.cargaSugeridaKg = cargaSugeridaKg;
		this.pideRir = pideRir;
		this.nota = nota;
	}

	public UUID getId() {
		return id;
	}

	public DiaRutina getDia() {
		return dia;
	}

	public Ejercicio getEjercicio() {
		return ejercicio;
	}

	public int getOrden() {
		return orden;
	}

	public int getSeries() {
		return series;
	}

	public int getRepeticionesMin() {
		return repeticionesMin;
	}

	public int getRepeticionesMax() {
		return repeticionesMax;
	}

	public int getDescansoSegundos() {
		return descansoSegundos;
	}

	public BigDecimal getCargaSugeridaKg() {
		return cargaSugeridaKg;
	}

	public boolean isPideRir() {
		return pideRir;
	}

	public String getNota() {
		return nota;
	}
}
