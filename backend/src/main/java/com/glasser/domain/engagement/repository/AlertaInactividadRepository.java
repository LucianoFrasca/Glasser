package com.glasser.domain.engagement.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.engagement.entity.AlertaInactividad;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AlertaInactividadRepository extends JpaRepository<AlertaInactividad, UUID> {

	/**
	 * Inserta de una vez todas las alertas candidatas (los arrays van en paralelo, una posición por alerta) salvo las
	 * que ya existen para su (alumno, tipo, semana), sea cual sea su estado: una VISTA no se regenera. Es un
	 * INSERT ... ON CONFLICT DO NOTHING en una sola sentencia, así dos lecturas simultáneas del tablero no se pisan
	 * ni abortan la transacción. Devuelve cuántas creó.
	 */
	@Modifying(flushAutomatically = true)
	@Query(value = """
			INSERT INTO alerta_inactividad (id, alumno_id, tipo, semana_inicio, estado, creada_en, valor)
			SELECT t.id, t.alumno_id, t.tipo, t.semana_inicio, 'ABIERTA', :creadaEn, t.valor
			FROM unnest(CAST(:ids AS uuid[]), CAST(:alumnoIds AS uuid[]), CAST(:tipos AS varchar[]),
			            CAST(:semanas AS date[]), CAST(:valores AS integer[]))
			     AS t(id, alumno_id, tipo, semana_inicio, valor)
			ON CONFLICT (alumno_id, tipo, semana_inicio) DO NOTHING
			""", nativeQuery = true)
	int insertarSiNoExisten(@Param("ids") UUID[] ids, @Param("alumnoIds") UUID[] alumnoIds,
			@Param("tipos") String[] tipos, @Param("semanas") LocalDate[] semanas, @Param("valores") Integer[] valores,
			@Param("creadaEn") Instant creadaEn);

	/** Alertas abiertas de esos alumnos, de la más nueva a la más vieja. */
	@Query("""
			select a from AlertaInactividad a
			join fetch a.alumno
			where a.alumno.id in :alumnoIds and a.estado = com.glasser.domain.engagement.entity.EstadoAlerta.ABIERTA
			order by a.semanaInicio desc, a.tipo
			""")
	List<AlertaInactividad> findAbiertasDe(@Param("alumnoIds") Collection<UUID> alumnoIds);

	/** Las últimas alertas del alumno, de cualquier estado, de la más nueva a la más vieja. */
	List<AlertaInactividad> findByAlumnoIdOrderBySemanaInicioDescCreadaEnDescTipoAsc(UUID alumnoId, Limit limite);

	/**
	 * Pasa a VISTA solo si sigue ABIERTA, en una sentencia atómica: con dos pedidos simultáneos uno solo escribe
	 * {@code vista_en} y el otro devuelve 0 sin pisarlo. Devuelve cuántas filas cambió.
	 */
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("""
			update AlertaInactividad a set a.estado = com.glasser.domain.engagement.entity.EstadoAlerta.VISTA,
			a.vistaEn = :vistaEn
			where a.id = :id and a.estado = com.glasser.domain.engagement.entity.EstadoAlerta.ABIERTA
			""")
	int marcarVistaSiAbierta(@Param("id") UUID id, @Param("vistaEn") Instant vistaEn);

	/** Resuelve el aislamiento: la alerta tiene que ser de ese alumno y el alumno de ese coach. */
	Optional<AlertaInactividad> findByIdAndAlumnoIdAndAlumnoCoachId(UUID id, UUID alumnoId, UUID coachId);
}
