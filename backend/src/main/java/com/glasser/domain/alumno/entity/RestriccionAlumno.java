package com.glasser.domain.alumno.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

/**
 * Restricción de salud vigente de un alumno, en tabla separada de {@link Alumno} (RNF-14: datos de
 * salud segregados de los datos de cuenta). A lo sumo una fila por alumno: editar reemplaza el texto
 * en vez de historizar versiones anteriores.
 */
@Entity
@Table(name = "restriccion_alumno")
public class RestriccionAlumno {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "alumno_id", nullable = false, unique = true)
	private Alumno alumno;

	@Column(nullable = false)
	private String texto;

	@Column(name = "creado_en", nullable = false)
	private Instant creadoEn;

	protected RestriccionAlumno() {
	}

	public RestriccionAlumno(Alumno alumno, String texto, Instant creadoEn) {
		this.alumno = alumno;
		this.texto = texto;
		this.creadoEn = creadoEn;
	}

	public UUID getId() {
		return id;
	}

	public Alumno getAlumno() {
		return alumno;
	}

	public String getTexto() {
		return texto;
	}

	public Instant getCreadoEn() {
		return creadoEn;
	}

	/** Reemplaza el texto vigente; no toca {@link #getCreadoEn()} porque no es una fila nueva. */
	public void actualizarTexto(String texto) {
		this.texto = texto;
	}
}
