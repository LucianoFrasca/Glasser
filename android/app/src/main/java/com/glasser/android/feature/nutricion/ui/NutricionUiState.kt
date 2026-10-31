package com.glasser.android.feature.nutricion.ui

import com.glasser.android.core.sync.elegibleDesdeParaDeshacer
import com.glasser.android.feature.entrenamiento.ui.ANTIRREBOTE_SIN_ENVIAR
import com.glasser.android.feature.entrenamiento.ui.MarcaDeEnvio
import com.glasser.android.feature.nutricion.domain.AlimentoPlanificado
import com.glasser.android.feature.nutricion.domain.ComidaPlanificada
import com.glasser.android.feature.nutricion.domain.ComparativoDelDia
import com.glasser.android.feature.nutricion.domain.DiaDelPlan
import com.glasser.android.feature.nutricion.domain.EstadoDeEnvioDeRegistro
import com.glasser.android.feature.nutricion.domain.Macros
import com.glasser.android.feature.nutricion.domain.ModalidadDeComida
import com.glasser.android.feature.nutricion.domain.RegistroDeComida
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/**
 * Estado de Nutrición (docs/diseno/nutricion.md 3.6). El plan sale siempre de Room; la red solo lo refresca.
 *
 * @property comidasRechazadas comidas que el backend rechazó de forma definitiva, de cualquier día.
 * @property revisando hay una descarga pedida por el alumno ("Volver a revisar", "Reintentar").
 */
data class NutricionUiState(
    val plan: EstadoDelPlan = EstadoDelPlan.Inicializando,
    val comidasRechazadas: Int = 0,
    val revisando: Boolean = false,
)

/** Qué hay para mostrar del plan de hoy. */
sealed interface EstadoDelPlan {

    /** Room todavía no respondió: no se dibuja nada del contenido (ni spinner ni "0 de 2.100"). */
    data object Inicializando : EstadoDelPlan

    /** No hay plan en el celular y todavía no terminó el primer intento de bajarlo. */
    data object Cargando : EstadoDelPlan

    /** El servidor respondió que el coach todavía no le asignó un plan. No es un error. */
    data object SinPlan : EstadoDelPlan

    /** Nunca bajó el plan y no hay conexión. */
    data object NuncaDescargadaSinConexion : EstadoDelPlan

    /** Nunca bajó el plan y la descarga falló (servidor, tiempo de espera o cuenta no disponible). */
    data object ErrorDeDescarga : EstadoDelPlan

    /** Hay plan, pero hoy no tiene comidas (descanso o día no incluido). */
    data object DiaSinComidas : EstadoDelPlan

    /** El día de [fecha] con la [comparativa] y las [comidas] en el orden del plan. */
    data class ConComidas(
        val fecha: LocalDate,
        val comparativa: ComparativaDelDia,
        val comidas: List<ComidaDelDia>,
    ) : EstadoDelPlan {

        /** Ninguna comida queda pendiente. */
        val todasRegistradas: Boolean get() = comidas.none { it.estado is EstadoDeComida.Pendiente }
    }
}

/**
 * Lo asignado del día contra lo consumido. [consumido] no suma las comidas libres, que cuentan como registradas
 * sin macros (regla 5).
 */
data class ComparativaDelDia(
    val asignado: Macros,
    val consumido: Macros,
    val comidasRegistradas: Int,
    val comidasLibres: Int,
) {
    /** Lo único registrado son comidas libres: no hay macros consumidos, ni siquiera 0 (spec 3.6). */
    val soloLibres: Boolean get() = comidasLibres > 0 && comidasLibres == comidasRegistradas
}

/** Una comida del plan de hoy con su estado. */
data class ComidaDelDia(
    val id: String,
    val nombre: String,
    val asignado: Macros,
    val alimentos: List<AlimentoPlanificado>,
    val estado: EstadoDeComida,
)

sealed interface EstadoDeComida {

    /**
     * Sin registrar. [proxima] es la primera pendiente en el orden del plan: lleva el botón grande. [registrando]
     * es que su registro se está escribiendo, para que un segundo toque no la registre otra vez (spec 3.7).
     */
    data class Pendiente(val proxima: Boolean, val registrando: Boolean) : EstadoDeComida

    /** Registrada, con la [marca] de su envío (spec 0.8). */
    data class Registrada(val registro: RegistroDeComida, val marca: MarcaDeEnvio) : EstadoDeComida {
        val libre: Boolean get() = registro.modalidad == ModalidadDeComida.LIBRE
    }
}

/**
 * Las comidas de [dia] en el orden del plan, cada una pendiente o con su registro. Un registro hecho con otra
 * versión del plan no tiene el id de ninguna comida de la vigente: se empareja por nombre (spec 0.6), y el que no
 * encuentre pareja se muestra igual al final, como registrado.
 */
