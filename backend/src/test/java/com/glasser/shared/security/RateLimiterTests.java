package com.glasser.shared.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import com.github.benmanes.caffeine.cache.Ticker;
import io.github.bucket4j.TimeMeter;
import org.junit.jupiter.api.Test;

class RateLimiterTests {

	/** Reloj manual compartido por Bucket4j y Caffeine, para probar la recarga y la expiración sin dormir. */
	private static final class RelojManual implements TimeMeter, Ticker {

		private long nanos;

		void avanzar(Duration duracion) {
			nanos += duracion.toNanos();
		}

		@Override
		public long currentTimeNanos() {
			return nanos;
		}

		@Override
		public boolean isWallClockBased() {
			return false;
		}

		@Override
		public long read() {
			return nanos;
		}
	}

	private static final RateLimiter.Limite DIEZ_POR_MINUTO = new RateLimiter.Limite(10, 10);

	private final RelojManual reloj = new RelojManual();
	private final RateLimiter limiter = new RateLimiter(100, Duration.ofMinutes(10), reloj, reloj);

	@Test
	void pasanLosPedidosHastaElTopeYElSiguienteSeRechazaConLosSegundosDeEspera() {
		for (int i = 0; i < 10; i++) {
			assertThat(limiter.consumir("ip-a", DIEZ_POR_MINUTO)).isZero();
		}

		assertThat(limiter.consumir("ip-a", DIEZ_POR_MINUTO)).isBetween(1L, 6L);
	}

	@Test
	void unaClaveAgotadaNoConsumeElCupoDeOtra() {
		for (int i = 0; i < 10; i++) {
			limiter.consumir("usuario-a", DIEZ_POR_MINUTO);
		}

		assertThat(limiter.consumir("usuario-a", DIEZ_POR_MINUTO)).isPositive();
		assertThat(limiter.consumir("usuario-b", DIEZ_POR_MINUTO)).isZero();
	}

	@Test
	void elCupoSeRecuperaConElPasoDelTiempo() {
		for (int i = 0; i < 10; i++) {
			limiter.consumir("ip-a", DIEZ_POR_MINUTO);
		}
		assertThat(limiter.consumir("ip-a", DIEZ_POR_MINUTO)).isPositive();

		reloj.avanzar(Duration.ofSeconds(7));

		assertThat(limiter.consumir("ip-a", DIEZ_POR_MINUTO)).isZero();
	}

	@Test
	void laRafagaPermiteAcumularMasQueElRitmoSostenido() {
		RateLimiter.Limite conRafaga = new RateLimiter.Limite(300, 120);

		for (int i = 0; i < 300; i++) {
			assertThat(limiter.consumir("sync", conRafaga)).isZero();
		}
		assertThat(limiter.consumir("sync", conRafaga)).isPositive();
	}

	@Test
	void unContadorInactivoExpiraYLaClaveEmpiezaDeNuevo() {
		RateLimiter conExpiracionCorta = new RateLimiter(100, Duration.ofMinutes(1), reloj, reloj);
		for (int i = 0; i < 10; i++) {
			conExpiracionCorta.consumir("ip-a", new RateLimiter.Limite(10, 1));
		}
		assertThat(conExpiracionCorta.consumir("ip-a", new RateLimiter.Limite(10, 1))).isPositive();

		reloj.avanzar(Duration.ofMinutes(2));

		assertThat(conExpiracionCorta.consumir("ip-a", new RateLimiter.Limite(10, 1))).isZero();
	}
}
