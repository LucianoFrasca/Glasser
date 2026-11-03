package com.glasser.domain.engagement.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.glasser.domain.alumno.entity.Alumno;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Foto de una semana cerrada del alumno, de solo alta: un trigger impide modificarla o borrarla. Se escribe solo con
 * {@code ResumenSemanalRepository.insertarSiNoExiste}; la entidad se usa para leer.
 */
@Entity
@Table(name = "resumen_semanal")
public class ResumenSemanal {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "alumno_id", nullable = false, updatable = false)
	private Alumno alumno;

	@Column(name = "semana_inicio", nullable = false, updatable = false)
	private LocalDate semanaInicio;

	@Column(nullable = false, updatable = false)
	private int entrenamientos;

	@Column(nullable = false, updatable = false)
	private int series;

	@Column(name = "volumen_kg", nullable = false, updatable = false)
	private BigDecimal volumenKg;

	@Column(name = "comidas_registradas", nullable = false, updatable = false)
	private int comidasRegistradas;

	@Column(name = "comidas_asignadas", nullable = false, updatable = false)
	private int comidasAsignadas;

	@Column(name = "racha_al_cierre", nullable = false, updatable = false)
	private int rachaAlCierre;

	@Column(name = "calculado_en", nullable = false, updatable = false)
	private Instant calculadoEn;

	protected ResumenSemanal() {
	}

	public LocalDate getSemanaInicio() {
		return semanaInicio;
	}

	public int getEntrenamientos() {
		return entrenamientos;
	}

	public int getSeries() {
		return series;
	}

	public BigDecimal getVolumenKg() {
		return volumenKg;
	}

	public int getComidasRegistradas() {
		return comidasRegistradas;
	}

	public int getComidasAsignadas() {
		return comidasAsignadas;
	}

	public int getRachaAlCierre() {
		return rachaAlCierre;
	}

	public Instant getCalculadoEn() {
		return calculadoEn;
	}
}
