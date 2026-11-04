package com.glasser.domain.progreso.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.glasser.config.ProgresoProperties;
import com.glasser.domain.progreso.repository.FotoProgresoRepository;
import com.glasser.domain.progreso.storage.AlmacenDeArchivos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Borra los archivos de fotos que quedaron sin dueño (datos de salud en disco, RNF-29): restos de un rollback cuyo
 * borrado falló o de una caída del proceso, y los temporales {@code subida-*.tmp}. Es conservador: solo mira
 * archivos con más de {@code huerfanosAntiguedadMinutos} (una subida en curso guarda el archivo segundos antes de
 * insertar la fila) y nunca borra uno que tenga fila. Corre un minuto después de arrancar y periódicamente. Solo
 * loguea cuántos borró, nunca nombres.
 */
@Service
public class BarridoDeFotosHuerfanas {

	private static final Logger log = LoggerFactory.getLogger(BarridoDeFotosHuerfanas.class);
	private static final int LOTE = 500;

	private final AlmacenDeArchivos almacen;
	private final FotoProgresoRepository fotoRepository;
	private final ProgresoProperties properties;
	private final Clock clock;

	public BarridoDeFotosHuerfanas(AlmacenDeArchivos almacen, FotoProgresoRepository fotoRepository,
			ProgresoProperties properties, Clock clock) {
		this.almacen = almacen;
		this.fotoRepository = fotoRepository;
		this.properties = properties;
		this.clock = clock;
	}

	@Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT${glasser.progreso.huerfanos-barrido-minutos}M")
	void barrerPeriodicamente() {
		int borrados = barrer();
		if (borrados > 0) {
			log.info("Barrido de fotos: se borraron {} archivos sin dueño", borrados);
		}
	}

	/** @return cuántos archivos (fotos sin fila y temporales) se borraron */
	public int barrer() {
		Instant limite = clock.instant().minus(Duration.ofMinutes(properties.huerfanosAntiguedadMinutos()));
		int borrados = almacen.borrarTemporalesAnterioresA(limite);
		List<UUID> candidatos = almacen.listarAnterioresA(limite);
		for (int desde = 0; desde < candidatos.size(); desde += LOTE) {
			List<UUID> lote = candidatos.subList(desde, Math.min(desde + LOTE, candidatos.size()));
			Set<UUID> conFila = new HashSet<>(fotoRepository.archivosConFila(lote));
			for (UUID archivo : lote) {
				if (!conFila.contains(archivo)) {
					almacen.borrar(archivo);
					borrados++;
				}
			}
		}
		return borrados;
	}
}
