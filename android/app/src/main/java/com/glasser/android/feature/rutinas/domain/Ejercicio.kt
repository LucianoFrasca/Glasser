package com.glasser.android.feature.rutinas.domain

/** Grupo muscular del catálogo. Kotlin puro: sin anotaciones de Room ni de serialización. */
data class GrupoMuscular(
    val id: String,
    val nombre: String,
)

/** Ejercicio del catálogo, con su grupo muscular. El catálogo es de solo lectura (D-30). */
data class Ejercicio(
    val id: String,
    val nombre: String,
    val grupoMuscular: GrupoMuscular,
)
