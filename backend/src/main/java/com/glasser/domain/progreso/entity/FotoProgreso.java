package com.glasser.domain.progreso.entity;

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
 * Metadatos de una foto de progreso. El JPEG vive en el almacenamiento con el nombre {@code archivo}, que
 * genera el servidor. Se inserta con {@code FotoProgresoRepository.insertarSiNoExiste} y solo se borra.
 */
@Entity
@Table(name = "foto_progreso")
public class FotoProgreso {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "alumno_id", nullable = false, updatable = false)
	private Alumno alumno;

	@Column(nullable = false, updatable = false)
	private LocalDate fecha;

	@Column(nullable = false, updatable = false)
	private UUID archivo;

	@Column(nullable = false, updatable = false)
	private int bytes;

	@Column(name = "creado_en", nullable = false, updatable = false)
	private Instant creadoEn;

	protected FotoProgreso() {
	}

	public UUID getId() {
		return id;
	}

	public Alumno getAlumno() {
		return alumno;
	}

	public LocalDate getFecha() {
		return fecha;
	}

	public UUID getArchivo() {
		return archivo;
	}

	public int getBytes() {
		return bytes;
	}

	public Instant getCreadoEn() {
		return creadoEn;
	}
}
