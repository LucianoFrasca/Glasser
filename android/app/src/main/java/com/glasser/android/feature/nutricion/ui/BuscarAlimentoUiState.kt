package com.glasser.android.feature.nutricion.ui

import com.glasser.android.feature.nutricion.domain.Alimento
import com.glasser.android.feature.nutricion.domain.Porcion

/** Letras desde las que se busca (spec 5.6): con menos se muestran "De tu plan" y "Usados antes". */
internal const val MINIMO_DE_LETRAS_PARA_BUSCAR = 2

/** Lo más largo que admite el campo: el límite del backend (`BusquedaInvalida`). */
internal const val LARGO_MAXIMO_DE_LA_BUSQUEDA = 100

/**
 * Estado de Búsqueda de alimentos (docs/diseno/nutricion.md 5). Lo local sale de Room al instante y la red solo
 * suma ([buscandoEnLinea], [errorEnLinea]): ninguna de las dos cosas bloquea la lista.
 *
 * @property texto lo que escribió el alumno.
 * @property deTuPlan y [usadosAntes] se muestran sin texto, funcionan sin red.
 * @property resultados los alimentos guardados que coinciden con [texto]: los del celular y los que trajo la red.
 * @property buscandoEnLinea se está consultando al servidor, con un tope de 5 s.
 * @property errorEnLinea la consulta falló o pasó el tope: se ve el aviso y los resultados locales siguen ahí.
 * @property sinConexion no hay red: solo se busca entre lo guardado.
 * @property hayMas el servidor tiene otra página para "Ver más resultados".
 * @property cargandoMas se está trayendo esa página.
 */
data class BuscarAlimentoUiState(
    val texto: String = "",
    val deTuPlan: List<Alimento> = emptyList(),
    val usadosAntes: List<Alimento> = emptyList(),
    val resultados: List<Alimento> = emptyList(),
    val buscandoEnLinea: Boolean = false,
    val errorEnLinea: Boolean = false,
    val sinConexion: Boolean = false,
    val hayMas: Boolean = false,
    val cargandoMas: Boolean = false,
) {
    /** Hay texto suficiente: se muestran resultados en lugar de las sugerencias. */
    val buscando: Boolean get() = texto.trim().length >= MINIMO_DE_LETRAS_PARA_BUSCAR

    /** Nada coincide y ya no se espera nada más de la red. */
    val sinResultados: Boolean get() = buscando && resultados.isEmpty() && !buscandoEnLinea

    /** Sin texto y sin nada guardado que sugerir. */
    val sinSugerencias: Boolean get() = !buscando && deTuPlan.isEmpty() && usadosAntes.isEmpty()
}

/** La porción con la que se muestra y se usa un alimento: la base o, si no hay, la primera. */
internal val Alimento.porcionBase: Porcion? get() = porciones.firstOrNull { it.base } ?: porciones.firstOrNull()