internal fun armarComidas(
    dia: DiaDelPlan,
    registros: List<RegistroDeComida>,
    ahora: Instant,
    registrando: Set<String>,
): List<ComidaDelDia> {
    val ids = dia.comidas.map { it.id }.toSet()
    val deOtraVersion = registros.filter { it.comidaPlanificadaId !in ids }.toMutableList()

    fun registroDe(comida: ComidaPlanificada): RegistroDeComida? =
        registros.firstOrNull { it.comidaPlanificadaId == comida.id }
            ?: deOtraVersion.firstOrNull { it.comidaNombre.equals(comida.nombre, ignoreCase = true) }
                ?.also { deOtraVersion.remove(it) }

    val delPlan = dia.comidas.sortedBy { it.orden }.map { comida ->
        val registro = registroDe(comida)
        ComidaDelDia(
            id = comida.id,
            nombre = comida.nombre,
            asignado = comida.asignado,
            alimentos = comida.alimentos,
            estado = if (registro != null) {
                EstadoDeComida.Registrada(registro, marcaDeEnvioDeComida(registro, ahora))
            } else {
                EstadoDeComida.Pendiente(proxima = false, registrando = comida.id in registrando)
            },
        )
    }
    val sueltas = deOtraVersion.map { registro ->
        ComidaDelDia(
            id = registro.comidaPlanificadaId,
            nombre = registro.comidaNombre,
            asignado = registro.asignado,
            alimentos = emptyList(),
            estado = EstadoDeComida.Registrada(registro, marcaDeEnvioDeComida(registro, ahora)),
        )
    }
    val todas = delPlan + sueltas
    val proxima = todas.indexOfFirst { it.estado is EstadoDeComida.Pendiente }
    return todas.mapIndexed { indice, comida ->
        val estado = comida.estado
        if (indice == proxima && estado is EstadoDeComida.Pendiente) comida.copy(estado = estado.copy(proxima = true)) else comida
    }
}

internal fun ComparativoDelDia.conAsignado(porDefecto: Macros): ComparativaDelDia = ComparativaDelDia(
    asignado = asignado ?: porDefecto,
    consumido = consumido,
    comidasRegistradas = comidasRegistradas,
    comidasLibres = comidasLibres,
)

/** Desde cuándo una comida pendiente de envío muestra " · Sin enviar": 5 s después de salir de la ventana de deshacer (spec 0.8). */
internal fun instanteDeMarcaSinEnviarDeComida(registro: RegistroDeComida): Instant =
    elegibleDesdeParaDeshacer(registro.creadoEn) + ANTIRREBOTE_SIN_ENVIAR

/** La marca del envío de [registro] en [ahora]. Una comida ya enviada no dice nada. */
internal fun marcaDeEnvioDeComida(registro: RegistroDeComida, ahora: Instant): MarcaDeEnvio = when (registro.envio) {
    EstadoDeEnvioDeRegistro.ENVIADO -> MarcaDeEnvio.NINGUNA
    EstadoDeEnvioDeRegistro.RECHAZADO -> MarcaDeEnvio.NO_SE_PUDO_ENVIAR
    EstadoDeEnvioDeRegistro.PENDIENTE ->
        if (ahora < instanteDeMarcaSinEnviarDeComida(registro)) MarcaDeEnvio.NINGUNA else MarcaDeEnvio.SIN_ENVIAR
}

/** Cuánto falta para que alguna comida pendiente pase a mostrar " · Sin enviar", o `null` si ninguna lo va a hacer sola. */
internal fun tiempoHastaLaProximaMarcaDeComida(registros: List<RegistroDeComida>, ahora: Instant): Duration? =
    registros
        .filter { it.envio == EstadoDeEnvioDeRegistro.PENDIENTE }
        .map { Duration.between(ahora, instanteDeMarcaSinEnviarDeComida(it)) }
        .filter { !it.isNegative && !it.isZero }
        .minOrNull()

/**
 * Lo que muestra la tarjeta "Tus comidas de hoy" de Hoy (spec 1). [kcalDeDiferencia] es lo asignado menos lo
 * consumido, en kcal enteras (positivo: faltan; negativo: se pasó), o `null` si lo único registrado son comidas
 * libres. [kcalAsignadas] son las del día, para "Llegaste a tus 2.100 kcal". [proxima] es el nombre de la próxima comida pendiente, o `null` si registró todas.
 */
data class ComidasDeHoy(val kcalDeDiferencia: Long?, val kcalAsignadas: Long, val proxima: String?)

/** La tarjeta de Hoy, o `null` si no hay plan ese día (spec 1: sin plan o sin comidas la tarjeta no se muestra). */
fun EstadoDelPlan.comidasDeHoy(): ComidasDeHoy? {
    val dia = this as? EstadoDelPlan.ConComidas ?: return null
    val comparativa = dia.comparativa
    return ComidasDeHoy(
        kcalDeDiferencia = if (comparativa.soloLibres) {
            null
        } else {
            redondear(comparativa.asignado.kcalCentesimas) - redondear(comparativa.consumido.kcalCentesimas)
        },
        kcalAsignadas = redondear(comparativa.asignado.kcalCentesimas),
        proxima = dia.comidas.firstOrNull { it.estado is EstadoDeComida.Pendiente }?.nombre,
    )
}
