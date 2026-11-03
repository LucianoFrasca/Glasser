package com.glasser.domain.engagement.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

class CalculadoraDeRachaTests {

	private static final LocalDate HOY = LocalDate.of(2026, 10, 30);

	private static LocalDate haceDias(int dias) {
		return HOY.minusDays(dias);
	}

	@Test
	void sinActividadLaRachaEsCeroYNoHayUltimoDiaNiRiesgo() {
		CalculadoraDeRacha.Racha racha = CalculadoraDeRacha.calcular(List.of(), HOY);

		assertThat(racha).isEqualTo(new CalculadoraDeRacha.Racha(0, 0, null, false));
	}

	@Test
	void diasConsecutivosHastaHoySumanYNoEstanEnRiesgo() {
		CalculadoraDeRacha.Racha racha = CalculadoraDeRacha.calcular(List.of(haceDias(2), haceDias(1), HOY), HOY);

		assertThat(racha.actual()).isEqualTo(3);
		assertThat(racha.maxima()).isEqualTo(3);
		assertThat(racha.ultimaActividad()).isEqualTo(HOY);
		assertThat(racha.enRiesgoHoy()).isFalse();
	}

	@Test
	void unDiaSinActividadEntreDosDiasConActividadNoCortaLaRachaYElDiaDeGraciaNoSuma() {
		CalculadoraDeRacha.Racha racha = CalculadoraDeRacha.calcular(List.of(haceDias(4), haceDias(2), HOY), HOY);

		assertThat(racha.actual()).isEqualTo(3);
		assertThat(racha.maxima()).isEqualTo(3);
	}

	@Test
	void dosDiasSeguidosSinActividadCortanLaRachaPeroLaMaximaQueda() {
		CalculadoraDeRacha.Racha racha = CalculadoraDeRacha.calcular(
				List.of(haceDias(10), haceDias(9), haceDias(8), haceDias(7), HOY), HOY);

		assertThat(racha.actual()).isEqualTo(1);
		assertThat(racha.maxima()).isEqualTo(4);
	}

	@Test
	void ayerConActividadYHoyPendienteMantieneLaRachaEnRiesgo() {
		CalculadoraDeRacha.Racha racha = CalculadoraDeRacha.calcular(List.of(haceDias(2), haceDias(1)), HOY);

		assertThat(racha.actual()).isEqualTo(2);
		assertThat(racha.enRiesgoHoy()).isTrue();
		assertThat(racha.ultimaActividad()).isEqualTo(haceDias(1));
	}

	@Test
	void conElDiaDeGraciaYaGastadoAntesDeHoyLaRachaSigueVivaPeroEnRiesgo() {
		CalculadoraDeRacha.Racha racha = CalculadoraDeRacha.calcular(List.of(haceDias(3), haceDias(2)), HOY);

		assertThat(racha.actual()).isEqualTo(2);
		assertThat(racha.enRiesgoHoy()).isTrue();
	}

	@Test
	void conDosDiasSinActividadHastaHoyLaRachaVigenteEsCeroSinRiesgoYLaMaximaQueda() {
		CalculadoraDeRacha.Racha racha = CalculadoraDeRacha.calcular(List.of(haceDias(4), haceDias(3)), HOY);

		assertThat(racha.actual()).isZero();
		assertThat(racha.maxima()).isEqualTo(2);
		assertThat(racha.enRiesgoHoy()).isFalse();
		assertThat(racha.ultimaActividad()).isEqualTo(haceDias(3));
	}
}
