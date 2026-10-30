package com.glasser.domain.alumno.entity;

import java.time.Instant;
import java.util.UUID;

import com.glasser.domain.auth.entity.Coach;
import com.glasser.domain.auth.entity.Usuario;
import com.glasser.shared.error.TransicionDeEstadoInvalidaException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

/** Un alumno es un usuario con rol ALUMNO (1:1), vinculado a un único coach. */
@Entity
@Table(name = "alumno")
public class Alumno {

	public static final String ZONA_POR_DEFECTO = "America/Argentina/Buenos_Aires";

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "usuario_id", nullable = false, unique = true)
	private Usuario usuario;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "coach_id", nullable = false)
	private Coach coach;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private EstadoAlumno estado;

	@Column(name = "consentimiento_en")
	private Instant consentimientoEn;

	@Column(name = "creado_en", nullable = false)
	private Instant creadoEn;

	/** Zona IANA con la que se corta el día y la semana del alumno (racha). Ya validada por el servicio. */
	@Column(name = "zona_horaria", nullable = false)
	private String zonaHoraria = ZONA_POR_DEFECTO;

	protected Alumno() {
	}

	/** Se crea siempre en estado INVITADO; pasa a ACTIVO cuando acepta el consentimiento. */
	public Alumno(Usuario usuario, Coach coach, Instant creadoEn) {
		this.usuario = usuario;
		this.coach = coach;
		this.estado = EstadoAlumno.INVITADO;
		this.creadoEn = creadoEn;
	}

	public UUID getId() {
		return id;
	}

	public Usuario getUsuario() {
		return usuario;
	}

	public Coach getCoach() {
		return coach;
	}

	public EstadoAlumno getEstado() {
		return estado;
	}

	public Instant getConsentimientoEn() {
		return consentimientoEn;
	}

	public Instant getCreadoEn() {
		return creadoEn;
	}

	public String getZonaHoraria() {
		return zonaHoraria;
	}

	public void cambiarZonaHoraria(String zonaHoraria) {
		this.zonaHoraria = zonaHoraria;
	}

	/** Solo un alumno ACTIVO se puede pausar (lesión, vacaciones). */
	public void pausar() {
		if (this.estado != EstadoAlumno.ACTIVO) {
			throw new TransicionDeEstadoInvalidaException("pausar", this.estado.name());
		}
		this.estado = EstadoAlumno.PAUSADO;
	}

	/** Solo un alumno PAUSADO se puede reactivar. */
	public void reactivar() {
		if (this.estado != EstadoAlumno.PAUSADO) {
			throw new TransicionDeEstadoInvalidaException("reactivar", this.estado.name());
		}
		this.estado = EstadoAlumno.ACTIVO;
	}

	/** Se puede dar de baja desde cualquier estado menos BAJA: hacerlo dos veces sería un no-op silencioso. */
	public void darDeBaja() {
		if (this.estado == EstadoAlumno.BAJA) {
			throw new TransicionDeEstadoInvalidaException("dar de baja a", this.estado.name());
		}
		this.estado = EstadoAlumno.BAJA;
	}
}
