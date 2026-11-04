package com.glasser.domain.progreso.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.progreso.entity.FotoProgreso;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FotoProgresoRepository extends JpaRepository<FotoProgreso, UUID> {

	/**
	 * Inserta los metadatos salvo que el id ya exista. Devuelve 1 si los creó y 0 si el id ya estaba: así dos
	 * PUT simultáneos con el mismo id no rompen la transacción con una violación de la PK (en PostgreSQL esa
	 * violación la deja abortada y no se podría releer la existente).
	 */
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query(value = """
			INSERT INTO foto_progreso (id, alumno_id, fecha, archivo, bytes, creado_en)
			VALUES (:id, :alumnoId, :fecha, :archivo, :bytes, :creadoEn)
			ON CONFLICT (id) DO NOTHING
			""", nativeQuery = true)
	int insertarSiNoExiste(@Param("id") UUID id, @Param("alumnoId") UUID alumnoId, @Param("fecha") LocalDate fecha,
			@Param("archivo") UUID archivo, @Param("bytes") int bytes, @Param("creadoEn") Instant creadoEn);

	/** La foto del alumno; una ajena no aparece, igual que una inexistente. */
	Optional<FotoProgreso> findByIdAndAlumnoId(UUID id, UUID alumnoId);

	long countByAlumnoId(UUID alumnoId);

	/** De los archivos recibidos, los que tienen una fila de foto: el resto no tiene dueño. */
	@Query("select f.archivo from FotoProgreso f where f.archivo in :archivos")
	List<UUID> archivosConFila(@Param("archivos") Collection<UUID> archivos);

	/** Fotos del alumno, la más reciente primero; usa el índice por alumno y fecha. */
	List<FotoProgreso> findByAlumnoIdOrderByFechaDescCreadoEnDesc(UUID alumnoId);
}
