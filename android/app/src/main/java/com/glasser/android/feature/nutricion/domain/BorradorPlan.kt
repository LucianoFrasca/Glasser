package com.glasser.android.feature.nutricion.domain

/**
 * Plan de alimentación que el coach está armando y todavía no guardó (RF-03, `docs/diseno/plan-alimentacion.md`).
 * Es puro e inmutable: cada operación devuelve un borrador nuevo, y la que no se puede aplicar (un día o una
 * comida que no está, un límite de [LimitesPlan] ya alcanzado) devuelve el mismo. Se guarda entero con
 * [PlanAlimentacionCoachRepository.guardar], que crea una versión nueva.
 *
 * Los días van siempre de lunes a domingo y se identifican por su [DiaDeLaSemana]. Las comidas y los alimentos,
 * por una clave local ([ComidaBorrador.clave], [AlimentoBorrador.clave]), única en el borrador, que no cambia al
 * reordenar y nunca es un id del servidor (spec 0.2). [base] es lo que se cargó, vacío si el alumno no tenía plan;
 * contra eso se calcula [hayCambios]. [proximaClave] es la clave que va a recibir la próxima comida o alimento.
 */
data class BorradorPlan(
    val dias: List<DiaBorrador> = emptyList(),
    val base: List<DiaBorrador> = emptyList(),
    val proximaClave: Long = siguienteClave(dias + base),
) {

    /** El día [dia] del plan, o `null` si no está. */
    fun dia(dia: DiaDeLaSemana): DiaBorrador? = dias.firstOrNull { it.dia == dia }

    /**
     * `true` si lo que se guardaría es distinto de [base]: se comparan en orden los días, el nombre de cada comida
     * sin los espacios de las puntas y el alimento, la porción y la cantidad de cada alimento. Volver a dejar algo
     * como estaba no es un cambio.
     */
    val hayCambios: Boolean get() = dias.map { it.contenido() } != base.map { it.contenido() }

    /** `true` si [validar] no encuentra errores. No dice si [hayCambios]. */
    val esValido: Boolean get() = validar().isEmpty()

    // ---- Días ----

    /** Agrega [dia] vacío en su lugar de la semana. No hace nada si ya está o si el plan ya tiene 7 días. */
    fun agregarDia(dia: DiaDeLaSemana): BorradorPlan =
        if (dia(dia) != null || dias.size >= LimitesPlan.DIAS.last) this else copy(dias = (dias + DiaBorrador(dia)).ordenados())

    /** Quita [dia] con sus comidas. */
    fun quitarDia(dia: DiaDeLaSemana): BorradorPlan =
        if (dia(dia) == null) this else copy(dias = dias.filterNot { it.dia == dia })

    /**
     * Copia las comidas de [origen] a cada uno de [destinos] (spec 4.7). Un destino que ya está en el plan se
     * reemplaza entero; uno que no está se crea. Las copias llevan claves nuevas. El origen nunca es destino, nunca
     * se repite un día y el plan no pasa de 7 días: si lo haría, no se copia nada.
     */
    fun copiarDia(origen: DiaDeLaSemana, destinos: Set<DiaDeLaSemana>): BorradorPlan {
        val fuente = dia(origen) ?: return this
        val elegidos = (destinos - origen).sorted()
        if (elegidos.isEmpty()) return this
        var clave = proximaClave
        val copias = elegidos.map { destino ->
            DiaBorrador(
                dia = destino,
                comidas = fuente.comidas.map { comida ->
                    comida.copy(clave = clave++, alimentos = comida.alimentos.map { it.copy(clave = clave++) })
                },
            )
        }
        val resultado = dias.filterNot { it.dia in elegidos } + copias
        if (resultado.size > LimitesPlan.DIAS.last) return this
        return copy(dias = resultado.ordenados(), proximaClave = clave)
    }

    // ---- Comidas ----

    /**
     * Agrega al final de [dia] una comida con [nombre] y sin alimentos, con la clave [proximaClave]. Nace
     * incompleta (spec 5.6). No hace nada si el día no está o ya tiene 8 comidas.
     */
    fun agregarComida(dia: DiaDeLaSemana, nombre: String = ""): BorradorPlan = conDia(dia, clavesUsadas = 1) { d ->
        if (d.comidas.size >= LimitesPlan.COMIDAS_POR_DIA_MAX) null else d.copy(comidas = d.comidas + ComidaBorrador(proximaClave, nombre))
    }

    /** Cambia el nombre de la comida [comida] de [dia]. Se guarda tal cual: [validar] lo revisa. */
    fun renombrarComida(dia: DiaDeLaSemana, comida: Long, nombre: String): BorradorPlan =
        conComida(dia, comida) { it.copy(nombre = nombre) }

    /** Lleva la comida [comida] de [dia] a [posicion] (desde 0). No hace nada si la posición está fuera de la lista. */
    fun moverComida(dia: DiaDeLaSemana, comida: Long, posicion: Int): BorradorPlan = conDia(dia) { d ->
        val actual = d.comidas.indexOfFirst { it.clave == comida }
        if (actual < 0 || posicion !in d.comidas.indices || posicion == actual) {
            null
        } else {
            d.copy(comidas = d.comidas.toMutableList().apply { add(posicion, removeAt(actual)) })
        }
    }

    /** Quita la comida [comida] de [dia] con sus alimentos. */
    fun quitarComida(dia: DiaDeLaSemana, comida: Long): BorradorPlan = conDia(dia) { d ->
        if (d.comidas.none { it.clave == comida }) null else d.copy(comidas = d.comidas.filterNot { it.clave == comida })
    }

    // ---- Alimentos ----

    /**
     * Agrega al final de la comida [comida] de [dia] [cantidadCentesimas] porciones de [porcion] de [alimento], con
     * la clave [proximaClave]. No hace nada si la comida no está o ya tiene 20 alimentos. Un valor inválido nunca
     * llega al borrador (spec 8.4): la porción tiene que ser de [alimento] y la cantidad, [esCantidadDelPlanValida].
     */
    fun agregarAlimento(
        dia: DiaDeLaSemana,
        comida: Long,
        alimento: Alimento,
        porcion: Porcion,
        cantidadCentesimas: Long,
    ): BorradorPlan {
        require(porcion in alimento.porciones) { "La porción no es del alimento" }
        require(esCantidadDelPlanValida(cantidadCentesimas)) { "Cantidad fuera de rango" }
        return conComida(dia, comida, clavesUsadas = 1) { c ->
            if (c.alimentos.size >= LimitesPlan.ALIMENTOS_POR_COMIDA.last) {
                null
            } else {
                c.copy(alimentos = c.alimentos + AlimentoBorrador.de(proximaClave, alimento, porcion, cantidadCentesimas))
            }
        }
    }

    /**
     * Cambia la cantidad del alimento [alimento] de la comida [comida] de [dia] y, si [porcionId] es otra, la porción.
     * La porción nueva tiene que estar en [AlimentoBorrador.porcionesConocidas]; la cantidad, ser
     * [esCantidadDelPlanValida].
     */
    fun editarAlimento(
        dia: DiaDeLaSemana,
        comida: Long,
        alimento: Long,
        cantidadCentesimas: Long,
        porcionId: String? = null,
    ): BorradorPlan {
        require(esCantidadDelPlanValida(cantidadCentesimas)) { "Cantidad fuera de rango" }
        return conAlimento(dia, comida, alimento) { a ->
            val porcion = if (porcionId == null || porcionId == a.porcionId) {
                null
            } else {
                requireNotNull(a.porcionesConocidas.firstOrNull { it.id == porcionId }) { "La porción no es del alimento" }
            }
            (if (porcion == null) a else a.conPorcion(porcion)).copy(cantidadCentesimas = cantidadCentesimas)
        }
    }

    /** Quita el alimento [alimento] de la comida [comida] de [dia]. */
    fun quitarAlimento(dia: DiaDeLaSemana, comida: Long, alimento: Long): BorradorPlan = conComida(dia, comida) { c ->
        if (c.alimentos.none { it.clave == alimento }) null else c.copy(alimentos = c.alimentos.filterNot { it.clave == alimento })
    }

    // ---- Validación ----

    /**
     * Todos los motivos por los que el borrador no se puede guardar, en orden de aparición; vacío si se puede. Son
     * las reglas del backend (`PlanAlimentacionService`, `LimitesPlanAlimentacion`), así un borrador válido no
     * recibe un `400`. Además de las de la spec, el backend exige que al menos un día tenga comidas, que los
     * nombres de comida no se repitan en un día (sin distinguir mayúsculas) y que un alimento no se repita en una
     * comida.
     */
    fun validar(): List<ErrorDeBorradorPlan> = buildList {
        if (dias.size !in LimitesPlan.DIAS) add(ErrorDeBorradorPlan.CantidadDeDiasFueraDeRango(dias.size))
        val vistos = mutableSetOf<DiaDeLaSemana>()
        dias.forEach { dia ->
            if (!vistos.add(dia.dia)) add(ErrorDeBorradorPlan.DiaRepetido(dia.dia))
            addAll(dia.validar())
        }
        if (dias.isNotEmpty() && dias.all { it.comidas.isEmpty() }) add(ErrorDeBorradorPlan.PlanSinComidas)
    }

    // ---- Auxiliares ----

    /** Aplica [cambio] al día [dia]; si el día no está o [cambio] da `null`, devuelve este mismo borrador. */
    private fun conDia(dia: DiaDeLaSemana, clavesUsadas: Int = 0, cambio: (DiaBorrador) -> DiaBorrador?): BorradorPlan {
        val indice = dias.indexOfFirst { it.dia == dia }
        if (indice < 0) return this
        val nuevo = cambio(dias[indice]) ?: return this
        return copy(dias = dias.reemplazando(indice, nuevo), proximaClave = proximaClave + clavesUsadas)
    }

    private fun conComida(
        dia: DiaDeLaSemana,
        comida: Long,
        clavesUsadas: Int = 0,
        cambio: (ComidaBorrador) -> ComidaBorrador?,
    ): BorradorPlan = conDia(dia, clavesUsadas) { d ->
        val indice = d.comidas.indexOfFirst { it.clave == comida }
        if (indice < 0) null else cambio(d.comidas[indice])?.let { d.copy(comidas = d.comidas.reemplazando(indice, it)) }
    }

    private fun conAlimento(
        dia: DiaDeLaSemana,
        comida: Long,
        alimento: Long,
        cambio: (AlimentoBorrador) -> AlimentoBorrador,
    ): BorradorPlan = conComida(dia, comida) { c ->
        val indice = c.alimentos.indexOfFirst { it.clave == alimento }
        if (indice < 0) null else c.copy(alimentos = c.alimentos.reemplazando(indice, cambio(c.alimentos[indice])))
    }

    companion object {

        /** El borrador para editar [plan], o uno sin días si el alumno no tiene plan (`204`). Arranca sin cambios. */
        fun desde(plan: PlanAlimentacionCoach?): BorradorPlan =
            if (plan == null) BorradorPlan() else BorradorPlan(dias = plan.dias, base = plan.dias)
    }
}

