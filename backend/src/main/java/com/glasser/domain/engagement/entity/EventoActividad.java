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
 * Algo que el alumno hizo (entrenó, comió, se pesó), de solo alta: un trigger impide modificarlo o borrarlo. Se
 * escribe solo con {@code EventoActividadRepository.insertarSiNoExiste}; la entidad se usa para leer.
 */
@Entity
@Table(name = "evento_actividad")
public class EventoActividad {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "alumno_id", nullable = false, updatable = false)
	private Alumno alumno;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false)
	private TipoEvento tipo;

	@Column(name = "referencia_id", nullable = false, updatable = false)
	private UUID referenciaId;

	@Column(name = "ocurrido_en", nullable = false, updatable = false)
	private Instant ocurridoEn;

	@Column(name = "fecha_local", nullable = false, updatable = false)
	private LocalDate fechaLocal;

	protected EventoActividad() {
	}
}
