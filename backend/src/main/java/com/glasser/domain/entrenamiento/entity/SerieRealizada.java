package com.glasser.domain.entrenamiento.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.glasser.domain.ejercicio.entity.Ejercicio;
import com.glasser.domain.rutina.entity.EjercicioRutina;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

/**
 * Serie que registró el alumno. Inmutable: se crea una vez y no tiene setters (editar o borrar series
 * queda fuera de esta parte). Su id lo genera el cliente; por eso implementa {@link Persistable}: sin
 * eso, {@code save} vería un id asignado, haría un merge y una PK repetida sobrescribiría la fila en
 * lugar de fallar.
 */
@Entity
@Table(name = "serie_realizada")
public class SerieRealizada implements Persistable<UUID> {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "entrenamiento_id", nullable = false, updatable = false)
	private EntrenamientoRealizado entrenamiento;

	/** Lo que realmente se hizo: puede ser distinto del planificado (D-37). */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "ejercicio_id", nullable = false, updatable = false)
	private Ejercicio ejercicio;

	/** El ejercicio planificado al que corresponde o reemplaza; null si es un ejercicio extra. */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "ejercicio_rutina_id", updatable = false)
	private EjercicioRutina ejercicioRutina;

	/** Posición dentro de la sesión, la manda el cliente; única por entrenamiento. */
	@Column(nullable = false, updatable = false)
	private int orden;

	@Column(name = "peso_kg", nullable = false, updatable = false, precision = 6, scale = 2)
	private BigDecimal pesoKg;

	@Column(nullable = false, updatable = false)
	private int repeticiones;

	/** null cuando no se registró; no es lo mismo que 0. */
	@Column(updatable = false)
	private Integer rir;

	@Column(name = "realizada_en", nullable = false, updatable = false)
	private Instant realizadaEn;

	@Column(name = "creado_en", nullable = false, updatable = false)
	private Instant creadoEn;

	@Transient
	private boolean nueva = true;

	protected SerieRealizada() {
	}

	public SerieRealizada(UUID id, EntrenamientoRealizado entrenamiento, Ejercicio ejercicio,
			EjercicioRutina ejercicioRutina, int orden, BigDecimal pesoKg, int repeticiones, Integer rir,
			Instant realizadaEn, Instant creadoEn) {
		this.id = id;
		this.entrenamiento = entrenamiento;
		this.ejercicio = ejercicio;
		this.ejercicioRutina = ejercicioRutina;
		this.orden = orden;
		this.pesoKg = pesoKg;
		this.repeticiones = repeticiones;
		this.rir = rir;
		this.realizadaEn = realizadaEn;
		this.creadoEn = creadoEn;
	}

	@Override
	public UUID getId() {
		return id;
	}

	@Override
	public boolean isNew() {
		return nueva;
	}

	@PostPersist
	@PostLoad
	void marcarComoExistente() {
		this.nueva = false;
	}

	public EntrenamientoRealizado getEntrenamiento() {
		return entrenamiento;
	}

	public Ejercicio getEjercicio() {
		return ejercicio;
	}

	public EjercicioRutina getEjercicioRutina() {
		return ejercicioRutina;
	}

	public int getOrden() {
		return orden;
	}

	public BigDecimal getPesoKg() {
		return pesoKg;
	}

	public int getRepeticiones() {
		return repeticiones;
	}

	public Integer getRir() {
		return rir;
	}

	public Instant getRealizadaEn() {
		return realizadaEn;
	}

	public Instant getCreadoEn() {
		return creadoEn;
	}
}
