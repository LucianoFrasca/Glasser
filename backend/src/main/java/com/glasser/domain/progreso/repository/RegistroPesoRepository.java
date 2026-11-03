package com.glasser.domain.progreso.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.progreso.entity.RegistroPeso;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RegistroPesoRepository extends JpaRepository<RegistroPeso, UUID> {

	/**
	 * Guarda el peso del día: lo crea o, si el alumno ya tenía uno esa fecha, lo reemplaza (la última
	 * escritura gana, una sola fila). Es un solo INSERT ... ON CONFLICT y no un {@code save}: con un id
	 * asignado por el cliente, {@code save} hace un merge y dos pedidos simultáneos no se resolverían bien.
	 * El id de la fila pasa a ser el del último pedido. No cubre un {@code id} que ya existe en otra fecha o
	 * de otro alumno: eso lo descarta el service antes.
	 */
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query(value = """
			INSERT INTO registro_peso (id, alumno_id, fecha, kg, creado_en, actualizado_en)
			VALUES (:id, :alumnoId, :fecha, :kg, :ahora, :ahora)
			ON CONFLICT (alumno_id, fecha)
			DO UPDATE SET id = EXCLUDED.id, kg = EXCLUDED.kg, actualizado_en = EXCLUDED.actualizado_en
			""", nativeQuery = true)
	int guardar(@Param("id") UUID id, @Param("alumnoId") UUID alumnoId, @Param("fecha") LocalDate fecha,
			@Param("kg") BigDecimal kg, @Param("ahora") Instant ahora);

	boolean existsByAlumnoIdAndFecha(UUID alumnoId, LocalDate fecha);

	/** Pesos del alumno en el rango (extremos incluidos), del más viejo al más nuevo; usa el UNIQUE por alumno y fecha. */
	List<RegistroPeso> findByAlumnoIdAndFechaBetweenOrderByFecha(UUID alumnoId, LocalDate desde, LocalDate hasta);

	/** El peso más reciente del alumno dentro del rango (extremos incluidos), si hay alguno. */
	Optional<RegistroPeso> findFirstByAlumnoIdAndFechaBetweenOrderByFechaDesc(UUID alumnoId, LocalDate desde,
			LocalDate hasta);

	/** El peso más reciente del alumno anterior a esa fecha, sin límite de antigüedad. */
	Optional<RegistroPeso> findFirstByAlumnoIdAndFechaLessThanOrderByFechaDesc(UUID alumnoId, LocalDate antesDe);

	/** Borra el peso del alumno en esa fecha y devuelve cuántas filas borró (0 si no había). */
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("delete from RegistroPeso r where r.alumno.id = :alumnoId and r.fecha = :fecha")
	int borrar(@Param("alumnoId") UUID alumnoId, @Param("fecha") LocalDate fecha);
}
