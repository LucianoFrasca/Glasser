package com.glasser.domain.nutricion.service;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Códigos de barras que Open Food Facts no devolvió, recordados un rato para no volver a consultarlos
 * en cada escaneo. Está en memoria y acotada: al llenarse descarta el más viejo. Se pierde al reiniciar,
 * que es aceptable: solo evita consultas repetidas.
 */
final class CodigosSinResultado {

	private final Duration vigencia;
	private final Map<String, Instant> vencimientos;

	CodigosSinResultado(Duration vigencia, int capacidad) {
		this.vigencia = vigencia;
		this.vencimientos = new LinkedHashMap<>() {
			@Override
			protected boolean removeEldestEntry(Map.Entry<String, Instant> eldest) {
				return size() > capacidad;
			}
		};
	}

	synchronized boolean contiene(String codigo, Instant ahora) {
		Instant vencimiento = vencimientos.get(codigo);
		if (vencimiento == null) {
			return false;
		}
		if (!ahora.isBefore(vencimiento)) {
			vencimientos.remove(codigo);
			return false;
		}
		return true;
	}

	synchronized void recordar(String codigo, Instant ahora) {
		vencimientos.remove(codigo);
		vencimientos.put(codigo, ahora.plus(vigencia));
	}
}
