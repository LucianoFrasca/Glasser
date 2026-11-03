package com.glasser.shared.security;

import java.time.Duration;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.TimeMeter;

/**
 * Contadores de pedidos en memoria, uno por clave (grupo + IP o usuario). Cada contador es un bucket de
 * Bucket4j que se recarga de forma continua. Viven en un cache de Caffeine acotado por cantidad y por
 * inactividad, así un atacante que cambia de clave no hace crecer la memoria sin límite. Un contador que
 * expira ya estaba recargado del todo si la expiración supera el tiempo de recarga, así que descartarlo
 * no regala cupo. Es por instancia: con varias réplicas, cada una cuenta aparte (D-182).
 */
public class RateLimiter {

	/**
	 * @param capacidad        pedidos que se pueden acumular (ráfaga máxima)
	 * @param recargaPorMinuto pedidos que se recuperan por minuto
	 */
	public record Limite(int capacidad, int recargaPorMinuto) {
	}

	private final Cache<String, Bucket> contadores;
	private final TimeMeter reloj;

	public RateLimiter(int maxContadores, Duration expiracion, TimeMeter reloj, Ticker ticker) {
		this.reloj = reloj;
		this.contadores = Caffeine.newBuilder()
				.maximumSize(maxContadores)
				.expireAfterAccess(expiracion)
				.ticker(ticker)
				.build();
	}

	/**
	 * Intenta consumir un pedido de la clave.
	 *
	 * @return 0 si el pedido pasa; si no, los segundos (al menos 1) que faltan para que haya cupo
	 */
	public long consumir(String clave, Limite limite) {
		Bucket bucket = contadores.get(clave, k -> Bucket.builder()
				.addLimit(l -> l.capacity(limite.capacidad())
						.refillGreedy(limite.recargaPorMinuto(), Duration.ofMinutes(1)))
				.withCustomTimePrecision(reloj)
				.build());
		ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
		if (probe.isConsumed()) {
			return 0;
		}
		return Math.max(1, Duration.ofNanos(probe.getNanosToWaitForRefill()).plusMillis(999).toSeconds());
	}

	/** Devuelve el pedido que consumió {@link #consumir}: un contador que ya expiró estaba lleno, no hace falta nada. */
	public void devolver(String clave) {
		Bucket bucket = contadores.getIfPresent(clave);
		if (bucket != null) {
			bucket.addTokens(1);
		}
	}
}