/**
 * Un día de la semana del plan con sus comidas, en el orden en que las ve el alumno. Sin comidas es válido (un día
 * de descanso, spec 0.4). [totales] es la suma de sus comidas.
 */
data class DiaBorrador(
    val dia: DiaDeLaSemana,
    val comidas: List<ComidaBorrador> = emptyList(),
) {
    val totales: Macros get() = CalculoDeMacros.sumar(comidas.map { it.totales })
}

/** Una comida del día. [nombre] es lo que escribió el coach; se guarda [nombreLimpio]. [totales] suma sus alimentos. */
data class ComidaBorrador(
    val clave: Long,
    val nombre: String,
    val alimentos: List<AlimentoBorrador> = emptyList(),
) {
    /** El nombre sin los espacios de las puntas, con el mismo criterio que `String.strip()` del backend. */
    val nombreLimpio: String get() = nombre.trim { Character.isWhitespace(it) }

    val totales: Macros get() = CalculoDeMacros.sumar(alimentos.map { it.macros })
}

/**
 * Un alimento de una comida: [cantidadCentesimas] porciones (`150` = 1,5) de la porción [porcionId]. [macrosPorcion]
 * son los de la porción entera (regla 5) y [macros], `cantidad × macros de la porción` con [CalculoDeMacros]: el mismo
 * cálculo y redondeo del backend (D-73), así lo que ve el coach coincide con lo que guarda el servidor.
 * [porcionesConocidas] son todas las porciones del alimento cuando se eligió en el buscador; de un alimento que vino
 * del plan vigente solo se conoce la porción elegida (el plan no trae las otras) y la lista está vacía.
 */
