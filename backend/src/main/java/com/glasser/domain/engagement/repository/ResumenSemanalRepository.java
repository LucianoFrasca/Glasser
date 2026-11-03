package com.glasser.domain.engagement.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.engagement.entity.ResumenSemanal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ResumenSemanalRepository extends JpaRepository<ResumenSemanal, UUID> {

	Optional<ResumenSemanal> findByAlumnoIdAndSemanaInicio(UUID alumnoId, LocalDate semanaInicio);

	/** Entrenamientos finalizados de un rango de días locales con sus series y su volumen. */
	interface TotalesDeEntrenamiento {

		long getEntrenamientos();

		long getSeries();

		BigDecimal getVolumenKg();
	}

	/**
	 * Entrenamientos cuyo evento {@code ENTRENAMIENTO_FINALIZADO} cae en el rango de días locales (extremos incluidos),
	 * con las series de esos entrenamientos y la suma de peso por repeticiones. Un rango sin entrenamientos devuelve
	 * ceros. Usa el índice de eventos por alumno y fecha y la FK de series por entrenamiento.
	 */
	@Query(value = """
			SELECT COUNT(DISTINCT e.referencia_id) AS entrenamientos,
			       COUNT(s.id) AS series,
			       COALESCE(SUM(s.peso_kg * s.repeticiones), 0) AS volumenKg
			FROM evento_actividad e
			LEFT JOIN serie_realizada s ON s.entrenamiento_id = e.referencia_id
			WHERE e.alumno_id = :alumnoId AND e.tipo = 'ENTRENAMIENTO_FINALIZADO'
			  AND e.fecha_local BETWEEN :desde AND :hasta
			""", nativeQuery = true)
	TotalesDeEntrenamiento totalesDeEntrenamiento(@Param("alumnoId") UUID alumnoId, @Param("desde") LocalDate desde,
			@Param("hasta") LocalDate hasta);

	/**
	 * Guarda la foto de la semana (sin peso) salvo que ya exista (UNIQUE alumno + semana): con dos lecturas simultáneas gana la
	 * primera y la otra no escribe ni falla. Devuelve 1 si la creó y 0 si ya existía.
	 */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = """
			INSERT INTO resumen_semanal (id, alumno_id, semana_inicio, entrenamientos, series, volumen_kg,
			                             comidas_registradas, comidas_asignadas, racha_al_cierre, calculado_en)
			VALUES (:id, :alumnoId, :semanaInicio, :entrenamientos, :series, :volumenKg, :comidasRegistradas,
			        :comidasAsignadas, :rachaAlCierre, :calculadoEn)
			ON CONFLICT (alumno_id, semana_inicio) DO NOTHING
			""", nativeQuery = true)
	int insertarSiNoExiste(@Param("id") UUID id, @Param("alumnoId") UUID alumnoId,
			@Param("semanaInicio") LocalDate semanaInicio, @Param("entrenamientos") int entrenamientos,
			@Param("series") int series, @Param("volumenKg") BigDecimal volumenKg,
			@Param("comidasRegistradas") int comidasRegistradas, @Param("comidasAsignadas") int comidasAsignadas,
			@Param("rachaAlCierre") int rachaAlCierre, @Param("calculadoEn") Instant calculadoEn);
}
