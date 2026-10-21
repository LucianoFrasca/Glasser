package com.glasser.domain.ejercicio.service;

import java.util.List;
import java.util.UUID;

import com.glasser.domain.ejercicio.dto.EjercicioResponse;
import com.glasser.domain.ejercicio.dto.EjerciciosPaginaResponse;
import com.glasser.domain.ejercicio.dto.GrupoMuscularResponse;
import com.glasser.domain.ejercicio.entity.Ejercicio;
import com.glasser.domain.ejercicio.entity.GrupoMuscular;
import com.glasser.domain.ejercicio.repository.EjercicioRepository;
import com.glasser.domain.ejercicio.repository.GrupoMuscularRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Catálogo de ejercicios: es el mismo para todos, así que no hay dueño que validar. Lo leen el coach
 * y el alumno (el rol se exige en {@code SecurityConfig}).
 */
@Service
@Transactional(readOnly = true)
public class EjercicioService {

	/** Máximo de ejercicios por página; el controller rechaza con 400 un {@code size} mayor. */
	public static final int TAMANIO_MAXIMO = 50;

	/**
	 * Última página que se acepta; el controller rechaza con 400 una mayor. Sin tope, una página enorme
	 * desborda el offset de Spring Data y termina en un 500.
	 */
	public static final int PAGINA_MAXIMA = 1_000;

	private final GrupoMuscularRepository grupoMuscularRepository;
	private final EjercicioRepository ejercicioRepository;

	public EjercicioService(GrupoMuscularRepository grupoMuscularRepository,
			EjercicioRepository ejercicioRepository) {
		this.grupoMuscularRepository = grupoMuscularRepository;
		this.ejercicioRepository = ejercicioRepository;
	}

	public List<GrupoMuscularResponse> listarGruposMusculares() {
		return grupoMuscularRepository.findAllByOrderByNombreAsc().stream()
				.map(EjercicioService::aRespuesta)
				.toList();
	}

	/**
	 * @param q               texto a buscar en el nombre; null o en blanco no filtra
	 * @param grupoMuscularId grupo por el que filtrar; null no filtra y uno inexistente da una página vacía
	 */
	public EjerciciosPaginaResponse buscar(String q, UUID grupoMuscularId, int pagina, int tamanio) {
		String termino = q == null ? "" : q.strip();
		Page<Ejercicio> resultado = ejercicioRepository.buscar(termino, grupoMuscularId,
				PageRequest.of(pagina, tamanio));
		return new EjerciciosPaginaResponse(
				resultado.getContent().stream().map(EjercicioService::aRespuesta).toList(),
				resultado.getNumber(),
				resultado.getSize(),
				resultado.getTotalElements(),
				resultado.getTotalPages());
	}

	private static GrupoMuscularResponse aRespuesta(GrupoMuscular grupo) {
		return new GrupoMuscularResponse(grupo.getId(), grupo.getNombre());
	}

	private static EjercicioResponse aRespuesta(Ejercicio ejercicio) {
		return new EjercicioResponse(ejercicio.getId(), ejercicio.getNombre(),
				aRespuesta(ejercicio.getGrupoMuscular()));
	}
}
