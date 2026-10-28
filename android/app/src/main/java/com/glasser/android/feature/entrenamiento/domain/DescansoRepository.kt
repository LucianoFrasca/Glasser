package com.glasser.android.feature.entrenamiento.domain

import kotlinx.coroutines.flow.Flow

/**
 * Cronómetro de descanso de la sesión en curso (spec 7, D-82). Vive solo en el celular: no usa red ni
 * pasa por la cola de salida, así que no tiene estado de sincronización. Guarda el instante absoluto de
 * fin; la pantalla arma su propio tic y calcula el estado con [estadoEn]. Ningún método recibe un
 * alumnoId: sale siempre de la sesión. Los fallos son [ErrorDeDescanso].
 *
 * El descanso se corta solo al registrar la serie siguiente, al deshacer la serie que lo abrió y al
 * finalizar la sesión ([EntrenamientoRepository]), y al cerrar sesión.
 */
interface DescansoRepository {

    /** El descanso en curso del alumno, o `null` si no hay. Emite ante cada cambio (+30 s, omitir, fin). */
    fun observar(): Flow<Descanso?>

    /**
     * Lee el descanso guardado al volver a la app o al abrir el cronómetro, y vuelve a programar el aviso
     * si todavía corre (por si el sistema lo perdió, por ejemplo tras un reinicio). Si ya terminó, lo da
     * por avisado y quita la alarma: al volver figura "Terminado" sin repetir el aviso. `null` si no hay.
     */
    suspend fun reabrir(): Descanso?

    /**
     * Abre el descanso que corresponde a la serie [serieId], recién registrada, y programa el aviso de
     * fin. Devuelve `null` si no hay cronómetro ([descansoTrasSerie]: descanso de 0 s o última serie del
     * día); en ese caso también corta cualquier descanso anterior. Falla con
     * [ErrorDeDescanso.SerieNoEncontrada] si no es la última serie de la sesión en curso.
     */
    suspend fun iniciar(serieId: String): Result<Descanso?>

    /** "+30 s" ([sumar30s]) y reprograma el aviso. Falla si no hay descanso o quedan 9:30 o más. */
    suspend fun sumar30s(): Result<Descanso>

    /** "Omitir descanso": lo borra y cancela el aviso. Sin descanso en curso no hace nada y termina bien. */
    suspend fun omitir(): Result<Unit>
}
