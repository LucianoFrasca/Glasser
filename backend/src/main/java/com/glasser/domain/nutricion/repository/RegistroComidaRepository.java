package com.glasser.domain.nutricion.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.nutricion.entity.RegistroComida;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RegistroComidaRepository extends JpaRepository<RegistroComida, UUID> {

	/**
	 * Inserta el registro salvo que choque con una restricción única: el id ya existe (de este alumno o de otro) o
	 * ya hay un registro de esa comida y fecha para el alumno. Devuelve 1 si lo creó y 0 si no. Así dos POST
	 * simultáneos no se pisan ni abortan la transacción con una violación (en PostgreSQL esa violación impediría
	 * releer el existente). Es un INSERT y no un {@code save}: con un id asignado por el cliente, {@code save}
	 * hace un merge y pisaría el registro de otro.
	 */
	@Modifying
	@Query(value = """
			INSERT INTO registro_comida (id, alumno_id, comida_planificada_id, fecha, modalidad, creado_en)
			VALUES (:id, :alumnoId, :comidaId, :fecha, :modalidad, :creadoEn)
			ON CONFLICT DO NOTHING
			""", nativeQuery = true)
	int insertarSiNoExiste(@Param("id") UUID id, @Param("alumnoId") UUID alumnoId, @Param("comidaId") UUID comidaId,
			@Param("fecha") LocalDate fecha, @Param("modalidad") String modalidad,
			@Param("creadoEn") Instant creadoEn);

	/** Registro del alumno; el id ajeno no aparece. */
	@Query("""
			select r from RegistroComida r
			join fetch r.comida c
			join fetch c.dia d
			join fetch d.version
			where r.id = :id and r.alumno.id = :alumnoId
			""")
	Optional<RegistroComida> findByIdAndAlumnoId(@Param("id") UUID id, @Param("alumnoId") UUID alumnoId);

	boolean existsByAlumnoIdAndComidaIdAndFecha(UUID alumnoId, UUID comidaId, LocalDate fecha);

	/** Registros del alumno en el día; usa el índice por alumno y fecha. */
	long countByAlumnoIdAndFecha(UUID alumnoId, LocalDate fecha);

	/** Registros del alumno en la fecha, con su comida y versión en la misma consulta (sin N+1). */
	@Query("""
			select r from RegistroComida r
			join fetch r.comida c
			join fetch c.dia d
			join fetch d.version
			where r.alumno.id = :alumnoId and r.fecha = :fecha
			order by c.orden, r.id
			""")
	List<RegistroComida> findDelDia(@Param("alumnoId") UUID alumnoId, @Param("fecha") LocalDate fecha);
}
