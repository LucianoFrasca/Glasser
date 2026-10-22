package com.glasser.domain.entrenamiento.entity;

import java.time.Instant;
import java.util.UUID;

import com.glasser.domain.alumno.entity.Alumno;
import com.glasser.domain.rutina.entity.DiaRutina;
import com.glasser.domain.rutina.entity.VersionRutina;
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
 * Sesión de entrenamiento de un alumno. Su id lo genera el cliente (clave de idempotencia) y apunta a
 * la versión de rutina con la que se hizo (regla 4), que se deriva del día. Se inserta con
 * {@code EntrenamientoRepository.insertarSiNoExiste}; lo único que cambia después es que se la finaliza
 * una vez, con {@link #finalizar(Instant)}.
 */
@Entity
@Table(name = "entrenamiento_realizado")
public class EntrenamientoRealizado {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "alumno_id", nullable = false, updatable = false)
	private Alumno alumno;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "version_rutina_id", nullable = false, updatable = false)
	private VersionRutina version;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "dia_rutina_id", nullable = false, updatable = false)
	private DiaRutina dia;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private EstadoEntrenamiento estado;

	@Column(name = "iniciado_en", nullable = false, updatable = false)
	private Instant iniciadoEn;

	/** null mientras la sesión está EN_CURSO. */
	@Column(name = "finalizado_en")
	private Instant finalizadoEn;

	@Column(name = "creado_en", nullable = false, updatable = false)
	private Instant creadoEn;

	protected EntrenamientoRealizado() {
	}

	public UUID getId() {
		return id;
	}

	public Alumno getAlumno() {
		return alumno;
	}

	public VersionRutina getVersion() {
		return version;
	}

	public DiaRutina getDia() {
		return dia;
	}

	public EstadoEntrenamiento getEstado() {
		return estado;
	}

	public Instant getIniciadoEn() {
		return iniciadoEn;
	}

	public Instant getFinalizadoEn() {
		return finalizadoEn;
	}

	public Instant getCreadoEn() {
		return creadoEn;
	}

	/** Cierra la sesión. Una sesión ya finalizada no se puede volver a finalizar ni reabrir. */
	public void finalizar(Instant momento) {
		if (estado == EstadoEntrenamiento.FINALIZADO) {
			throw new IllegalStateException("El entrenamiento " + id + " ya está finalizado.");
		}
		this.estado = EstadoEntrenamiento.FINALIZADO;
		this.finalizadoEn = momento;
	}
}
