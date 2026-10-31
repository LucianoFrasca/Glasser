package com.glasser.android.feature.nutricion.ui

import com.glasser.android.feature.nutricion.domain.CARACTERES_NO_PERMITIDOS
import com.glasser.android.feature.nutricion.domain.LimitesAlimento
import com.glasser.android.feature.nutricion.domain.Macros
import com.glasser.android.feature.nutricion.domain.NuevoAlimento
import com.glasser.android.feature.nutricion.domain.esCodigoDeBarrasValido

/** Los campos de la Carga manual, en el orden de la pantalla: el primero con error toma el foco (spec 7.6). */
enum class CampoDeAlimento { NOMBRE, MARCA, CODIGO, KCAL, PROTEINAS, CARBOHIDRATOS, GRASAS }

/** Por qué un campo no es válido. La pantalla elige el texto. */
enum class ErrorDeCampo { NOMBRE_VACIO, TEXTO_NO_PERMITIDO, CODIGO_INVALIDO, VALOR_INVALIDO }

/** Lo que el alumno escribió, tal cual: un campo vacío nunca se interpreta como 0 (spec 7.10). */
data class FormularioDeAlimento(
    val nombre: String = "",
    val marca: String = "",
    val codigo: String = "",
    val kcal: String = "",
    val proteinas: String = "",
    val carbohidratos: String = "",
    val grasas: String = "",
) {
    fun de(campo: CampoDeAlimento): String = when (campo) {
        CampoDeAlimento.NOMBRE -> nombre
        CampoDeAlimento.MARCA -> marca
        CampoDeAlimento.CODIGO -> codigo
        CampoDeAlimento.KCAL -> kcal
        CampoDeAlimento.PROTEINAS -> proteinas
        CampoDeAlimento.CARBOHIDRATOS -> carbohidratos
        CampoDeAlimento.GRASAS -> grasas
    }

    fun con(campo: CampoDeAlimento, texto: String): FormularioDeAlimento = when (campo) {
        CampoDeAlimento.NOMBRE -> copy(nombre = texto)
        CampoDeAlimento.MARCA -> copy(marca = texto)
        CampoDeAlimento.CODIGO -> copy(codigo = texto)
        CampoDeAlimento.KCAL -> copy(kcal = texto)
        CampoDeAlimento.PROTEINAS -> copy(proteinas = texto)
        CampoDeAlimento.CARBOHIDRATOS -> copy(carbohidratos = texto)
        CampoDeAlimento.GRASAS -> copy(grasas = texto)
    }

    /** Nombre y los cuatro valores completos: lo que habilita "Guardar alimento" (spec 7.6). */
    val completo: Boolean
        get() = nombre.isNotBlank() && listOf(kcal, proteinas, carbohidratos, grasas).all { it.isNotBlank() }

    /** Los errores de cada campo, con las reglas del backend ([LimitesAlimento]). Vacío si todo es válido. */
    fun errores(): Map<CampoDeAlimento, ErrorDeCampo> = buildMap {
        if (nombre.isBlank()) put(CampoDeAlimento.NOMBRE, ErrorDeCampo.NOMBRE_VACIO)
        else if (CARACTERES_NO_PERMITIDOS.containsMatchIn(nombre)) put(CampoDeAlimento.NOMBRE, ErrorDeCampo.TEXTO_NO_PERMITIDO)
        if (CARACTERES_NO_PERMITIDOS.containsMatchIn(marca)) put(CampoDeAlimento.MARCA, ErrorDeCampo.TEXTO_NO_PERMITIDO)
        if (codigo.isNotBlank() && !esCodigoDeBarrasValido(codigo.trim())) put(CampoDeAlimento.CODIGO, ErrorDeCampo.CODIGO_INVALIDO)
        listOf(
            CampoDeAlimento.KCAL to kcal,
            CampoDeAlimento.PROTEINAS to proteinas,
            CampoDeAlimento.CARBOHIDRATOS to carbohidratos,
            CampoDeAlimento.GRASAS to grasas,
        ).forEach { (campo, texto) ->
            val valor = interpretarCentesimas(texto)
            if (valor == null || valor > LimitesAlimento.VALOR_MAX_CENTESIMAS) put(campo, ErrorDeCampo.VALOR_INVALIDO)
        }
    }

    /** El alimento a guardar, o `null` si algún valor no es válido. */
    fun aNuevoAlimento(): NuevoAlimento? {
        val valores = listOf(kcal, proteinas, carbohidratos, grasas).map { interpretarCentesimas(it) ?: return null }
        return NuevoAlimento(
            nombre = nombre,
            marca = marca,
            codigoBarras = codigo,
            macrosPor100Gramos = Macros(valores[0], valores[1], valores[2], valores[3]),
        )
    }
}

/**
 * Estado de la Carga manual (docs/diseno/nutricion.md 7).
 *
 * @property tocados los campos que el alumno ya dejó: sus errores se ven; los demás, al intentar guardar.
 * @property guardando se está guardando en el servidor (es una acción de red, spec 0.3).
 * @property sinConexion no hay red: todo lo escrito se conserva.
 * @property errorAlGuardar falló el servidor: se conserva todo.
 * @property codigoYaCargado el alumno ya tiene un alimento con ese código: se ofrece usar ese.
 * @property confirmandoSalida el diálogo "¿Descartar el alimento?" está abierto.
 */
data class CargarAlimentoUiState(
    val formulario: FormularioDeAlimento,
    val inicial: FormularioDeAlimento = formulario,
    val tocados: Set<CampoDeAlimento> = emptySet(),
    val intentoDeGuardar: Boolean = false,
    val guardando: Boolean = false,
    val sinConexion: Boolean = false,
    val errorAlGuardar: Boolean = false,
    val codigoYaCargado: Boolean = false,
    val confirmandoSalida: Boolean = false,
) {
    /** El error de [campo] si ya corresponde mostrarlo. */
    fun errorVisible(campo: CampoDeAlimento): ErrorDeCampo? =
        formulario.errores()[campo]?.takeIf { intentoDeGuardar || campo in tocados }

    val hayCambios: Boolean get() = formulario != inicial

    val puedeGuardar: Boolean get() = !guardando && formulario.completo
}
