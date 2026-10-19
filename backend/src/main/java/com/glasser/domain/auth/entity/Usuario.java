package com.glasser.domain.auth.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "usuario")
public class Usuario {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(nullable = false, unique = true, columnDefinition = "citext")
	private String email;

	@Column(name = "password_hash", nullable = false)
	private String passwordHash;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private Rol rol;

	@Column(nullable = false)
	private String nombre;

	@Column(name = "creado_en", nullable = false)
	private Instant creadoEn;

	protected Usuario() {
	}

	public Usuario(String email, String passwordHash, Rol rol, String nombre, Instant creadoEn) {
		this.email = email;
		this.passwordHash = passwordHash;
		this.rol = rol;
		this.nombre = nombre;
		this.creadoEn = creadoEn;
	}

	public UUID getId() {
		return id;
	}

	public String getEmail() {
		return email;
	}

	public String getPasswordHash() {
		return passwordHash;
	}

	public Rol getRol() {
		return rol;
	}

	public String getNombre() {
		return nombre;
	}

	public Instant getCreadoEn() {
		return creadoEn;
	}
}
