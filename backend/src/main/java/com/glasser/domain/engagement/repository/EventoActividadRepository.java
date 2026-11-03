package com.glasser.domain.engagement.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import com.glasser.domain.engagement.entity.EventoActividad;
import com.glasser.domain.engagement.entity.TipoEvento;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EventoActividadRepository extends JpaRepository<EventoActividad, UUID> {

	/**
	 * Inserta el evento salvo que ese registro de origen ya haya generado uno (UNIQUE tipo + referencia): un
	 * reintento no duplica. Devuelve 1 si lo creó y 0 si ya existía. Es un INSERT ... ON CONFLICT y no un
	 * {@code save}, igual que el resto de las altas idempotentes (D-10).
	 */
	@Modifying(flushAutomatically = true)
	@Query(value = """
			INSERT INTO evento_actividad (id, alumno_id, tipo, referencia_id, ocurrido_en, fecha_local)
			VALUES (:id, :alumnoId, :tipo, :referenciaId, :ocurridoEn, :fechaLocal)
			ON CONFLICT (tipo, referencia_id) DO NOTHING
			""", nativeQuery = true)
	int insertarSiNoExiste(@Param("id") UUID id, @Param("alumnoId") UUID alumnoId, @Param("tipo") String tipo,
			@Param("referenciaId") UUID referenciaId, @Param("ocurridoEn") Instant ocurridoEn,
			@Param("fechaLocal") LocalDate fechaLocal);

	/** Días locales distintos del alumno con eventos de esos tipos hasta {@code hasta}, del más viejo al más nuevo. */
	@Query("""
			select distinct e.fechaLocal from EventoActividad e
			where e.alumno.id = :alumnoId and e.tipo in :tipos and e.fechaLocal <= :hasta
			order by e.fechaLocal
			""")
	List<LocalDate> fechasConActividad(@Param("alumnoId") UUID alumnoId, @Param("tipos") Collection<TipoEvento> tipos,
			@Param("hasta") LocalDate hasta);

	/** Eventos de un tipo del alumno en un rango de días locales (extremos incluidos). */
	long countByAlumnoIdAndTipoAndFechaLocalBetween(UUID alumnoId, TipoEvento tipo, LocalDate desde, LocalDate hasta);

	/** Cantidad de eventos de un alumno en un día local, para armar racha y conteos semanales de varios alumnos. */
	record ActividadDelDia(UUID alumnoId, TipoEvento tipo, LocalDate fecha, long cantidad) {
	}

	/**
	 * Resumen por alumno, tipo y día local de todos esos alumnos desde {@code desde} (inclusive) en una sola consulta
	 * agregada (tablero del coach, sin N+1). Acotado por fecha para que el costo de leer el tablero no crezca con el
	 * historial (D-162). Usa el índice por alumno y fecha.
	 */
	@Query("""
			select new com.glasser.domain.engagement.repository.EventoActividadRepository$ActividadDelDia(
				e.alumno.id, e.tipo, e.fechaLocal, count(e))
			from EventoActividad e
			where e.alumno.id in :alumnoIds and e.tipo in :tipos and e.fechaLocal >= :desde
			group by e.alumno.id, e.tipo, e.fechaLocal
			""")
	List<ActividadDelDia> resumenPorDia(@Param("alumnoIds") Collection<UUID> alumnoIds,
			@Param("tipos") Collection<TipoEvento> tipos, @Param("desde") LocalDate desde);
}
