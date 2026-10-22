package com.glasser.android.feature.rutinas.ui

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
