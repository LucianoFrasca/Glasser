package com.glasser.android.feature.rutinas.ui

import com.glasser.android.feature.rutinas.domain.BorradorRutina

private val DIA_POR_DEFECTO = Regex("Día \\d+")

/** `true` si [nombre] es uno de los "Día N" que arma la app cuando el coach no le puso nombre. */
internal fun esNombreDeDiaPorDefecto(nombre: String): Boolean = DIA_POR_DEFECTO.matches(nombre.trim())

/**
 * El primer "Día N" (N desde 1) que no usa ningún día de [nombresEnUso], sin distinguir
 * mayúsculas. El dominio exige nombres no repetidos, así que siempre se elige uno libre.
 */
internal fun nombreDeDiaPorDefecto(nombresEnUso: Collection<String>): String {
    val usados = nombresEnUso.map { it.trim().lowercase() }.toSet()
    var numero = 1
    while ("día $numero" in usados) numero++
    return "Día $numero"
}

/**
 * El borrador con cada nombre "Día N" reemplazado por la posición actual del día: es el nombre
 * resuelto que se valida y se envía (`docs/diseno/rutinas.md` 0.5). Los demás nombres no cambian.
 */
internal fun BorradorRutina.conNombresResueltos(): BorradorRutina = BorradorRutina(
    dias.mapIndexed { indice, dia ->
        if (esNombreDeDiaPorDefecto(dia.nombre)) dia.copy(nombre = "Día ${indice + 1}") else dia
    },
)