data class AlimentoBorrador(
    val clave: Long,
    val alimentoId: String,
    val nombre: String,
    val marca: String?,
    val porcionId: String,
    val porcionDescripcion: String,
    val porcionGramosCentesimas: Long,
    val macrosPorcion: Macros,
    val cantidadCentesimas: Long,
    val porcionesConocidas: List<Porcion> = emptyList(),
) {
    val macros: Macros get() = CalculoDeMacros.macrosDe(macrosPorcion, cantidadCentesimas)

    internal fun conPorcion(porcion: Porcion): AlimentoBorrador = copy(
        porcionId = porcion.id,
        porcionDescripcion = porcion.descripcion,
        porcionGramosCentesimas = porcion.gramosCentesimas,
        macrosPorcion = porcion.macros,
    )

    companion object {
        internal fun de(clave: Long, alimento: Alimento, porcion: Porcion, cantidadCentesimas: Long) = AlimentoBorrador(
            clave = clave,
            alimentoId = alimento.id,
            nombre = alimento.nombre,
            marca = alimento.marca,
            porcionId = porcion.id,
            porcionDescripcion = porcion.descripcion,
            porcionGramosCentesimas = porcion.gramosCentesimas,
            macrosPorcion = porcion.macros,
            cantidadCentesimas = cantidadCentesimas,
            porcionesConocidas = alimento.porciones,
        )
    }
}

