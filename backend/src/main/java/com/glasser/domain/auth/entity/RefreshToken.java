package com.glasser.domain.auth.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Refresh token persistido por su hash SHA-256. Se usa una sola vez: al rotarlo queda revocado. */
@Entity
@Table(name = "refresh_token")
public class RefreshToken {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "usuario_id", nullable = false)
	private Usuario usuario;

	@Column(nullable = false, unique = true, length = 64)
	private String hash;

	@Column(name = "expira_en", nullable = false)
	private Instant expiraEn;

	@Column(name = "revocado_en")
	private Instant revocadoEn;

	@Column(name = "creado_en", nullable = false)
	private Instant creadoEn;

	protected RefreshToken() {
	}

	public RefreshToken(Usuario usuario, String hash, Instant expiraEn, Instant creadoEn) {
		this.usuario = usuario;
		this.hash = hash;
		this.expiraEn = expiraEn;
		this.creadoEn = creadoEn;
	}

	public UUID getId() {
		return id;
	}

	public Usuario getUsuario() {
		return usuario;
	}

	public String getHash() {
		return hash;
	}

	public Instant getExpiraEn() {
		return expiraEn;
	}

	public Instant getRevocadoEn() {
		return revocadoEn;
	}

	public boolean estaRevocado() {
		return revocadoEn != null;
	}

	public boolean estaVencido(Instant ahora) {
		return !expiraEn.isAfter(ahora);
	}

	public void revocar(Instant ahora) {
		this.revocadoEn = ahora;
	}
}
