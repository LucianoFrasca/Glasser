package com.glasser.domain.engagement.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.glasser.domain.alumno.entity.Alumno;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Alerta del coach sobre un alumno, una por (alumno, tipo, semana). Se crea solo con
 * {@code AlertaInactividadRepository.insertarSiNoExisten}; lo único que cambia después es que se la marca vista.
 */
@Entity
@Table(name = "alerta_inactividad")
public class AlertaInactividad {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "alumno_id", nullable = false, updatable = false)
	private Alumno alumno;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false)
	private TipoAlerta tipo;

	@Column(name = "semana_inicio", nullable = false, updatable = false)
	private LocalDate semanaInicio;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private EstadoAlerta estado;

	@Column(name = "creada_en", nullable = false, updatable = false)
	private Instant creadaEn;

	@Column(name = "vista_en")
	private Instant vistaEn;

	@Column(updatable = false)
	private Integer valor;

	protected AlertaInactividad() {
	}

	public UUID getId() {
		return id;
	}

	public Alumno getAlumno() {
		return alumno;
	}

	public TipoAlerta getTipo() {
		return tipo;
	}

	public LocalDate getSemanaInicio() {
		return semanaInicio;
	}

	public EstadoAlerta getEstado() {
		return estado;
	}

	public Instant getCreadaEn() {
		return creadaEn;
	}

	public Instant getVistaEn() {
		return vistaEn;
	}

	public Integer getValor() {
		return valor;
	}

	/** Idempotente: marcar vista una alerta ya vista no cambia el momento en que se vio. */
	public void marcarVista(Instant momento) {
		if (estado == EstadoAlerta.ABIERTA) {
			this.estado = EstadoAlerta.VISTA;
			this.vistaEn = momento;
		}
	}
}