/**
 * Motivo por el que el borrador no se puede guardar. Cada error dice dónde está: el día y, si corresponde, la
 * clave de la comida y del alimento, para marcarlos (spec 8.3). Sin textos: la UI los elige según el tipo.
 */
sealed interface ErrorDeBorradorPlan {

    /** El plan no tiene entre 1 y 7 días; 0 es "Agregá al menos un día". */
    data class CantidadDeDiasFueraDeRango(val cantidad: Int) : ErrorDeBorradorPlan

    /** Un día de la semana aparece más de una vez. */
    data class DiaRepetido(val dia: DiaDeLaSemana) : ErrorDeBorradorPlan

    /** Ningún día tiene comidas: el backend pide al menos una en algún día. */
    data object PlanSinComidas : ErrorDeBorradorPlan

    /** El día pasa de 8 comidas. */
    data class DemasiadasComidas(val dia: DiaDeLaSemana) : ErrorDeBorradorPlan

    /** El nombre de la comida está vacío o tiene solo espacios. */
    data class ComidaSinNombre(val dia: DiaDeLaSemana, val comida: Long) : ErrorDeBorradorPlan

    /** El nombre de la comida pasa de 60 caracteres. */
    data class NombreDeComidaDemasiadoLargo(val dia: DiaDeLaSemana, val comida: Long) : ErrorDeBorradorPlan

    /** El nombre de la comida tiene caracteres de control o de formato. */
    data class NombreDeComidaConCaracteresNoPermitidos(val dia: DiaDeLaSemana, val comida: Long) : ErrorDeBorradorPlan

    /** Otra comida anterior del mismo día tiene el mismo nombre, sin distinguir mayúsculas. */
    data class NombreDeComidaRepetido(val dia: DiaDeLaSemana, val comida: Long) : ErrorDeBorradorPlan

    /** La comida no tiene alimentos. */
    data class ComidaSinAlimentos(val dia: DiaDeLaSemana, val comida: Long) : ErrorDeBorradorPlan

    /** La comida pasa de 20 alimentos. */
    data class DemasiadosAlimentos(val dia: DiaDeLaSemana, val comida: Long) : ErrorDeBorradorPlan

