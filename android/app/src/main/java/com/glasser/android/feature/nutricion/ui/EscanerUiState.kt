package com.glasser.android.feature.nutricion.ui

/** Dígitos que admite un código de barras (EAN-8 a GTIN-14): los del backend (`CODIGO_BARRAS_REGEX`). */
internal const val LARGO_MAXIMO_DEL_CODIGO = 14

/**
 * Dónde está el escaneo (docs/diseno/nutricion.md 6.6). Los códigos que llevan los estados de abajo son los que el
 * alumno pidió: sirven para completar la Carga manual y nunca se muestran ni se registran.
 */
sealed interface EtapaDelEscaneo {

    /** La cámara busca un código (o espera que el alumno lo escriba). */
    data object Apuntando : EtapaDelEscaneo

    /** Se leyó un código y se consulta el alimento. Tope de 5 s, con "Cancelar". */
    data object Buscando : EtapaDelEscaneo

    /** El backend no conoce ese código (`404`): se ofrece cargarlo a mano con el código ya completado. */
    data class Desconocido(val codigo: String) : EtapaDelEscaneo

    /** Sin red y el código nunca se vio en el celular: se avisa al instante. */
    data class SinConexion(val codigo: String) : EtapaDelEscaneo

    /** Error del servidor o tiempo agotado: no se afirma que el código no exista. */
    data class ErrorDeBusqueda(val codigo: String) : EtapaDelEscaneo
}

/**
 * Estado del Escáner.
 *
 * @property pocaLuz pasaron unos segundos apuntando sin leer nada: la ayuda sugiere la linterna.
 * @property linterna la linterna está prendida.
 * @property escribiendoCodigo el diálogo "Escribí el código" está abierto.
 * @property codigoEscrito lo que lleva escrito, solo dígitos.
 * @property codigoEscritoInvalido se intentó buscar un código que no tiene de 8 a 14 números.
 */
data class EscanerUiState(
    val etapa: EtapaDelEscaneo = EtapaDelEscaneo.Apuntando,
    val pocaLuz: Boolean = false,
    val linterna: Boolean = false,
    val escribiendoCodigo: Boolean = false,
    val codigoEscrito: String = "",
    val codigoEscritoInvalido: Boolean = false,
)

/** Si la app puede usar la cámara ahora (spec 6.6). Lo decide la pantalla: depende del permiso y del equipo. */
enum class AccesoALaCamara {
    /** Todavía no se pidió el permiso: se explica para qué se usa antes del diálogo del sistema. */
    SIN_PEDIR,

    /** El alumno lo negó: se ofrece escribir el código y abrir los ajustes. */
    DENEGADO,

    /** El equipo no tiene cámara. */
    SIN_CAMARA,

    /** Permiso concedido. */
    CONCEDIDO,
}
