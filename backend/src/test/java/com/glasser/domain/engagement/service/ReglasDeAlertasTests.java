package com.glasser.domain.engagement.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import com.glasser.domain.engagement.entity.TipoAlerta;
import com.glasser.domain.engagement.service.ReglasDeAlertas.Candidata;
import com.glasser.domain.engagement.service.ReglasDeAlertas.Situacion;
import org.junit.jupiter.api.Test;

class ReglasDeAlertasTests {

	private static final LocalDate LUNES = LocalDate.of(2026, 10, 26);
	private static final LocalDate MIERCOLES = LUNES.plusDays(2);
	private static final LocalDate JUEVES = LUNES.plusDays(3);
	private static final LocalDate DOMINGO = LUNES.plusDays(6);

	private static List<TipoAlerta> tipos(Situacion situacion) {
		return ReglasDeAlertas.evaluar(situacion).stream().map(Candidata::tipo).toList();
	}

	@Test
	void conDosDiasSinActividadNoHayInactividadYConTresSi() {
		Situacion dosDias = new Situacion(JUEVES, JUEVES.minusDays(2), LUNES, 1, 1);
		Situacion tresDias = new Situacion(JUEVES, JUEVES.minusDays(3), LUNES, 1, 1);

		assertThat(ReglasDeAlertas.inactivo(dosDias)).isFalse();
		assertThat(tipos(dosDias)).isEmpty();
		assertThat(ReglasDeAlertas.inactivo(tresDias)).isTrue();
		assertThat(ReglasDeAlertas.evaluar(tresDias)).containsExactly(new Candidata(TipoAlerta.INACTIVIDAD, LUNES, 3));
	}

	@Test
	void sinActividadNuncaLaInactividadSeCuentaDesdeElConsentimiento() {
		Situacion recienLlegado = new Situacion(MIERCOLES, null, MIERCOLES.minusDays(1), 0, 0);
		Situacion hace4Dias = new Situacion(MIERCOLES, null, MIERCOLES.minusDays(4), 0, 0);

		assertThat(ReglasDeAlertas.inactivo(recienLlegado)).isFalse();
		assertThat(ReglasDeAlertas.evaluar(hace4Dias)).containsExactly(new Candidata(TipoAlerta.INACTIVIDAD, LUNES, 4));
	}

	@Test
	void sinEntrenarSoloAlertaDesdeElJuevesYSoloConCeroEntrenamientosEnLaSemana() {
		assertThat(tipos(new Situacion(MIERCOLES, MIERCOLES, LUNES, 0, 1))).isEmpty();
		assertThat(ReglasDeAlertas.evaluar(new Situacion(JUEVES, JUEVES, LUNES, 0, 1)))
				.containsExactly(new Candidata(TipoAlerta.SIN_ENTRENAR, LUNES, null));
		assertThat(ReglasDeAlertas.evaluar(new Situacion(DOMINGO, DOMINGO, LUNES, 0, 1)))
				.containsExactly(new Candidata(TipoAlerta.SIN_ENTRENAR, LUNES, null));
		assertThat(tipos(new Situacion(JUEVES, JUEVES, LUNES, 1, 1))).isEmpty();
	}

	@Test
	void rachaPerdidaRequiereUnaRachaDeAlMenosTresDiasYQueSeHayaCortado() {
		LocalDate hoy = LocalDate.of(2026, 10, 30);
		LocalDate ultima = hoy.minusDays(3);

		assertThat(tipos(new Situacion(hoy, ultima, LUNES, 1, 3))).contains(TipoAlerta.RACHA_PERDIDA);
		// Racha de 2 días: se corta, pero no llegó al mínimo.
		assertThat(tipos(new Situacion(hoy, ultima, LUNES, 1, 2))).doesNotContain(TipoAlerta.RACHA_PERDIDA);
		// Racha de 3 días que sigue vigente (un día de gracia): no se cortó.
		assertThat(tipos(new Situacion(hoy, hoy.minusDays(2), LUNES, 1, 3))).doesNotContain(TipoAlerta.RACHA_PERDIDA);
		// Nunca hubo actividad: no hay racha que perder.
		assertThat(tipos(new Situacion(hoy, null, hoy.minusDays(10), 0, 0))).doesNotContain(TipoAlerta.RACHA_PERDIDA);
	}

	@Test
	void rachaPerdidaTieneLaClaveDeLaSemanaDeLaUltimaActividadYLlevaElLargoDeLaRacha() {
		LocalDate hoy = LocalDate.of(2026, 11, 2);
		LocalDate ultima = LocalDate.of(2026, 10, 30);

		List<Candidata> candidatas = ReglasDeAlertas.evaluar(new Situacion(hoy, ultima, LUNES, 1, 5));

		assertThat(candidatas).contains(new Candidata(TipoAlerta.RACHA_PERDIDA, LUNES, 5),
				new Candidata(TipoAlerta.INACTIVIDAD, hoy, 3));
	}

	@Test
	void rachaPerdidaDejaDeAlertarPasadaLaVentana() {
		LocalDate hoy = LocalDate.of(2026, 10, 30);

		assertThat(tipos(new Situacion(hoy, hoy.minusDays(14), LUNES, 1, 4))).contains(TipoAlerta.RACHA_PERDIDA);
		assertThat(tipos(new Situacion(hoy, hoy.minusDays(15), LUNES, 1, 4))).doesNotContain(TipoAlerta.RACHA_PERDIDA);
	}

	@Test
	void unAlumnoAlDiaNoGeneraNingunaAlerta() {
		assertThat(ReglasDeAlertas.evaluar(new Situacion(DOMINGO, DOMINGO, LUNES, 3, 7))).isEmpty();
	}
}