    /** El mismo alimento ya aparece antes en la comida. */
    data class AlimentoRepetido(val dia: DiaDeLaSemana, val comida: Long, val alimento: Long) : ErrorDeBorradorPlan

    /** La cantidad no es mayor que 0 y hasta 9999,99. */
    data class CantidadFueraDeRango(val dia: DiaDeLaSemana, val comida: Long, val alimento: Long) : ErrorDeBorradorPlan
}

private fun DiaBorrador.validar(): List<ErrorDeBorradorPlan> = buildList {
    if (comidas.size > LimitesPlan.COMIDAS_POR_DIA_MAX) add(ErrorDeBorradorPlan.DemasiadasComidas(dia))
    val nombresVistos = mutableSetOf<String>()
    comidas.forEach { comida ->
        val errorDeNombre = comida.errorDeNombre(dia)
        when {
            errorDeNombre != null -> add(errorDeNombre)
            !nombresVistos.add(comida.nombreLimpio.lowercase()) -> add(ErrorDeBorradorPlan.NombreDeComidaRepetido(dia, comida.clave))
        }
        addAll(comida.validarAlimentos(dia))
    }
}

/**
 * Las reglas del nombre en el orden del backend: largo sin los espacios de las puntas, que no sean solo espacios
 * (incluido el no separable, que `strip()` no saca) y caracteres no permitidos en el texto crudo.
 */
private fun ComidaBorrador.errorDeNombre(dia: DiaDeLaSemana): ErrorDeBorradorPlan? {
    val limpio = nombreLimpio
    return when {
        limpio.isEmpty() || limpio.all { Character.isWhitespace(it) || Character.isSpaceChar(it) } ->
            ErrorDeBorradorPlan.ComidaSinNombre(dia, clave)
        limpio.length > LimitesPlan.NOMBRE_COMIDA_MAX -> ErrorDeBorradorPlan.NombreDeComidaDemasiadoLargo(dia, clave)
        CARACTERES_NO_PERMITIDOS.containsMatchIn(nombre) -> ErrorDeBorradorPlan.NombreDeComidaConCaracteresNoPermitidos(dia, clave)
        else -> null
    }
}

private fun ComidaBorrador.validarAlimentos(dia: DiaDeLaSemana): List<ErrorDeBorradorPlan> = buildList {
    when {
        alimentos.size < LimitesPlan.ALIMENTOS_POR_COMIDA.first -> add(ErrorDeBorradorPlan.ComidaSinAlimentos(dia, clave))
        alimentos.size > LimitesPlan.ALIMENTOS_POR_COMIDA.last -> add(ErrorDeBorradorPlan.DemasiadosAlimentos(dia, clave))
    }
    val vistos = mutableSetOf<String>()
    alimentos.forEach { alimento ->
        if (!esCantidadDelPlanValida(alimento.cantidadCentesimas)) {
            add(ErrorDeBorradorPlan.CantidadFueraDeRango(dia, clave, alimento.clave))
        }
        if (!vistos.add(alimento.alimentoId)) add(ErrorDeBorradorPlan.AlimentoRepetido(dia, clave, alimento.clave))
    }
}

/** Lo que se manda al guardar, sin claves ni datos derivados: lo que compara [BorradorPlan.hayCambios]. */
private fun DiaBorrador.contenido(): Any = dia to comidas.map { comida ->
    comida.nombreLimpio to comida.alimentos.map { Triple(it.alimentoId, it.porcionId, it.cantidadCentesimas) }
}

/** Una clave mayor que todas las de [dias]. */
private fun siguienteClave(dias: List<DiaBorrador>): Long =
    dias.flatMap { dia -> dia.comidas.flatMap { comida -> listOf(comida.clave) + comida.alimentos.map { it.clave } } }
        .maxOrNull()?.plus(1) ?: 1L

private fun List<DiaBorrador>.ordenados(): List<DiaBorrador> = sortedBy { it.dia }

private fun <T> List<T>.reemplazando(indice: Int, valor: T): List<T> = toMutableList().apply { set(indice, valor) }
