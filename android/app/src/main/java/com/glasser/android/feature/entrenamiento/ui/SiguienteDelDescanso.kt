package com.glasser.android.feature.entrenamiento.ui

import com.glasser.android.feature.entrenamiento.domain.EjercicioEnSesion
import com.glasser.android.feature.entrenamiento.domain.OrigenDeEjercicio
import com.glasser.android.feature.entrenamiento.domain.ProgresoDeSesion
import com.glasser.android.feature.entrenamiento.domain.SiguienteSerie

/**
 * El "Siguiente" del descanso que abrió una serie de [ejercicio] (spec 13.5), en el Cronómetro y en la tarjeta
 * de Sesión. Una sola regla: si [ejercicio] sigue incompleto, su próxima serie; si no, el primer ejercicio con
 * series sin hacer. Un extra no tiene objetivo y nunca está incompleto, así que va primero lo planificado que
 * falte; recién cuando no queda nada, la serie siguiente del propio extra (`de` es `null`: ahí el Cronómetro
 * ofrece sumar otra o finalizar). `null` si no hay serie siguiente.
 */
internal fun ProgresoDeSesion.siguienteDelDescanso(ejercicio: EjercicioEnSesion): SiguienteSerie? =
    if (ejercicio.origen == OrigenDeEjercicio.EXTRA) siguiente ?: siguienteTras(ejercicio.id) else siguienteTras(ejercicio.id)
