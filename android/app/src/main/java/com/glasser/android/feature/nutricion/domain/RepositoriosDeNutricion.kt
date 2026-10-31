package com.glasser.android.feature.nutricion.domain

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/*
 * Repositorios de la nutrición del alumno (parte 12a). Ninguno recibe un alumnoId: siempre es el de la
 * sesión (regla 3). La UI lee de Room (regla 1) y lo que registra el alumno funciona sin red (regla 2).
 */

/**
 * Plan de alimentación vigente del alumno, que arma su coach. La UI lo lee de la copia local, así
 * funciona sin conexión; [sincronizar] lo trae del backend y reemplaza esa copia entera. Los fallos son
 * [ErrorDePlanAlimentacion].
 */
interface PlanAlimentacionAlumnoRepository {

    /**
     * Lo que el plan guardado asigna a [diaSemana], o `null` si no hay plan (el coach todavía no le
     * asignó uno, o nunca se descargó). Emite de nuevo cada vez que [sincronizar] cambia la copia.
     */
    fun observarDia(diaSemana: DiaDeLaSemana): Flow<PlanDelDia?>

    /**
     * Trae la versión vigente y reemplaza la copia local en una sola transacción. Que no tenga plan
     * (`204`) es un éxito: se borra la copia. Si la cuenta ya no está disponible también se borra y falla
     * con [ErrorDePlanAlimentacion.CuentaNoDisponible]. Con cualquier otro fallo la copia queda como estaba.
     */
    suspend fun sincronizar(): Result<Unit>
}

/**
 * Alimentos para registrar un EDITADO o un REEMPLAZADO. Lo local manda: [buscar] lee del celular al
 * instante y la red solo suma ([buscarEnLinea] y [porCodigoDeBarras] guardan lo que traen, y [buscar]
 * lo muestra). Una falla de red nunca rompe lo local. Los fallos son [ErrorDeAlimento].
 */
interface AlimentoRepository {

    /**
     * Alimentos guardados en el celular cuyo nombre o marca contienen [texto], sin mayúsculas ni acentos
     * (como el backend, D-52), ordenados por nombre. Vacío los lista todos. Emite de nuevo cuando la red
     * guarda alimentos nuevos.
     */
    fun buscar(texto: String): Flow<List<Alimento>>

    /**
     * Trae la página [pagina] (50 por página, desde 0) de la búsqueda del backend y la guarda en el
     * celular, donde la ve [buscar]. Sin red falla al instante con [ErrorDeAlimento.SinConexion].
     */
    suspend fun buscarEnLinea(texto: String, pagina: Int): Result<PaginaEnLinea>

    /**
     * El alimento con ese código: primero el guardado en el celular (un global antes que uno MANUAL,
     * D-52) y, si no está, el del backend, que queda guardado. Sin red y sin copia local falla al
     * instante con [ErrorDeAlimento.SinConexion]; un código que el backend no conoce, con
     * [ErrorDeAlimento.NoEncontrado].
     */
    suspend fun porCodigoDeBarras(codigo: String): Result<Alimento>

    /**
     * "De tu plan" (spec 5.3): hasta 10 alimentos guardados en el celular que están en el plan vigente, por
     * nombre. Solo de lectura local: funciona sin red. Un alimento del plan aparece cuando el celular ya lo
     * tiene de una búsqueda o un escaneo (D-124).
     */
    fun observarDeTuPlan(): Flow<List<Alimento>>

    /**
     * "Usados antes" (spec 5.3): hasta 10 alimentos guardados en el celular que el alumno consumió en una
     * comida registrada, del más reciente al más viejo. Solo de lectura local: funciona sin red.
     */
    fun observarUsadosAntes(): Flow<List<Alimento>>

    /**
     * Carga [alimento] a mano en el backend (`POST /api/alimentos`, spec 7) y lo guarda en el celular, donde
     * lo ven [buscar] y [porCodigoDeBarras]. Necesita red: no es una escritura offline (spec 11.3). Valida
     * antes con [validarNuevoAlimento] y, sin red, falla al instante con [ErrorDeCargaDeAlimento.SinConexion].
     * Devuelve el alimento creado, con su única porción "100 g". Los fallos son [ErrorDeCargaDeAlimento].
     */
    suspend fun crear(alimento: NuevoAlimento): Result<Alimento>
}

/**
 * Registro de comidas del alumno, offline first (regla 2; D-77, D-101, D-103). Las escrituras van a Room
 * y a la cola en una transacción, y nunca llaman a la red. Los fallos son [ErrorDeRegistroComida].
 */
interface RegistroComidaRepository {

    /**
     * Registra la comida [comidaPlanificadaId] del plan guardado en [fecha] (la del celular) con la
     * [modalidad] dada y devuelve el id del registro, un UUID del dispositivo. [alimentos] va solo en
     * EDITADO y REEMPLAZADO; [descripcion], solo en LIBRE. La fila de la cola queda retenida 11 s para
     * poder deshacerla con [deshacer] durante los primeros 10 s.
     */
    suspend fun registrar(
        comidaPlanificadaId: String,
        fecha: LocalDate,
        modalidad: ModalidadDeComida,
        alimentos: List<NuevoAlimentoConsumido>?,
        descripcion: String?,
    ): Result<String>

    /**
     * Borra el registro [id] y su fila de la cola, solo si la fila sigue retenida dentro de la ventana de
     * deshacer. Si no, falla con [ErrorDeRegistroComida.NoSePuedeDeshacer] y no toca nada.
     */
    suspend fun deshacer(id: String): Result<Unit>

    /** Las comidas registradas en [fecha], en el orden del plan, con su asignado, consumido y estado de envío. */
    fun observarRegistros(fecha: LocalDate): Flow<List<RegistroDeComida>>

    /** El comparativo de [fecha]: asignado por el plan vigente contra lo consumido, sin las comidas libres. */
    fun observarComparativo(fecha: LocalDate): Flow<ComparativoDelDia>

    /**
     * Cuántas comidas registradas, de cualquier fecha, rechazó el backend de forma definitiva
     * ([EstadoDeEnvioDeRegistro.RECHAZADO]), para el aviso de Nutrición (spec 0.8). 0 sin sesión.
     */
    fun observarRechazadas(): Flow<Int>
}
