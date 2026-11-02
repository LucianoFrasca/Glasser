package com.glasser.domain.engagement.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;

import com.glasser.domain.engagement.entity.TipoAlerta;

/**
 * Criterios de las alertas de inactividad (D-126 y D-128). Es una función pura de la situación del alumno, con los
 * días ya expresados en su zona horaria, igual que {@link CalculadoraDeRacha}. El peso sin cargar no genera alerta.
 */
final class ReglasDeAlertas {

	/** Días sin actividad desde los que el alumno se considera inactivo. */
	static final int DIAS_SIN_ACTIVIDAD = 3;
	/** Días con actividad que tuvo que sumar una racha para que su corte sea una alerta. */
	static final int RACHA_MINIMA = 3;
	/** Pasado este tiempo desde la última actividad, una racha cortada ya no es una novedad y no se alerta. */
	static final int VENTANA_RACHA_PERDIDA_DIAS = 14;
	/** Desde este día de la semana, no haber entrenado todavía es una alerta. */
	static final DayOfWeek PRIMER_DIA_SIN_ENTRENAR = DayOfWeek.THURSDAY;

	/**
	 * @param ultimaActividad        último día con entrenamiento o comida; null si nunca hubo
	 * @param referenciaSinActividad día desde el que se cuenta la inactividad si nunca hubo (el consentimiento)
	 * @param largoUltimaRacha       días con actividad de la última racha, vigente o ya cortada
	 */
	record Situacion(LocalDate hoy, LocalDate ultimaActividad, LocalDate referenciaSinActividad,
			int entrenamientosSemana, int largoUltimaRacha) {

		int diasSinActividad() {
			LocalDate desde = ultimaActividad != null ? ultimaActividad : referenciaSinActividad;
			return (int) Math.max(0, ChronoUnit.DAYS.between(desde, hoy));
		}
	}

	/** Alerta que corresponde generar: el tipo, la semana de su clave única y su dato. */
	record Candidata(TipoAlerta tipo, LocalDate semanaInicio, Integer valor) {
	}

	private ReglasDeAlertas() {
	}

	static LocalDate lunesDe(LocalDate dia) {
		return dia.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
	}

	static boolean inactivo(Situacion s) {
		return s.diasSinActividad() >= DIAS_SIN_ACTIVIDAD;
	}

	static List<Candidata> evaluar(Situacion s) {
		List<Candidata> candidatas = new ArrayList<>();
		LocalDate lunes = lunesDe(s.hoy());
		if (inactivo(s)) {
			candidatas.add(new Candidata(TipoAlerta.INACTIVIDAD, lunes, s.diasSinActividad()));
		}
		if (s.entrenamientosSemana() == 0 && s.hoy().getDayOfWeek().getValue() >= PRIMER_DIA_SIN_ENTRENAR.getValue()) {
			candidatas.add(new Candidata(TipoAlerta.SIN_ENTRENAR, lunes, null));
		}
		if (rachaPerdida(s)) {
			// La clave es la semana de la última actividad: una racha cortada es un solo hecho aunque el corte
			// se vea en dos semanas distintas, y una vez vista no vuelve a aparecer.
			candidatas.add(new Candidata(TipoAlerta.RACHA_PERDIDA, lunesDe(s.ultimaActividad()), s.largoUltimaRacha()));
		}
		return candidatas;
	}

	private static boolean rachaPerdida(Situacion s) {
		return s.ultimaActividad() != null && s.largoUltimaRacha() >= RACHA_MINIMA && inactivo(s)
				&& s.diasSinActividad() <= VENTANA_RACHA_PERDIDA_DIAS;
	}
}
