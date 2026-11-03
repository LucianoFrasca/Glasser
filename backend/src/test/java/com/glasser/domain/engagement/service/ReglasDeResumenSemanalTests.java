package com.glasser.domain.engagement.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class ReglasDeResumenSemanalTests {

	/** Martes 2026-11-03: la semana en curso empezó el lunes 2026-11-02. */
	private static final LocalDate HOY = LocalDate.of(2026, 11, 3);
	private static final LocalDate LUNES_ACTUAL = LocalDate.of(2026, 11, 2);
	/** Consentimiento viejo: no limita nada en estos casos. */
	private static final LocalDate CONSENTIMIENTO_VIEJO = LocalDate.of(2026, 1, 1);

	@Test
	void laUltimaSemanaCerradaEsLaDelLunesAnteriorAlActual() {
		assertThat(ReglasDeResumenSemanal.ultimaSemanaCerrada(HOY)).isEqualTo(LocalDate.of(2026, 10, 26));
		// Un domingo todavía pertenece a la semana en curso: la cerrada es la anterior.
		assertThat(ReglasDeResumenSemanal.ultimaSemanaCerrada(LocalDate.of(2026, 11, 8)))
				.isEqualTo(LocalDate.of(2026, 10, 26));
	}

	@Test
	void unaSemanaCerradaTieneResumen() {
		assertThat(ReglasDeResumenSemanal.hayResumen(LocalDate.of(2026, 10, 26), HOY, CONSENTIMIENTO_VIEJO)).isTrue();
	}

	@Test
	void laSemanaEnCursoYLasFuturasNoTienenResumen() {
		assertThat(ReglasDeResumenSemanal.hayResumen(LUNES_ACTUAL, HOY, CONSENTIMIENTO_VIEJO)).isFalse();
		assertThat(ReglasDeResumenSemanal.hayResumen(LUNES_ACTUAL.plusWeeks(1), HOY, CONSENTIMIENTO_VIEJO)).isFalse();
	}

	@Test
	void elLunesDeHaceDocesSemanasEntraYElDeHaceTreceNo() {
		assertThat(ReglasDeResumenSemanal.hayResumen(LUNES_ACTUAL.minusWeeks(12), HOY, CONSENTIMIENTO_VIEJO)).isTrue();
		assertThat(ReglasDeResumenSemanal.hayResumen(LUNES_ACTUAL.minusWeeks(13), HOY, CONSENTIMIENTO_VIEJO)).isFalse();
	}

	@Test
	void unaSemanaAnteriorAlConsentimientoNoTieneResumenPeroLaDelConsentimientoSi() {
		// Consentimiento el miércoles 2026-10-21: su semana empezó el lunes 2026-10-19.
		LocalDate consentimiento = LocalDate.of(2026, 10, 21);

		assertThat(ReglasDeResumenSemanal.hayResumen(LocalDate.of(2026, 10, 12), HOY, consentimiento)).isFalse();
		assertThat(ReglasDeResumenSemanal.hayResumen(LocalDate.of(2026, 10, 19), HOY, consentimiento)).isTrue();
	}

	@Test
	void laFotoSeGuardaDesdeElMiercolesSiguienteAlCierreYNoAntes() {
		LocalDate lunes = LocalDate.of(2026, 10, 26);

		assertThat(ReglasDeResumenSemanal.sePuedeGuardar(lunes, LocalDate.of(2026, 11, 2))).isFalse();
		assertThat(ReglasDeResumenSemanal.sePuedeGuardar(lunes, LocalDate.of(2026, 11, 3))).isFalse();
		assertThat(ReglasDeResumenSemanal.sePuedeGuardar(lunes, LocalDate.of(2026, 11, 4))).isTrue();
		assertThat(ReglasDeResumenSemanal.sePuedeGuardar(lunes, LocalDate.of(2026, 11, 20))).isTrue();
	}
}
